package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.Opcodes
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction31c
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.iface.Annotation
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.DualReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodProtoReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.Reference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.iface.value.AnnotationEncodedValue
import com.android.tools.smali.dexlib2.iface.value.ArrayEncodedValue
import com.android.tools.smali.dexlib2.iface.value.EncodedValue
import com.android.tools.smali.dexlib2.iface.value.EnumEncodedValue
import com.android.tools.smali.dexlib2.iface.value.FieldEncodedValue
import com.android.tools.smali.dexlib2.iface.value.MethodEncodedValue
import com.android.tools.smali.dexlib2.iface.value.StringEncodedValue
import com.android.tools.smali.dexlib2.iface.value.TypeEncodedValue
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.immutable.value.ImmutableStringEncodedValue
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore
import com.android.tools.smali.dexlib2.writer.pool.DexPool
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.ArrayDeque
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class PatchSummary(
    val patchedDexFiles: List<String>,
    val appliedHooks: Int,
    val expectedHooks: Int,
    val payloadDexName: String,
    val payloadClassCount: Int,
    val payloadDexBytes: Int,
    val elapsedMs: Long
)

object ApkPatcher {
    private const val BASELINE_PROF_PATH = "assets/dexopt/baseline.prof"
    private const val BASELINE_PROFM_PATH = "assets/dexopt/baseline.profm"
    internal const val MAX_DEX_TABLE_ITEMS = 65536

    private const val STOCK_ACCOUNT_TYPE = "com.reddit.account"

    fun patch(
        hostApk: File,
        moduleApk: File,
        outputApk: File,
        cloneAccountType: String? = null
    ): PatchSummary {
        val startMs = System.currentTimeMillis()
        require(hostApk.isFile) { "Missing host APK: ${hostApk.absolutePath}" }
        require(moduleApk.isFile) { "Missing module APK: ${moduleApk.absolutePath}" }

        println("Resolving structural anchors in ${hostApk.name}...")
        val report = AnchorResolver.resolveAll(hostApk, PatchAnchors.ALL_TARGETS, ignoreKnownNames = true)
        if (!report.allVerifiedUnique) {
            throw IllegalStateException(
                "Anchor resolution failed: unique=${report.uniqueCount}/${report.targets.size}, " +
                    "ambiguous=${report.ambiguousTargets.map { it.anchor.id }}, " +
                    "missing=${report.missingTargets.map { it.anchor.id }}"
            )
        }
        val symbols = HostSymbolResolver.resolve(hostApk, report)
        println(
            "  Resolved ${report.uniqueCount}/${report.targets.size} anchors " +
                "(exact=${report.exactCount}, remapped=${report.remappedCount}); " +
                "symbols: ad=${symbols.adPostClass}, promoted=${symbols.promotedCellClass}, " +
                "rec=${symbols.recommendationCellClass}, survey=${symbols.surveyCellClass}, " +
                "cellsMethod=${symbols.postCellsMethod}, " +
                "adErr=${symbols.commentAdErrorType}/${symbols.commentAdWrapperType}"
        )

        val patcher = RedditPatches(report, symbols)
        val patchedDexBytes = LinkedHashMap<String, ByteArray>()
        val dexRemaps = LinkedHashMap<String, BaselineProfileFilter.DexRemap>()
        val untouchedDexInfo = LinkedHashMap<String, BaselineProfileFilter.UntouchedDexInfo>()
        val hostClasses = HashSet<String>(131072)
        val spilledClasses = ArrayList<ClassDef>()
        val spilledTypes = HashSet<String>()
        val pinnedInOriginalDex = setOf(PatchAnchors.FRONTPAGE_APPLICATION)

        ZipFile(hostApk).use { zf ->
            val dexEntries = zf.entries().asSequence()
                .filter { it.name.matches(Regex("classes[0-9]*\\.dex")) }
                .sortedBy { dexOrdinal(it.name) }
                .toList()
            val maxOrdinal = dexEntries.maxOfOrNull { dexOrdinal(it.name) } ?: 1
            val payloadDexName = "classes${maxOrdinal + 1}.dex"

            println("Scanning ${dexEntries.size} host DEX file(s)...")
            for (entry in dexEntries) {
                val raw = zf.getInputStream(entry).use { it.readBytes() }
                val dex = DexBackedDexFile.fromInputStream(null, BufferedInputStream(raw.inputStream()))
                for (cls in dex.classes) {
                    hostClasses.add(cls.type)
                }
                val hasAccountString = cloneAccountType != null && dex.stringSection.any { it == STOCK_ACCOUNT_TYPE }
                val needsPatch = dex.classes.any { it.type in patcher.targetClasses } || hasAccountString
                if (!needsPatch) {
                    val types = Array(dex.typeSection.size) { i -> dex.typeSection[i] }
                    untouchedDexInfo[entry.name] = BaselineProfileFilter.UntouchedDexInfo(
                        crc32 = entry.crc.toInt(),
                        numMethodIds = dex.methodSection.size,
                        numTypeIds = types.size,
                        typeIdToClassDefIdx = buildTypeIdToClassDefIdx(dex, types)
                    )
                    continue
                }

                val (oldTypes, oldMethods) = extractDexTables(dex)
                val allClasses = dex.classes.toList()
                val patchedMap = LinkedHashMap<String, ClassDef>()
                var acctRewrites = 0
                for (cls in allClasses) {
                    var current: ClassDef = cls
                    var modified = false
                    if (cls.type in patcher.targetClasses) {
                        current = patcher.patchClass(current)
                        modified = true
                    }
                    if (cloneAccountType != null && hasAccountString) {
                        val (rewritten, count) = rewriteAccountTypeStrings(current, STOCK_ACCOUNT_TYPE, cloneAccountType)
                        if (count > 0) {
                            current = rewritten
                            acctRewrites += count
                            modified = true
                        }
                    }
                    if (modified) {
                        patchedMap[cls.type] = current
                    }
                }
                val (pool, localSpilled) = buildFittingDexPool(
                    opcodes = dex.opcodes,
                    allClasses = allClasses,
                    patchedMap = patchedMap,
                    pinnedTypes = pinnedInOriginalDex
                )
                for (sc in localSpilled) {
                    spilledClasses.add(sc)
                    spilledTypes.add(sc.type)
                    hostClasses.remove(sc.type)
                }

                val outStore = MemoryDataStore(raw.size + 65536)
                pool.writeTo(outStore)
                val patchedBytes = outStore.data.copyOf(outStore.size)
                patchedDexBytes[entry.name] = patchedBytes

                val patchedDex = DexBackedDexFile.fromInputStream(null, BufferedInputStream(patchedBytes.inputStream()))
                val (newTypes, newMethods) = extractDexTables(patchedDex)
                val newTypeMap = HashMap<String, Int>(newTypes.size * 2)
                for (i in newTypes.indices) newTypeMap.putIfAbsent(newTypes[i], i)
                val newMethodMap = HashMap<String, Int>(newMethods.size * 2)
                for (i in newMethods.indices) newMethodMap.putIfAbsent(newMethods[i], i)
                val newCrc = CRC32().apply { update(patchedBytes) }.value.toInt()
                dexRemaps[entry.name] = BaselineProfileFilter.DexRemap(
                    oldCrc32 = entry.crc.toInt(),
                    newCrc32 = newCrc,
                    oldTypeDescriptors = oldTypes,
                    oldMethodKeys = oldMethods,
                    newTypeIndexByDescriptor = newTypeMap,
                    newMethodIndexByKey = newMethodMap,
                    newNumMethodIds = newMethods.size,
                    newNumTypeIds = newTypes.size,
                    newTypeIdToClassDefIdx = buildTypeIdToClassDefIdx(patchedDex, newTypes)
                )
                val spillNote = if (localSpilled.isNotEmpty()) {
                    ", spilled ${localSpilled.size} class(es) to $payloadDexName"
                } else {
                    ""
                }
                val acctNote = if (acctRewrites > 0) ", accountType=$acctRewrites" else ""
                println("  Patched ${entry.name}: ${patchedMap.size} class(es)$spillNote$acctNote (${raw.size / 1024} -> ${outStore.size / 1024} KiB, methods=${newMethods.size})")
            }

            patcher.verifyAllApplied()

            val (payloadBytes, payloadClassCount) = buildPayloadDex(moduleApk, hostClasses, symbols, spilledClasses)
            println("Built $payloadDexName: $payloadClassCount class(es) (${spilledClasses.size} spilled), ${payloadBytes.size / 1024} KiB")

            val payloadProfile = buildPayloadBaselineProfile(payloadDexName, payloadBytes)
            println("Built $payloadDexName baseline profile: ${payloadProfile.classTypeIndices.size} class(es), ${payloadProfile.hotMethodIndices.size} hot method(s)")
            val filteredProfile = zf.getEntry(BASELINE_PROF_PATH)?.let { entry ->
                val rawProf = zf.getInputStream(entry).use { it.readBytes() }
                BaselineProfileFilter.remapAndFilterP010WithInfo(
                    original = rawProf,
                    remaps = dexRemaps,
                    untouchedDexInfo = untouchedDexInfo,
                    syntheticEntries = listOf(payloadProfile)
                )
            }
            if (filteredProfile != null) {
                val untouched = filteredProfile.keptDexCount - filteredProfile.remappedDexCount - filteredProfile.syntheticDexCount
                println("Updated $BASELINE_PROF_PATH: kept ${filteredProfile.keptDexCount}/${filteredProfile.totalDexCount} DEX entries ($untouched untouched, ${filteredProfile.remappedDexCount} remapped, ${filteredProfile.syntheticDexCount} payload, ${filteredProfile.bytes.size / 1024} KiB)")
                val profm = filteredProfile.profmBytes
                if (profm != null) {
                    println("Updated $BASELINE_PROFM_PATH: ${profm.size / 1024} KiB (${filteredProfile.keptDexCount} DEX entries)")
                } else {
                    println("Dropped $BASELINE_PROFM_PATH (could not build M002 metadata)")
                }
            } else {
                println("Dropped $BASELINE_PROF_PATH (missing or incompatible)")
            }

            outputApk.parentFile?.mkdirs()
            ZipOutputStream(FileOutputStream(outputApk)).use { zos ->
                zos.setLevel(Deflater.BEST_COMPRESSION)
                var wroteProfm = false
                val entries = zf.entries()
                while (entries.hasMoreElements()) {
                    val entry = entries.nextElement()
                    val name = entry.name
                    if (shouldDropEntry(name)) continue
                    if (name == BASELINE_PROF_PATH) {
                        if (filteredProfile != null) {
                            writeEntry(zos, name, filteredProfile.bytes, ZipEntry.STORED)
                        }
                        continue
                    }
                    if (name == BASELINE_PROFM_PATH) {
                        val profm = filteredProfile?.profmBytes
                        if (profm != null) {
                            writeEntry(zos, name, profm, ZipEntry.STORED)
                            wroteProfm = true
                        }
                        continue
                    }
                    val replacement = patchedDexBytes[name]
                    if (replacement != null) {
                        writeEntry(zos, name, replacement, entry.method)
                    } else {
                        val bytes = zf.getInputStream(entry).use { it.readBytes() }
                        writeEntry(zos, name, bytes, entry.method)
                    }
                }
                if (!wroteProfm) {
                    filteredProfile?.profmBytes?.let { writeEntry(zos, BASELINE_PROFM_PATH, it, ZipEntry.STORED) }
                }
                val dexMethod = dexEntries.lastOrNull()?.method ?: ZipEntry.DEFLATED
                writeEntry(zos, payloadDexName, payloadBytes, dexMethod)
            }

            val elapsed = System.currentTimeMillis() - startMs
            return PatchSummary(
                patchedDexFiles = patchedDexBytes.keys.toList(),
                appliedHooks = patcher.appliedCount(),
                expectedHooks = patcher.expectedSites.size,
                payloadDexName = payloadDexName,
                payloadClassCount = payloadClassCount,
                payloadDexBytes = payloadBytes.size,
                elapsedMs = elapsed
            )
        }
    }

    private fun rewriteAccountTypeStrings(
        cls: ClassDef,
        oldValue: String,
        newValue: String
    ): Pair<ClassDef, Int> {
        var count = 0
        val newStaticFields = ArrayList<com.android.tools.smali.dexlib2.iface.Field>()
        var fieldsChanged = false
        for (f in cls.staticFields) {
            val init = f.initialValue
            if (init is StringEncodedValue && init.value == oldValue) {
                newStaticFields.add(
                    ImmutableField(
                        f.definingClass,
                        f.name,
                        f.type,
                        f.accessFlags,
                        ImmutableStringEncodedValue(newValue),
                        f.annotations,
                        f.hiddenApiRestrictions
                    )
                )
                count++
                fieldsChanged = true
            } else {
                newStaticFields.add(f)
            }
        }

        fun rewriteMethod(m: com.android.tools.smali.dexlib2.iface.Method): com.android.tools.smali.dexlib2.iface.Method {
            val impl = m.implementation ?: return m
            var methodChanged = false
            val insns = impl.instructions.toList()
            for (insn in insns) {
                if ((insn.opcode == Opcode.CONST_STRING || insn.opcode == Opcode.CONST_STRING_JUMBO) &&
                    insn is ReferenceInstruction && (insn.reference as? StringReference)?.string == oldValue
                ) {
                    methodChanged = true
                    break
                }
            }
            if (!methodChanged) return m
            val mutable = MutableMethodImplementation(impl)
            val mInsns = mutable.instructions
            for (i in mInsns.indices) {
                val insn = mInsns[i]
                if ((insn.opcode == Opcode.CONST_STRING || insn.opcode == Opcode.CONST_STRING_JUMBO) &&
                    insn is ReferenceInstruction && (insn.reference as? StringReference)?.string == oldValue
                ) {
                    val reg = (insn as OneRegisterInstruction).registerA
                    val replacement = if (insn.opcode == Opcode.CONST_STRING_JUMBO) {
                        BuilderInstruction31c(Opcode.CONST_STRING_JUMBO, reg, ImmutableStringReference(newValue))
                    } else {
                        BuilderInstruction21c(Opcode.CONST_STRING, reg, ImmutableStringReference(newValue))
                    }
                    mutable.replaceInstruction(i, replacement)
                    count++
                }
            }
            return ImmutableMethod(
                m.definingClass,
                m.name,
                m.parameters,
                m.returnType,
                m.accessFlags,
                m.annotations,
                m.hiddenApiRestrictions,
                mutable
            )
        }

        val beforeCount = count
        val newDirect = cls.directMethods.map(::rewriteMethod)
        val newVirtual = cls.virtualMethods.map(::rewriteMethod)
        if (!fieldsChanged && count == beforeCount) {
            return cls to 0
        }
        return ImmutableClassDef(
            cls.type,
            cls.accessFlags,
            cls.superclass,
            cls.interfaces,
            cls.sourceFile,
            cls.annotations,
            if (fieldsChanged) newStaticFields else cls.staticFields,
            cls.instanceFields,
            newDirect,
            newVirtual
        ) to count
    }

    internal fun exceedsDexLimit(methodCount: Int, fieldCount: Int, typeCount: Int): Boolean =
        methodCount > MAX_DEX_TABLE_ITEMS || fieldCount > MAX_DEX_TABLE_ITEMS || typeCount > MAX_DEX_TABLE_ITEMS

    internal fun buildFittingDexPool(
        opcodes: Opcodes,
        allClasses: List<ClassDef>,
        patchedMap: Map<String, ClassDef>,
        pinnedTypes: Set<String>
    ): Pair<DexPool, List<ClassDef>> {
        val spillSet = LinkedHashSet<String>()
        val spilled = ArrayList<ClassDef>()

        fun buildPool(): DexPool {
            val pool = DexPool(opcodes)
            for (cls in allClasses) {
                if (cls.type in spillSet) continue
                pool.internClass(patchedMap[cls.type] ?: cls)
            }
            return pool
        }

        fun isOver(pool: DexPool): Boolean = exceedsDexLimit(
            methodCount = pool.methodSection.itemCount,
            fieldCount = pool.fieldSection.itemCount,
            typeCount = pool.typeSection.itemCount
        )

        var pool = buildPool()
        if (!isOver(pool)) return pool to spilled

        // First spill non-pinned patched classes to the overflow/payload DEX.
        for (cls in patchedMap.values) {
            if (!isOver(pool)) break
            if (cls.type in pinnedTypes || cls.type in spillSet) continue
            spillSet.add(cls.type)
            spilled.add(cls)
            pool = buildPool()
        }

        // If still over limit, spill untouched non-pinned classes from the end (preferring non-framework classes with >= 4 methods).
        if (isOver(pool)) {
            val candidates = allClasses.asReversed()
                .filter { it.type !in spillSet && it.type !in pinnedTypes }
                .sortedBy { cls ->
                    val isFramework = cls.type.startsWith("Landroid/") || cls.type.startsWith("Landroidx/")
                    val hasEnoughMethods = cls.methods.count() >= 4
                    when {
                        !isFramework && hasEnoughMethods -> 0
                        !isFramework -> 1
                        hasEnoughMethods -> 2
                        else -> 3
                    }
                }
            for (cls in candidates) {
                if (!isOver(pool)) break
                spillSet.add(cls.type)
                spilled.add(cls)
                pool = buildPool()
            }
        }

        check(!isOver(pool)) {
            "DEX still exceeds 65536 limit after spilling ${spilled.size} class(es): " +
                "methods=${pool.methodSection.itemCount}, fields=${pool.fieldSection.itemCount}, types=${pool.typeSection.itemCount}"
        }
        return pool to spilled
    }

    private fun buildPayloadDex(
        moduleApk: File,
        hostClasses: Set<String>,
        symbols: HostSymbolsResolved,
        spilledClasses: List<ClassDef>
    ): Pair<ByteArray, Int> {
        val moduleClasses = LinkedHashMap<String, ClassDef>()
        ZipFile(moduleApk).use { zf ->
            val dexEntries = zf.entries().asSequence()
                .filter { it.name.matches(Regex("classes[0-9]*\\.dex")) }
                .sortedBy { dexOrdinal(it.name) }
                .toList()
            for (entry in dexEntries) {
                val raw = zf.getInputStream(entry).use { it.readBytes() }
                val dex = DexBackedDexFile.fromInputStream(null, BufferedInputStream(raw.inputStream()))
                for (cls in dex.classes) {
                    moduleClasses.putIfAbsent(cls.type, cls)
                }
            }
        }

        val selected = selectReachablePayloadClasses(moduleClasses, hostClasses)
        val pool = DexPool(Opcodes.forApi(29))
        for (cls in spilledClasses) {
            pool.internClass(cls)
        }
        var stamped = false
        for (cls in selected) {
            if (cls.type == HostSymbolResolver.HOST_SYMBOLS_DESCRIPTOR) {
                pool.internClass(HostSymbolResolver.stampHostSymbols(cls, symbols))
                stamped = true
            } else {
                pool.internClass(cls)
            }
        }
        check(stamped) { "Payload did not contain ${HostSymbolResolver.HOST_SYMBOLS_DESCRIPTOR}" }
        check(!exceedsDexLimit(pool.methodSection.itemCount, pool.fieldSection.itemCount, pool.typeSection.itemCount)) {
            "Payload/overflow DEX exceeds 65536 limit: methods=${pool.methodSection.itemCount}, " +
                "fields=${pool.fieldSection.itemCount}, types=${pool.typeSection.itemCount}"
        }

        val store = MemoryDataStore(512 * 1024)
        pool.writeTo(store)
        return store.data.copyOf(store.size) to (selected.size + spilledClasses.size)
    }

    internal fun selectReachablePayloadClasses(
        moduleClasses: Map<String, ClassDef>,
        hostClasses: Set<String>
    ): List<ClassDef> {
        val selected = LinkedHashMap<String, ClassDef>()
        val queue = ArrayDeque<ClassDef>()

        for (cls in moduleClasses.values) {
            val t = cls.type
            if (t.startsWith("Ldev/romaddit/mod/")) {
                if (selected.putIfAbsent(t, cls) == null) {
                    queue.addLast(cls)
                }
            }
        }

        val deps = HashSet<String>()
        while (queue.isNotEmpty()) {
            val cls = queue.removeFirst()
            deps.clear()
            collectReferencedTypes(cls, deps)
            for (raw in deps) {
                val dep = normalizeClassDescriptor(raw) ?: continue
                if (dep !in hostClasses && dep !in selected) {
                    val target = moduleClasses[dep] ?: continue
                    selected[dep] = target
                    queue.addLast(target)
                }
            }
        }

        return selected.values.toList()
    }

    private fun normalizeClassDescriptor(raw: String?): String? {
        if (raw.isNullOrEmpty()) return null
        val trimmed = raw.trimStart('[')
        return if (trimmed.startsWith('L')) trimmed else null
    }

    private fun collectReferencedTypes(cls: ClassDef, out: MutableSet<String>) {
        cls.superclass?.let(out::add)
        out.addAll(cls.interfaces)
        collectAnnotations(cls.annotations, out)

        for (field in cls.fields) {
            out.add(field.type)
            collectAnnotations(field.annotations, out)
            field.initialValue?.let { collectEncodedValue(it, out) }
        }

        for (method in cls.methods) {
            out.add(method.returnType)
            for (paramType in method.parameterTypes) {
                out.add(paramType.toString())
            }
            for (param in method.parameters) {
                collectAnnotations(param.annotations, out)
            }
            collectAnnotations(method.annotations, out)

            val impl = method.implementation ?: continue
            for (insn in impl.instructions) {
                if (insn is ReferenceInstruction) {
                    collectReference(insn.reference, out)
                }
                if (insn is DualReferenceInstruction) {
                    collectReference(insn.reference2, out)
                }
            }
            for (tb in impl.tryBlocks) {
                for (handler in tb.exceptionHandlers) {
                    handler.exceptionType?.let(out::add)
                }
            }
        }
    }

    private fun collectReference(ref: Reference?, out: MutableSet<String>) {
        when (ref) {
            is TypeReference -> out.add(ref.type)
            is FieldReference -> {
                out.add(ref.definingClass)
                out.add(ref.type)
            }
            is MethodReference -> {
                out.add(ref.definingClass)
                out.add(ref.returnType)
                for (p in ref.parameterTypes) {
                    out.add(p.toString())
                }
            }
            is MethodProtoReference -> {
                out.add(ref.returnType)
                for (p in ref.parameterTypes) {
                    out.add(p.toString())
                }
            }
        }
    }

    private fun collectAnnotations(annotations: Set<Annotation>, out: MutableSet<String>) {
        for (ann in annotations) {
            out.add(ann.type)
            for (el in ann.elements) {
                collectEncodedValue(el.value, out)
            }
        }
    }

    private fun collectEncodedValue(value: EncodedValue, out: MutableSet<String>) {
        when (value) {
            is TypeEncodedValue -> out.add(value.value)
            is FieldEncodedValue -> {
                out.add(value.value.definingClass)
                out.add(value.value.type)
            }
            is MethodEncodedValue -> {
                out.add(value.value.definingClass)
                out.add(value.value.returnType)
                for (p in value.value.parameterTypes) {
                    out.add(p.toString())
                }
            }
            is EnumEncodedValue -> {
                out.add(value.value.definingClass)
                out.add(value.value.type)
            }
            is AnnotationEncodedValue -> {
                out.add(value.type)
                for (el in value.elements) {
                    collectEncodedValue(el.value, out)
                }
            }
            is ArrayEncodedValue -> {
                for (item in value.value) {
                    collectEncodedValue(item, out)
                }
            }
        }
    }

    private fun shouldDropEntry(name: String): Boolean {
        if (name.startsWith("META-INF/")) {
            val upper = name.uppercase()
            if (upper.endsWith(".SF") || upper.endsWith(".RSA") ||
                upper.endsWith(".DSA") || upper.endsWith(".EC") ||
                upper == "META-INF/MANIFEST.MF"
            ) return true
        }
        return false
    }

    private fun writeEntry(zos: ZipOutputStream, name: String, data: ByteArray, method: Int) {
        val entry = ZipEntry(name)
        entry.time = 0L
        if (method == ZipEntry.STORED) {
            entry.method = ZipEntry.STORED
            entry.size = data.size.toLong()
            entry.compressedSize = data.size.toLong()
            val crc = CRC32()
            crc.update(data)
            entry.crc = crc.value
        } else {
            entry.method = ZipEntry.DEFLATED
        }
        zos.putNextEntry(entry)
        zos.write(data)
        zos.closeEntry()
    }

    private fun buildPayloadBaselineProfile(
        payloadDexName: String,
        payloadBytes: ByteArray
    ): BaselineProfileFilter.SyntheticDexProfile {
        val dex = DexBackedDexFile.fromInputStream(null, BufferedInputStream(payloadBytes.inputStream()))
        val (types, methods) = extractDexTables(dex)
        val typeIdxByDesc = HashMap<String, Int>(types.size * 2)
        for (i in types.indices) typeIdxByDesc.putIfAbsent(types[i], i)
        val methodIdxByKey = HashMap<String, Int>(methods.size * 2)
        for (i in methods.indices) methodIdxByKey.putIfAbsent(methods[i], i)

        val hotClasses = ArrayList<Int>()
        val hotMethods = ArrayList<Int>()
        for (cls in dex.classes) {
            val t = cls.type
            if (!t.startsWith("Ldev/romaddit/mod/")) continue
            if (t.startsWith("Ldev/romaddit/mod/SettingsDialog")) continue
            typeIdxByDesc[t]?.let(hotClasses::add)
            for (m in cls.directMethods) {
                if (m.implementation == null) continue
                methodIdxByKey[fullMethodKey(m)]?.let(hotMethods::add)
            }
            for (m in cls.virtualMethods) {
                if (m.implementation == null) continue
                methodIdxByKey[fullMethodKey(m)]?.let(hotMethods::add)
            }
        }
        check(hotMethods.isNotEmpty()) { "Payload baseline profile matched 0 hot methods" }
        val crc = CRC32().apply { update(payloadBytes) }.value.toInt()
        val midArray = hotMethods.toIntArray()
        return BaselineProfileFilter.SyntheticDexProfile(
            dexName = payloadDexName,
            dexCrc32 = crc,
            numMethodIds = methods.size,
            classTypeIndices = hotClasses.toIntArray(),
            hotMethodIndices = midArray,
            startupMethodIndices = midArray,
            postStartupMethodIndices = midArray,
            numTypeIds = types.size,
            typeIdToClassDefIdx = buildTypeIdToClassDefIdx(dex, types)
        )
    }

    private fun buildTypeIdToClassDefIdx(dex: DexBackedDexFile, typeDescs: Array<String>): IntArray {
        val typeIdxByDesc = HashMap<String, Int>(typeDescs.size * 2)
        for (i in typeDescs.indices) typeIdxByDesc.putIfAbsent(typeDescs[i], i)
        val map = IntArray(typeDescs.size) { -1 }
        var cdefIdx = 0
        for (cls in dex.classes) {
            val tid = typeIdxByDesc[cls.type]
            if (tid != null && tid in map.indices) {
                map[tid] = cdefIdx
            }
            cdefIdx++
        }
        return map
    }

    private fun fullMethodKey(m: MethodReference): String = buildString(64) {
        append(m.definingClass)
        append("->")
        append(m.name)
        append('(')
        for (p in m.parameterTypes) append(p)
        append(')')
        append(m.returnType)
    }

    private fun extractDexTables(dex: DexBackedDexFile): Pair<Array<String>, Array<String>> {
        val types = dex.typeSection
        val typeDescs = Array(types.size) { i -> types[i] }
        val methods = dex.methodSection
        val methodKeys = Array(methods.size) { i -> fullMethodKey(methods[i]) }
        return typeDescs to methodKeys
    }

    private fun dexOrdinal(name: String): Int {
        if (name == "classes.dex") return 1
        return name.removePrefix("classes").removeSuffix(".dex").toIntOrNull() ?: Int.MAX_VALUE
    }
}

package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipFile

fun main(args: Array<String>) {
    if (args.size == 2 && (args[0] == "--verify-anchors" || args[0] == "--resolve-anchors")) {
        val verifyOnly = args[0] == "--verify-anchors"
        val hostApk = File(args[1])
        val report = AnchorResolver.resolveAll(hostApk, PatchAnchors.ALL_TARGETS, ignoreKnownNames = true)
        println(
            "ANCHOR SCAN: ${report.scannedClasses} classes across ${report.scannedDexFiles} DEXs in ${report.elapsedMs}ms"
        )
        println(
            "  Unique: ${report.uniqueCount}/${report.targets.size} " +
                "(exact=${report.exactCount}, remapped=${report.remappedCount}, " +
                "ambiguous=${report.ambiguousTargets.size}, missing=${report.missingTargets.size})"
        )
        if (!verifyOnly) {
            for (t in report.targets) {
                val dest = t.resolvedDescriptor ?: t.candidates.joinToString(",")
                println("  [${t.status}] ${t.anchor.id}: ${t.anchor.knownDescriptor} -> $dest (${t.dexName ?: "-"})")
                for ((site, sig) in t.resolvedMethods) {
                    println("      $site -> $sig")
                }
            }
            if (report.allVerifiedUnique) {
                val symbols = HostSymbolResolver.resolve(hostApk, report)
                println("HOST SYMBOLS:")
                println("  AD_POST_CLASS=${symbols.adPostClass}")
                println("  PROMOTED_CELL_CLASS=${symbols.promotedCellClass}")
                println("  RECOMMENDATION_CELL_CLASS=${symbols.recommendationCellClass}")
                println("  SURVEY_CELL_CLASS=${symbols.surveyCellClass}")
                println("  POST_CELLS_METHOD=${symbols.postCellsMethod}")
                println("  METADATA_CELL_CLASS=${symbols.metadataCellClass}")
                println("  METADATA_IS_RECOMMENDED_FIELD=${symbols.metadataIsRecommendedField}")
                println("  METADATA_DOMAIN_FIELD=${symbols.metadataDomainField}")
                println("  METADATA_PATH_FIELD=${symbols.metadataPathField}")
                println("  VIDEO_ELEMENT_CLASS=${symbols.videoElementClass}")
                println("  VIDEO_URL_FIELD=${symbols.videoUrlField}")
                println("  VIDEO_IS_GIF_FIELD=${symbols.videoIsGifField}")
                println("  VIDEO_TYPE_FIELD=${symbols.videoTypeField}")
                println("  VIDEO_MP4_DETAILS_FIELD=${symbols.videoMp4DetailsField}")
                println("  VIDEO_MEDIA_SYNTHESIS_FIELD=${symbols.videoMediaSynthesisField}")
                println("  VIDEO_PREFETCH_FIELD=${symbols.videoPrefetchField}")
                println("  EMPTY_PERSISTENT_LIST_CLASS=${symbols.emptyPersistentListClass}")
                println("  EMPTY_PERSISTENT_LIST_FIELD=${symbols.emptyPersistentListField}")
                println("  COMMENT_AD_ERROR_TYPE=${symbols.commentAdErrorType}")
                println("  COMMENT_AD_WRAPPER_TYPE=${symbols.commentAdWrapperType}")
                println("  VISIBLE_VISIBILITY=${symbols.visibleVisibilityOwner}->${symbols.visibleVisibilityFieldName}:${symbols.visibleVisibilityFieldType}")
                println("  SETTINGS_ICON=${symbols.settingsIconOwner}->${symbols.settingsIconFieldName}:${symbols.settingsIconFieldType}")
            }
        } else {
            for (t in report.ambiguousTargets) {
                println("  [AMBIGUOUS] ${t.anchor.id} (${t.anchor.knownDescriptor}): ${t.candidates}")
            }
            for (t in report.missingTargets) {
                println("  [MISSING] ${t.anchor.id} (${t.anchor.knownDescriptor}) missingMethods=${t.missingMethods}")
            }
        }
        if (verifyOnly && (!report.allVerifiedUnique || report.remappedCount > 0)) {
            kotlin.system.exitProcess(2)
        }
        if (!verifyOnly && !report.allVerifiedUnique) {
            kotlin.system.exitProcess(2)
        }
        return
    }

    if (args.size == 2 && args[0] == "--verify-output") {
        verifyOutputApk(File(args[1]))
        return
    }

    var cloneAccountType: String? = null
    val positional = ArrayList<String>(3)
    var argIdx = 0
    while (argIdx < args.size) {
        when (args[argIdx]) {
            "--clone-account-type" -> {
                if (argIdx + 1 >= args.size) {
                    System.err.println("Missing value for --clone-account-type")
                    kotlin.system.exitProcess(1)
                }
                cloneAccountType = args[argIdx + 1]
                argIdx += 2
            }
            else -> {
                positional.add(args[argIdx])
                argIdx++
            }
        }
    }

    if (positional.size != 3) {
        System.err.println("Usage: patcher [--clone-account-type <type>] <host-apk> <module-apk> <output-unsigned-apk>")
        System.err.println("   or: patcher --verify-anchors <host-apk>")
        System.err.println("   or: patcher --resolve-anchors <host-apk>")
        System.err.println("   or: patcher --verify-output <patched-apk>")
        kotlin.system.exitProcess(1)
    }
    val hostApk = File(positional[0])
    val moduleApk = File(positional[1])
    val outputApk = File(positional[2])

    val summary = ApkPatcher.patch(hostApk, moduleApk, outputApk, cloneAccountType = cloneAccountType)
    println("DONE in ${summary.elapsedMs}ms")
    println("  Patched DEX files (${summary.patchedDexFiles.size}): ${summary.patchedDexFiles.joinToString(", ")}")
    println("  Hooks applied: ${summary.appliedHooks}/${summary.expectedHooks}")
    println("  Payload: ${summary.payloadDexName} (${summary.payloadClassCount} classes, ${summary.payloadDexBytes / 1024} KiB)")
    println("  Output: ${outputApk.absolutePath} (${outputApk.length() / (1024 * 1024)} MiB)")
}

private fun verifyOutputApk(apk: File) {
    require(apk.isFile) { "Missing APK: ${apk.absolutePath}" }
    ZipFile(apk).use { zf ->
        val dexEntries = zf.entries().asSequence()
            .filter { it.name.matches(Regex("classes[0-9]*\\.dex")) }
            .sortedBy {
                if (it.name == "classes.dex") 1
                else it.name.removePrefix("classes").removeSuffix(".dex").toIntOrNull() ?: Int.MAX_VALUE
            }
            .toList()
        val payloadName = dexEntries.last().name
        val seenClasses = HashMap<String, String>(131072)
        val hostSuperclass = HashMap<String, String?>(131072)
        val hostInterfaces = HashMap<String, List<String>>(65536)
        val hostFields = HashSet<String>(262144)
        val hostMethods = HashSet<String>(262144)
        val payloadClasses = ArrayList<String>()
        var duplicateCollisions = 0
        val collisions = ArrayList<String>()
        val stampedSymbols = LinkedHashMap<String, String>()
        var runtimeHookRefs = 0
        val payloadFieldRefs = ArrayList<Pair<String, String>>()
        val payloadMethodRefs = ArrayList<Pair<String, String>>()
        val payloadClassSet = HashSet<String>()

        fun fieldKey(owner: String, name: String, type: String) = "$owner->$name:$type"
        fun methodKey(owner: String, name: String, params: List<CharSequence>, ret: String) =
            buildString(64) {
                append(owner).append("->").append(name).append('(')
                for (p in params) append(p)
                append(')').append(ret)
            }

        for (entry in dexEntries) {
            val raw = zf.getInputStream(entry).use { it.readBytes() }
            val dex = DexBackedDexFile.fromInputStream(null, BufferedInputStream(raw.inputStream()))
            val isPayload = entry.name == payloadName
            for (methodRef in dex.methodSection) {
                if (methodRef.definingClass == DexPatchPrimitives.RUNTIME_CLASS) {
                    runtimeHookRefs++
                }
                if (isPayload) {
                    val mSig = buildString(48) {
                        append(methodRef.name).append('(')
                        for (p in methodRef.parameterTypes) append(p)
                        append(')').append(methodRef.returnType)
                    }
                    payloadMethodRefs.add(methodRef.definingClass to mSig)
                }
            }
            if (isPayload) {
                for (fieldRef in dex.fieldSection) {
                    payloadFieldRefs.add(fieldRef.definingClass to "${fieldRef.name}:${fieldRef.type}")
                }
            }
            for (cls in dex.classes) {
                val prevDex = seenClasses.putIfAbsent(cls.type, entry.name)
                if (prevDex != null) {
                    duplicateCollisions++
                    if (collisions.size < 20) collisions.add("${cls.type}($prevDex+${entry.name})")
                }
                if (isPayload) {
                    payloadClasses.add(cls.type)
                    payloadClassSet.add(cls.type)
                    if (cls.type == HostSymbolResolver.HOST_SYMBOLS_DESCRIPTOR) {
                        val clinit = cls.directMethods.firstOrNull { it.name == "<clinit>" }
                        val insns = clinit?.implementation?.instructions?.toList().orEmpty()
                        var lastStr: String? = null
                        for (insn in insns) {
                            if (insn is ReferenceInstruction) {
                                when (val ref = insn.reference) {
                                    is StringReference -> lastStr = ref.string
                                    is FieldReference -> if (lastStr != null) {
                                        stampedSymbols[ref.name] = lastStr
                                        lastStr = null
                                    }
                                }
                            }
                        }
                    }
                } else {
                    hostSuperclass[cls.type] = cls.superclass
                    if (cls.interfaces.isNotEmpty()) {
                        hostInterfaces[cls.type] = cls.interfaces.toList()
                    }
                    for (f in cls.staticFields) hostFields.add(fieldKey(cls.type, f.name, f.type))
                    for (f in cls.instanceFields) hostFields.add(fieldKey(cls.type, f.name, f.type))
                    for (m in cls.directMethods) hostMethods.add(methodKey(cls.type, m.name, m.parameterTypes, m.returnType))
                    for (m in cls.virtualMethods) hostMethods.add(methodKey(cls.type, m.name, m.parameterTypes, m.returnType))
                }
            }
        }

        fun resolvesInHostHierarchy(owner: String, sig: String, table: Set<String>): Boolean {
            val queue = ArrayDeque<String>()
            val visited = HashSet<String>()
            queue.add(owner)
            while (queue.isNotEmpty()) {
                val cur = queue.removeFirst()
                if (!visited.add(cur)) continue
                if ("$cur->$sig" in table) return true
                val sup = hostSuperclass[cur]
                if (sup != null) {
                    if (sup !in hostSuperclass && sup != "Ljava/lang/Object;") {
                        // Exited into Android/JDK framework class whose members are not in host DEXs.
                        return true
                    }
                    if (sup in hostSuperclass) queue.add(sup)
                }
                val ifaces = hostInterfaces[cur]
                if (ifaces != null) {
                    for (iface in ifaces) {
                        if (iface !in hostSuperclass) return true
                        queue.add(iface)
                    }
                }
            }
            return false
        }

        val missingFields = ArrayList<String>()
        for ((owner, sig) in payloadFieldRefs) {
            if (owner in hostSuperclass && owner !in payloadClassSet) {
                if (!resolvesInHostHierarchy(owner, sig, hostFields)) {
                    missingFields.add("$owner->$sig")
                }
            }
        }
        val missingMethods = ArrayList<String>()
        for ((owner, sig) in payloadMethodRefs) {
            if (owner in hostSuperclass && owner !in payloadClassSet) {
                if (!resolvesInHostHierarchy(owner, sig, hostMethods)) {
                    missingMethods.add("$owner->$sig")
                }
            }
        }

        val romadditCount = payloadClasses.count { it.startsWith("Ldev/romaddit/mod/") }
        val hasRuntime = "Ldev/romaddit/mod/RomadditRuntime;" in seenClasses
        println("OUTPUT VERIFY: ${dexEntries.size} DEX files, payload=$payloadName")
        println("  Payload classes: ${payloadClasses.size} (dev.romaddit.mod=$romadditCount, hasRuntime=$hasRuntime, runtimeRefs=$runtimeHookRefs)")
        println("  Stamped HostSymbols: $stampedSymbols")
        println("  Cross-DEX class collisions: $duplicateCollisions ${if (collisions.isNotEmpty()) collisions else ""}")
        println("  Missing host ABI refs: ${missingFields.size}/${missingMethods.size}")
        for (f in missingFields.take(20)) println("    MISSING FIELD: $f")
        for (m in missingMethods.take(20)) println("    MISSING METHOD: $m")
        if (romadditCount == 0 || !hasRuntime || runtimeHookRefs == 0 || duplicateCollisions > 0 ||
            stampedSymbols.size < 18 || missingFields.isNotEmpty() || missingMethods.isNotEmpty()
        ) {
            kotlin.system.exitProcess(3)
        }
    }
}

package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.SwitchPayload
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import java.io.BufferedInputStream
import java.io.File
import java.util.zip.ZipFile

data class HostSymbolsResolved(
    val adPostClass: String,
    val promotedCellClass: String,
    val recommendationCellClass: String,
    val surveyCellClass: String,
    val postCellsMethod: String,
    val metadataCellClass: String,
    val metadataIsRecommendedField: String,
    val metadataDomainField: String,
    val metadataPathField: String,
    val videoElementClass: String,
    val videoUrlField: String,
    val videoIsGifField: String,
    val videoTypeField: String,
    val videoMp4DetailsField: String,
    val videoMediaSynthesisField: String,
    val videoPrefetchField: String,
    val emptyPersistentListClass: String,
    val emptyPersistentListField: String,
    val commentAdErrorType: String,
    val commentAdWrapperType: String,
    val visibleVisibilityOwner: String,
    val visibleVisibilityFieldName: String,
    val visibleVisibilityFieldType: String,
    val settingsIconOwner: String,
    val settingsIconFieldName: String,
    val settingsIconFieldType: String
)

/**
 * Resolves obfuscated Reddit runtime symbols and error-wrapper types directly from
 * unobfuscated coroutine/mapper classes in the target host APK.
 */
object HostSymbolResolver {
    const val HOST_SYMBOLS_DESCRIPTOR = "Ldev/romaddit/mod/HostSymbols;"

    private const val AD_POST_FILTER_CONT = "Lcom/reddit/feeds/impl/caching/filter/AdPostFilter\$filter\$1;"
    private const val DEVVIT_FILTER_CONT = "Lcom/reddit/feeds/impl/caching/filter/DevvitPostFilter\$filter\$1;"
    private const val PROMOTED_MAPPER_2 =
        "Lcom/reddit/feeds/impl/data/mapper/gql/cells/AdPromotedCommunityPostCellDataMapper\$2;"
    private const val REC_CONTEXT_MAPPER_2 =
        "Lcom/reddit/feeds/impl/data/mapper/gql/cells/RichTextRecommendationContextCellDataMapper\$2;"
    private const val SURVEY_MAPPER_2 =
        "Lcom/reddit/feeds/impl/data/mapper/gql/cells/FeedSurveyCellDataMapper\$2;"
    private const val METADATA_MAPPER_2 =
        "Lcom/reddit/feeds/impl/data/mapper/gql/cells/MetadataCellDataMapper\$2;"
    private const val IS_RECOMMENDED_MARKER = ", isRecommended="
    private const val MEDIA_DOMAIN_MARKER = ", mediaDomain="
    private const val VIDEO_ELEMENT_TOSTRING_PREFIX = "VideoElement(linkId="
    private const val VIDEO_DEFAULT_URL_MARKER = ", defaultUrl="
    private const val VIDEO_IS_GIF_MARKER = ", isGif="
    private const val VIDEO_MP4_DETAILS_MARKER = ", mp4VideoDetails="
    private const val VIDEO_MEDIA_SYNTHESIS_MARKER = ", mediaSynthesis="
    private const val VIDEO_TYPE_ENUM_DESC = "Lcom/reddit/feeds/model/VideoElement\$Type;"
    private const val NO_AD_RESULT_STRING = "No ad result available"
    private const val ICON_ENUM_DESC = "Lcom/reddit/ui/compose/icons/IconEnum;"
    private const val COMPOSE_LAMBDA_DESC = "Landroidx/compose/runtime/internal/a;"
    private const val FUNCTION2_DESC = "Lkotlin/jvm/functions/Function2;"
    private val SETTINGS_ICON_PRIORITY = listOf("Tools", "Settings", "Mod")

    fun resolve(hostApk: File, report: ResolutionReport): HostSymbolsResolved {
        val commentAdTarget = report.byId("comment_ad_repository")
        val commentAdDesc = commentAdTarget.resolvedDescriptor
            ?: throw IllegalStateException("comment_ad_repository did not resolve uniquely")
        val commentAdMethod = commentAdTarget.resolvedMethodDetails["comment_ad_repository_retrieve"]
            ?: throw IllegalStateException("comment_ad_repository_retrieve method missing")
        val settingsItemTarget = report.byId("settings_test_crash_item")
        val settingsItemDesc = settingsItemTarget.resolvedDescriptor
            ?: throw IllegalStateException("settings_test_crash_item did not resolve uniquely")

        var adPostFilterOwner: String? = null
        var devvitFilterOwner: String? = null
        var promotedCellDesc: String? = null
        var recCellDesc: String? = null
        var surveyCellDesc: String? = null
        var metadataCellDesc: String? = null

        val interestingConts = setOf(
            AD_POST_FILTER_CONT,
            DEVVIT_FILTER_CONT,
            PROMOTED_MAPPER_2,
            REC_CONTEXT_MAPPER_2,
            SURVEY_MAPPER_2,
            METADATA_MAPPER_2,
            commentAdDesc,
            settingsItemDesc
        )

        val ownerClasses = HashMap<String, ClassDef>()
        var commentAdClassDef: ClassDef? = null
        var videoElementDef: ClassDef? = null
        var settingsItemInterfaceDesc: String? = null
        var iconEnumDef: ClassDef? = null

        // Pass 1: find coroutine/mapper classes, comment ad repository, and IconEnum.
        ZipFile(hostApk).use { zf ->
            val dexEntries = zf.entries().asSequence()
                .filter { it.name.matches(Regex("classes[0-9]*\\.dex")) }
                .toList()
            for (entry in dexEntries) {
                val raw = zf.getInputStream(entry).use { it.readBytes() }
                val dex = DexBackedDexFile.fromInputStream(null, BufferedInputStream(raw.inputStream()))
                for (cls in dex.classes) {
                    if (videoElementDef == null && isVideoElementClass(cls)) {
                        videoElementDef = cls
                    }
                    if (iconEnumDef == null && cls.type == ICON_ENUM_DESC) {
                        iconEnumDef = cls
                    }
                    if (cls.type !in interestingConts) continue
                    when (cls.type) {
                        AD_POST_FILTER_CONT -> {
                            adPostFilterOwner = cls.instanceFields.firstOrNull { it.name == "this\$0" }?.type
                        }
                        DEVVIT_FILTER_CONT -> {
                            devvitFilterOwner = cls.instanceFields.firstOrNull { it.name == "this\$0" }?.type
                        }
                        PROMOTED_MAPPER_2 -> promotedCellDesc = extractMapperReturnType(cls)
                        REC_CONTEXT_MAPPER_2 -> recCellDesc = extractMapperReturnType(cls)
                        SURVEY_MAPPER_2 -> surveyCellDesc = extractMapperReturnType(cls)
                        METADATA_MAPPER_2 -> metadataCellDesc = extractMapperReturnType(cls)
                    }
                    if (cls.type == commentAdDesc) {
                        commentAdClassDef = cls
                    }
                    if (cls.type == settingsItemDesc) {
                        settingsItemInterfaceDesc = cls.interfaces.firstOrNull()
                    }
                }
            }
        }

        val iconFieldCandidates = iconEnumDef?.let { extractIconFieldCandidates(it) }
            ?: emptyMap()
        val targetFieldToPriority = HashMap<String, Int>()
        val targetIconTypes = HashSet<String>()
        SETTINGS_ICON_PRIORITY.forEachIndexed { priority, name ->
            val fields = iconFieldCandidates[name] ?: return@forEachIndexed
            for (ref in fields) {
                targetFieldToPriority["${ref.definingClass}->${ref.name}:${ref.type}"] = priority
                targetIconTypes.add(ref.type)
            }
        }

        val adFilterDesc = adPostFilterOwner
            ?: throw IllegalStateException("Could not resolve this\$0 from $AD_POST_FILTER_CONT")
        val devvitDesc = devvitFilterOwner
            ?: throw IllegalStateException("Could not resolve this\$0 from $DEVVIT_FILTER_CONT")
        val resolvedMetadataCellDesc = metadataCellDesc
            ?: throw IllegalStateException("Could not resolve metadata cell from $METADATA_MAPPER_2")

        // Pass 2: inspect AdPostFilter, DevvitPostFilter, metadata cell, UserSettingsItem interface,
        // and Function2 switch lambdas rendering candidate settings icons.
        var metadataCellDef: ClassDef? = null
        var settingsItemInterfaceDef: ClassDef? = null
        val iconLambdaCandidates = HashMap<Int, MutableList<Pair<String, Int>>>()
        val composeSingletonClasses = ArrayList<ClassDef>()
        ZipFile(hostApk).use { zf ->
            val dexEntries = zf.entries().asSequence()
                .filter { it.name.matches(Regex("classes[0-9]*\\.dex")) }
                .toList()
            for (entry in dexEntries) {
                val raw = zf.getInputStream(entry).use { it.readBytes() }
                val dex = DexBackedDexFile.fromInputStream(null, BufferedInputStream(raw.inputStream()))
                for (cls in dex.classes) {
                    if (cls.type == adFilterDesc || cls.type == devvitDesc) {
                        ownerClasses[cls.type] = cls
                    }
                    if (cls.type == resolvedMetadataCellDesc) {
                        metadataCellDef = cls
                    }
                    if (settingsItemInterfaceDesc != null && cls.type == settingsItemInterfaceDesc) {
                        settingsItemInterfaceDef = cls
                    }
                    if (targetFieldToPriority.isNotEmpty() && FUNCTION2_DESC in cls.interfaces) {
                        collectIconLambdaCases(cls, targetFieldToPriority, targetIconTypes, iconLambdaCandidates)
                    }
                    if (targetFieldToPriority.isNotEmpty() && hasPublicStaticComposeLambda(cls)) {
                        composeSingletonClasses.add(cls)
                    }
                }
            }
        }

        val settingsIconFieldRef = resolveSettingsIconSingleton(composeSingletonClasses, iconLambdaCandidates)
            ?: throw IllegalStateException(
                "Could not resolve native settings icon singleton from $ICON_ENUM_DESC " +
                    "(candidates=${iconFieldCandidates.keys}, lambdas=$iconLambdaCandidates)"
            )

        val adPostDesc = ownerClasses[adFilterDesc]?.let { extractAdPostClass(it) }
            ?: throw IllegalStateException("Could not resolve AdPost element class from $adFilterDesc")
        val postCellsMethod = ownerClasses[devvitDesc]?.let { extractPostCellsMethod(it) }
            ?: throw IllegalStateException("Could not resolve post cells method from $devvitDesc")
        val metadataIsRecField = metadataCellDef?.let { extractMetadataIsRecommendedField(it) }
            ?: throw IllegalStateException("Could not resolve isRecommended field from $resolvedMetadataCellDesc")
        val (metadataDomainField, metadataPathField) = metadataCellDef?.let {
            extractMetadataDomainAndPathFields(it)
        } ?: throw IllegalStateException("Could not resolve mediaDomain/mediaPath fields from $resolvedMetadataCellDesc")
        val resolvedVideoElementDef = videoElementDef
            ?: throw IllegalStateException("Could not resolve VideoElement class")
        val videoUrlField = extractStringFieldAfterMarker(resolvedVideoElementDef, VIDEO_DEFAULT_URL_MARKER)
            ?: throw IllegalStateException("Could not resolve defaultUrl field from ${resolvedVideoElementDef.type}")
        val videoIsGifField = extractBooleanFieldAfterMarker(resolvedVideoElementDef, VIDEO_IS_GIF_MARKER)
            ?: throw IllegalStateException("Could not resolve isGif field from ${resolvedVideoElementDef.type}")
        val videoMp4DetailsField = extractObjectFieldAfterMarker(resolvedVideoElementDef, VIDEO_MP4_DETAILS_MARKER)
            ?: throw IllegalStateException("Could not resolve mp4VideoDetails field from ${resolvedVideoElementDef.type}")
        val videoMediaSynthesisField = extractObjectFieldAfterMarker(resolvedVideoElementDef, VIDEO_MEDIA_SYNTHESIS_MARKER)
            ?: throw IllegalStateException("Could not resolve mediaSynthesis field from ${resolvedVideoElementDef.type}")
        val videoTypeField = resolvedVideoElementDef.instanceFields.singleOrNull { it.type == VIDEO_TYPE_ENUM_DESC }?.name
            ?: throw IllegalStateException("Could not resolve VideoElement.type field from ${resolvedVideoElementDef.type}")
        val (videoPrefetchField, emptyPersistentListClass, emptyPersistentListField) =
            extractVideoPrefetchAndEmptyList(resolvedVideoElementDef)
                ?: throw IllegalStateException("Could not resolve VideoElement prefetch field/empty list from ${resolvedVideoElementDef.type}")
        val (errorType, wrapperType) = commentAdClassDef?.let {
            extractCommentAdErrorPair(it, commentAdMethod)
        } ?: throw IllegalStateException("Could not resolve comment-ad error wrapper from $commentAdDesc")
        val visFieldRef = settingsItemInterfaceDef?.let { extractVisibleVisibilityField(it) }
            ?: throw IllegalStateException("Could not resolve default visible field from $settingsItemInterfaceDesc")

        return HostSymbolsResolved(
            adPostClass = descriptorToDotName(adPostDesc),
            promotedCellClass = descriptorToDotName(
                promotedCellDesc ?: throw IllegalStateException("Could not resolve promoted cell from $PROMOTED_MAPPER_2")
            ),
            recommendationCellClass = descriptorToDotName(
                recCellDesc ?: throw IllegalStateException("Could not resolve recommendation cell from $REC_CONTEXT_MAPPER_2")
            ),
            surveyCellClass = descriptorToDotName(
                surveyCellDesc ?: throw IllegalStateException("Could not resolve survey cell from $SURVEY_MAPPER_2")
            ),
            postCellsMethod = postCellsMethod,
            metadataCellClass = descriptorToDotName(resolvedMetadataCellDesc),
            metadataIsRecommendedField = metadataIsRecField,
            metadataDomainField = metadataDomainField,
            metadataPathField = metadataPathField,
            videoElementClass = descriptorToDotName(resolvedVideoElementDef.type),
            videoUrlField = videoUrlField,
            videoIsGifField = videoIsGifField,
            videoTypeField = videoTypeField,
            videoMp4DetailsField = videoMp4DetailsField,
            videoMediaSynthesisField = videoMediaSynthesisField,
            videoPrefetchField = videoPrefetchField,
            emptyPersistentListClass = emptyPersistentListClass,
            emptyPersistentListField = emptyPersistentListField,
            commentAdErrorType = errorType,
            commentAdWrapperType = wrapperType,
            visibleVisibilityOwner = visFieldRef.definingClass,
            visibleVisibilityFieldName = visFieldRef.name,
            visibleVisibilityFieldType = visFieldRef.type,
            settingsIconOwner = settingsIconFieldRef.definingClass,
            settingsIconFieldName = settingsIconFieldRef.name,
            settingsIconFieldType = settingsIconFieldRef.type
        )
    }

    private fun hasPublicStaticComposeLambda(cls: ClassDef): Boolean {
        if (!AccessFlags.PUBLIC.isSet(cls.accessFlags)) return false
        return cls.staticFields.any {
            it.type == COMPOSE_LAMBDA_DESC && AccessFlags.PUBLIC.isSet(it.accessFlags)
        }
    }

    private fun extractIconFieldCandidates(iconEnum: ClassDef): Map<String, List<FieldReference>> {
        val clinit = iconEnum.directMethods.firstOrNull { it.name == "<clinit>" && it.parameterTypes.isEmpty() }
            ?: return emptyMap()
        val impl = clinit.implementation ?: return emptyMap()
        val targetNames = SETTINGS_ICON_PRIORITY.toSet()
        val insns = impl.instructions.toList()
        val intRegs = HashMap<Int, Int>()
        val ordinals = LinkedHashMap<String, Int>()

        for (i in insns.indices) {
            val insn = insns[i]
            trackIntRegister(insn, intRegs)
            if (insn.opcode == Opcode.CONST_STRING && insn is ReferenceInstruction) {
                val str = (insn.reference as? StringReference)?.string ?: continue
                if (str !in targetNames) continue
                val end = minOf(insns.size, i + 6)
                for (j in i + 1 until end) {
                    val next = insns[j]
                    trackIntRegister(next, intRegs)
                    if (next.opcode == Opcode.INVOKE_DIRECT && next is ReferenceInstruction &&
                        next is FiveRegisterInstruction
                    ) {
                        val ref = next.reference as? MethodReference ?: continue
                        if (ref.definingClass == ICON_ENUM_DESC &&
                            ref.name == "<init>" &&
                            ref.parameterTypes.map(CharSequence::toString) ==
                            listOf("Ljava/lang/String;", "I", FUNCTION2_DESC)
                        ) {
                            val ord = intRegs[next.registerE]
                            if (ord != null) {
                                ordinals[str] = ord
                            }
                            break
                        }
                    }
                }
            }
        }

        val result = LinkedHashMap<String, List<FieldReference>>()
        for ((name, ordinal) in ordinals) {
            val lambdaName = "_init_\$lambda\$$ordinal"
            val lambdaMethod = iconEnum.directMethods.firstOrNull {
                it.name == lambdaName && it.parameterTypes.size == 2 && it.returnType.startsWith("L")
            } ?: continue
            val lambdaImpl = lambdaMethod.implementation ?: continue
            val iconType = lambdaMethod.returnType
            val fields = ArrayList<FieldReference>()
            for (insn in lambdaImpl.instructions) {
                if (insn.opcode == Opcode.SGET_OBJECT && insn is ReferenceInstruction) {
                    val fRef = insn.reference as? FieldReference ?: continue
                    if (fRef.type == iconType) {
                        fields.add(fRef)
                    }
                }
            }
            if (fields.isNotEmpty()) {
                result[name] = fields
            }
        }
        return result
    }

    private fun collectIconLambdaCases(
        cls: ClassDef,
        targetFieldToPriority: Map<String, Int>,
        targetIconTypes: Set<String>,
        out: MutableMap<Int, MutableList<Pair<String, Int>>>
    ) {
        val invoke = cls.virtualMethods.firstOrNull {
            it.name == "invoke" &&
                it.returnType == "Ljava/lang/Object;" &&
                it.parameterTypes.map(CharSequence::toString) == listOf("Ljava/lang/Object;", "Ljava/lang/Object;")
        } ?: return
        val impl = invoke.implementation ?: return
        val insns = impl.instructions.toList()
        if (insns.isEmpty()) return

        // Map instruction index -> code unit offset and payload offset -> SwitchPayload.
        val offsets = IntArray(insns.size)
        val payloadByOffset = HashMap<Int, SwitchPayload>()
        var curOffset = 0
        for (i in insns.indices) {
            offsets[i] = curOffset
            val insn = insns[i]
            if (insn is SwitchPayload) {
                payloadByOffset[curOffset] = insn
            }
            curOffset += insn.codeUnits
        }

        // Parse packed/sparse switch targets into sorted (caseStartOffset, key) entries.
        val caseEntries = ArrayList<Pair<Int, Int>>()
        for (i in insns.indices) {
            val insn = insns[i]
            if (insn.opcode == Opcode.PACKED_SWITCH || insn.opcode == Opcode.SPARSE_SWITCH) {
                val rel = when (insn) {
                    is com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction -> insn.codeOffset
                    else -> continue
                }
                val switchOffset = offsets[i]
                val payload = payloadByOffset[switchOffset + rel] ?: continue
                for (elem in payload.switchElements) {
                    caseEntries.add((switchOffset + elem.offset) to elem.key)
                }
            }
        }
        if (caseEntries.isEmpty()) return
        caseEntries.sortBy { it.first }

        // Map code unit offset -> instruction index for slicing.
        val offsetToIndex = HashMap<Int, Int>(insns.size)
        for (i in insns.indices) {
            offsetToIndex[offsets[i]] = i
        }

        for (i in insns.indices) {
            val insn = insns[i]
            if (insn.opcode != Opcode.SGET_OBJECT || insn !is ReferenceInstruction) continue
            val fRef = insn.reference as? FieldReference ?: continue
            val priority = targetFieldToPriority["${fRef.definingClass}->${fRef.name}:${fRef.type}"] ?: continue
            val refOffset = offsets[i]

            // Find enclosing switch case [caseStart, nextCaseStart).
            var caseIdx = -1
            for (c in caseEntries.indices) {
                if (caseEntries[c].first <= refOffset) {
                    caseIdx = c
                } else {
                    break
                }
            }
            if (caseIdx < 0) continue
            val caseStart = caseEntries[caseIdx].first
            val caseKey = caseEntries[caseIdx].second
            val caseEnd = if (caseIdx + 1 < caseEntries.size) caseEntries[caseIdx + 1].first else curOffset
            val startInsnIdx = offsetToIndex[caseStart] ?: continue
            val endInsnIdx = (startInsnIdx until insns.size).firstOrNull { offsets[it] >= caseEnd } ?: insns.size

            var hasConstString = false
            var hasIconCall = false
            for (k in startInsnIdx until endInsnIdx) {
                val sliceInsn = insns[k]
                if (sliceInsn.opcode == Opcode.CONST_STRING || sliceInsn.opcode == Opcode.CONST_STRING_JUMBO) {
                    hasConstString = true
                    break
                }
                if ((sliceInsn.opcode == Opcode.INVOKE_STATIC || sliceInsn.opcode == Opcode.INVOKE_STATIC_RANGE) &&
                    sliceInsn is ReferenceInstruction
                ) {
                    val mRef = sliceInsn.reference as? MethodReference ?: continue
                    if (mRef.returnType == "V" &&
                        mRef.parameterTypes.size == 8 &&
                        mRef.parameterTypes[0].toString() in targetIconTypes &&
                        mRef.parameterTypes[1].toString() == "Ljava/lang/String;"
                    ) {
                        hasIconCall = true
                    }
                }
            }
            if (!hasConstString && hasIconCall) {
                val list = out.getOrPut(priority) { ArrayList() }
                val pair = cls.type to caseKey
                if (pair !in list) {
                    list.add(pair)
                }
            }
        }
    }

    private fun resolveSettingsIconSingleton(
        singletonClasses: List<ClassDef>,
        candidatesByPriority: Map<Int, List<Pair<String, Int>>>
    ): FieldReference? {
        for (priority in SETTINGS_ICON_PRIORITY.indices) {
            val candidates = candidatesByPriority[priority] ?: continue
            val wantedByClass = HashMap<String, MutableSet<Int>>()
            for ((clsType, caseKey) in candidates) {
                wantedByClass.getOrPut(clsType) { HashSet() }.add(caseKey)
            }
            for (cls in singletonClasses) {
                val clinit = cls.directMethods.firstOrNull {
                    it.name == "<clinit>" && it.parameterTypes.isEmpty()
                } ?: continue
                val impl = clinit.implementation ?: continue
                val publicStaticFields = cls.staticFields
                    .filter { it.type == COMPOSE_LAMBDA_DESC && AccessFlags.PUBLIC.isSet(it.accessFlags) }
                    .map { it.name }
                    .toSet()
                if (publicStaticFields.isEmpty()) continue

                val insns = impl.instructions.toList()
                val intRegs = HashMap<Int, Int>()
                for (i in insns.indices) {
                    val insn = insns[i]
                    trackIntRegister(insn, intRegs)
                    if (insn.opcode == Opcode.INVOKE_DIRECT && insn is ReferenceInstruction &&
                        insn is FiveRegisterInstruction
                    ) {
                        val mRef = insn.reference as? MethodReference ?: continue
                        val wantedKeys = wantedByClass[mRef.definingClass] ?: continue
                        if (mRef.name != "<init>" ||
                            mRef.parameterTypes.map(CharSequence::toString) != listOf("I")
                        ) {
                            continue
                        }
                        val caseArg = intRegs[insn.registerD] ?: continue
                        if (caseArg !in wantedKeys) continue
                        val end = minOf(insns.size, i + 7)
                        for (j in i + 1 until end) {
                            val next = insns[j]
                            if (next.opcode == Opcode.SPUT_OBJECT && next is ReferenceInstruction) {
                                val fRef = next.reference as? FieldReference ?: continue
                                if (fRef.definingClass == cls.type &&
                                    fRef.type == COMPOSE_LAMBDA_DESC &&
                                    fRef.name in publicStaticFields
                                ) {
                                    return fRef
                                }
                            }
                        }
                    }
                }
            }
        }
        return null
    }

    private fun trackIntRegister(insn: com.android.tools.smali.dexlib2.iface.instruction.Instruction, regs: MutableMap<Int, Int>) {
        when (insn.opcode) {
            Opcode.CONST_4, Opcode.CONST_16, Opcode.CONST, Opcode.CONST_HIGH16 -> {
                if (insn is OneRegisterInstruction && insn is NarrowLiteralInstruction) {
                    regs[insn.registerA] = insn.narrowLiteral
                }
            }
            Opcode.MOVE, Opcode.MOVE_FROM16, Opcode.MOVE_16 -> {
                if (insn is TwoRegisterInstruction) {
                    val v = regs[insn.registerB]
                    if (v != null) regs[insn.registerA] = v else regs.remove(insn.registerA)
                }
            }
            else -> Unit
        }
    }

    private fun extractVisibleVisibilityField(iface: ClassDef): FieldReference? {
        val m = iface.virtualMethods.firstOrNull {
            it.name == "getVisibility" && it.parameterTypes.isEmpty()
        } ?: return null
        val impl = m.implementation ?: return null
        for (insn in impl.instructions) {
            if (insn.opcode == Opcode.SGET_OBJECT && insn is ReferenceInstruction) {
                return insn.reference as? FieldReference
            }
        }
        return null
    }

    private fun extractMapperReturnType(cls: ClassDef): String? =
        cls.virtualMethods.firstOrNull {
            it.name == "invoke" && it.returnType != "Ljava/lang/Object;" && it.parameterTypes.size == 2
        }?.returnType

    private fun extractAdPostClass(cls: ClassDef): String? {
        val candidates = LinkedHashSet<String>()
        for (m in cls.virtualMethods) {
            val impl = m.implementation ?: continue
            for (insn in impl.instructions) {
                if (insn.opcode == Opcode.INSTANCE_OF && insn is ReferenceInstruction) {
                    val type = (insn.reference as? TypeReference)?.type ?: continue
                    if (type == AD_POST_FILTER_CONT) continue
                    if (type.startsWith("Ljava/") || type.startsWith("Lkotlin/")) continue
                    candidates.add(type)
                }
            }
        }
        // In AdPostFilter.a, the loop checks `obj instanceof <AdPostClass>`.
        return candidates.lastOrNull()
    }

    private fun extractPostCellsMethod(cls: ClassDef): String? {
        for (m in cls.virtualMethods) {
            val impl = m.implementation ?: continue
            val insns = impl.instructions.toList()
            for (insn in insns) {
                if ((insn.opcode == Opcode.INVOKE_INTERFACE || insn.opcode == Opcode.INVOKE_VIRTUAL) &&
                    insn is ReferenceInstruction
                ) {
                    val ref = insn.reference as? MethodReference ?: continue
                    if (ref.parameterTypes.isNotEmpty()) continue
                    if (ref.definingClass.startsWith("Ljava/") || ref.definingClass.startsWith("Lkotlin/")) continue
                    if (ref.returnType == "V" || ref.returnType == "Z" || ref.returnType == "Ljava/lang/String;") continue
                    // First zero-arg non-JDK call returning a collection-like object on the post container is cells().
                    return ref.name
                }
            }
        }
        return null
    }

    private fun extractMetadataIsRecommendedField(cls: ClassDef): String? =
        extractBooleanFieldAfterMarker(cls, IS_RECOMMENDED_MARKER)

    private fun isVideoElementClass(cls: ClassDef): Boolean {
        if (cls.instanceFields.none { it.type == VIDEO_TYPE_ENUM_DESC }) return false
        val toStringMethod = cls.virtualMethods.firstOrNull {
            it.name == "toString" && it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;"
        } ?: return false
        val impl = toStringMethod.implementation ?: return false
        var hasPrefix = false
        var hasDefaultUrl = false
        var hasIsGif = false
        var hasMp4Details = false
        for (insn in impl.instructions) {
            if (insn is ReferenceInstruction && insn.reference is StringReference) {
                when ((insn.reference as StringReference).string) {
                    VIDEO_ELEMENT_TOSTRING_PREFIX -> hasPrefix = true
                    VIDEO_DEFAULT_URL_MARKER -> hasDefaultUrl = true
                    VIDEO_IS_GIF_MARKER -> hasIsGif = true
                    VIDEO_MP4_DETAILS_MARKER -> hasMp4Details = true
                }
            }
        }
        return hasPrefix && hasDefaultUrl && hasIsGif && hasMp4Details
    }

    private fun extractMetadataDomainAndPathFields(cls: ClassDef): Pair<String, String>? {
        val toStringMethod = cls.virtualMethods.firstOrNull {
            it.name == "toString" && it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;"
        } ?: return null
        val impl = toStringMethod.implementation ?: return null
        val insns = impl.instructions.toList()
        for (i in insns.indices) {
            val insn = insns[i]
            if (insn is ReferenceInstruction && insn.reference is StringReference &&
                (insn.reference as StringReference).string == MEDIA_DOMAIN_MARKER
            ) {
                val found = ArrayList<String>(2)
                val end = minOf(insns.size, i + 16)
                for (j in i + 1 until end) {
                    val next = insns[j]
                    if (next.opcode == Opcode.IGET_OBJECT && next is ReferenceInstruction) {
                        val fieldRef = next.reference as? FieldReference ?: continue
                        if (fieldRef.definingClass == cls.type && fieldRef.type == "Ljava/lang/String;") {
                            found.add(fieldRef.name)
                            if (found.size == 2) return found[0] to found[1]
                        }
                    }
                }
            }
        }
        return null
    }

    private fun extractBooleanFieldAfterMarker(cls: ClassDef, marker: String): String? =
        extractFieldAfterMarker(cls, marker, Opcode.IGET_BOOLEAN, "Z")

    private fun extractStringFieldAfterMarker(cls: ClassDef, marker: String): String? =
        extractFieldAfterMarker(cls, marker, Opcode.IGET_OBJECT, "Ljava/lang/String;")

    private fun extractObjectFieldAfterMarker(cls: ClassDef, marker: String): String? =
        extractFieldAfterMarker(cls, marker, Opcode.IGET_OBJECT, null)

    private fun extractFieldAfterMarker(
        cls: ClassDef,
        marker: String,
        opcode: Opcode,
        requiredType: String?
    ): String? {
        val toStringMethod = cls.virtualMethods.firstOrNull {
            it.name == "toString" && it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;"
        } ?: return null
        val impl = toStringMethod.implementation ?: return null
        val insns = impl.instructions.toList()
        for (i in insns.indices) {
            val insn = insns[i]
            if (insn is ReferenceInstruction && insn.reference is StringReference) {
                if ((insn.reference as StringReference).string != marker) continue
                val end = minOf(insns.size, i + 16)
                for (j in i + 1 until end) {
                    val next = insns[j]
                    if (next.opcode == opcode && next is ReferenceInstruction) {
                        val fieldRef = next.reference as? FieldReference ?: continue
                        if (fieldRef.definingClass == cls.type &&
                            (requiredType == null || fieldRef.type == requiredType)
                        ) {
                            return fieldRef.name
                        }
                    }
                }
            }
        }
        return null
    }

    private fun extractVideoPrefetchAndEmptyList(cls: ClassDef): Triple<String, String, String>? {
        for (m in cls.directMethods) {
            if (m.name != "<init>") continue
            val impl = m.implementation ?: continue
            val insns = impl.instructions.toList()
            for (i in insns.indices) {
                val insn = insns[i]
                if (insn.opcode != Opcode.SGET_OBJECT || insn !is ReferenceInstruction || insn !is OneRegisterInstruction) {
                    continue
                }
                val emptyRef = insn.reference as? FieldReference ?: continue
                if (emptyRef.definingClass != emptyRef.type) continue
                if (emptyRef.definingClass.startsWith("Ljava/") || emptyRef.definingClass.startsWith("Lkotlin/")) continue
                val valReg = insn.registerA
                val end = minOf(insns.size, i + 3)
                for (j in i + 1 until end) {
                    val next = insns[j]
                    if (next.opcode == Opcode.IPUT_OBJECT && next is ReferenceInstruction && next is TwoRegisterInstruction) {
                        if (next.registerA != valReg) continue
                        val prefetchRef = next.reference as? FieldReference ?: continue
                        if (prefetchRef.definingClass == cls.type && prefetchRef.type != emptyRef.type) {
                            return Triple(
                                prefetchRef.name,
                                descriptorToDotName(emptyRef.definingClass),
                                emptyRef.name
                            )
                        }
                    }
                }
            }
        }
        return null
    }

    private fun extractCommentAdErrorPair(cls: ClassDef, method: ResolvedMethod): Pair<String, String>? {
        val target = cls.virtualMethods.firstOrNull {
            it.name == method.name &&
                it.returnType == method.returnType &&
                it.parameterTypes.map(CharSequence::toString) == method.params
        } ?: return null
        val impl = target.implementation ?: return null
        val insns = impl.instructions.toList()
        for (i in insns.indices) {
            val insn = insns[i]
            if (insn is ReferenceInstruction && insn.reference is StringReference) {
                if ((insn.reference as StringReference).string != NO_AD_RESULT_STRING) continue
                var errorType: String? = null
                var wrapperType: String? = null
                val end = minOf(insns.size, i + 6)
                for (j in i + 1 until end) {
                    val next = insns[j]
                    if (next is ReferenceInstruction && next.reference is MethodReference) {
                        val ref = next.reference as MethodReference
                        if (ref.name == "<init>") {
                            val params = ref.parameterTypes.map(CharSequence::toString)
                            if (errorType == null && params == listOf("Ljava/lang/String;")) {
                                errorType = ref.definingClass
                            } else if (wrapperType == null && params == listOf("Ljava/lang/Object;")) {
                                wrapperType = ref.definingClass
                            }
                        }
                    }
                }
                if (errorType != null && wrapperType != null) {
                    return errorType to wrapperType
                }
            }
        }
        return null
    }

    /**
     * Rewrites `Ldev/romaddit/mod/HostSymbols;<clinit>()V` so R8-shrunk payload code
     * always observes the dynamically resolved host symbols regardless of original defaults.
     */
    fun stampHostSymbols(cls: ClassDef, symbols: HostSymbolsResolved): ClassDef {
        require(cls.type == HOST_SYMBOLS_DESCRIPTOR) { "Expected $HOST_SYMBOLS_DESCRIPTOR, got ${cls.type}" }
        val values = linkedMapOf(
            "AD_POST_CLASS" to symbols.adPostClass,
            "PROMOTED_CELL_CLASS" to symbols.promotedCellClass,
            "RECOMMENDATION_CELL_CLASS" to symbols.recommendationCellClass,
            "SURVEY_CELL_CLASS" to symbols.surveyCellClass,
            "POST_CELLS_METHOD" to symbols.postCellsMethod,
            "METADATA_CELL_CLASS" to symbols.metadataCellClass,
            "METADATA_IS_RECOMMENDED_FIELD" to symbols.metadataIsRecommendedField,
            "METADATA_DOMAIN_FIELD" to symbols.metadataDomainField,
            "METADATA_PATH_FIELD" to symbols.metadataPathField,
            "VIDEO_ELEMENT_CLASS" to symbols.videoElementClass,
            "VIDEO_URL_FIELD" to symbols.videoUrlField,
            "VIDEO_IS_GIF_FIELD" to symbols.videoIsGifField,
            "VIDEO_TYPE_FIELD" to symbols.videoTypeField,
            "VIDEO_MP4_DETAILS_FIELD" to symbols.videoMp4DetailsField,
            "VIDEO_MEDIA_SYNTHESIS_FIELD" to symbols.videoMediaSynthesisField,
            "VIDEO_PREFETCH_FIELD" to symbols.videoPrefetchField,
            "EMPTY_PERSISTENT_LIST_CLASS" to symbols.emptyPersistentListClass,
            "EMPTY_PERSISTENT_LIST_FIELD" to symbols.emptyPersistentListField
        )
        val b = MethodImplementationBuilder(1)
        for ((fieldName, value) in values) {
            val fieldRef = DexPatchPrimitives.fieldRef(HOST_SYMBOLS_DESCRIPTOR, fieldName, "Ljava/lang/String;")
            b.addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference(value)))
            b.addInstruction(BuilderInstruction21c(Opcode.SPUT_OBJECT, 0, fieldRef))
        }
        b.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))

        val clinit = ImmutableMethod(
            HOST_SYMBOLS_DESCRIPTOR,
            "<clinit>",
            emptyList(),
            "V",
            AccessFlags.STATIC.value or AccessFlags.CONSTRUCTOR.value,
            emptySet(),
            emptySet(),
            b.methodImplementation
        )
        val existing = cls.directMethods.firstOrNull { it.name == "<clinit>" && it.parameterTypes.isEmpty() }
        return if (existing != null) {
            DexPatchPrimitives.replaceMethods(
                cls,
                replaceDirect = mapOf(DexPatchPrimitives.methodKey(existing) to clinit)
            )
        } else {
            DexPatchPrimitives.replaceMethods(cls, addDirect = listOf(clinit))
        }
    }

    internal fun descriptorToDotName(desc: String): String {
        val trimmed = desc.trim()
        return if (trimmed.startsWith("L") && trimmed.endsWith(";")) {
            trimmed.substring(1, trimmed.length - 1).replace('/', '.')
        } else {
            trimmed
        }
    }
}

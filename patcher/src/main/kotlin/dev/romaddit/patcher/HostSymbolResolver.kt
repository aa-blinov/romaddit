package dev.romaddit.patcher

import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.MethodImplementationBuilder
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.dexbacked.DexBackedDexFile
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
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
    val commentAdErrorType: String,
    val commentAdWrapperType: String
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

    fun resolve(hostApk: File, report: ResolutionReport): HostSymbolsResolved {
        val commentAdTarget = report.byId("comment_ad_repository")
        val commentAdDesc = commentAdTarget.resolvedDescriptor
            ?: throw IllegalStateException("comment_ad_repository did not resolve uniquely")
        val commentAdMethod = commentAdTarget.resolvedMethodDetails["comment_ad_repository_retrieve"]
            ?: throw IllegalStateException("comment_ad_repository_retrieve method missing")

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
            commentAdDesc
        )

        val ownerClasses = HashMap<String, ClassDef>()
        var commentAdClassDef: ClassDef? = null
        var videoElementDef: ClassDef? = null

        // Pass 1: find coroutine/mapper classes and comment ad repository.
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
                }
            }
        }

        val adFilterDesc = adPostFilterOwner
            ?: throw IllegalStateException("Could not resolve this\$0 from $AD_POST_FILTER_CONT")
        val devvitDesc = devvitFilterOwner
            ?: throw IllegalStateException("Could not resolve this\$0 from $DEVVIT_FILTER_CONT")
        val resolvedMetadataCellDesc = metadataCellDesc
            ?: throw IllegalStateException("Could not resolve metadata cell from $METADATA_MAPPER_2")

        // Pass 2: inspect AdPostFilter, DevvitPostFilter, and metadata cell classes.
        var metadataCellDef: ClassDef? = null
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
                }
            }
        }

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
        val (errorType, wrapperType) = commentAdClassDef?.let {
            extractCommentAdErrorPair(it, commentAdMethod)
        } ?: throw IllegalStateException("Could not resolve comment-ad error wrapper from $commentAdDesc")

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
            commentAdErrorType = errorType,
            commentAdWrapperType = wrapperType
        )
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
            "VIDEO_MEDIA_SYNTHESIS_FIELD" to symbols.videoMediaSynthesisField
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

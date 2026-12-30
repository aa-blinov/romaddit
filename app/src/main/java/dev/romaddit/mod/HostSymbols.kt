package dev.romaddit.mod

/**
 * Runtime-resolved obfuscated Reddit symbols.
 * Values below are fallback defaults; :patcher rewrites <clinit> in the embedded
 * payload DEX with the exact symbols resolved from the target host APK.
 */
object HostSymbols {
    @JvmField var AD_POST_CLASS: String = "qq0"
    @JvmField var PROMOTED_CELL_CLASS: String = "y01"
    @JvmField var RECOMMENDATION_CELL_CLASS: String = "rad0"
    @JvmField var SURVEY_CELL_CLASS: String = "myj"
    @JvmField var POST_CELLS_METHOD: String = "c"
    @JvmField var METADATA_CELL_CLASS: String = "jlw"
    @JvmField var METADATA_IS_RECOMMENDED_FIELD: String = "y"
    @JvmField var METADATA_DOMAIN_FIELD: String = "w"
    @JvmField var METADATA_PATH_FIELD: String = "x"
    @JvmField var VIDEO_ELEMENT_CLASS: String = "s9q0"
    @JvmField var VIDEO_URL_FIELD: String = "k"
    @JvmField var VIDEO_IS_GIF_FIELD: String = "o"
    @JvmField var VIDEO_TYPE_FIELD: String = "i"
    @JvmField var VIDEO_MP4_DETAILS_FIELD: String = "w"
    @JvmField var VIDEO_MEDIA_SYNTHESIS_FIELD: String = "x"
    @JvmField var VIDEO_PREFETCH_FIELD: String = "G"
    @JvmField var EMPTY_PERSISTENT_LIST_CLASS: String = "afi0"
    @JvmField var EMPTY_PERSISTENT_LIST_FIELD: String = "b"
}

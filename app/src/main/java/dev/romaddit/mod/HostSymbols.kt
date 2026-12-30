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
}

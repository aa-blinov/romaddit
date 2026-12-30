package dev.romaddit.mod

/**
 * Pure-JVM classification and filtering rules for Reddit feed elements and their nested cells.
 * Class-name constants correspond to Reddit 2026.49.0 (versionCode 2649050) observed via REA.
 */
object FeedFilterRules {
    data class FilterResult(
        val elements: List<Any?>,
        val adsRemoved: Int,
        val recommendedRemoved: Int,
        val clutterRemoved: Int
    ) {
        val totalRemoved: Int get() = adsRemoved + recommendedRemoved + clutterRemoved
    }

    private val AD_NAME_MARKERS: Array<String> = arrayOf(
        "AdPost",
        "PromotedCommunityPost",
        "AdBrandLiftStudy",
        "AdLlmPostSuggestions",
        "AdSpotlightVideo"
    )

    private val CLUTTER_PACKAGE_MARKERS: Array<String> = arrayOf(
        "com.reddit.contributioncopilot.",
        "com.reddit.communityguidance.",
        "com.reddit.contributorinspiration."
    )

    private val CLUTTER_NAME_MARKERS: Array<String> = arrayOf(
        "FeedSurvey",
        "RecommendedAction"
    )

    fun isAdElementClassName(className: String): Boolean {
        if (className == HostSymbols.AD_POST_CLASS || className == HostSymbols.PROMOTED_CELL_CLASS) return true
        val jName = className as java.lang.String
        if (jName.startsWith("com.reddit.ads.")) return true
        var i = 0
        while (i < AD_NAME_MARKERS.size) {
            if (jName.contains(AD_NAME_MARKERS[i])) return true
            i++
        }
        return false
    }

    fun isRecommendationCellClassName(className: String): Boolean {
        if (className == HostSymbols.RECOMMENDATION_CELL_CLASS) return true
        return (className as java.lang.String).contains("RecommendationContext")
    }

    fun isClutterElementClassName(className: String): Boolean {
        if (className == HostSymbols.SURVEY_CELL_CLASS) return true
        val jName = className as java.lang.String
        var i = 0
        while (i < CLUTTER_PACKAGE_MARKERS.size) {
            if (jName.startsWith(CLUTTER_PACKAGE_MARKERS[i])) return true
            i++
        }
        var j = 0
        while (j < CLUTTER_NAME_MARKERS.size) {
            if (jName.contains(CLUTTER_NAME_MARKERS[j])) return true
            j++
        }
        return false
    }

    fun filterElements(
        elements: List<Any?>,
        removeAds: Boolean,
        hideRecommended: Boolean,
        hideClutter: Boolean,
        cellsExtractor: (Any) -> Iterable<Any?>?
    ): FilterResult {
        val sz = elements.size
        if (sz == 0 || (!removeAds && !hideRecommended && !hideClutter)) {
            return FilterResult(elements, 0, 0, 0)
        }

        var adsRemoved = 0
        var recommendedRemoved = 0
        var clutterRemoved = 0
        var out: ArrayList<Any?>? = null

        var i = 0
        while (i < sz) {
            val item = elements[i]
            var dropReason = 0 // 0=keep, 1=ad, 2=recommended, 3=clutter
            if (item != null) {
                val clsName = item.javaClass.name
                if (removeAds && isAdElementClassName(clsName)) {
                    dropReason = 1
                } else if (hideClutter && isClutterElementClassName(clsName)) {
                    dropReason = 3
                } else if (hideRecommended && isRecommendationCellClassName(clsName)) {
                    dropReason = 2
                } else {
                    val cells = cellsExtractor(item)
                    if (cells != null) {
                        for (cell in cells) {
                            if (cell == null) continue
                            val cellName = cell.javaClass.name
                            if (removeAds && isAdElementClassName(cellName)) {
                                dropReason = 1
                                break
                            }
                            if (hideRecommended && isRecommendationCellClassName(cellName)) {
                                dropReason = 2
                                break
                            }
                            if (hideClutter && isClutterElementClassName(cellName)) {
                                dropReason = 3
                                break
                            }
                        }
                    }
                }
            }

            if (dropReason != 0) {
                if (out == null) {
                    out = ArrayList(sz)
                    var j = 0
                    while (j < i) {
                        out.add(elements[j])
                        j++
                    }
                }
                when (dropReason) {
                    1 -> adsRemoved++
                    2 -> recommendedRemoved++
                    3 -> clutterRemoved++
                }
            } else if (out != null) {
                out.add(item)
            }
            i++
        }

        return if (out == null) {
            FilterResult(elements, 0, 0, 0)
        } else {
            FilterResult(out, adsRemoved, recommendedRemoved, clutterRemoved)
        }
    }
}

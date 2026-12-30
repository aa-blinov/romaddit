package dev.romaddit.mod

import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-JVM classification and filtering rules for Reddit feed elements and their nested cells.
 * Class-name constants correspond to Reddit 2026.49.0 (versionCode 2649050) observed via REA.
 */
object FeedFilterRules {
    private const val MASK_AD = 1
    private const val MASK_RECOMMENDED = 2
    private const val MASK_CLUTTER = 4
    private const val MAX_CLASS_CACHE = 512

    private val classMaskCache = ConcurrentHashMap<Class<*>, Int>(128)

    interface KeptItemListener {
        fun onKept(item: Any, cells: Iterable<Any?>?)
    }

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
        val jName = className as java.lang.String
        return jName.contains("RecommendationContext") || jName.contains("CommunityRecommendation")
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

    private fun classifyClass(cls: Class<*>): Int {
        val cached = classMaskCache[cls]
        if (cached != null) return cached
        val name = cls.name
        var mask = 0
        if (isAdElementClassName(name)) mask = mask or MASK_AD
        if (isRecommendationCellClassName(name)) mask = mask or MASK_RECOMMENDED
        if (isClutterElementClassName(name)) mask = mask or MASK_CLUTTER
        if (classMaskCache.size < MAX_CLASS_CACHE) {
            classMaskCache[cls] = mask
        }
        return mask
    }

    fun filterElements(
        elements: List<Any?>,
        removeAds: Boolean,
        hideRecommended: Boolean,
        hideClutter: Boolean,
        cellsExtractor: (Any) -> Iterable<Any?>?,
        recommendedCellChecker: ((Any) -> Boolean)? = null,
        keptItemListener: KeptItemListener? = null
    ): FilterResult {
        val sz = elements.size
        if (sz == 0 || (!removeAds && !hideRecommended && !hideClutter)) {
            return FilterResult(elements, 0, 0, 0)
        }

        var adsRemoved = 0
        var recommendedRemoved = 0
        var clutterRemoved = 0
        var firstRecommendedItem: Any? = null
        var firstRecommendedCells: Iterable<Any?>? = null
        var hasFirstRecommended = false
        var out: ArrayList<Any?>? = null

        var i = 0
        while (i < sz) {
            val item = elements[i]
            var dropReason = 0 // 0=keep, 1=ad, 2=recommended, 3=clutter
            var itemCells: Iterable<Any?>? = null
            if (item != null) {
                val itemMask = classifyClass(item.javaClass)
                if (removeAds && (itemMask and MASK_AD) != 0) {
                    dropReason = 1
                } else if (hideClutter && (itemMask and MASK_CLUTTER) != 0) {
                    dropReason = 3
                } else if (hideRecommended && (itemMask and MASK_RECOMMENDED) != 0) {
                    dropReason = 2
                } else {
                    val cells = cellsExtractor(item)
                    itemCells = cells
                    if (cells != null) {
                        for (cell in cells) {
                            if (cell == null) continue
                            val cellMask = classifyClass(cell.javaClass)
                            if (removeAds && (cellMask and MASK_AD) != 0) {
                                dropReason = 1
                                break
                            }
                            if (hideRecommended && ((cellMask and MASK_RECOMMENDED) != 0 ||
                                    (recommendedCellChecker != null && recommendedCellChecker(cell)))
                            ) {
                                dropReason = 2
                                break
                            }
                            if (hideClutter && (cellMask and MASK_CLUTTER) != 0) {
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
                    2 -> {
                        if (!hasFirstRecommended && item != null) {
                            firstRecommendedItem = item
                            firstRecommendedCells = itemCells
                            hasFirstRecommended = true
                        }
                        recommendedRemoved++
                    }
                    3 -> clutterRemoved++
                }
            } else {
                if (out != null) {
                    out.add(item)
                }
                if (keptItemListener != null && item != null) {
                    keptItemListener.onKept(item, itemCells)
                }
            }
            i++
        }

        if (out != null && out.isEmpty() && hasFirstRecommended && recommendedRemoved > 0) {
            out.add(firstRecommendedItem)
            recommendedRemoved--
            if (keptItemListener != null && firstRecommendedItem != null) {
                keptItemListener.onKept(firstRecommendedItem, firstRecommendedCells)
            }
        }

        return if (out == null) {
            FilterResult(elements, 0, 0, 0)
        } else {
            FilterResult(out, adsRemoved, recommendedRemoved, clutterRemoved)
        }
    }
}

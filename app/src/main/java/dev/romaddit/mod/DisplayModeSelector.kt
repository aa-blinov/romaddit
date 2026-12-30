package dev.romaddit.mod

/**
 * Pure-JVM selector for picking the highest supported display refresh rate mode
 * at the current physical resolution. Zero kotlin-stdlib helper dependencies.
 */
class DisplayModeInfo(
    @JvmField val modeId: Int,
    @JvmField val width: Int,
    @JvmField val height: Int,
    @JvmField val refreshRate: Float
)

object DisplayModeSelector {
    @JvmStatic
    fun pickHighestRefreshMode(
        modes: Array<DisplayModeInfo>?,
        currentWidth: Int,
        currentHeight: Int
    ): DisplayModeInfo? {
        if (modes == null || modes.isEmpty() || currentWidth <= 0 || currentHeight <= 0) {
            return null
        }
        var best: DisplayModeInfo? = null
        var i = 0
        val len = modes.size
        while (i < len) {
            val m = modes[i]
            if (m.width == currentWidth && m.height == currentHeight && m.refreshRate > 0f) {
                if (best == null || m.refreshRate > best.refreshRate) {
                    best = m
                }
            }
            i++
        }
        return best
    }
}

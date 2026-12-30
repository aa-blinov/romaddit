package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayModeSelectorTest {
    @Test
    fun picksHighestRefreshRateAtMatchingResolution() {
        val modes = arrayOf(
            DisplayModeInfo(modeId = 1, width = 1440, height = 3120, refreshRate = 60.0f),
            DisplayModeInfo(modeId = 2, width = 1440, height = 3120, refreshRate = 120.0f),
            DisplayModeInfo(modeId = 3, width = 1440, height = 3120, refreshRate = 144.0f),
            DisplayModeInfo(modeId = 4, width = 1440, height = 3120, refreshRate = 144.0f)
        )
        val best = DisplayModeSelector.pickHighestRefreshMode(modes, 1440, 3120)
        assertNotNull(best)
        assertEquals(3, best!!.modeId)
        assertEquals(144.0f, best.refreshRate, 0.001f)
    }

    @Test
    fun ignoresHigherRefreshModesAtDifferentResolution() {
        val modes = arrayOf(
            DisplayModeInfo(modeId = 1, width = 1440, height = 3120, refreshRate = 60.0f),
            DisplayModeInfo(modeId = 2, width = 1080, height = 2340, refreshRate = 120.0f),
            DisplayModeInfo(modeId = 3, width = 1440, height = 3120, refreshRate = 90.0f)
        )
        val best = DisplayModeSelector.pickHighestRefreshMode(modes, 1440, 3120)
        assertNotNull(best)
        assertEquals(3, best!!.modeId)
        assertEquals(90.0f, best.refreshRate, 0.001f)
    }

    @Test
    fun handlesNullEmptyAndSingleMode() {
        assertNull(DisplayModeSelector.pickHighestRefreshMode(null, 1080, 2400))
        assertNull(DisplayModeSelector.pickHighestRefreshMode(emptyArray(), 1080, 2400))
        assertNull(
            DisplayModeSelector.pickHighestRefreshMode(
                arrayOf(DisplayModeInfo(1, 1080, 2400, 60.0f)),
                0,
                2400
            )
        )
        val single = DisplayModeSelector.pickHighestRefreshMode(
            arrayOf(DisplayModeInfo(1, 1080, 2400, 60.000004f)),
            1080,
            2400
        )
        assertNotNull(single)
        assertEquals(1, single!!.modeId)
        assertEquals(60.000004f, single.refreshRate, 0.001f)
    }

    @Test
    fun picksTargetHzWithToleranceAndSafeFallbacks() {
        val triMode = arrayOf(
            DisplayModeInfo(1, 1080, 2400, 60.0f),
            DisplayModeInfo(2, 1080, 2400, 90.00001f),
            DisplayModeInfo(3, 1080, 2400, 120.0f)
        )
        val picked90 = DisplayModeSelector.pickModeForTargetHz(triMode, 1080, 2400, 90.0f)
        assertNotNull(picked90)
        assertEquals(2, picked90!!.modeId)

        val dualMode = arrayOf(
            DisplayModeInfo(1, 1080, 2400, 60.0f),
            DisplayModeInfo(2, 1080, 2400, 120.0f)
        )
        val underFallback = DisplayModeSelector.pickModeForTargetHz(dualMode, 1080, 2400, 90.0f)
        assertNotNull(underFallback)
        assertEquals(1, underFallback!!.modeId)

        val highOnly = arrayOf(
            DisplayModeInfo(1, 1080, 2400, 120.0f),
            DisplayModeInfo(2, 1080, 2400, 144.0f)
        )
        val overFallback = DisplayModeSelector.pickModeForTargetHz(highOnly, 1080, 2400, 90.0f)
        assertNotNull(overFallback)
        assertEquals(1, overFallback!!.modeId)

        val maxMode = DisplayModeSelector.pickModeForTargetHz(triMode, 1080, 2400, 0.0f)
        assertNotNull(maxMode)
        assertEquals(3, maxMode!!.modeId)
    }
}

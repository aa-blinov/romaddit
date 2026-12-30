package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomadditPrefsTest {
    @Test
    fun allExpectedTogglesExistWithUniqueKeysAndDefaults() {
        val keys = RomadditPrefs.toggles.map { it.key }
        assertEquals(16, keys.size)
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(
            setOf(
                RomadditPrefs.KEY_REMOVE_ADS,
                RomadditPrefs.KEY_HIDE_RECOMMENDED,
                RomadditPrefs.KEY_HIDE_CLUTTER,
                RomadditPrefs.KEY_HIDE_DRAWER_GAMES,
                RomadditPrefs.KEY_HIDE_DRAWER_PRO,
                RomadditPrefs.KEY_HIDE_DRAWER_RESOURCES,
                RomadditPrefs.KEY_HIDE_DRAWER_RECENT,
                RomadditPrefs.KEY_HIDE_DRAWER_ABOUT,
                RomadditPrefs.KEY_REDGIFS_AUDIO,
                RomadditPrefs.KEY_REMOVE_WATERMARK,
                RomadditPrefs.KEY_DISABLE_TELEMETRY,
                RomadditPrefs.KEY_CLEAN_SHARE_LINKS,
                RomadditPrefs.KEY_BYPASS_SHORT_LINKS,
                RomadditPrefs.KEY_BLOCK_VIDEO_FPS_THROTTLE,
                RomadditPrefs.KEY_EMAIL_ONLY_AUTH,
                RomadditPrefs.KEY_BYPASS_PLAY_INTEGRITY
            ),
            keys.toSet()
        )
        for (spec in RomadditPrefs.toggles) {
            if (spec.key == RomadditPrefs.KEY_HIDE_DRAWER_RECENT ||
                spec.key == RomadditPrefs.KEY_HIDE_DRAWER_ABOUT
            ) {
                assertFalse("expected default false for ${spec.key}", spec.defaultValue)
            } else {
                assertTrue("expected default true for ${spec.key}", spec.defaultValue)
            }
        }
    }

    @Test
    fun setEnabledAndIntSelectorsClampAndPresetsApply() {
        try {
            RomadditPrefs.setEnabled(RomadditPrefs.KEY_REMOVE_ADS, false)
            assertFalse(RomadditPrefs.isEnabled(RomadditPrefs.KEY_REMOVE_ADS, true))
            assertFalse(RomadditPrefs.cachedRemoveAds)

            RomadditPrefs.setInt(RomadditPrefs.KEY_REDGIFS_QUALITY, 99)
            assertEquals(RomadditPrefs.REDGIFS_QUALITY_HD, RomadditPrefs.cachedRedgifsQuality)
            RomadditPrefs.setInt(RomadditPrefs.KEY_REDGIFS_QUALITY, -5)
            assertEquals(RomadditPrefs.REDGIFS_QUALITY_AUTO, RomadditPrefs.cachedRedgifsQuality)

            RomadditPrefs.setInt(RomadditPrefs.KEY_REDGIFS_DOWNLOAD_QUALITY, 5)
            assertEquals(RomadditPrefs.REDGIFS_DL_MATCH, RomadditPrefs.cachedRedgifsDownloadQuality)
            RomadditPrefs.setInt(RomadditPrefs.KEY_REDGIFS_PREFETCH, 10)
            assertEquals(RomadditPrefs.REDGIFS_PREFETCH_OFF, RomadditPrefs.cachedRedgifsPrefetch)
            RomadditPrefs.setInt(RomadditPrefs.KEY_REFRESH_RATE_MODE, 10)
            assertEquals(RomadditPrefs.REFRESH_SYSTEM, RomadditPrefs.cachedRefreshRateMode)

            RomadditPrefs.applyPreset(RomadditPrefs.PRESET_DATA_SAVER)
            assertTrue(RomadditPrefs.cachedRemoveAds)
            assertEquals(RomadditPrefs.REDGIFS_QUALITY_SD, RomadditPrefs.cachedRedgifsQuality)
            assertEquals(RomadditPrefs.REDGIFS_DL_MATCH, RomadditPrefs.cachedRedgifsDownloadQuality)
            assertEquals(RomadditPrefs.REDGIFS_PREFETCH_OFF, RomadditPrefs.cachedRedgifsPrefetch)
            assertEquals(RomadditPrefs.REFRESH_90, RomadditPrefs.cachedRefreshRateMode)
            assertTrue(RomadditPrefs.cachedBlockVideoFpsThrottle)

            RomadditPrefs.applyPreset(RomadditPrefs.PRESET_MAX_QUALITY)
            assertEquals(RomadditPrefs.REDGIFS_QUALITY_HD, RomadditPrefs.cachedRedgifsQuality)
            assertEquals(RomadditPrefs.REDGIFS_DL_HD, RomadditPrefs.cachedRedgifsDownloadQuality)
            assertEquals(RomadditPrefs.REDGIFS_PREFETCH_SMART, RomadditPrefs.cachedRedgifsPrefetch)
            assertEquals(RomadditPrefs.REFRESH_MAX, RomadditPrefs.cachedRefreshRateMode)

            RomadditPrefs.setEnabled(RomadditPrefs.KEY_HIDE_DRAWER_RECENT, true)
            RomadditPrefs.resetToDefaults()
            assertEquals(RomadditPrefs.REDGIFS_QUALITY_AUTO, RomadditPrefs.cachedRedgifsQuality)
            assertEquals(RomadditPrefs.REDGIFS_DL_HD, RomadditPrefs.cachedRedgifsDownloadQuality)
            assertEquals(RomadditPrefs.REDGIFS_PREFETCH_SMART, RomadditPrefs.cachedRedgifsPrefetch)
            assertEquals(RomadditPrefs.REFRESH_MAX, RomadditPrefs.cachedRefreshRateMode)
            assertFalse(RomadditPrefs.cachedHideDrawerRecent)
            assertFalse(RomadditPrefs.cachedHideDrawerAbout)
        } finally {
            RomadditPrefs.resetToDefaults()
        }
    }
}

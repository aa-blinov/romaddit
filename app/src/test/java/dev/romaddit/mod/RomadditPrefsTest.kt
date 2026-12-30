package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RomadditPrefsTest {
    @Test
    fun allExpectedTogglesExistWithUniqueKeysAndDefaultTrue() {
        val keys = RomadditPrefs.toggles.map { it.key }
        assertEquals(11, keys.size)
        assertEquals(keys.size, keys.toSet().size)
        assertEquals(
            setOf(
                RomadditPrefs.KEY_REMOVE_ADS,
                RomadditPrefs.KEY_DISABLE_TELEMETRY,
                RomadditPrefs.KEY_HIDE_RECOMMENDED,
                RomadditPrefs.KEY_HIDE_CLUTTER,
                RomadditPrefs.KEY_HIDE_DRAWER_PROMOS,
                RomadditPrefs.KEY_REMOVE_WATERMARK,
                RomadditPrefs.KEY_CLEAN_SHARE_LINKS,
                RomadditPrefs.KEY_EMAIL_ONLY_AUTH,
                RomadditPrefs.KEY_BYPASS_PLAY_INTEGRITY,
                RomadditPrefs.KEY_REDGIFS_AUDIO,
                RomadditPrefs.KEY_HIGH_REFRESH_RATE
            ),
            keys.toSet()
        )
        assertTrue(RomadditPrefs.toggles.all { it.defaultValue })
    }

    @Test
    fun setEnabledUpdatesCachedFlagsImmediately() {
        val prev = RomadditPrefs.cachedRemoveAds
        try {
            RomadditPrefs.setEnabled(RomadditPrefs.KEY_REMOVE_ADS, false)
            assertEquals(false, RomadditPrefs.isEnabled(RomadditPrefs.KEY_REMOVE_ADS, true))
            assertEquals(false, RomadditPrefs.cachedRemoveAds)
        } finally {
            RomadditPrefs.setEnabled(RomadditPrefs.KEY_REMOVE_ADS, prev)
        }
    }
}

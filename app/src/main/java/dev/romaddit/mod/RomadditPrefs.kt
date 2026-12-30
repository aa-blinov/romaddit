package dev.romaddit.mod

import android.content.Context
import android.content.SharedPreferences
import java.util.Arrays
import java.util.Collections
import java.util.concurrent.locks.ReentrantLock

object RomadditPrefs {
    private const val PREFS_NAME = "romaddit_prefs"

    const val KEY_REMOVE_ADS = "remove_ads"
    const val KEY_DISABLE_TELEMETRY = "disable_telemetry"
    const val KEY_HIDE_RECOMMENDED = "hide_recommended"
    const val KEY_HIDE_CLUTTER = "hide_clutter"
    const val KEY_HIDE_DRAWER_PROMOS = "hide_drawer_promos"
    const val KEY_REMOVE_WATERMARK = "remove_watermark"
    const val KEY_CLEAN_SHARE_LINKS = "clean_share_links"
    const val KEY_EMAIL_ONLY_AUTH = "email_only_auth"
    const val KEY_BYPASS_PLAY_INTEGRITY = "bypass_play_integrity"
    const val KEY_REDGIFS_AUDIO = "redgifs_audio"
    const val KEY_HIGH_REFRESH_RATE = "high_refresh_rate"
    const val KEY_BROWSER_LOGIN_URL = "browser_login_url"
    const val DEFAULT_BROWSER_LOGIN_URL = "https://www.reddit.com/login/"

    data class ToggleSpec(
        val key: String,
        val title: String,
        val summary: String,
        val defaultValue: Boolean
    )

    @JvmField
    val toggles: List<ToggleSpec> = Collections.unmodifiableList(
        Arrays.asList(
            ToggleSpec(
                key = KEY_REMOVE_ADS,
                title = "Remove Ads",
                summary = "Hide promoted posts in feeds and ads inside comment threads",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_DISABLE_TELEMETRY,
                title = "Disable Telemetry",
                summary = "Drop EventKit analytics, ad pixels, and third-party tracker requests",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_RECOMMENDED,
                title = "Hide Recommended",
                summary = "Hide suggested posts with recommendation context banners",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_CLUTTER,
                title = "Hide Feed Clutter",
                summary = "Hide surveys, contribution copilot cards, and guidance prompts",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_DRAWER_PROMOS,
                title = "Hide Drawer Promos",
                summary = "Hide Games on Reddit, Reddit Pro, Reddit Premium, Earn, and Reddit Ads in the side drawer",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_REMOVE_WATERMARK,
                title = "Remove Watermarks",
                summary = "Download and copy images without Reddit attribution banners",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_CLEAN_SHARE_LINKS,
                title = "Clean Share Links",
                summary = "Strip tracking query params and bypass /s/ share shortlinks",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_EMAIL_ONLY_AUTH,
                title = "Email-Only Login",
                summary = "Hide broken Google, Phone, and Passkey sign-in buttons on self-signed builds",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_BYPASS_PLAY_INTEGRITY,
                title = "Browser Login",
                summary = "Sign in on Reddit's own web login page and use the resulting session",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_REDGIFS_AUDIO,
                title = "Redgifs Audio",
                summary = "Play Redgifs videos with native sound via Redgifs API",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIGH_REFRESH_RATE,
                title = "120+ Hz Refresh Rate",
                summary = "Request max display refresh rate and stop feed videos from dropping to 60 Hz",
                defaultValue = true
            )
        )
    )

    @JvmField @Volatile var cachedRemoveAds: Boolean = true
    @JvmField @Volatile var cachedDisableTelemetry: Boolean = true
    @JvmField @Volatile var cachedHideRecommended: Boolean = true
    @JvmField @Volatile var cachedHideClutter: Boolean = true
    @JvmField @Volatile var cachedHideDrawerPromos: Boolean = true
    @JvmField @Volatile var cachedRemoveWatermark: Boolean = true
    @JvmField @Volatile var cachedCleanShareLinks: Boolean = true
    @JvmField @Volatile var cachedEmailOnlyAuth: Boolean = true
    @JvmField @Volatile var cachedBypassPlayIntegrity: Boolean = true
    @JvmField @Volatile var cachedRedgifsAudio: Boolean = true
    @JvmField @Volatile var cachedHighRefreshRate: Boolean = true
    @JvmField @Volatile var browserLoginUrl: String = DEFAULT_BROWSER_LOGIN_URL

    @Volatile
    private var prefs: SharedPreferences? = null

    private val initLock = ReentrantLock()

    @JvmStatic
    fun init(context: Context) {
        if (prefs != null) return
        initLock.lock()
        try {
            if (prefs != null) return
            val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs = sp
            reloadLocked(sp)
        } finally {
            initLock.unlock()
        }
    }

    @JvmStatic
    fun isEnabled(key: String, defaultValue: Boolean): Boolean {
        val sp = prefs
        if (sp != null) {
            return sp.getBoolean(key, defaultValue)
        }
        return when (key) {
            KEY_REMOVE_ADS -> cachedRemoveAds
            KEY_DISABLE_TELEMETRY -> cachedDisableTelemetry
            KEY_HIDE_RECOMMENDED -> cachedHideRecommended
            KEY_HIDE_CLUTTER -> cachedHideClutter
            KEY_HIDE_DRAWER_PROMOS -> cachedHideDrawerPromos
            KEY_REMOVE_WATERMARK -> cachedRemoveWatermark
            KEY_CLEAN_SHARE_LINKS -> cachedCleanShareLinks
            KEY_EMAIL_ONLY_AUTH -> cachedEmailOnlyAuth
            KEY_BYPASS_PLAY_INTEGRITY -> cachedBypassPlayIntegrity
            KEY_REDGIFS_AUDIO -> cachedRedgifsAudio
            KEY_HIGH_REFRESH_RATE -> cachedHighRefreshRate
            else -> defaultValue
        }
    }

    @JvmStatic
    fun setEnabled(key: String, value: Boolean) {
        updateCache(key, value)
        prefs?.edit()?.putBoolean(key, value)?.apply()
    }

    private fun reloadLocked(sp: SharedPreferences) {
        cachedRemoveAds = sp.getBoolean(KEY_REMOVE_ADS, true)
        cachedDisableTelemetry = sp.getBoolean(KEY_DISABLE_TELEMETRY, true)
        cachedHideRecommended = sp.getBoolean(KEY_HIDE_RECOMMENDED, true)
        cachedHideClutter = sp.getBoolean(KEY_HIDE_CLUTTER, true)
        cachedHideDrawerPromos = sp.getBoolean(KEY_HIDE_DRAWER_PROMOS, true)
        cachedRemoveWatermark = sp.getBoolean(KEY_REMOVE_WATERMARK, true)
        cachedCleanShareLinks = sp.getBoolean(KEY_CLEAN_SHARE_LINKS, true)
        cachedEmailOnlyAuth = sp.getBoolean(KEY_EMAIL_ONLY_AUTH, true)
        cachedBypassPlayIntegrity = sp.getBoolean(KEY_BYPASS_PLAY_INTEGRITY, true)
        cachedRedgifsAudio = sp.getBoolean(KEY_REDGIFS_AUDIO, true)
        cachedHighRefreshRate = sp.getBoolean(KEY_HIGH_REFRESH_RATE, true)
        browserLoginUrl = sp.getString(KEY_BROWSER_LOGIN_URL, DEFAULT_BROWSER_LOGIN_URL)
            ?: DEFAULT_BROWSER_LOGIN_URL
    }

    private fun updateCache(key: String, value: Boolean) {
        when (key) {
            KEY_REMOVE_ADS -> cachedRemoveAds = value
            KEY_DISABLE_TELEMETRY -> cachedDisableTelemetry = value
            KEY_HIDE_RECOMMENDED -> cachedHideRecommended = value
            KEY_HIDE_CLUTTER -> cachedHideClutter = value
            KEY_HIDE_DRAWER_PROMOS -> cachedHideDrawerPromos = value
            KEY_REMOVE_WATERMARK -> cachedRemoveWatermark = value
            KEY_CLEAN_SHARE_LINKS -> cachedCleanShareLinks = value
            KEY_EMAIL_ONLY_AUTH -> cachedEmailOnlyAuth = value
            KEY_BYPASS_PLAY_INTEGRITY -> cachedBypassPlayIntegrity = value
            KEY_REDGIFS_AUDIO -> cachedRedgifsAudio = value
            KEY_HIGH_REFRESH_RATE -> cachedHighRefreshRate = value
        }
    }
}

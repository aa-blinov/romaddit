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
    const val KEY_REMOVE_WATERMARK = "remove_watermark"
    const val KEY_CLEAN_SHARE_LINKS = "clean_share_links"
    const val KEY_EMAIL_ONLY_AUTH = "email_only_auth"
    const val KEY_BYPASS_PLAY_INTEGRITY = "bypass_play_integrity"
    const val KEY_SCRIPT_CLIENT_ID = "script_client_id"
    const val KEY_SCRIPT_CLIENT_SECRET = "script_client_secret"
    const val KEY_SCRIPT_BASE_URL = "script_base_url"

    const val DEFAULT_SCRIPT_BASE_URL = "https://www.reddit.com"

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
                title = "Skip Play Integrity",
                summary = "Skip device attestation so email and password sign-in works on self-signed builds",
                defaultValue = true
            )
        )
    )

    @JvmField @Volatile var cachedRemoveAds: Boolean = true
    @JvmField @Volatile var cachedDisableTelemetry: Boolean = true
    @JvmField @Volatile var cachedHideRecommended: Boolean = true
    @JvmField @Volatile var cachedHideClutter: Boolean = true
    @JvmField @Volatile var cachedRemoveWatermark: Boolean = true
    @JvmField @Volatile var cachedCleanShareLinks: Boolean = true
    @JvmField @Volatile var cachedEmailOnlyAuth: Boolean = true
    @JvmField @Volatile var cachedBypassPlayIntegrity: Boolean = true
    @JvmField @Volatile var scriptClientId: String = ""
    @JvmField @Volatile var scriptClientSecret: String = ""
    @JvmField @Volatile var scriptBaseUrl: String = DEFAULT_SCRIPT_BASE_URL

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
            KEY_REMOVE_WATERMARK -> cachedRemoveWatermark
            KEY_CLEAN_SHARE_LINKS -> cachedCleanShareLinks
            KEY_EMAIL_ONLY_AUTH -> cachedEmailOnlyAuth
            KEY_BYPASS_PLAY_INTEGRITY -> cachedBypassPlayIntegrity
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
        cachedRemoveWatermark = sp.getBoolean(KEY_REMOVE_WATERMARK, true)
        cachedCleanShareLinks = sp.getBoolean(KEY_CLEAN_SHARE_LINKS, true)
        cachedEmailOnlyAuth = sp.getBoolean(KEY_EMAIL_ONLY_AUTH, true)
        cachedBypassPlayIntegrity = sp.getBoolean(KEY_BYPASS_PLAY_INTEGRITY, true)
        scriptClientId = sp.getString(KEY_SCRIPT_CLIENT_ID, "") ?: ""
        scriptClientSecret = sp.getString(KEY_SCRIPT_CLIENT_SECRET, "") ?: ""
        scriptBaseUrl = sp.getString(KEY_SCRIPT_BASE_URL, DEFAULT_SCRIPT_BASE_URL) ?: DEFAULT_SCRIPT_BASE_URL
    }

    @JvmStatic
    fun effectiveScriptClientId(): String {
        return if (scriptClientId.isEmpty()) BuildConfig.SCRIPT_CLIENT_ID else scriptClientId
    }

    @JvmStatic
    fun effectiveScriptClientSecret(): String {
        return if (scriptClientSecret.isEmpty()) BuildConfig.SCRIPT_CLIENT_SECRET else scriptClientSecret
    }

    @JvmStatic
    fun hasEmbeddedScriptAuth(): Boolean {
        return BuildConfig.SCRIPT_CLIENT_ID.isNotEmpty() && BuildConfig.SCRIPT_CLIENT_SECRET.isNotEmpty()
    }

    @JvmStatic
    fun setScriptAuth(clientId: String, clientSecret: String, baseUrl: String = DEFAULT_SCRIPT_BASE_URL) {
        val jId = (clientId as java.lang.String).trim() as java.lang.String
        val jSecret = (clientSecret as java.lang.String).trim() as java.lang.String
        val jBase = (baseUrl as java.lang.String).trim() as java.lang.String
        scriptClientId = jId as String
        scriptClientSecret = jSecret as String
        scriptBaseUrl = if ((jBase as java.lang.String).isEmpty()) DEFAULT_SCRIPT_BASE_URL else jBase as String
        prefs?.edit()
            ?.putString(KEY_SCRIPT_CLIENT_ID, scriptClientId)
            ?.putString(KEY_SCRIPT_CLIENT_SECRET, scriptClientSecret)
            ?.putString(KEY_SCRIPT_BASE_URL, scriptBaseUrl)
            ?.apply()
    }

    private fun updateCache(key: String, value: Boolean) {
        when (key) {
            KEY_REMOVE_ADS -> cachedRemoveAds = value
            KEY_DISABLE_TELEMETRY -> cachedDisableTelemetry = value
            KEY_HIDE_RECOMMENDED -> cachedHideRecommended = value
            KEY_HIDE_CLUTTER -> cachedHideClutter = value
            KEY_REMOVE_WATERMARK -> cachedRemoveWatermark = value
            KEY_CLEAN_SHARE_LINKS -> cachedCleanShareLinks = value
            KEY_EMAIL_ONLY_AUTH -> cachedEmailOnlyAuth = value
            KEY_BYPASS_PLAY_INTEGRITY -> cachedBypassPlayIntegrity = value
        }
    }
}

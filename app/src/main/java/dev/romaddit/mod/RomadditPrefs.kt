package dev.romaddit.mod

import android.content.Context
import android.content.SharedPreferences
import java.util.Arrays
import java.util.Collections
import java.util.concurrent.locks.ReentrantLock

object RomadditPrefs {
    private const val PREFS_NAME = "romaddit_prefs"

    const val SECTION_FEED = 0
    const val SECTION_DRAWER = 1
    const val SECTION_MEDIA = 2
    const val SECTION_PRIVACY = 3
    const val SECTION_PERFORMANCE = 4
    const val SECTION_AUTH = 5

    // Boolean toggle keys (16 total)
    const val KEY_REMOVE_ADS = "remove_ads"
    const val KEY_HIDE_RECOMMENDED = "hide_recommended"
    const val KEY_HIDE_CLUTTER = "hide_clutter"

    const val KEY_HIDE_DRAWER_GAMES = "hide_drawer_games"
    const val KEY_HIDE_DRAWER_PRO = "hide_drawer_pro"
    const val KEY_HIDE_DRAWER_RESOURCES = "hide_drawer_resources"
    const val KEY_HIDE_DRAWER_RECENT = "hide_drawer_recent"
    const val KEY_HIDE_DRAWER_ABOUT = "hide_drawer_about"

    const val KEY_REDGIFS_AUDIO = "redgifs_audio"
    const val KEY_REMOVE_WATERMARK = "remove_watermark"

    const val KEY_DISABLE_TELEMETRY = "disable_telemetry"
    const val KEY_CLEAN_SHARE_LINKS = "clean_share_links"
    const val KEY_BYPASS_SHORT_LINKS = "bypass_short_links"

    const val KEY_BLOCK_VIDEO_FPS_THROTTLE = "block_video_fps_throttle"

    const val KEY_EMAIL_ONLY_AUTH = "email_only_auth"
    const val KEY_BYPASS_PLAY_INTEGRITY = "bypass_play_integrity"

    // Legacy keys preserved for seamless migration from v0.1.x - v0.2.2
    const val KEY_HIDE_DRAWER_PROMOS = "hide_drawer_promos"
    const val KEY_HIGH_REFRESH_RATE = "high_refresh_rate"

    // Multi-option integer selector keys (4 total)
    const val KEY_REDGIFS_QUALITY = "redgifs_quality"
    const val REDGIFS_QUALITY_AUTO = 0
    const val REDGIFS_QUALITY_SD = 1
    const val REDGIFS_QUALITY_HD = 2

    const val KEY_REDGIFS_DOWNLOAD_QUALITY = "redgifs_download_quality"
    const val REDGIFS_DL_HD = 0
    const val REDGIFS_DL_MATCH = 1

    const val KEY_REDGIFS_PREFETCH = "redgifs_prefetch"
    const val REDGIFS_PREFETCH_SMART = 0
    const val REDGIFS_PREFETCH_META = 1
    const val REDGIFS_PREFETCH_OFF = 2

    const val KEY_REFRESH_RATE_MODE = "refresh_rate_mode"
    const val REFRESH_MAX = 0
    const val REFRESH_90 = 1
    const val REFRESH_SYSTEM = 2

    // One-tap presets
    const val PRESET_DEFAULT = 0
    const val PRESET_DATA_SAVER = 1
    const val PRESET_MAX_QUALITY = 2

    const val KEY_BROWSER_LOGIN_URL = "browser_login_url"
    const val DEFAULT_BROWSER_LOGIN_URL = "https://www.reddit.com/login/"

    class ToggleSpec(
        @JvmField val key: String,
        @JvmField val section: Int,
        @JvmField val title: String,
        @JvmField val summary: String,
        @JvmField val titleRu: String,
        @JvmField val summaryRu: String,
        @JvmField val defaultValue: Boolean
    )

    @JvmField
    val toggles: List<ToggleSpec> = Collections.unmodifiableList(
        Arrays.asList(
            ToggleSpec(
                key = KEY_REMOVE_ADS,
                section = SECTION_FEED,
                title = "Remove Ads",
                summary = "Hide promoted posts in feeds and ads inside comment threads",
                titleRu = "Убирать рекламу",
                summaryRu = "Скрывать промо-посты в ленте и рекламу внутри комментариев",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_RECOMMENDED,
                section = SECTION_FEED,
                title = "Hide Recommended",
                summary = "Hide suggested posts with recommendation context banners",
                titleRu = "Скрывать рекомендации",
                summaryRu = "Прятать предложенные посты с плашками рекомендаций",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_CLUTTER,
                section = SECTION_FEED,
                title = "Hide Feed Clutter",
                summary = "Hide surveys, contribution copilot cards, and guidance prompts",
                titleRu = "Убирать мусор из ленты",
                summaryRu = "Скрывать опросы, карточки copilot и подсказки сообществ",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_DRAWER_GAMES,
                section = SECTION_DRAWER,
                title = "Hide Games on Reddit",
                summary = "Remove the Games section from the side drawer",
                titleRu = "Скрыть Games on Reddit",
                summaryRu = "Убрать раздел игр из боковой панели",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_DRAWER_PRO,
                section = SECTION_DRAWER,
                title = "Hide Reddit Pro",
                summary = "Remove Reddit Pro entries from the side drawer",
                titleRu = "Скрыть Reddit Pro",
                summaryRu = "Убрать блок Reddit Pro из боковой панели",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_DRAWER_RESOURCES,
                section = SECTION_DRAWER,
                title = "Hide Resources",
                summary = "Remove Premium, Earn, and Reddit Ads from the side drawer",
                titleRu = "Скрыть Resources",
                summaryRu = "Убрать Premium, Earn и Reddit Ads из боковой панели",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_HIDE_DRAWER_RECENT,
                section = SECTION_DRAWER,
                title = "Hide Recently Visited",
                summary = "Hide the Recently Visited section in the side drawer",
                titleRu = "Скрыть недавно посещённые",
                summaryRu = "Убрать секцию Recently Visited из боковой панели",
                defaultValue = false
            ),
            ToggleSpec(
                key = KEY_HIDE_DRAWER_ABOUT,
                section = SECTION_DRAWER,
                title = "Hide About Section",
                summary = "Hide the About Reddit footer section in the side drawer",
                titleRu = "Скрыть раздел About",
                summaryRu = "Убрать нижний блок About из боковой панели",
                defaultValue = false
            ),
            ToggleSpec(
                key = KEY_REDGIFS_AUDIO,
                section = SECTION_MEDIA,
                title = "Redgifs Audio",
                summary = "Play and download Redgifs videos with native sound via Redgifs API",
                titleRu = "Звук в Redgifs",
                summaryRu = "Воспроизводить и скачивать Redgifs со звуком через API",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_REMOVE_WATERMARK,
                section = SECTION_MEDIA,
                title = "Remove Watermarks",
                summary = "Download and copy images without Reddit attribution banners",
                titleRu = "Без водяных знаков",
                summaryRu = "Скачивать и копировать картинки без плашки Reddit",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_DISABLE_TELEMETRY,
                section = SECTION_PRIVACY,
                title = "Disable Telemetry",
                summary = "Drop EventKit analytics, ad pixels, and third-party tracker requests",
                titleRu = "Отключить телеметрию",
                summaryRu = "Блокировать аналитику EventKit, пиксели и сторонние трекеры",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_CLEAN_SHARE_LINKS,
                section = SECTION_PRIVACY,
                title = "Clean Share Links",
                summary = "Strip share_id, rdt, ref*, and utm_* tracking query params",
                titleRu = "Чистить ссылки",
                summaryRu = "Вырезать share_id, rdt, ref* и utm_* при отправке",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_BYPASS_SHORT_LINKS,
                section = SECTION_PRIVACY,
                title = "Bypass /s/ Shortlinks",
                summary = "Share canonical post URLs directly instead of /s/ tracking redirects",
                titleRu = "Обходить /s/ ссылки",
                summaryRu = "Делиться прямыми ссылками вместо редиректов /s/",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_BLOCK_VIDEO_FPS_THROTTLE,
                section = SECTION_PERFORMANCE,
                title = "Block Video FPS Downclock",
                summary = "Stop feed video autoplay from lowering display refresh rate to 60 Hz",
                titleRu = "Не сбрасывать Гц на видео",
                summaryRu = "Не давать автоплею видео ронять частоту экрана до 60 Гц",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_EMAIL_ONLY_AUTH,
                section = SECTION_AUTH,
                title = "Email-Only Login",
                summary = "Hide broken Google, Phone, and Passkey sign-in buttons on self-signed builds",
                titleRu = "Вход только по Email",
                summaryRu = "Скрыть неработающие кнопки Google, Phone и Passkey",
                defaultValue = true
            ),
            ToggleSpec(
                key = KEY_BYPASS_PLAY_INTEGRITY,
                section = SECTION_AUTH,
                title = "Browser Login",
                summary = "Sign in on Reddit's own web login page and use the resulting session",
                titleRu = "Вход через браузер",
                summaryRu = "Входить на веб-странице Reddit без Play Integrity",
                defaultValue = true
            )
        )
    )

    // Volatile cached booleans for lock-free hot paths
    @JvmField @Volatile var cachedRemoveAds: Boolean = true
    @JvmField @Volatile var cachedHideRecommended: Boolean = true
    @JvmField @Volatile var cachedHideClutter: Boolean = true
    @JvmField @Volatile var cachedHideDrawerGames: Boolean = true
    @JvmField @Volatile var cachedHideDrawerPro: Boolean = true
    @JvmField @Volatile var cachedHideDrawerResources: Boolean = true
    @JvmField @Volatile var cachedHideDrawerRecent: Boolean = false
    @JvmField @Volatile var cachedHideDrawerAbout: Boolean = false
    @JvmField @Volatile var cachedRedgifsAudio: Boolean = true
    @JvmField @Volatile var cachedRemoveWatermark: Boolean = true
    @JvmField @Volatile var cachedDisableTelemetry: Boolean = true
    @JvmField @Volatile var cachedCleanShareLinks: Boolean = true
    @JvmField @Volatile var cachedBypassShortLinks: Boolean = true
    @JvmField @Volatile var cachedBlockVideoFpsThrottle: Boolean = true
    @JvmField @Volatile var cachedEmailOnlyAuth: Boolean = true
    @JvmField @Volatile var cachedBypassPlayIntegrity: Boolean = true

    // Volatile cached integer selectors
    @JvmField @Volatile var cachedRedgifsQuality: Int = REDGIFS_QUALITY_AUTO
    @JvmField @Volatile var cachedRedgifsDownloadQuality: Int = REDGIFS_DL_HD
    @JvmField @Volatile var cachedRedgifsPrefetch: Int = REDGIFS_PREFETCH_SMART
    @JvmField @Volatile var cachedRefreshRateMode: Int = REFRESH_MAX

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
        return when (key) {
            KEY_REMOVE_ADS -> cachedRemoveAds
            KEY_HIDE_RECOMMENDED -> cachedHideRecommended
            KEY_HIDE_CLUTTER -> cachedHideClutter
            KEY_HIDE_DRAWER_GAMES -> cachedHideDrawerGames
            KEY_HIDE_DRAWER_PRO -> cachedHideDrawerPro
            KEY_HIDE_DRAWER_RESOURCES -> cachedHideDrawerResources
            KEY_HIDE_DRAWER_RECENT -> cachedHideDrawerRecent
            KEY_HIDE_DRAWER_ABOUT -> cachedHideDrawerAbout
            KEY_HIDE_DRAWER_PROMOS -> cachedHideDrawerGames && cachedHideDrawerPro && cachedHideDrawerResources
            KEY_REDGIFS_AUDIO -> cachedRedgifsAudio
            KEY_REMOVE_WATERMARK -> cachedRemoveWatermark
            KEY_DISABLE_TELEMETRY -> cachedDisableTelemetry
            KEY_CLEAN_SHARE_LINKS -> cachedCleanShareLinks
            KEY_BYPASS_SHORT_LINKS -> cachedBypassShortLinks
            KEY_BLOCK_VIDEO_FPS_THROTTLE -> cachedBlockVideoFpsThrottle
            KEY_HIGH_REFRESH_RATE -> cachedRefreshRateMode != REFRESH_SYSTEM
            KEY_EMAIL_ONLY_AUTH -> cachedEmailOnlyAuth
            KEY_BYPASS_PLAY_INTEGRITY -> cachedBypassPlayIntegrity
            else -> {
                val sp = prefs
                if (sp != null) sp.getBoolean(key, defaultValue) else defaultValue
            }
        }
    }

    @JvmStatic
    fun setEnabled(key: String, value: Boolean) {
        updateBoolCache(key, value)
        val sp = prefs
        if (sp != null) {
            sp.edit().putBoolean(key, value).apply()
        }
    }

    @JvmStatic
    fun getInt(key: String, defaultValue: Int): Int {
        return when (key) {
            KEY_REDGIFS_QUALITY -> cachedRedgifsQuality
            KEY_REDGIFS_DOWNLOAD_QUALITY -> cachedRedgifsDownloadQuality
            KEY_REDGIFS_PREFETCH -> cachedRedgifsPrefetch
            KEY_REFRESH_RATE_MODE -> cachedRefreshRateMode
            else -> {
                val sp = prefs
                if (sp != null) sp.getInt(key, defaultValue) else defaultValue
            }
        }
    }

    @JvmStatic
    fun setInt(key: String, value: Int) {
        val clamped = clampInt(key, value)
        updateIntCache(key, clamped)
        val sp = prefs
        if (sp != null) {
            sp.edit().putInt(key, clamped).apply()
        }
    }

    @JvmStatic
    fun applyPreset(preset: Int) {
        val redgifsQuality: Int
        val dlQuality: Int
        val prefetchMode: Int
        val refreshMode: Int
        when (preset) {
            PRESET_DATA_SAVER -> {
                redgifsQuality = REDGIFS_QUALITY_SD
                dlQuality = REDGIFS_DL_MATCH
                prefetchMode = REDGIFS_PREFETCH_OFF
                refreshMode = REFRESH_90
            }
            PRESET_MAX_QUALITY -> {
                redgifsQuality = REDGIFS_QUALITY_HD
                dlQuality = REDGIFS_DL_HD
                prefetchMode = REDGIFS_PREFETCH_SMART
                refreshMode = REFRESH_MAX
            }
            else -> {
                redgifsQuality = REDGIFS_QUALITY_AUTO
                dlQuality = REDGIFS_DL_HD
                prefetchMode = REDGIFS_PREFETCH_SMART
                refreshMode = REFRESH_MAX
            }
        }
        val editor = prefs?.edit()
        var i = 0
        val sz = toggles.size
        while (i < sz) {
            val spec = toggles[i]
            updateBoolCache(spec.key, spec.defaultValue)
            editor?.putBoolean(spec.key, spec.defaultValue)
            i++
        }
        updateIntCache(KEY_REDGIFS_QUALITY, redgifsQuality)
        updateIntCache(KEY_REDGIFS_DOWNLOAD_QUALITY, dlQuality)
        updateIntCache(KEY_REDGIFS_PREFETCH, prefetchMode)
        updateIntCache(KEY_REFRESH_RATE_MODE, refreshMode)
        if (editor != null) {
            editor.putInt(KEY_REDGIFS_QUALITY, redgifsQuality)
            editor.putInt(KEY_REDGIFS_DOWNLOAD_QUALITY, dlQuality)
            editor.putInt(KEY_REDGIFS_PREFETCH, prefetchMode)
            editor.putInt(KEY_REFRESH_RATE_MODE, refreshMode)
            editor.apply()
        }
    }

    @JvmStatic
    fun resetToDefaults() {
        applyPreset(PRESET_DEFAULT)
    }

    private fun clampInt(key: String, value: Int): Int {
        val maxVal = when (key) {
            KEY_REDGIFS_QUALITY -> REDGIFS_QUALITY_HD
            KEY_REDGIFS_DOWNLOAD_QUALITY -> REDGIFS_DL_MATCH
            KEY_REDGIFS_PREFETCH -> REDGIFS_PREFETCH_OFF
            KEY_REFRESH_RATE_MODE -> REFRESH_SYSTEM
            else -> return value
        }
        return when {
            value < 0 -> 0
            value > maxVal -> maxVal
            else -> value
        }
    }

    private fun reloadLocked(sp: SharedPreferences) {
        val legacyPromosDefault = if (sp.contains(KEY_HIDE_DRAWER_PROMOS)) {
            sp.getBoolean(KEY_HIDE_DRAWER_PROMOS, true)
        } else {
            true
        }
        val legacyShortDefault = if (sp.contains(KEY_CLEAN_SHARE_LINKS)) {
            sp.getBoolean(KEY_CLEAN_SHARE_LINKS, true)
        } else {
            true
        }
        val hasLegacyRefresh = sp.contains(KEY_HIGH_REFRESH_RATE)
        val legacyRefreshEnabled = if (hasLegacyRefresh) {
            sp.getBoolean(KEY_HIGH_REFRESH_RATE, true)
        } else {
            true
        }

        cachedRemoveAds = sp.getBoolean(KEY_REMOVE_ADS, true)
        cachedHideRecommended = sp.getBoolean(KEY_HIDE_RECOMMENDED, true)
        cachedHideClutter = sp.getBoolean(KEY_HIDE_CLUTTER, true)

        cachedHideDrawerGames = if (sp.contains(KEY_HIDE_DRAWER_GAMES)) {
            sp.getBoolean(KEY_HIDE_DRAWER_GAMES, true)
        } else {
            legacyPromosDefault
        }
        cachedHideDrawerPro = if (sp.contains(KEY_HIDE_DRAWER_PRO)) {
            sp.getBoolean(KEY_HIDE_DRAWER_PRO, true)
        } else {
            legacyPromosDefault
        }
        cachedHideDrawerResources = if (sp.contains(KEY_HIDE_DRAWER_RESOURCES)) {
            sp.getBoolean(KEY_HIDE_DRAWER_RESOURCES, true)
        } else {
            legacyPromosDefault
        }
        cachedHideDrawerRecent = sp.getBoolean(KEY_HIDE_DRAWER_RECENT, false)
        cachedHideDrawerAbout = sp.getBoolean(KEY_HIDE_DRAWER_ABOUT, false)

        cachedRedgifsAudio = sp.getBoolean(KEY_REDGIFS_AUDIO, true)
        cachedRemoveWatermark = sp.getBoolean(KEY_REMOVE_WATERMARK, true)

        cachedDisableTelemetry = sp.getBoolean(KEY_DISABLE_TELEMETRY, true)
        cachedCleanShareLinks = sp.getBoolean(KEY_CLEAN_SHARE_LINKS, true)
        cachedBypassShortLinks = if (sp.contains(KEY_BYPASS_SHORT_LINKS)) {
            sp.getBoolean(KEY_BYPASS_SHORT_LINKS, true)
        } else {
            legacyShortDefault
        }

        cachedBlockVideoFpsThrottle = if (sp.contains(KEY_BLOCK_VIDEO_FPS_THROTTLE)) {
            sp.getBoolean(KEY_BLOCK_VIDEO_FPS_THROTTLE, true)
        } else {
            legacyRefreshEnabled
        }

        cachedEmailOnlyAuth = sp.getBoolean(KEY_EMAIL_ONLY_AUTH, true)
        cachedBypassPlayIntegrity = sp.getBoolean(KEY_BYPASS_PLAY_INTEGRITY, true)

        cachedRedgifsQuality = clampInt(
            KEY_REDGIFS_QUALITY,
            sp.getInt(KEY_REDGIFS_QUALITY, REDGIFS_QUALITY_AUTO)
        )
        cachedRedgifsDownloadQuality = clampInt(
            KEY_REDGIFS_DOWNLOAD_QUALITY,
            sp.getInt(KEY_REDGIFS_DOWNLOAD_QUALITY, REDGIFS_DL_HD)
        )
        cachedRedgifsPrefetch = clampInt(
            KEY_REDGIFS_PREFETCH,
            sp.getInt(KEY_REDGIFS_PREFETCH, REDGIFS_PREFETCH_SMART)
        )
        cachedRefreshRateMode = if (sp.contains(KEY_REFRESH_RATE_MODE)) {
            clampInt(KEY_REFRESH_RATE_MODE, sp.getInt(KEY_REFRESH_RATE_MODE, REFRESH_MAX))
        } else {
            if (legacyRefreshEnabled) REFRESH_MAX else REFRESH_SYSTEM
        }

        browserLoginUrl = sp.getString(KEY_BROWSER_LOGIN_URL, DEFAULT_BROWSER_LOGIN_URL)
            ?: DEFAULT_BROWSER_LOGIN_URL
    }

    private fun updateBoolCache(key: String, value: Boolean) {
        when (key) {
            KEY_REMOVE_ADS -> cachedRemoveAds = value
            KEY_HIDE_RECOMMENDED -> cachedHideRecommended = value
            KEY_HIDE_CLUTTER -> cachedHideClutter = value
            KEY_HIDE_DRAWER_GAMES -> cachedHideDrawerGames = value
            KEY_HIDE_DRAWER_PRO -> cachedHideDrawerPro = value
            KEY_HIDE_DRAWER_RESOURCES -> cachedHideDrawerResources = value
            KEY_HIDE_DRAWER_RECENT -> cachedHideDrawerRecent = value
            KEY_HIDE_DRAWER_ABOUT -> cachedHideDrawerAbout = value
            KEY_REDGIFS_AUDIO -> cachedRedgifsAudio = value
            KEY_REMOVE_WATERMARK -> cachedRemoveWatermark = value
            KEY_DISABLE_TELEMETRY -> cachedDisableTelemetry = value
            KEY_CLEAN_SHARE_LINKS -> cachedCleanShareLinks = value
            KEY_BYPASS_SHORT_LINKS -> cachedBypassShortLinks = value
            KEY_BLOCK_VIDEO_FPS_THROTTLE -> cachedBlockVideoFpsThrottle = value
            KEY_EMAIL_ONLY_AUTH -> cachedEmailOnlyAuth = value
            KEY_BYPASS_PLAY_INTEGRITY -> cachedBypassPlayIntegrity = value
        }
    }

    private fun updateIntCache(key: String, value: Int) {
        when (key) {
            KEY_REDGIFS_QUALITY -> cachedRedgifsQuality = value
            KEY_REDGIFS_DOWNLOAD_QUALITY -> cachedRedgifsDownloadQuality = value
            KEY_REDGIFS_PREFETCH -> cachedRedgifsPrefetch = value
            KEY_REFRESH_RATE_MODE -> cachedRefreshRateMode = value
        }
    }
}

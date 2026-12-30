package dev.romaddit.mod

import android.accounts.AccountManager
import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import okhttp3.OkHttpClient
import java.io.IOException
import java.lang.ref.WeakReference
import java.lang.reflect.Field
import java.lang.reflect.Method
import java.lang.reflect.Modifier
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * Native embedded runtime invoked directly by bytecode hooks patched into
 * com.reddit.frontpage by :patcher. Contains zero Xposed or DexKit references.
 */
object RomadditRuntime {
    private const val TAG = "Romaddit"
    const val ACTION_OPEN_SETTINGS = "dev.romaddit.mod.OPEN_SETTINGS"
    private const val USER_SETTINGS_SCREEN_CLASS = "com.reddit.screen.settings.usersettings.UserSettingsScreen"
    private const val SETTINGS_FAB_TAG = "romaddit_settings_fab"
    private const val BROWSER_LOGIN_FAB_TAG = "romaddit_browser_login_fab"
    private const val EXTERNAL_AUTH_ACTIVITY_CLASS = "com.reddit.session.ui.external.ExternalAuthActivity"
    private const val AUTH_ACTIVITY_CLASS = "com.reddit.auth.login.screen.AuthActivityKt"
    private const val MAX_CELL_METHOD_CACHE = 512
    private const val MAX_AUTH_ICON_CACHE = 128

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentActivity: WeakReference<Activity>? = null

    private val initialized = AtomicBoolean(false)
    private val lifecycleRegistered = AtomicBoolean(false)
    private val receiverRegistered = AtomicBoolean(false)

    private val adsBlockedCount = AtomicInteger(0)
    private val recommendedHiddenCount = AtomicInteger(0)
    private val clutterHiddenCount = AtomicInteger(0)
    private val drawerPromosHiddenCount = AtomicInteger(0)
    private val telemetryBlockedCount = AtomicInteger(0)
    private val watermarkStrippedCount = AtomicInteger(0)
    private val shareLinksCleanedCount = AtomicInteger(0)
    private val playIntegrityBypassedCount = AtomicInteger(0)
    private val scriptLoginCount = AtomicInteger(0)
    private val redgifsAudioResolvedCount = AtomicInteger(0)
    private val redgifsHdResolvedCount = AtomicInteger(0)
    private val redgifsSdResolvedCount = AtomicInteger(0)
    private val redgifsPrefetchRewrittenCount = AtomicInteger(0)
    private val redgifsPrefetchClearedCount = AtomicInteger(0)
    private val videoRefreshThrottleBlockedCount = AtomicInteger(0)
    private val highRefreshRateLogged = AtomicBoolean(false)
    private val pendingRelaunchAfterBrowserLogin = AtomicBoolean(false)

    @Volatile private var lastMeteredCheckMs: Long = 0L
    @Volatile private var cachedMetered: Boolean = false
    @Volatile private var lastAppliedRefreshMode: Int = -1

    private val cellMethodCache = ConcurrentHashMap<Class<*>, Method>(64)
    private val noCellMethodClasses = ConcurrentHashMap<Class<*>, Boolean>(64)
    private val authIconHideCache = ConcurrentHashMap<Int, Boolean>(16)

    @Volatile
    private var metadataRecommendedField: java.lang.reflect.Field? = null
    private val metadataRecommendedFieldChecked = AtomicBoolean(false)

    @Volatile private var metadataDomainField: java.lang.reflect.Field? = null
    @Volatile private var metadataPathField: java.lang.reflect.Field? = null
    private val metadataLinkFieldsChecked = AtomicBoolean(false)

    @Volatile private var videoUrlField: Field? = null
    @Volatile private var videoIsGifField: Field? = null
    @Volatile private var videoTypeField: Field? = null
    @Volatile private var videoMp4DetailsField: Field? = null
    @Volatile private var videoMediaSynthesisField: Field? = null
    @Volatile private var videoPrefetchField: Field? = null
    @Volatile private var emptyPersistentList: Any? = null
    @Volatile private var videoTypeMp4Enum: Any? = null
    @Volatile private var prefetchItemUrlsField: Field? = null
    @Volatile private var prefetchItemTypeField: Field? = null
    @Volatile private var prefetchItemFieldsChecked: Boolean = false
    @Volatile private var videoUrlsLegacyField: Field? = null
    @Volatile private var videoUrlsDashField: Field? = null
    @Volatile private var videoUrlsMp4sField: Field? = null
    @Volatile private var videoUrlsLocalField: Field? = null
    @Volatile private var videoUrlsFieldsChecked: Boolean = false
    @Volatile private var cachedMetaClass: Class<*>? = null
    @Volatile private var cachedVideoClass: Class<*>? = null
    private val videoFieldsChecked = AtomicBoolean(false)
    private val cronetHookLogged = AtomicBoolean(false)

    @Volatile private var dataSpecUriField: java.lang.reflect.Field? = null
    @Volatile private var dataSpecBuildUponMethod: Method? = null
    @Volatile private var builderUriField: java.lang.reflect.Field? = null
    @Volatile private var builderHeadersField: java.lang.reflect.Field? = null
    @Volatile private var builderKeyField: java.lang.reflect.Field? = null
    @Volatile private var builderBuildMethod: Method? = null
    private val dataSpecReflectionChecked = AtomicBoolean(false)

    @Volatile private var drawerHeaderItemField: java.lang.reflect.Field? = null
    private val drawerHeaderItemFieldChecked = AtomicBoolean(false)

    private val CELLS_EXTRACTOR: (Any) -> Iterable<Any?>? = { item -> extractCells(item) }
    private val RECOMMENDED_CELL_CHECKER: (Any) -> Boolean = { cell -> isRecommendedMetadataCell(cell) }
    private val REDGIFS_POST_LISTENER = object : FeedFilterRules.KeptItemListener {
        override fun onKept(item: Any, cells: Iterable<Any?>?) {
            rewriteRedgifsPostIfNeeded(item, cells)
        }
    }

    @JvmStatic
    fun onApplicationCreate(app: Application) {
        try {
            appContext = app.applicationContext
            RomadditPrefs.init(app)
            if (initialized.compareAndSet(false, true)) {
                Log.i(TAG, "Romaddit v${BuildConfig.VERSION_NAME} initialized")
            }
            if (lifecycleRegistered.compareAndSet(false, true)) {
                app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityResumed(activity: Activity) {
                        if (currentActivity?.get() !== activity) {
                            currentActivity = WeakReference(activity)
                        }
                        applyHighRefreshRate(activity)
                        activity.runOnUiThread {
                            try {
                                injectBrowserLoginButton(activity)
                            } catch (_: Throwable) {
                            }
                        }
                    }

                    override fun onActivityStarted(activity: Activity) {
                        if (currentActivity?.get() !== activity) {
                            currentActivity = WeakReference(activity)
                        }
                    }

                    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                        if (currentActivity?.get() !== activity) {
                            currentActivity = WeakReference(activity)
                        }
                        applyHighRefreshRate(activity)
                    }

                    override fun onActivityPaused(activity: Activity) {}
                    override fun onActivityStopped(activity: Activity) {}
                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                    override fun onActivityDestroyed(activity: Activity) {
                        if (currentActivity?.get() === activity) {
                            currentActivity = null
                        }
                        try {
                            if (activity.javaClass.name == EXTERNAL_AUTH_ACTIVITY_CLASS &&
                                pendingRelaunchAfterBrowserLogin.compareAndSet(true, false) &&
                                hasAuthenticatedRedditAccount(activity)
                            ) {
                                val launch = activity.packageManager.getLaunchIntentForPackage(activity.packageName)
                                if (launch != null) {
                                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                                    activity.startActivity(launch)
                                }
                            }
                        } catch (t: Throwable) {
                            Log.w(TAG, "post-browser-login relaunch failed", t)
                        }
                    }
                })
            }
            if (receiverRegistered.compareAndSet(false, true)) {
                val filter = IntentFilter(ACTION_OPEN_SETTINGS)
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context?, intent: Intent?) {
                        val activity = currentActivity?.get() ?: return
                        activity.runOnUiThread {
                            try {
                                SettingsDialog.show(activity)
                            } catch (t: Throwable) {
                                Log.w(TAG, "Failed to open settings dialog", t)
                            }
                        }
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    app.registerReceiver(receiver, filter)
                }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "onApplicationCreate failed", t)
        }
    }

    @JvmStatic
    fun getNativeSettingsTitle(): String = "Romaddit"

    @JvmStatic
    fun openSettingsFromCurrentActivity() {
        try {
            val activity = currentActivity?.get() ?: return
            activity.runOnUiThread(object : Runnable {
                override fun run() {
                    try {
                        SettingsDialog.show(activity)
                    } catch (t: Throwable) {
                        Log.w(TAG, "Failed to open settings dialog", t)
                    }
                }
            })
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun onScreenAttach(screen: Any?, view: View?) {
        // Native Romaddit row is injected directly into UserSettingsScreen via Compose hooks.
    }

    @JvmStatic
    fun onScreenDetach(screen: Any?, view: View?) {
        // No floating settings overlay to detach.
    }

    @JvmStatic
    fun isMeteredNetwork(): Boolean {
        val now = System.currentTimeMillis()
        if (now - lastMeteredCheckMs < 2000L) {
            return cachedMetered
        }
        val ctx = appContext ?: return false
        val metered = try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                false
            } else {
                val net = cm.activeNetwork
                if (net == null) {
                    false
                } else {
                    val caps = cm.getNetworkCapabilities(net)
                    if (caps != null) {
                        !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    } else {
                        cm.isActiveNetworkMetered
                    }
                }
            }
        } catch (_: Throwable) {
            false
        }
        cachedMetered = metered
        lastMeteredCheckMs = now
        return metered
    }

    @JvmStatic
    fun shouldPreferSdForPlayback(): Boolean {
        return when (RomadditPrefs.cachedRedgifsQuality) {
            RomadditPrefs.REDGIFS_QUALITY_SD -> true
            RomadditPrefs.REDGIFS_QUALITY_HD -> false
            else -> isMeteredNetwork()
        }
    }

    @JvmStatic
    fun shouldPreferSdForDownload(): Boolean {
        return when (RomadditPrefs.cachedRedgifsDownloadQuality) {
            RomadditPrefs.REDGIFS_DL_MATCH -> shouldPreferSdForPlayback()
            else -> false
        }
    }

    private fun applyHighRefreshRate(activity: Activity) {
        try {
            val window = activity.window ?: return
            val lp = window.attributes ?: return
            val mode = RomadditPrefs.cachedRefreshRateMode
            if (mode == RomadditPrefs.REFRESH_SYSTEM) {
                if (lp.preferredDisplayModeId != 0 || lp.preferredRefreshRate != 0f) {
                    lp.preferredDisplayModeId = 0
                    lp.preferredRefreshRate = 0f
                    window.attributes = lp
                }
                return
            }
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                activity.display
            } else {
                @Suppress("DEPRECATION")
                activity.windowManager.defaultDisplay
            }
            if (display == null) return
            val curMode = display.mode ?: return
            val supported = display.supportedModes ?: return
            val count = supported.size
            if (count == 0) return
            val infos = Array<DisplayModeInfo>(count) { idx ->
                val m = supported[idx]
                DisplayModeInfo(m.modeId, m.physicalWidth, m.physicalHeight, m.refreshRate)
            }
            val best = if (mode == RomadditPrefs.REFRESH_90) {
                DisplayModeSelector.pickModeForTargetHz(
                    infos,
                    curMode.physicalWidth,
                    curMode.physicalHeight,
                    90f
                )
            } else {
                DisplayModeSelector.pickHighestRefreshMode(
                    infos,
                    curMode.physicalWidth,
                    curMode.physicalHeight
                )
            } ?: return
            if (lp.preferredDisplayModeId != best.modeId || lp.preferredRefreshRate != best.refreshRate) {
                lp.preferredDisplayModeId = best.modeId
                lp.preferredRefreshRate = best.refreshRate
                window.attributes = lp
            }
            if (Build.VERSION.SDK_INT >= 34 && mode == RomadditPrefs.REFRESH_MAX) {
                window.setFrameRateBoostOnTouchEnabled(true)
            }
            if (highRefreshRateLogged.compareAndSet(false, true) || lastAppliedRefreshMode != mode) {
                lastAppliedRefreshMode = mode
                Log.i(
                    TAG,
                    "refresh rate active: policy=" + mode +
                        " modeId=" + best.modeId +
                        " hz=" + best.refreshRate +
                        " modes=" + count
                )
            }
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun shouldPreventVideoFrameRateThrottle(frameRate: Float): Boolean {
        return try {
            if (RomadditPrefs.cachedBlockVideoFpsThrottle &&
                RomadditPrefs.cachedRefreshRateMode != RomadditPrefs.REFRESH_SYSTEM &&
                frameRate > 0f
            ) {
                videoRefreshThrottleBlockedCount.incrementAndGet()
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun filterFeedElements(list: List<*>?): List<*>? {
        try {
            if (list == null || list.isEmpty()) return list
            val removeAds = RomadditPrefs.cachedRemoveAds
            val hideRecommended = RomadditPrefs.cachedHideRecommended
            val hideClutter = RomadditPrefs.cachedHideClutter
            val redgifsAudio = RomadditPrefs.cachedRedgifsAudio
            if (!removeAds && !hideRecommended && !hideClutter && !redgifsAudio) return list

            if (removeAds || hideRecommended || hideClutter) {
                val result = FeedFilterRules.filterElements(
                    elements = list,
                    removeAds = removeAds,
                    hideRecommended = hideRecommended,
                    hideClutter = hideClutter,
                    cellsExtractor = CELLS_EXTRACTOR,
                    recommendedCellChecker = RECOMMENDED_CELL_CHECKER,
                    keptItemListener = if (redgifsAudio) REDGIFS_POST_LISTENER else null
                )
                if (result.totalRemoved > 0) {
                    if (result.adsRemoved > 0) adsBlockedCount.addAndGet(result.adsRemoved)
                    if (result.recommendedRemoved > 0) recommendedHiddenCount.addAndGet(result.recommendedRemoved)
                    if (result.clutterRemoved > 0) clutterHiddenCount.addAndGet(result.clutterRemoved)
                    return result.elements
                }
                return list
            }

            var i = 0
            val sz = list.size
            while (i < sz) {
                val item = list[i]
                if (item != null) {
                    rewriteRedgifsPostIfNeeded(item, null)
                }
                i++
            }
            return list
        } catch (_: Throwable) {
            return list
        }
    }

    private fun rewriteRedgifsPostIfNeeded(item: Any, preExtractedCells: Iterable<Any?>?) {
        try {
            val cells = preExtractedCells ?: extractCells(item) ?: return
            val metaClass = HostSymbols.METADATA_CELL_CLASS
            val videoClass = HostSymbols.VIDEO_ELEMENT_CLASS
            if ((metaClass as java.lang.String).length == 0 || (videoClass as java.lang.String).length == 0) return

            var metaCls = cachedMetaClass
            var videoCls = cachedVideoClass
            var metaCell: Any? = null
            var videoCell: Any? = null
            for (cell in cells) {
                if (cell == null) continue
                val cls = cell.javaClass
                if (metaCell == null) {
                    if (metaCls != null) {
                        if (cls === metaCls) {
                            metaCell = cell
                        }
                    } else if (cls.name == metaClass) {
                        cachedMetaClass = cls
                        metaCls = cls
                        metaCell = cell
                    }
                }
                if (videoCell == null) {
                    if (videoCls != null) {
                        if (cls === videoCls) {
                            videoCell = cell
                        }
                    } else if (cls.name == videoClass) {
                        cachedVideoClass = cls
                        videoCls = cls
                        videoCell = cell
                    }
                }
                if (metaCell != null && videoCell != null) break
            }
            if (videoCell == null) return

            ensureVideoFields(videoCell.javaClass)
            val urlField = videoUrlField ?: return
            val origUrl = urlField.get(videoCell) as? String
            if (origUrl != null && (origUrl as java.lang.String).startsWith(RedgifsParser.SENTINEL_PREFIX)) {
                return
            }

            var domain: String? = null
            var path: String? = null
            if (metaCell != null) {
                ensureMetadataLinkFields(metaCell.javaClass)
                domain = metadataDomainField?.get(metaCell) as? String
                path = metadataPathField?.get(metaCell) as? String
            }

            val isRedgifs = RedgifsParser.isRedgifsDomain(domain) || RedgifsParser.isRedgifsDomain(origUrl)
            if (!isRedgifs) return

            val slug = RedgifsParser.extractSlugFromPathOrUrl(path)
                ?: RedgifsParser.extractSlugFromPathOrUrl(origUrl)
            if (slug == null) {
                Log.w(TAG, "redgifs slug parse failed: domain=" + domain + " path=" + path + " url=" + origUrl)
                return
            }

            val origType = videoTypeField?.get(videoCell)
            val sentinelUrl = RedgifsParser.buildSentinelUrl(slug)
            val prefetchMode = RomadditPrefs.cachedRedgifsPrefetch
            when (prefetchMode) {
                RomadditPrefs.REDGIFS_PREFETCH_SMART -> {
                    RedgifsResolver.registerAndPrefetch(slug, origUrl, true, 8)
                }
                RomadditPrefs.REDGIFS_PREFETCH_META -> {
                    RedgifsResolver.registerAndPrefetch(slug, origUrl, true, 6)
                }
                else -> {
                    RedgifsResolver.registerAndPrefetch(slug, origUrl, false, 0)
                }
            }
            urlField.set(videoCell, sentinelUrl)
            videoIsGifField?.setBoolean(videoCell, false)
            videoMp4DetailsField?.set(videoCell, null)
            videoMediaSynthesisField?.set(videoCell, null)
            val mp4Enum = videoTypeMp4Enum
            if (mp4Enum != null) {
                videoTypeField?.set(videoCell, mp4Enum)
            }
            updateVideoPrefetchField(videoCell, sentinelUrl, mp4Enum, prefetchMode)
            Log.i(
                TAG,
                "redgifs audio armed: " + slug +
                    " type=" + origType +
                    " prefetch=" + prefetchMode
            )
        } catch (t: Throwable) {
            Log.w(TAG, "redgifs arm failed", t)
        }
    }

    private fun updateVideoPrefetchField(
        videoCell: Any,
        sentinelUrl: String,
        mp4Enum: Any?,
        prefetchMode: Int
    ) {
        val pfField = videoPrefetchField ?: return
        try {
            if (prefetchMode == RomadditPrefs.REDGIFS_PREFETCH_SMART) {
                val listObj = pfField.get(videoCell) as? Iterable<*>
                var rewritten = 0
                if (listObj != null) {
                    val it = listObj.iterator()
                    while (it.hasNext()) {
                        val item = it.next() ?: continue
                        if (!prefetchItemFieldsChecked) {
                            ensurePrefetchItemFields(item.javaClass)
                        }
                        val uField = prefetchItemUrlsField
                        val urlsObj = uField?.get(item)
                        if (urlsObj != null) {
                            if (!videoUrlsFieldsChecked) {
                                ensureVideoUrlsFields(urlsObj.javaClass)
                            }
                            val leg = videoUrlsLegacyField
                            if (leg != null) {
                                leg.set(urlsObj, sentinelUrl)
                                videoUrlsDashField?.set(urlsObj, null)
                                videoUrlsMp4sField?.set(urlsObj, null)
                                videoUrlsLocalField?.set(urlsObj, null)
                                if (mp4Enum != null) {
                                    prefetchItemTypeField?.set(item, mp4Enum)
                                }
                                rewritten++
                            }
                        }
                    }
                }
                if (rewritten > 0) {
                    redgifsPrefetchRewrittenCount.addAndGet(rewritten)
                    return
                }
            }
            val emptyObj = emptyPersistentList
            if (emptyObj != null) {
                pfField.set(videoCell, emptyObj)
                redgifsPrefetchClearedCount.incrementAndGet()
            }
        } catch (_: Throwable) {
            try {
                val emptyObj = emptyPersistentList
                if (emptyObj != null) {
                    pfField.set(videoCell, emptyObj)
                    redgifsPrefetchClearedCount.incrementAndGet()
                }
            } catch (_: Throwable) {
            }
        }
    }

    private fun ensurePrefetchItemFields(cls: Class<*>) {
        prefetchItemFieldsChecked = true
        try {
            val fields = cls.declaredFields
            var i = 0
            while (i < fields.size) {
                val f = fields[i]
                if (!Modifier.isStatic(f.modifiers)) {
                    val tName = f.type.name
                    if (tName == "com.reddit.domain.model.VideoUrls") {
                        f.isAccessible = true
                        prefetchItemUrlsField = f
                    } else if (tName == "com.reddit.feeds.model.VideoElement\$Type") {
                        f.isAccessible = true
                        prefetchItemTypeField = f
                    }
                }
                i++
            }
        } catch (_: Throwable) {
        }
    }

    private fun ensureVideoUrlsFields(cls: Class<*>) {
        videoUrlsFieldsChecked = true
        try {
            val leg = cls.getDeclaredField("legacyUrl")
            leg.isAccessible = true
            videoUrlsLegacyField = leg
            val dash = cls.getDeclaredField("dashUrl")
            dash.isAccessible = true
            videoUrlsDashField = dash
            val mp4s = cls.getDeclaredField("playbackMp4s")
            mp4s.isAccessible = true
            videoUrlsMp4sField = mp4s
            val loc = cls.getDeclaredField("localUri")
            loc.isAccessible = true
            videoUrlsLocalField = loc
        } catch (_: Throwable) {
        }
    }

    private fun ensureMetadataLinkFields(cls: Class<*>) {
        if (metadataLinkFieldsChecked.get()) return
        try {
            val dName = HostSymbols.METADATA_DOMAIN_FIELD
            val pName = HostSymbols.METADATA_PATH_FIELD
            if ((dName as java.lang.String).length > 0) {
                val df = cls.getDeclaredField(dName)
                df.isAccessible = true
                metadataDomainField = df
            }
            if ((pName as java.lang.String).length > 0) {
                val pf = cls.getDeclaredField(pName)
                pf.isAccessible = true
                metadataPathField = pf
            }
        } catch (_: Throwable) {
        }
        metadataLinkFieldsChecked.set(true)
    }

    private fun ensureVideoFields(cls: Class<*>) {
        if (videoFieldsChecked.get()) return
        try {
            val uf = cls.getDeclaredField(HostSymbols.VIDEO_URL_FIELD)
            uf.isAccessible = true
            videoUrlField = uf

            val gf = cls.getDeclaredField(HostSymbols.VIDEO_IS_GIF_FIELD)
            gf.isAccessible = true
            videoIsGifField = gf

            val mf = cls.getDeclaredField(HostSymbols.VIDEO_MP4_DETAILS_FIELD)
            mf.isAccessible = true
            videoMp4DetailsField = mf

            val sf = cls.getDeclaredField(HostSymbols.VIDEO_MEDIA_SYNTHESIS_FIELD)
            sf.isAccessible = true
            videoMediaSynthesisField = sf

            val tf = cls.getDeclaredField(HostSymbols.VIDEO_TYPE_FIELD)
            tf.isAccessible = true
            videoTypeField = tf
            val constants = tf.type.enumConstants
            if (constants != null) {
                var i = 0
                while (i < constants.size) {
                    val c = constants[i]
                    if (c is Enum<*> && c.name == "MP4") {
                        videoTypeMp4Enum = c
                        break
                    }
                    i++
                }
            }

            val pfName = HostSymbols.VIDEO_PREFETCH_FIELD
            if ((pfName as java.lang.String).length > 0) {
                try {
                    val pf = cls.getDeclaredField(pfName)
                    pf.isAccessible = true
                    videoPrefetchField = pf
                } catch (_: Throwable) {
                }
            }
            val emptyClsName = HostSymbols.EMPTY_PERSISTENT_LIST_CLASS
            val emptyFldName = HostSymbols.EMPTY_PERSISTENT_LIST_FIELD
            if ((emptyClsName as java.lang.String).length > 0 && (emptyFldName as java.lang.String).length > 0) {
                try {
                    val emptyCls = Class.forName(emptyClsName, false, cls.classLoader)
                    val ef = emptyCls.getDeclaredField(emptyFldName)
                    ef.isAccessible = true
                    emptyPersistentList = ef.get(null)
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
        videoFieldsChecked.set(true)
    }

    @JvmStatic
    fun rewriteVideoDataSpec(dataSpec: Any?): Any? {
        if (dataSpec != null && cronetHookLogged.compareAndSet(false, true)) {
            Log.i(TAG, "video datasource hook active")
        }
        if (dataSpec == null || !RomadditPrefs.cachedRedgifsAudio) return dataSpec
        if (!RedgifsResolver.hasArmedSlugs()) return dataSpec
        return try {
            val dsClass = dataSpec.javaClass
            ensureDataSpecReflection(dsClass)
            val uriField = dataSpecUriField ?: return dataSpec
            val uri = uriField.get(dataSpec) as? Uri ?: return dataSpec
            val uriStr = uri.toString()
            if (!(uriStr as java.lang.String).startsWith(RedgifsParser.SENTINEL_PREFIX)) {
                return dataSpec
            }
            val slug = RedgifsParser.extractSlugFromSentinel(uriStr) ?: return dataSpec
            val preferSd = shouldPreferSdForPlayback()
            val resolved = RedgifsResolver.resolveBlocking(slug, 8000L, preferSd)
            val targetUrl: String
            val addHeaders: Boolean
            if (resolved != null) {
                targetUrl = resolved
                addHeaders = true
                redgifsAudioResolvedCount.incrementAndGet()
                val isSdSelected = (resolved as java.lang.String).indexOf("-mobile") >= 0
                if (isSdSelected) {
                    redgifsSdResolvedCount.incrementAndGet()
                } else {
                    redgifsHdResolvedCount.incrementAndGet()
                }
                Log.i(TAG, "redgifs audio resolved: " + slug + (if (isSdSelected) " [SD]" else " [HD]"))
            } else {
                val fallbackMp4 = RedgifsResolver.resolvePlayableFallbackBlocking(slug, 4000L)
                if (fallbackMp4 != null) {
                    targetUrl = fallbackMp4
                    addHeaders = false
                    Log.w(TAG, "redgifs audio fallback mp4: " + slug)
                } else {
                    Log.w(TAG, "redgifs stream unavailable: " + slug)
                    throw IOException("Redgifs stream unavailable: " + slug)
                }
            }

            val buildUpon = dataSpecBuildUponMethod ?: return dataSpec
            val builder = buildUpon.invoke(dataSpec) ?: return dataSpec
            val bUri = builderUriField ?: return dataSpec
            val bBuild = builderBuildMethod ?: return dataSpec
            bUri.set(builder, Uri.parse(targetUrl))
            builderKeyField?.set(builder, null)

            if (addHeaders) {
                val bHeaders = builderHeadersField
                if (bHeaders != null) {
                    val existing = bHeaders.get(builder) as? Map<*, *>
                    val nextHeaders = HashMap<String, String>(if (existing != null) existing.size + 3 else 3)
                    if (existing != null) {
                        val it = existing.entries.iterator()
                        while (it.hasNext()) {
                            val entry = it.next()
                            val k = entry.key
                            val v = entry.value
                            if (k is String && v is String) {
                                val kLower = (k as java.lang.String).toLowerCase(Locale.ROOT) as java.lang.String
                                if (!kLower.equals("user-agent") &&
                                    !kLower.equals("referer") &&
                                    !kLower.equals("origin") &&
                                    !kLower.equals("authorization") &&
                                    !kLower.startsWith("x-reddit-")
                                ) {
                                    nextHeaders[k] = v
                                }
                            }
                        }
                    }
                    nextHeaders["User-Agent"] = RedgifsResolver.BROWSER_UA
                    nextHeaders["Referer"] = "https://www.redgifs.com/"
                    nextHeaders["Origin"] = "https://www.redgifs.com"
                    bHeaders.set(builder, nextHeaders)
                }
            }
            bBuild.invoke(builder) ?: dataSpec
        } catch (io: IOException) {
            throw io
        } catch (t: Throwable) {
            Log.w(TAG, "rewriteVideoDataSpec failed", t)
            dataSpec
        }
    }

    private fun ensureDataSpecReflection(dsClass: Class<*>) {
        if (dataSpecReflectionChecked.get()) return
        try {
            val fields = dsClass.declaredFields
            var i = 0
            while (i < fields.size) {
                val f = fields[i]
                if (!java.lang.reflect.Modifier.isStatic(f.modifiers) && f.type == Uri::class.java) {
                    f.isAccessible = true
                    dataSpecUriField = f
                    break
                }
                i++
            }
            val methods = dsClass.declaredMethods
            var mIdx = 0
            while (mIdx < methods.size) {
                val m = methods[mIdx]
                if (!java.lang.reflect.Modifier.isStatic(m.modifiers) &&
                    m.parameterTypes.isEmpty() &&
                    m.returnType != Void.TYPE &&
                    m.returnType != String::class.java &&
                    !m.returnType.isPrimitive &&
                    m.returnType != dsClass
                ) {
                    val retFields = m.returnType.declaredFields
                    var hasUri = false
                    var hasMap = false
                    var k = 0
                    while (k < retFields.size) {
                        val rf = retFields[k]
                        if (rf.type == Uri::class.java) hasUri = true
                        if (Map::class.java.isAssignableFrom(rf.type)) hasMap = true
                        k++
                    }
                    if (hasUri && hasMap) {
                        m.isAccessible = true
                        dataSpecBuildUponMethod = m
                        val bClass = m.returnType
                        var j = 0
                        while (j < retFields.size) {
                            val rf = retFields[j]
                            if (!java.lang.reflect.Modifier.isStatic(rf.modifiers)) {
                                if (rf.type == Uri::class.java && builderUriField == null) {
                                    rf.isAccessible = true
                                    builderUriField = rf
                                } else if (Map::class.java.isAssignableFrom(rf.type) && builderHeadersField == null) {
                                    rf.isAccessible = true
                                    builderHeadersField = rf
                                } else if (rf.type == String::class.java && builderKeyField == null) {
                                    rf.isAccessible = true
                                    builderKeyField = rf
                                }
                            }
                            j++
                        }
                        val bMethods = bClass.declaredMethods
                        var bm = 0
                        while (bm < bMethods.size) {
                            val candidate = bMethods[bm]
                            if (!java.lang.reflect.Modifier.isStatic(candidate.modifiers) &&
                                candidate.parameterTypes.isEmpty() &&
                                candidate.returnType == dsClass
                            ) {
                                candidate.isAccessible = true
                                builderBuildMethod = candidate
                                break
                            }
                            bm++
                        }
                        break
                    }
                }
                mIdx++
            }
        } catch (_: Throwable) {
        }
        dataSpecReflectionChecked.set(true)
    }

    private fun extractCells(item: Any): Iterable<Any?>? {
        val cls = item.javaClass
        val cached = cellMethodCache[cls]
        if (cached != null) {
            return cached.invoke(item) as? Iterable<*>
        }
        if (noCellMethodClasses.containsKey(cls)) return null

        val rawMethodName = HostSymbols.POST_CELLS_METHOD
        val methodName = if (rawMethodName.isEmpty()) "c" else rawMethodName
        val found = try {
            val m = cls.getMethod(methodName)
            val ret = m.returnType
            if (Iterable::class.java.isAssignableFrom(ret)) m else null
        } catch (_: Throwable) {
            null
        }

        if (found != null) {
            if (cellMethodCache.size < MAX_CELL_METHOD_CACHE) {
                cellMethodCache[cls] = found
            }
            return found.invoke(item) as? Iterable<*>
        } else {
            if (noCellMethodClasses.size < MAX_CELL_METHOD_CACHE) {
                noCellMethodClasses[cls] = true
            }
            return null
        }
    }

    private fun isRecommendedMetadataCell(cell: Any): Boolean {
        return try {
            val rawClass = HostSymbols.METADATA_CELL_CLASS
            if ((rawClass as java.lang.String).length == 0) return false
            if (cell.javaClass.name != rawClass) return false
            var field = metadataRecommendedField
            if (!metadataRecommendedFieldChecked.get()) {
                val rawField = HostSymbols.METADATA_IS_RECOMMENDED_FIELD
                val fieldName = if ((rawField as java.lang.String).length > 0) rawField else "y"
                try {
                    val f = cell.javaClass.getDeclaredField(fieldName)
                    f.isAccessible = true
                    metadataRecommendedField = f
                    field = f
                } catch (_: Throwable) {
                    metadataRecommendedField = null
                    field = null
                }
                metadataRecommendedFieldChecked.set(true)
            }
            field != null && field.getBoolean(cell)
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun shouldBlockCommentAdPlaceholder(): Boolean {
        return try {
            if (RomadditPrefs.cachedRemoveAds) {
                adsBlockedCount.incrementAndGet()
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun shouldBlockCommentAds(): Boolean {
        return try {
            if (RomadditPrefs.cachedRemoveAds) {
                adsBlockedCount.incrementAndGet()
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun shouldDisableWatermark(): Boolean {
        return try {
            if (RomadditPrefs.cachedRemoveWatermark) {
                watermarkStrippedCount.incrementAndGet()
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun sanitizeShareUrl(url: String?): String? {
        return try {
            if (url == null || !RomadditPrefs.cachedCleanShareLinks) return url
            val cleaned = ShareUrlSanitizer.sanitize(url)
            if (cleaned != url) {
                shareLinksCleanedCount.incrementAndGet()
            }
            cleaned
        } catch (_: Throwable) {
            url
        }
    }

    @JvmStatic
    fun shouldBypassShortUrl(): Boolean {
        return try {
            if (RomadditPrefs.cachedBypassShortLinks) {
                shareLinksCleanedCount.incrementAndGet()
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun shouldHideNonEmailAuth(): Boolean {
        return try {
            RomadditPrefs.cachedEmailOnlyAuth
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun shouldHideAuthButton(iconRes: Int, label: String?): Boolean {
        return try {
            if (!RomadditPrefs.cachedEmailOnlyAuth) return false
            if (iconRes != 0) {
                val cached = authIconHideCache[iconRes]
                if (cached != null) return cached
                val ctx = appContext
                if (ctx != null) {
                    val entryName = try {
                        ctx.resources.getResourceEntryName(iconRes)
                    } catch (_: Throwable) {
                        null
                    }
                    if (entryName != null) {
                        val hide = AuthButtonFilter.shouldHideDrawableName(entryName)
                        if (authIconHideCache.size < MAX_AUTH_ICON_CACHE) {
                            authIconHideCache[iconRes] = hide
                        }
                        return hide
                    }
                }
            }
            AuthButtonFilter.shouldHideLabel(label)
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun shouldBypassPlayIntegrity(): Boolean {
        return try {
            if (RomadditPrefs.cachedBypassPlayIntegrity) {
                playIntegrityBypassedCount.incrementAndGet()
                true
            } else {
                false
            }
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun resolveDownloadUrl(url: String?): String? {
        return try {
            if (url == null || !RomadditPrefs.cachedRedgifsAudio || !RedgifsResolver.hasArmedSlugs()) {
                return url
            }
            if (!(url as java.lang.String).startsWith(RedgifsParser.SENTINEL_PREFIX)) {
                return url
            }
            val slug = RedgifsParser.extractSlugFromSentinel(url) ?: return url
            val resolved = RedgifsResolver.resolveBlocking(slug, 8000L, shouldPreferSdForDownload())
            resolved ?: RedgifsResolver.resolvePlayableFallbackBlocking(slug, 4000L) ?: url
        } catch (_: Throwable) {
            url
        }
    }

    @JvmStatic
    fun onOkHttpBuilder(builder: Any?) {
        try {
            if (builder !is OkHttpClient.Builder) return
            val existing = builder.interceptors()
            var hasTelemetry = false
            var hasScriptAuth = false
            var hasRedgifsDl = false
            val sz = existing.size
            var i = 0
            while (i < sz) {
                val item = existing[i]
                if (item === TelemetryInterceptor.INSTANCE || item is TelemetryInterceptor) {
                    hasTelemetry = true
                } else if (item === ScriptAuthInterceptor.INSTANCE) {
                    hasScriptAuth = true
                } else if (item === RedgifsDownloadInterceptor.INSTANCE) {
                    hasRedgifsDl = true
                }
                i++
            }
            if (!hasTelemetry) {
                builder.addInterceptor(TelemetryInterceptor.INSTANCE)
            }
            if (!hasScriptAuth) {
                builder.addInterceptor(ScriptAuthInterceptor.INSTANCE)
            }
            if (!hasRedgifsDl) {
                builder.addInterceptor(RedgifsDownloadInterceptor.INSTANCE)
            }
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun allowExternalAuth(origAllowed: Boolean): Boolean {
        return try {
            origAllowed || (RomadditPrefs.cachedBypassPlayIntegrity && BrowserLogin.hasPendingSession())
        } catch (_: Throwable) {
            origAllowed
        }
    }

    @JvmStatic
    internal fun markBrowserLoginDelivered() {
        pendingRelaunchAfterBrowserLogin.set(true)
    }

    private fun hasAuthenticatedRedditAccount(activity: Activity): Boolean {
        return try {
            val am = AccountManager.get(activity)
            val accountType = if (activity.packageName == "com.romaddit.clone") {
                "com.romaddit.clone.account"
            } else {
                "com.reddit.account"
            }
            val accounts = am.getAccountsByType(accountType)
            val placeholder = "Reddit for Android" as java.lang.String
            var i = 0
            while (i < accounts.size) {
                val rawName = accounts[i].name
                val jName = rawName as java.lang.String
                if (jName.length > 0 && !placeholder.equals(jName)) {
                    return true
                }
                i++
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    internal fun recordTelemetryBlocked() {
        telemetryBlockedCount.incrementAndGet()
    }

    @JvmStatic
    internal fun recordScriptLogin() {
        scriptLoginCount.incrementAndGet()
    }

    private fun injectBrowserLoginButton(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val name = activity.javaClass.name
        val isLogin = name == AUTH_ACTIVITY_CLASS
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        val existing = content.findViewWithTag<View>(BROWSER_LOGIN_FAB_TAG)
        if (!isLogin || !RomadditPrefs.cachedBypassPlayIntegrity) {
            if (existing != null) content.removeView(existing)
            return
        }
        if (existing != null) return
        val density = activity.resources.displayMetrics.density
        val padH = (16f * density).toInt()
        val padV = (10f * density).toInt()
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.RECTANGLE
        bg.cornerRadius = 20f * density
        bg.setColor(Color.rgb(255, 69, 0))
        val pill = TextView(activity)
        pill.tag = BROWSER_LOGIN_FAB_TAG
        pill.text = "Log in via browser"
        pill.setTextColor(Color.WHITE)
        pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        pill.setTypeface(pill.typeface, Typeface.BOLD)
        pill.setPadding(padH, padV, padH, padV)
        pill.elevation = 8f * density
        pill.background = bg
        pill.setOnClickListener {
            try {
                BrowserLogin.start(activity)
            } catch (t: Throwable) {
                Log.w(TAG, "browser login failed", t)
            }
        }
        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP or Gravity.END
        )
        lp.setMarginEnd((16f * density).toInt())
        lp.topMargin = (110f * density).toInt()
        content.addView(pill, lp)
    }

    @JvmStatic
    fun onLoginRequestCredentials(identifier: String?, password: String?) {
        try {
            Log.i(TAG, "login request hook fired")
            val session = BrowserLogin.consumeSession() ?: return
            if ((session.accessToken as java.lang.String).length == 0) return
            ScriptAuthInterceptor.setPendingToken(
                ScriptAuthInterceptor.Token(
                    session.accessToken,
                    session.sessionCookie,
                    session.expiresIn,
                    session.userId,
                    session.issuedAtSeconds
                )
            )
            recordScriptLogin()
            Log.i(TAG, "browser login token attached")
        } catch (t: Throwable) {
            Log.w(TAG, "browser login token attach failed", t)
        }
    }

    @JvmStatic
    fun shouldHideDrawerSection(headerUiModel: Any?): Boolean {
        return try {
            if (headerUiModel == null) return false
            var field = drawerHeaderItemField
            if (!drawerHeaderItemFieldChecked.get()) {
                val fields = headerUiModel.javaClass.declaredFields
                var i = 0
                while (i < fields.size) {
                    val f = fields[i]
                    if (!Modifier.isStatic(f.modifiers) &&
                        f.type.name == "com.reddit.screens.drawer.community.HeaderItem"
                    ) {
                        f.isAccessible = true
                        drawerHeaderItemField = f
                        field = f
                        break
                    }
                    i++
                }
                drawerHeaderItemFieldChecked.set(true)
            }
            val value = field?.get(headerUiModel)
            if (value is Enum<*>) {
                val hide = when (value.name) {
                    "GAMES_ON_REDDIT" -> RomadditPrefs.cachedHideDrawerGames
                    "REDDIT_PRO" -> RomadditPrefs.cachedHideDrawerPro
                    "RESOURCES" -> RomadditPrefs.cachedHideDrawerResources
                    "RECENTLY_VISITED" -> RomadditPrefs.cachedHideDrawerRecent
                    "ABOUT" -> RomadditPrefs.cachedHideDrawerAbout
                    else -> false
                }
                if (hide) {
                    drawerPromosHiddenCount.incrementAndGet()
                    return true
                }
            }
            false
        } catch (_: Throwable) {
            false
        }
    }

    @JvmStatic
    fun statsSummary(): String =
        "Session: ads=${adsBlockedCount.get()}, rec=${recommendedHiddenCount.get()}, " +
            "clutter=${clutterHiddenCount.get()}, drawer=${drawerPromosHiddenCount.get()}, " +
            "telemetry=${telemetryBlockedCount.get()}, watermarks=${watermarkStrippedCount.get()}, " +
            "links=${shareLinksCleanedCount.get()}, browserLogin=${scriptLoginCount.get()}, " +
            "redgifs=${redgifsAudioResolvedCount.get()} (HD=${redgifsHdResolvedCount.get()}, SD=${redgifsSdResolvedCount.get()}), " +
            "prefetch=${redgifsPrefetchRewrittenCount.get()}rw/${redgifsPrefetchClearedCount.get()}clr, " +
            "fpsThrottle=${videoRefreshThrottleBlockedCount.get()}"

    @JvmStatic
    fun diagnosticsSummary(isRu: Boolean): String {
        val metered = isMeteredNetwork()
        val netLabel = if (isRu) {
            if (metered) "Мобильная" else "Wi-Fi"
        } else {
            if (metered) "Cellular" else "Wi-Fi"
        }
        val cacheSize = RedgifsResolver.cachedEntryCount()
        return if (isRu) {
            "Сеть: " + netLabel +
                " | Кэш Redgifs: " + cacheSize + "\n" +
                "Реклама: " + adsBlockedCount.get() +
                ", рек.: " + recommendedHiddenCount.get() +
                ", мусор: " + clutterHiddenCount.get() +
                ", панель: " + drawerPromosHiddenCount.get() + "\n" +
                "Телеметрия: " + telemetryBlockedCount.get() +
                ", водяные знаки: " + watermarkStrippedCount.get() +
                ", ссылки: " + shareLinksCleanedCount.get() + "\n" +
                "Redgifs: " + redgifsAudioResolvedCount.get() +
                " (HD=" + redgifsHdResolvedCount.get() +
                ", SD=" + redgifsSdResolvedCount.get() + ")" +
                ", префетч: " + redgifsPrefetchRewrittenCount.get() + "/" + redgifsPrefetchClearedCount.get() +
                ", Гц: " + videoRefreshThrottleBlockedCount.get()
        } else {
            "Network: " + netLabel +
                " | Redgifs cache: " + cacheSize + "\n" +
                "Ads: " + adsBlockedCount.get() +
                ", rec: " + recommendedHiddenCount.get() +
                ", clutter: " + clutterHiddenCount.get() +
                ", drawer: " + drawerPromosHiddenCount.get() + "\n" +
                "Telemetry: " + telemetryBlockedCount.get() +
                ", watermarks: " + watermarkStrippedCount.get() +
                ", links: " + shareLinksCleanedCount.get() + "\n" +
                "Redgifs: " + redgifsAudioResolvedCount.get() +
                " (HD=" + redgifsHdResolvedCount.get() +
                ", SD=" + redgifsSdResolvedCount.get() + ")" +
                ", prefetch: " + redgifsPrefetchRewrittenCount.get() + "/" + redgifsPrefetchClearedCount.get() +
                ", fpsThrottle: " + videoRefreshThrottleBlockedCount.get()
        }
    }
}

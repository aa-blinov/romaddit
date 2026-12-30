package dev.romaddit.mod

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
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
import java.lang.ref.WeakReference
import java.lang.reflect.Method
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Native embedded runtime invoked directly by bytecode hooks patched into
 * com.reddit.frontpage by :patcher. Contains zero Xposed or DexKit references.
 */
object RomadditRuntime {
    private const val TAG = "Romaddit"
    const val ACTION_OPEN_SETTINGS = "dev.romaddit.mod.OPEN_SETTINGS"
    private const val USER_SETTINGS_SCREEN_CLASS = "com.reddit.screen.settings.usersettings.UserSettingsScreen"
    private const val SETTINGS_FAB_TAG = "romaddit_settings_fab"
    private const val MAX_CELL_METHOD_CACHE = 512
    private const val MAX_AUTH_ICON_CACHE = 128

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var currentActivity: WeakReference<Activity>? = null

    private val AUTH_EXECUTOR = Executors.newSingleThreadExecutor()
    private val initialized = AtomicBoolean(false)
    private val lifecycleRegistered = AtomicBoolean(false)
    private val receiverRegistered = AtomicBoolean(false)

    private val adsBlockedCount = AtomicInteger(0)
    private val recommendedHiddenCount = AtomicInteger(0)
    private val clutterHiddenCount = AtomicInteger(0)
    private val telemetryBlockedCount = AtomicInteger(0)
    private val watermarkStrippedCount = AtomicInteger(0)
    private val shareLinksCleanedCount = AtomicInteger(0)
    private val playIntegrityBypassedCount = AtomicInteger(0)
    private val scriptLoginCount = AtomicInteger(0)

    private val cellMethodCache = ConcurrentHashMap<Class<*>, Method>(64)
    private val noCellMethodClasses = ConcurrentHashMap<Class<*>, Boolean>(64)
    private val authIconHideCache = ConcurrentHashMap<Int, Boolean>(16)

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
                    }

                    override fun onActivityPaused(activity: Activity) {}
                    override fun onActivityStopped(activity: Activity) {}
                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                    override fun onActivityDestroyed(activity: Activity) {
                        if (currentActivity?.get() === activity) {
                            currentActivity = null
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
    fun onScreenAttach(screen: Any?, view: View?) {
        try {
            if (screen == null || screen.javaClass.name != USER_SETTINGS_SCREEN_CLASS) return
            val activity = currentActivity?.get() ?: (view?.context as? Activity) ?: return
            activity.runOnUiThread {
                try {
                    injectSettingsFab(activity)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to inject settings button", t)
                }
            }
        } catch (_: Throwable) {
        }
    }

    @JvmStatic
    fun onScreenDetach(screen: Any?, view: View?) {
        try {
            if (screen == null || screen.javaClass.name != USER_SETTINGS_SCREEN_CLASS) return
            val activity = currentActivity?.get() ?: (view?.context as? Activity) ?: return
            activity.runOnUiThread {
                try {
                    val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return@runOnUiThread
                    val existing = content.findViewWithTag<View>(SETTINGS_FAB_TAG)
                    if (existing != null) {
                        content.removeView(existing)
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
    }

    private fun injectSettingsFab(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val content = activity.findViewById<ViewGroup>(android.R.id.content) ?: return
        if (content.findViewWithTag<View>(SETTINGS_FAB_TAG) != null) return

        val density = activity.resources.displayMetrics.density
        val padH = (18f * density).toInt()
        val padV = (11f * density).toInt()
        val marginEnd = (20f * density).toInt()
        val marginBottom = (36f * density).toInt()

        val pill = TextView(activity).apply {
            tag = SETTINGS_FAB_TAG
            text = "Romaddit"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(padH, padV, padH, padV)
            elevation = 8f * density
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = 24f * density
                setColor(Color.rgb(255, 69, 0))
            }
            setOnClickListener {
                try {
                    SettingsDialog.show(activity)
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to open settings dialog", t)
                }
            }
        }

        val lp = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.END
        ).apply {
            setMarginEnd(marginEnd)
            bottomMargin = marginBottom
        }
        content.addView(pill, lp)
    }

    @JvmStatic
    fun filterFeedElements(list: List<*>?): List<*>? {
        try {
            if (list == null || list.isEmpty()) return list
            val removeAds = RomadditPrefs.cachedRemoveAds
            val hideRecommended = RomadditPrefs.cachedHideRecommended
            val hideClutter = RomadditPrefs.cachedHideClutter
            if (!removeAds && !hideRecommended && !hideClutter) return list

            val result = FeedFilterRules.filterElements(
                elements = list,
                removeAds = removeAds,
                hideRecommended = hideRecommended,
                hideClutter = hideClutter,
                cellsExtractor = { item -> extractCells(item) }
            )
            if (result.totalRemoved > 0) {
                if (result.adsRemoved > 0) adsBlockedCount.addAndGet(result.adsRemoved)
                if (result.recommendedRemoved > 0) recommendedHiddenCount.addAndGet(result.recommendedRemoved)
                if (result.clutterRemoved > 0) clutterHiddenCount.addAndGet(result.clutterRemoved)
                return result.elements
            }
            return list
        } catch (_: Throwable) {
            return list
        }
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
            if (RomadditPrefs.cachedCleanShareLinks) {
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
    fun onOkHttpBuilder(builder: Any?) {
        try {
            if (builder !is OkHttpClient.Builder) return
            val existing = builder.interceptors()
            val sz = existing.size
            var i = 0
            while (i < sz) {
                if (existing[i] === TelemetryInterceptor.INSTANCE || existing[i] is TelemetryInterceptor) return
                i++
            }
            builder.addInterceptor(TelemetryInterceptor.INSTANCE)
            val after = builder.interceptors()
            val sz2 = after.size
            var j = 0
            while (j < sz2) {
                if (after[j] === ScriptAuthInterceptor.INSTANCE) return
                j++
            }
            builder.addInterceptor(ScriptAuthInterceptor.INSTANCE)
        } catch (_: Throwable) {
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

    @JvmStatic
    fun onLoginRequestCredentials(identifier: String?, password: String?) {
        try {
            if (!ScriptAuthRelay.isConfigured()) return
            val latch = CountDownLatch(1)
            val holder = arrayOfNulls<ScriptAuthRelay.Token>(1)
            AUTH_EXECUTOR.execute {
                try {
                    holder[0] = ScriptAuthClient.exchange(identifier, password)
                } catch (_: Throwable) {
                } finally {
                    latch.countDown()
                }
            }
            latch.await(10, TimeUnit.SECONDS)
            val token = holder[0]
            if (token != null) {
                ScriptAuthInterceptor.setPendingToken(token)
                recordScriptLogin()
                Log.i(TAG, "script OAuth token ready")
            } else {
                Log.w(TAG, "script OAuth exchange failed")
            }
        } catch (t: Throwable) {
            Log.w(TAG, "script OAuth exchange error", t)
        }
    }

    @JvmStatic
    fun statsSummary(): String =
        "Session: ads=${adsBlockedCount.get()}, rec=${recommendedHiddenCount.get()}, " +
            "clutter=${clutterHiddenCount.get()}, telemetry=${telemetryBlockedCount.get()}, " +
            "watermarks=${watermarkStrippedCount.get()}, links=${shareLinksCleanedCount.get()}, " +
            "attestation=${playIntegrityBypassedCount.get()}, scriptLogin=${scriptLoginCount.get()}"
}

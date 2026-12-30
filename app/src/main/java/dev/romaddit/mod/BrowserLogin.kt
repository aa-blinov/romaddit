package dev.romaddit.mod

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.TextView
import java.io.BufferedReader
import java.io.InputStreamReader
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Browser-style Reddit login: opens reddit.com's own login page inside a WebView
 * overlay on the current activity, captures either the authenticated session cookies
 * (reddit_session + token_v2) or the bearer token used for gql.reddit.com, resolves
 * /api/v1/me on a background thread when targeting reddit.com, and hands off to the
 * host's ExternalAuthActivity so RedditSessionManager persists a normal session.
 */
object BrowserLogin {
    private const val TAG = "Romaddit"
    private const val OVERLAY_TAG = "romaddit_browser_login"
    private const val DEFAULT_EXPIRES_IN = 3600
    private const val MIN_EXPIRES_IN = 300
    private const val FALLBACK_USERNAME = "romaddit_browser"
    private const val EXTERNAL_AUTH_CLASS = "com.reddit.session.ui.external.ExternalAuthActivity"
    private const val TOKEN_HOOK_JS = """(function(){
if(window.__romadditHook) return; window.__romadditHook=true;
function send(v){ if(v && v.length>20) { try{ window.RomadditBridge.onBrowserToken(v); }catch(e){} } }
var f=window.fetch;
if(f){ window.fetch=function(){
 try{
  var a=arguments, r=a[1]||{}, h=r.headers, q=a[0];
  var v=(h&&h.get)?h.get('Authorization'):(h&&h['Authorization']);
  if(!v&&q&&q.headers&&q.headers.get) v=q.headers.get('Authorization');
  if(v&&/^bearer /i.test(v)) send(v.replace(/^bearer /i,''));
 }catch(e){}
 return f.apply(this,arguments);
};}
var s=XMLHttpRequest.prototype.setRequestHeader;
XMLHttpRequest.prototype.setRequestHeader=function(k,v){
 try{ if(k&&k.toLowerCase()==='authorization'&&v&&/^bearer /i.test(v)) send(v.replace(/^bearer /i,'')); }catch(e){}
 return s.apply(this,arguments);
};
})();"""

    class CapturedSession(
        @JvmField val accessToken: String,
        @JvmField val sessionCookie: String,
        @JvmField val expiresIn: Int,
        @JvmField val userId: String,
        @JvmField val username: String,
        @JvmField val issuedAtSeconds: Long
    )

    private val capturedSession = AtomicReference<CapturedSession?>(null)
    private val isOpen = AtomicBoolean(false)
    private val tokenAccepted = AtomicBoolean(false)

    @Volatile
    private var pendingActivity: WeakReference<Activity>? = null

    @Volatile
    private var pendingView: WeakReference<WebView>? = null

    @Volatile
    private var pendingClose: Runnable? = null

    @JvmStatic
    fun hasPendingSession(): Boolean = capturedSession.get() != null

    @JvmStatic
    fun consumeSession(): CapturedSession? = capturedSession.getAndSet(null)

    @JavascriptInterface
    fun onBrowserToken(token: String?) {
        try {
            if (token == null) return
            val jTok = (token as java.lang.String).trim() as java.lang.String
            if (jTok.length <= 20) return
            val tokStr = jTok as String
            if (BrowserAuthParser.isThreePartJwt(tokStr)) {
                val info = BrowserAuthParser.parseJwtInfo(tokStr) ?: return
                if (!info.isAuthenticatedUser) return
            }
            val cookieHeader = readRedditCookies()
            val sessionCookie = BrowserAuthParser.extractCookie(cookieHeader, "reddit_session") ?: ""
            acceptCredentials(tokStr, sessionCookie)
        } catch (t: Throwable) {
            Log.w(TAG, "browser token callback failed", t)
        }
    }

    @JvmStatic
    fun start(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        if (!isOpen.compareAndSet(false, true)) return
        tokenAccepted.set(false)
        capturedSession.set(null)
        try {
            val content = activity.findViewById<ViewGroup>(android.R.id.content)
            if (content == null) {
                isOpen.set(false)
                return
            }
            if (content.findViewWithTag<View>(OVERLAY_TAG) != null) {
                isOpen.set(false)
                return
            }

            val cookieManager = CookieManager.getInstance()
            cookieManager.setAcceptCookie(true)
            cookieManager.removeAllCookies(null)
            cookieManager.flush()

            val web = WebView(activity)
            web.tag = OVERLAY_TAG
            web.setBackgroundColor(Color.WHITE)
            val settings = web.settings
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            val ua = settings.userAgentString
            if (ua != null) {
                val cleanedUa = (ua as java.lang.String).replace("; wv", "")
                settings.userAgentString = cleanedUa
            }
            cookieManager.setAcceptThirdPartyCookies(web, true)
            web.addJavascriptInterface(this, "RomadditBridge")
            web.webChromeClient = WebChromeClient()

            pendingActivity = WeakReference(activity)
            pendingView = WeakReference(web)
            pendingClose = Runnable { finish(activity, web, content) }

            web.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    try {
                        view?.evaluateJavascript(TOKEN_HOOK_JS, null)
                    } catch (_: Throwable) {
                    }
                    checkCookies(url)
                }

                override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                    checkCookies(url)
                }

                override fun onLoadResource(view: WebView?, url: String?) {
                    checkCookies(view?.url)
                }
            }

            val density = activity.resources.displayMetrics.density
            val statusBarId = activity.resources.getIdentifier("status_bar_height", "dimen", "android")
            val topInset = if (statusBarId > 0) {
                activity.resources.getDimensionPixelSize(statusBarId)
            } else {
                (36f * density).toInt()
            }

            val close = TextView(activity)
            close.text = "Close browser login"
            close.setTextColor(Color.WHITE)
            close.setBackgroundColor(Color.rgb(255, 69, 0))
            close.setPadding((14f * density).toInt(), (10f * density).toInt(), (14f * density).toInt(), (10f * density).toInt())
            close.setOnClickListener { finish(activity, web, content) }

            val wrapper = FrameLayout(activity)
            wrapper.tag = OVERLAY_TAG
            wrapper.setBackgroundColor(Color.WHITE)
            wrapper.setPadding(0, topInset, 0, 0)
            val closeLp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.END or Gravity.TOP
            )
            wrapper.addView(close, closeLp)
            val webLp = FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            webLp.topMargin = (48f * density).toInt()
            wrapper.addView(web, webLp)
            content.addView(
                wrapper,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            )
            web.loadUrl(RomadditPrefs.browserLoginUrl)
        } catch (t: Throwable) {
            clearPendingRefs()
            isOpen.set(false)
            Log.w(TAG, "browser login start failed", t)
        }
    }

    private fun checkCookies(currentUrl: String?) {
        try {
            if (tokenAccepted.get()) return
            val cookieHeader = readRedditCookies()
            val loginUrl = RomadditPrefs.browserLoginUrl
            val mockHeader = if (BrowserAuthParser.isLocalMockUrl(loginUrl)) {
                try {
                    CookieManager.getInstance().getCookie(loginUrl)
                } catch (_: Throwable) {
                    null
                }
            } else {
                null
            }
            val redditSession = BrowserAuthParser.extractCookie(cookieHeader, "reddit_session")
                ?: BrowserAuthParser.extractCookie(mockHeader, "reddit_session")
            val tokenV2 = BrowserAuthParser.extractCookie(cookieHeader, "token_v2")
                ?: BrowserAuthParser.extractCookie(mockHeader, "token_v2")
            if (redditSession == null || tokenV2 == null) return
            val info = BrowserAuthParser.parseJwtInfo(tokenV2)
            val isAuth = (info != null && info.isAuthenticatedUser) || !BrowserAuthParser.isAuthPageUrl(currentUrl)
            if (!isAuth) return
            acceptCredentials(tokenV2, redditSession)
        } catch (_: Throwable) {
        }
    }

    private fun readRedditCookies(): String? {
        return try {
            val cm = CookieManager.getInstance()
            val www = cm.getCookie("https://www.reddit.com")
            if (www != null && (www as java.lang.String).length > 0) {
                www
            } else {
                cm.getCookie("https://reddit.com")
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun acceptCredentials(accessToken: String, sessionCookie: String) {
        if (!tokenAccepted.compareAndSet(false, true)) return
        Log.i(TAG, "browser login token captured")
        val worker = Thread {
            val session = buildSession(accessToken, sessionCookie)
            capturedSession.set(session)
            val view = pendingView?.get()
            val closeAction = pendingClose
            if (view != null && closeAction != null) {
                view.post(closeAction)
            } else {
                val act = pendingActivity?.get()
                clearPendingRefs()
                isOpen.set(false)
                if (act != null && !act.isFinishing && !act.isDestroyed) {
                    act.runOnUiThread { launchExternalAuth(act, session) }
                }
            }
        }
        worker.isDaemon = true
        worker.name = "romaddit-browser-auth"
        worker.start()
    }

    private fun buildSession(accessToken: String, sessionCookie: String): CapturedSession {
        val nowSeconds = System.currentTimeMillis() / 1000L
        var userId = ""
        var expiresIn = DEFAULT_EXPIRES_IN
        val info = BrowserAuthParser.parseJwtInfo(accessToken)
        if (info != null) {
            if (info.isAuthenticatedUser) {
                userId = info.sub
            }
            if (info.exp > nowSeconds) {
                val remaining = info.exp - nowSeconds
                expiresIn = if (remaining < MIN_EXPIRES_IN.toLong()) {
                    MIN_EXPIRES_IN
                } else if (remaining > 86400L) {
                    86400
                } else {
                    remaining.toInt()
                }
            }
        }
        var username = if ((userId as java.lang.String).length > 0) userId else FALLBACK_USERNAME
        if (!BrowserAuthParser.isLocalMockUrl(RomadditPrefs.browserLoginUrl)) {
            val meJson = fetchMe(accessToken)
            if (meJson != null) {
                val name = BrowserAuthParser.extractJsonString(meJson, "name")
                if (name != null && (name as java.lang.String).length > 0) {
                    username = name
                }
                val id = BrowserAuthParser.extractJsonString(meJson, "id")
                if (id != null && (id as java.lang.String).length > 0) {
                    userId = if ((id as java.lang.String).startsWith("t2_")) id else "t2_" + id
                }
            }
        }
        return CapturedSession(accessToken, sessionCookie, expiresIn, userId, username, nowSeconds)
    }

    private fun fetchMe(accessToken: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL("https://oauth.reddit.com/api/v1/me")
            conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 3000
            conn.readTimeout = 3000
            conn.setRequestProperty("Authorization", "Bearer " + accessToken)
            conn.setRequestProperty("User-Agent", "android:com.reddit.frontpage:v2026.49.0")
            val code = conn.responseCode
            if (code !in 200..299) {
                null
            } else {
                val reader = BufferedReader(InputStreamReader(conn.inputStream, StandardCharsets.UTF_8))
                val sb = StringBuilder()
                val buf = CharArray(1024)
                while (true) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                }
                reader.close()
                sb.toString()
            }
        } catch (_: Throwable) {
            null
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun finish(activity: Activity, web: WebView, content: ViewGroup) {
        try {
            val existing = content.findViewWithTag<View>(OVERLAY_TAG)
            if (existing != null) content.removeView(existing)
            web.stopLoading()
            web.removeJavascriptInterface("RomadditBridge")
            web.destroy()
        } catch (_: Throwable) {
        }
        clearPendingRefs()
        isOpen.set(false)
        val session = capturedSession.get()
        Log.i(TAG, "browser login closing, token=" + (session != null))
        if (session != null) {
            launchExternalAuth(activity, session)
        }
    }

    private fun clearPendingRefs() {
        pendingActivity = null
        pendingView = null
        pendingClose = null
    }

    private fun launchExternalAuth(activity: Activity, session: CapturedSession) {
        try {
            val cls = Class.forName(EXTERNAL_AUTH_CLASS)
            val intent = Intent(activity, cls)
            intent.putExtra("com.reddit.extra.command", "login")
            intent.putExtra("com.reddit.extra.username", session.username)
            intent.putExtra("com.reddit.extra.password", "browserlogin")
            intent.putExtra("com.reddit.extra.reset_account_manager", true)
            activity.startActivity(intent)
            Log.i(TAG, "launched ExternalAuthActivity for browser login")
        } catch (t: Throwable) {
            Log.w(TAG, "ExternalAuthActivity launch failed", t)
        }
    }
}

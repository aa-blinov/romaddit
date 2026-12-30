package dev.romaddit.mod

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.InterruptedIOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.locks.ReentrantLock

/**
 * Resolves Redgifs slugs to direct HD/SD MP4 URLs with audio via Redgifs v2 API.
 * Caches both HD and SD URLs per slug so playback and downloads switch seamlessly with
 * zero extra API calls, uses OkHttp HTTP/2 pooling with HttpURLConnection fallback,
 * supports configurable prefetching, and propagates InterruptedIOException cleanly.
 */
object RedgifsResolver {
    private const val TAG = "Romaddit"
    private const val TEMP_AUTH_URL = "https://api.redgifs.com/v2/auth/temporary"
    private const val GIF_API_PREFIX = "https://api.redgifs.com/v2/gifs/"
    internal const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val POSITIVE_TTL_MS = 6L * 60L * 60L * 1000L
    private const val PREFETCH_NEGATIVE_TTL_MS = 3L * 1000L
    private const val TOKEN_TTL_MS = 12L * 60L * 60L * 1000L
    private const val MAX_CACHE_ENTRIES = 256
    private const val CONNECT_TIMEOUT_SEC = 6L
    private const val READ_TIMEOUT_SEC = 8L
    private const val CALL_TIMEOUT_SEC = 10L
    private const val RETRY_DELAY_MS = 250L

    private class CacheEntry(
        @JvmField val hdUrl: String?,
        @JvmField val sdUrl: String?,
        @JvmField val hasAudio: Boolean,
        @JvmField val expiresAtMs: Long
    ) {
        fun hasAnyUrl(): Boolean = hdUrl != null || sdUrl != null

        fun pickUrl(preferSd: Boolean): String? =
            if (preferSd) (sdUrl ?: hdUrl) else (hdUrl ?: sdUrl)
    }

    private val fallbackUrls = ConcurrentHashMap<String, String>(64)
    private val dashFallbackCache = ConcurrentHashMap<String, String>(64)
    private val cache = ConcurrentHashMap<String, CacheEntry>(64)
    private val prefetchInFlight = ConcurrentHashMap<String, Future<CacheEntry>>(16)
    private val onDemandInFlight = ConcurrentHashMap<String, Future<CacheEntry>>(32)
    private val tokenLock = ReentrantLock()
    private val clientLock = ReentrantLock()
    private val tokenWarmStarted = AtomicBoolean(false)
    private val prefetchPending = AtomicInteger(0)

    @Volatile
    private var armedAny: Boolean = false

    @Volatile
    private var tempToken: String? = null

    @Volatile
    private var tempTokenFetchedAtMs: Long = 0L

    @Volatile
    private var okHttpClient: OkHttpClient? = null

    private val prefetchExecutor: ExecutorService = Executors.newFixedThreadPool(3, object : ThreadFactory {
        override fun newThread(r: Runnable): Thread {
            val t = Thread(r, "romaddit-redgifs-prefetch")
            t.isDaemon = true
            return t
        }
    })

    private val onDemandExecutor: ExecutorService = Executors.newFixedThreadPool(6, object : ThreadFactory {
        override fun newThread(r: Runnable): Thread {
            val t = Thread(r, "romaddit-redgifs-ondemand")
            t.isDaemon = true
            return t
        }
    })

    @JvmStatic
    fun hasArmedSlugs(): Boolean = armedAny

    @JvmStatic
    fun cachedEntryCount(): Int = cache.size

    @JvmStatic
    fun clearCaches() {
        cache.clear()
        dashFallbackCache.clear()
        tokenLock.lock()
        try {
            tempToken = null
            tempTokenFetchedAtMs = 0L
        } finally {
            tokenLock.unlock()
        }
    }

    @JvmStatic
    fun registerAndPrefetch(
        slug: String,
        fallbackOrigUrl: String?,
        prefetchMetadata: Boolean,
        maxPrefetchPending: Int
    ) {
        armedAny = true
        if (fallbackOrigUrl != null && (fallbackOrigUrl as java.lang.String).length > 0) {
            if (fallbackUrls.size > MAX_CACHE_ENTRIES) {
                fallbackUrls.clear()
            }
            fallbackUrls[slug] = fallbackOrigUrl
        }
        if (!prefetchMetadata || maxPrefetchPending <= 0) return
        warmTokenAsync()
        val cached = getFreshEntry(slug, allowNegative = true)
        if (cached != null) return
        if (prefetchInFlight.containsKey(slug) || onDemandInFlight.containsKey(slug)) return
        if (prefetchPending.get() >= maxPrefetchPending) return
        submitPrefetch(slug, maxPrefetchPending)
    }

    @JvmStatic
    fun getFallbackUrl(slug: String): String? = fallbackUrls[slug]

    @JvmStatic
    @Throws(InterruptedIOException::class)
    fun resolveBlocking(slug: String, timeoutMs: Long, preferSd: Boolean): String? {
        val cached = getFreshEntry(slug, allowNegative = false)
        if (cached != null) return cached.pickUrl(preferSd)
        return try {
            val future = ensureOnDemand(slug)
            val entry = future.get(timeoutMs, TimeUnit.MILLISECONDS)
            entry?.pickUrl(preferSd)
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Redgifs resolve interrupted for " + slug)
        } catch (ee: ExecutionException) {
            val cause = ee.cause
            if (cause is InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Redgifs resolve interrupted for " + slug)
            }
            logWarn("redgifs resolveBlocking failed for " + slug + ": " + (cause ?: ee).javaClass.simpleName)
            null
        } catch (t: Throwable) {
            logWarn("redgifs resolveBlocking failed for " + slug + ": " + t.javaClass.simpleName)
            null
        }
    }

    @JvmStatic
    @Throws(InterruptedIOException::class)
    fun resolvePlayableFallbackBlocking(slug: String, timeoutMs: Long): String? {
        val origUrl = fallbackUrls[slug] ?: return null
        if (!RedgifsParser.isDashManifestUrl(origUrl)) {
            return origUrl
        }
        val cached = dashFallbackCache[origUrl]
        if (cached != null) return cached
        val future = onDemandExecutor.submit(object : Callable<String?> {
            override fun call(): String? {
                val again = dashFallbackCache[origUrl]
                if (again != null) return again
                val resp = httpGet(origUrl, null, false)
                if (resp.code !in 200..299 || resp.body == null) {
                    logWarn("redgifs DASH fallback HTTP " + resp.code + " for " + slug)
                    return null
                }
                val mp4 = RedgifsParser.extractMp4FromDashManifest(resp.body, origUrl)
                if (mp4 != null) {
                    if (dashFallbackCache.size > MAX_CACHE_ENTRIES) {
                        dashFallbackCache.clear()
                    }
                    dashFallbackCache[origUrl] = mp4
                } else {
                    logWarn("redgifs DASH fallback had no MP4 for " + slug)
                }
                return mp4
            }
        })
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (ie: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Redgifs fallback interrupted for " + slug)
        } catch (ee: ExecutionException) {
            val cause = ee.cause
            if (cause is InterruptedException) {
                Thread.currentThread().interrupt()
                throw InterruptedIOException("Redgifs fallback interrupted for " + slug)
            }
            logWarn("redgifs fallback failed for " + slug + ": " + (cause ?: ee).javaClass.simpleName)
            null
        } catch (t: Throwable) {
            logWarn("redgifs fallback failed for " + slug + ": " + t.javaClass.simpleName)
            null
        }
    }

    private fun warmTokenAsync() {
        val cur = tempToken
        if (cur != null && System.currentTimeMillis() - tempTokenFetchedAtMs < TOKEN_TTL_MS) {
            return
        }
        if (!tokenWarmStarted.compareAndSet(false, true)) return
        try {
            onDemandExecutor.execute(object : Runnable {
                override fun run() {
                    try {
                        getOrFetchToken(forceRefresh = false)
                    } finally {
                        tokenWarmStarted.set(false)
                    }
                }
            })
        } catch (_: Throwable) {
            tokenWarmStarted.set(false)
        }
    }

    private fun getFreshEntry(slug: String, allowNegative: Boolean): CacheEntry? {
        val entry = cache[slug] ?: return null
        if (System.currentTimeMillis() < entry.expiresAtMs) {
            if (!allowNegative && !entry.hasAnyUrl()) return null
            return entry
        }
        cache.remove(slug, entry)
        return null
    }

    private fun submitPrefetch(slug: String, maxPrefetchPending: Int) {
        val count = prefetchPending.incrementAndGet()
        if (count > maxPrefetchPending) {
            prefetchPending.decrementAndGet()
            return
        }
        val created = try {
            prefetchExecutor.submit(object : Callable<CacheEntry> {
                override fun call(): CacheEntry {
                    try {
                        val result = fetchGif(slug)
                        putCache(slug, result)
                        return result
                    } finally {
                        prefetchInFlight.remove(slug)
                        prefetchPending.decrementAndGet()
                    }
                }
            })
        } catch (_: Throwable) {
            prefetchPending.decrementAndGet()
            return
        }
        val raced = prefetchInFlight.putIfAbsent(slug, created)
        if (raced != null) {
            created.cancel(false)
            prefetchPending.decrementAndGet()
        }
    }

    private fun ensureOnDemand(slug: String): Future<CacheEntry> {
        val existing = onDemandInFlight[slug]
        if (existing != null) return existing
        val created = submitOnDemand(slug)
        val raced = onDemandInFlight.putIfAbsent(slug, created)
        if (raced != null) {
            created.cancel(false)
            return raced
        }
        return created
    }

    private fun submitOnDemand(slug: String): Future<CacheEntry> {
        return onDemandExecutor.submit(object : Callable<CacheEntry> {
            override fun call(): CacheEntry {
                try {
                    val existing = getFreshEntry(slug, allowNegative = false)
                    if (existing != null) return existing
                    val result = fetchGif(slug)
                    putCache(slug, result)
                    return result
                } finally {
                    onDemandInFlight.remove(slug)
                }
            }
        })
    }

    private fun putCache(slug: String, entry: CacheEntry) {
        if (!entry.hasAnyUrl()) {
            val cur = cache[slug]
            if (cur != null && cur.hasAnyUrl() && System.currentTimeMillis() < cur.expiresAtMs) {
                return
            }
        }
        if (cache.size > MAX_CACHE_ENTRIES) {
            cache.clear()
        }
        cache[slug] = entry
    }

    private fun fetchGif(slug: String): CacheEntry {
        var attempt = 0
        while (attempt < 2) {
            val now = System.currentTimeMillis()
            var token = getOrFetchToken(forceRefresh = false)
            if (token != null) {
                var resp = httpGet(GIF_API_PREFIX + slug, token, true)
                if (resp.code == 401) {
                    token = getOrFetchToken(forceRefresh = true)
                    if (token != null) {
                        resp = httpGet(GIF_API_PREFIX + slug, token, true)
                    }
                }
                if (resp.code == 200 && resp.body != null) {
                    val info = RedgifsParser.parseGifResponse(resp.body)
                    return if (info != null && (info.hdUrl != null || info.sdUrl != null)) {
                        CacheEntry(info.hdUrl, info.sdUrl, info.hasAudio, now + POSITIVE_TTL_MS)
                    } else {
                        logWarn("redgifs gif API returned empty urls for " + slug)
                        CacheEntry(null, null, false, now + PREFETCH_NEGATIVE_TTL_MS)
                    }
                }
                val retryable = resp.code == 0 || resp.code == 429 || resp.code >= 500
                if (!retryable) {
                    logWarn("redgifs gif API HTTP " + resp.code + " for " + slug)
                    return CacheEntry(null, null, false, now + PREFETCH_NEGATIVE_TTL_MS)
                }
                logWarn("redgifs gif API HTTP " + resp.code + " for " + slug + " (attempt " + (attempt + 1) + ")")
            }
            attempt++
            if (attempt < 2) {
                if (Thread.currentThread().isInterrupted) break
                try {
                    Thread.sleep(RETRY_DELAY_MS)
                } catch (_: InterruptedException) {
                    Thread.currentThread().interrupt()
                    break
                }
            }
        }
        return CacheEntry(null, null, false, System.currentTimeMillis() + PREFETCH_NEGATIVE_TTL_MS)
    }

    private fun getOrFetchToken(forceRefresh: Boolean): String? {
        val now = System.currentTimeMillis()
        val cur = tempToken
        if (!forceRefresh && cur != null && now - tempTokenFetchedAtMs < TOKEN_TTL_MS) {
            return cur
        }
        tokenLock.lock()
        try {
            val recheck = tempToken
            val tNow = System.currentTimeMillis()
            if (!forceRefresh && recheck != null && tNow - tempTokenFetchedAtMs < TOKEN_TTL_MS) {
                return recheck
            }
            val resp = httpGet(TEMP_AUTH_URL, null, true)
            if (resp.code == 200 && resp.body != null) {
                val parsed = RedgifsParser.parseTempToken(resp.body)
                if (parsed != null) {
                    tempToken = parsed
                    tempTokenFetchedAtMs = tNow
                    return parsed
                }
            }
            logWarn("redgifs auth API HTTP " + resp.code)
            return null
        } finally {
            tokenLock.unlock()
        }
    }

    private fun getOkHttpClient(): OkHttpClient {
        val existing = okHttpClient
        if (existing != null) return existing
        clientLock.lock()
        try {
            val recheck = okHttpClient
            if (recheck != null) return recheck
            val created = OkHttpClient.Builder()
                .connectTimeout(CONNECT_TIMEOUT_SEC, TimeUnit.SECONDS)
                .readTimeout(READ_TIMEOUT_SEC, TimeUnit.SECONDS)
                .callTimeout(CALL_TIMEOUT_SEC, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
            okHttpClient = created
            return created
        } finally {
            clientLock.unlock()
        }
    }

    private class HttpResult(
        @JvmField val code: Int,
        @JvmField val body: String?
    )

    private fun httpGet(urlStr: String, bearerToken: String?, redgifsHeaders: Boolean): HttpResult {
        return try {
            val reqBuilder = Request.Builder()
                .url(urlStr)
                .header("User-Agent", BROWSER_UA)
            if (redgifsHeaders) {
                reqBuilder.header("Accept", "application/json")
                reqBuilder.header("Referer", "https://www.redgifs.com/")
                reqBuilder.header("Origin", "https://www.redgifs.com")
                if (bearerToken != null) {
                    reqBuilder.header("Authorization", "Bearer " + bearerToken)
                }
            }
            val resp = getOkHttpClient().newCall(reqBuilder.build()).execute()
            try {
                val code = resp.code
                val body = resp.body?.string()
                HttpResult(code, body)
            } finally {
                try {
                    resp.close()
                } catch (_: Throwable) {
                }
            }
        } catch (_: LinkageError) {
            httpGetLegacy(urlStr, bearerToken, redgifsHeaders)
        } catch (t: Throwable) {
            logWarn("redgifs HTTP error for " + urlStr + ": " + t.javaClass.simpleName + " " + t.message)
            HttpResult(0, null)
        }
    }

    private fun httpGetLegacy(urlStr: String, bearerToken: String?, redgifsHeaders: Boolean): HttpResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = (CONNECT_TIMEOUT_SEC * 1000L).toInt()
            conn.readTimeout = (READ_TIMEOUT_SEC * 1000L).toInt()
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", BROWSER_UA)
            if (redgifsHeaders) {
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("Referer", "https://www.redgifs.com/")
                conn.setRequestProperty("Origin", "https://www.redgifs.com")
                if (bearerToken != null) {
                    conn.setRequestProperty("Authorization", "Bearer " + bearerToken)
                }
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            if (stream == null) {
                HttpResult(code, null)
            } else {
                val reader = BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8))
                val sb = StringBuilder(2048)
                val buf = CharArray(1024)
                while (true) {
                    val n = reader.read(buf)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                    if (sb.length > 65536) break
                }
                reader.close()
                HttpResult(code, sb.toString())
            }
        } catch (t: Throwable) {
            logWarn("redgifs HTTP error for " + urlStr + ": " + t.javaClass.simpleName + " " + t.message)
            HttpResult(0, null)
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    private fun logWarn(msg: String) {
        try {
            android.util.Log.w(TAG, msg)
        } catch (_: Throwable) {
        }
    }
}

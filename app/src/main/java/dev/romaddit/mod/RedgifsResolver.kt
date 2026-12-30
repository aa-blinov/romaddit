package dev.romaddit.mod

import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.ThreadFactory
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

/**
 * Resolves Redgifs slugs to direct HD/SD MP4 URLs with audio via Redgifs v2 API.
 * Uses only java.* APIs so injected bytecode stays independent of host kotlin-stdlib.
 */
object RedgifsResolver {
    private const val TEMP_AUTH_URL = "https://api.redgifs.com/v2/auth/temporary"
    private const val GIF_API_PREFIX = "https://api.redgifs.com/v2/gifs/"
    private const val BROWSER_UA =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    private const val POSITIVE_TTL_MS = 6L * 60L * 60L * 1000L
    private const val NEGATIVE_TTL_MS = 60L * 1000L
    private const val TOKEN_TTL_MS = 12L * 60L * 60L * 1000L
    private const val MAX_CACHE_ENTRIES = 256

    private class CacheEntry(
        @JvmField val url: String?,
        @JvmField val hasAudio: Boolean,
        @JvmField val expiresAtMs: Long
    )

    private val fallbackUrls = ConcurrentHashMap<String, String>(64)
    private val cache = ConcurrentHashMap<String, CacheEntry>(64)
    private val inFlight = ConcurrentHashMap<String, Future<CacheEntry>>(32)
    private val tokenLock = ReentrantLock()

    @Volatile
    private var armedAny: Boolean = false

    @Volatile
    private var tempToken: String? = null

    @Volatile
    private var tempTokenFetchedAtMs: Long = 0L

    private val executor: ExecutorService = Executors.newFixedThreadPool(2, object : ThreadFactory {
        override fun newThread(r: Runnable): Thread {
            val t = Thread(r, "romaddit-redgifs")
            t.isDaemon = true
            return t
        }
    })

    @JvmStatic
    fun hasArmedSlugs(): Boolean = armedAny

    @JvmStatic
    fun registerAndPrefetch(slug: String, fallbackOrigUrl: String?) {
        armedAny = true
        if (fallbackOrigUrl != null && (fallbackOrigUrl as java.lang.String).length > 0) {
            if (fallbackUrls.size > MAX_CACHE_ENTRIES) {
                fallbackUrls.clear()
            }
            fallbackUrls[slug] = fallbackOrigUrl
        }
        val cached = getFreshEntry(slug)
        if (cached != null) return
        ensureInFlight(slug)
    }

    @JvmStatic
    fun getFallbackUrl(slug: String): String? = fallbackUrls[slug]

    @JvmStatic
    fun resolveBlocking(slug: String, timeoutMs: Long): String? {
        val cached = getFreshEntry(slug)
        if (cached != null) return cached.url
        return try {
            val future = ensureInFlight(slug)
            val entry = future.get(timeoutMs, TimeUnit.MILLISECONDS)
            entry?.url
        } catch (_: Throwable) {
            null
        }
    }

    private fun getFreshEntry(slug: String): CacheEntry? {
        val entry = cache[slug] ?: return null
        if (System.currentTimeMillis() < entry.expiresAtMs) return entry
        cache.remove(slug, entry)
        return null
    }

    private fun ensureInFlight(slug: String): Future<CacheEntry> {
        val existing = inFlight[slug]
        if (existing != null) return existing
        val created = executor.submit(object : Callable<CacheEntry> {
            override fun call(): CacheEntry {
                try {
                    val result = fetchGif(slug)
                    if (cache.size > MAX_CACHE_ENTRIES) {
                        cache.clear()
                    }
                    cache[slug] = result
                    return result
                } finally {
                    inFlight.remove(slug)
                }
            }
        })
        val raced = inFlight.putIfAbsent(slug, created)
        return raced ?: created
    }

    private fun fetchGif(slug: String): CacheEntry {
        val now = System.currentTimeMillis()
        var token = getOrFetchToken(forceRefresh = false)
        if (token == null) {
            return CacheEntry(null, false, now + NEGATIVE_TTL_MS)
        }
        var resp = httpGet(GIF_API_PREFIX + slug, token)
        if (resp.code == 401) {
            token = getOrFetchToken(forceRefresh = true)
            if (token == null) {
                return CacheEntry(null, false, now + NEGATIVE_TTL_MS)
            }
            resp = httpGet(GIF_API_PREFIX + slug, token)
        }
        if (resp.code != 200 || resp.body == null) {
            return CacheEntry(null, false, now + NEGATIVE_TTL_MS)
        }
        val info = RedgifsParser.parseGifResponse(resp.body)
        val bestUrl = info?.bestUrl()
        return if (info != null && bestUrl != null) {
            CacheEntry(bestUrl, info.hasAudio, now + POSITIVE_TTL_MS)
        } else {
            CacheEntry(null, false, now + NEGATIVE_TTL_MS)
        }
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
            val resp = httpGet(TEMP_AUTH_URL, null)
            if (resp.code == 200 && resp.body != null) {
                val parsed = RedgifsParser.parseTempToken(resp.body)
                if (parsed != null) {
                    tempToken = parsed
                    tempTokenFetchedAtMs = tNow
                    return parsed
                }
            }
            return null
        } finally {
            tokenLock.unlock()
        }
    }

    private class HttpResult(
        @JvmField val code: Int,
        @JvmField val body: String?
    )

    private fun httpGet(urlStr: String, bearerToken: String?): HttpResult {
        var conn: HttpURLConnection? = null
        return try {
            val url = URL(urlStr)
            conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "GET"
            conn.connectTimeout = 3000
            conn.readTimeout = 4000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", BROWSER_UA)
            conn.setRequestProperty("Accept", "application/json")
            conn.setRequestProperty("Referer", "https://www.redgifs.com/")
            conn.setRequestProperty("Origin", "https://www.redgifs.com")
            if (bearerToken != null) {
                conn.setRequestProperty("Authorization", "Bearer " + bearerToken)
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
        } catch (_: Throwable) {
            HttpResult(0, null)
        } finally {
            try {
                conn?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }
}

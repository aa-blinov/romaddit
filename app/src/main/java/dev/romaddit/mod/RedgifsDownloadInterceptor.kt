package dev.romaddit.mod

import okhttp3.Interceptor
import okhttp3.Response

/**
 * OkHttp interceptor resolving Redgifs sentinel download URLs to direct HD/SD MP4 streams
 * with audio and the Referer/Origin headers required by Redgifs CDN.
 * Uses only java.* APIs and OkHttp binary-compatible methods.
 */
class RedgifsDownloadInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        try {
            if (RomadditPrefs.cachedRedgifsAudio && RedgifsResolver.hasArmedSlugs()) {
                val urlStr = request.url.toString()
                if ((urlStr as java.lang.String).startsWith(RedgifsParser.SENTINEL_PREFIX)) {
                    val slug = RedgifsParser.extractSlugFromSentinel(urlStr)
                    if (slug != null) {
                        val resolved = RedgifsResolver.resolveBlocking(
                            slug,
                            8000L,
                            RomadditRuntime.shouldPreferSdForDownload()
                        )
                        val targetUrl = resolved ?: RedgifsResolver.resolvePlayableFallbackBlocking(slug, 4000L)
                        if (targetUrl != null) {
                            val builder = request.newBuilder().url(targetUrl)
                            if (resolved != null) {
                                builder.header("User-Agent", RedgifsResolver.BROWSER_UA)
                                builder.header("Referer", "https://www.redgifs.com/")
                                builder.header("Origin", "https://www.redgifs.com")
                            }
                            return chain.proceed(builder.build())
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // Fall through to original request.
        }
        return chain.proceed(request)
    }

    companion object {
        @JvmField
        val INSTANCE = RedgifsDownloadInterceptor()
    }
}

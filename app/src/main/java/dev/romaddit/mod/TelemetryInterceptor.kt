package dev.romaddit.mod

import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * OkHttp interceptor attached to every host OkHttpClient.
 * Short-circuits telemetry/pixel/tracker requests with a synthetic 200 OK JSON body
 * so EventKit drains its local queue cleanly instead of retrying forever.
 */
class TelemetryInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        try {
            if (RomadditPrefs.cachedDisableTelemetry) {
                val httpUrl = request.url
                if (TelemetryUrlFilter.isTelemetryHostAndPath(httpUrl.host, httpUrl.encodedPath)) {
                    RomadditRuntime.recordTelemetryBlocked()
                    val body = "{}".toResponseBody(JSON_MEDIA_TYPE)
                    return Response.Builder()
                        .request(request)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body(body)
                        .build()
                }
            }
        } catch (_: Throwable) {
            // Fall through to real request on any unexpected failure.
        }
        return chain.proceed(request)
    }

    companion object {
        @JvmField
        val INSTANCE = TelemetryInterceptor()

        private val JSON_MEDIA_TYPE: MediaType? =
            "application/json; charset=utf-8".toMediaTypeOrNull()
    }
}

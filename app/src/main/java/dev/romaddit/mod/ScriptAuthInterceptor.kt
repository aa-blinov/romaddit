package dev.romaddit.mod

import android.util.Log
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Feeds a bearer token and session cookie captured from Reddit's own web login
 * into the host's login responses (LoginSuccess + AccessTokenSuccess) so
 * RedditSessionManager persists a normal authenticated session without Play Integrity.
 */
class ScriptAuthInterceptor : Interceptor {
    class Token(
        @JvmField val accessToken: String,
        @JvmField val sessionCookie: String,
        @JvmField val expiresIn: Int,
        @JvmField val userId: String,
        @JvmField val issuedAtSeconds: Long
    )

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = pendingToken
        if (token == null || !RomadditPrefs.cachedBypassPlayIntegrity) return chain.proceed(request)
        try {
            val jPath = request.url.encodedPath as java.lang.String
            val cookieValue = if ((token.sessionCookie as java.lang.String).length > 0) {
                token.sessionCookie
            } else {
                token.accessToken
            }
            if (jPath.indexOf("/auth/v2/login/password") >= 0 && request.method == "POST") {
                Log.i("Romaddit", "browser login response")
                var json = "{\"userId\":\"\",\"modhash\":\"\",\"sessionCookie\":\"\"}"
                if ((token.userId as java.lang.String).length > 0) {
                    json = "{\"userId\":\"" + token.userId + "\",\"modhash\":\"\",\"sessionCookie\":\"\"}"
                }
                return synthetic(
                    request,
                    json,
                    "reddit_session=" + cookieValue + "; Path=/"
                )
            }
            if (jPath.indexOf("/api/v1/access_token") >= 0 ||
                jPath.indexOf("/auth/v2/oauth/access-token/session") >= 0 ||
                jPath.indexOf("/auth/v2/oauth/access-token/loid") >= 0
            ) {
                pendingToken = null
                RomadditRuntime.markBrowserLoginDelivered()
                Log.i("Romaddit", "browser login bearer token delivered")
                val expiry = token.issuedAtSeconds + token.expiresIn
                val json = "{\"access_token\":\"" + token.accessToken + "\"," +
                    "\"expires_in\":" + token.expiresIn + ",\"expiry_ts\":" + expiry + "}"
                return synthetic(request, json, "reddit_session=" + cookieValue + "; Path=/")
            }
        } catch (_: Throwable) {
            pendingToken = null
        }
        return chain.proceed(request)
    }

    private fun synthetic(request: okhttp3.Request, json: String, cookie: String? = null): Response {
        val builder = Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(200)
            .message("OK")
            .body(json.toResponseBody(JSON_MEDIA_TYPE))
        if (cookie != null) builder.header("Set-Cookie", cookie)
        return builder.build()
    }

    companion object {
        @JvmField
        val INSTANCE = ScriptAuthInterceptor()

        private val JSON_MEDIA_TYPE: MediaType? =
            "application/json; charset=utf-8".toMediaTypeOrNull()

        @Volatile
        private var pendingToken: Token? = null

        @JvmStatic
        fun setPendingToken(token: Token?) {
            pendingToken = token
        }
    }
}

package dev.romaddit.mod

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * Returns synthetic LoginSuccess / AccessTokenSuccess responses backed by a
 * user-owned Reddit "script" OAuth2 token exchanged in RomadditRuntime.
 * Host's own RedditSessionManager then persists a normal authenticated session
 * without Play Integrity or reCAPTCHA Enterprise.
 */
class ScriptAuthInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val token = pendingToken
        if (token == null || !ScriptAuthRelay.isConfigured()) return chain.proceed(request)
        try {
            val path = request.url.encodedPath as java.lang.String
            val jPath = path as java.lang.String
            if (jPath.indexOf("/auth/v2/login/password") >= 0 && request.method == "POST") {
                Log.i("Romaddit", "script OAuth login response")
                return synthetic(
                    request,
                    ScriptAuthRelay.loginSuccessJson(token.userId),
                    "reddit_session=" + token.accessToken + "; Path=/"
                )
            }
            if (jPath.indexOf("/api/v1/access_token") >= 0 ||
                jPath.indexOf("/auth/v2/oauth/access-token/session") >= 0 ||
                jPath.indexOf("/auth/v2/oauth/access-token/loid") >= 0
            ) {
                pendingToken = null
                Log.i("Romaddit", "script OAuth token response")
                val json = ScriptAuthRelay.accessTokenSuccessJson(
                    token.accessToken,
                    token.expiresIn,
                    token.issuedAtSeconds + token.expiresIn
                )
                return synthetic(request, json, "reddit_session=" + token.accessToken + "; Path=/")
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
            .body(json.toResponseBody(ScriptAuthClient.JSON_MEDIA_TYPE))
        if (cookie != null) builder.header("Set-Cookie", cookie)
        return builder.build()
    }

    companion object {
        @JvmField
        val INSTANCE = ScriptAuthInterceptor()

        @Volatile
        private var pendingToken: ScriptAuthRelay.Token? = null

        @JvmStatic
        fun setPendingToken(token: ScriptAuthRelay.Token?) {
            pendingToken = token
        }
    }
}

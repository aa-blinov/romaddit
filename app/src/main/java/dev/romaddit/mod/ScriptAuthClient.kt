package dev.romaddit.mod

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.charset.StandardCharsets

/** Performs the script-app OAuth2 password grant and resolves the Reddit user id. */
object ScriptAuthClient {
    @JvmField
    val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaTypeOrNull()

    private val FORM_TYPE = "application/x-www-form-urlencoded; charset=utf-8".toMediaTypeOrNull()
    private val client = OkHttpClient()

    @JvmStatic
    fun exchange(identifier: String?, password: String?): ScriptAuthRelay.Token? {
        if (identifier == null || password == null || identifier.isEmpty() || password.isEmpty()) return null
        val base = RomadditPrefs.scriptBaseUrl
        val id = RomadditPrefs.effectiveScriptClientId()
        val secret = RomadditPrefs.effectiveScriptClientSecret()
        if (id.isEmpty() || secret.isEmpty()) return null

        val form = (ScriptAuthRelay.buildTokenForm(identifier, password) as java.lang.String)
            .getBytes(StandardCharsets.UTF_8)
            .toRequestBody(FORM_TYPE)
        val tokenRequest = Request.Builder()
            .url(base + "/api/v1/access_token")
            .header("Authorization", ScriptAuthRelay.basicHeader(id, secret))
            .header("User-Agent", "android:dev.romaddit.mod:0.1.0")
            .post(form)
            .build()

        val response = client.newCall(tokenRequest).execute()
        try {
            if (!response.isSuccessful) return null
            val body = response.body?.string() ?: return null
            val access = ScriptAuthRelay.jsonStringField(body, "access_token")
            if (access.isEmpty()) return null
            val meRequest = Request.Builder()
                .url(base + "/api/v1/me")
                .header("Authorization", "Bearer " + access)
                .header("User-Agent", "android:dev.romaddit.mod:0.1.0")
                .get()
                .build()
            val userId = try {
                val me = client.newCall(meRequest).execute()
                try {
                    if (me.isSuccessful) {
                        ScriptAuthRelay.jsonStringField(me.body?.string() ?: "", "id")
                    } else {
                        ""
                    }
                } finally {
                    me.close()
                }
            } catch (_: Throwable) {
                ""
            }
            return ScriptAuthRelay.parseTokenJson(body, userId)
        } finally {
            response.close()
        }
    }
}

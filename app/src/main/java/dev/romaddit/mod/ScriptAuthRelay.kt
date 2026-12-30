package dev.romaddit.mod

import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Base64

/**
 * Pure helpers for bridging the stock Email/Username + Password form to Reddit's
 * official OAuth2 password grant for a user-owned "script" app. Stays on
 * java.* / org.json so it works both on Android and in JVM unit tests.
 */
object ScriptAuthRelay {
    class Token(
        @JvmField val accessToken: String,
        @JvmField val expiresIn: Int,
        @JvmField val userId: String,
        @JvmField val issuedAtSeconds: Long
    )

    @JvmStatic
    fun isConfigured(): Boolean {
        val id = RomadditPrefs.effectiveScriptClientId()
        val secret = RomadditPrefs.effectiveScriptClientSecret()
        return id.isNotEmpty() && secret.isNotEmpty() && RomadditPrefs.cachedBypassPlayIntegrity
    }

    @JvmStatic
    fun formValue(body: String, key: String): String? {
        val jBody = body as java.lang.String
        var start = 0
        val len = jBody.length
        val needle = key + "="
        while (start < len) {
            val amp = (jBody as java.lang.String).indexOf('&'.code, start)
            val end = if (amp < 0) len else amp
            val pair = (jBody as java.lang.String).substring(start, end) as java.lang.String
            if ((pair as java.lang.String).startsWith(needle)) {
                return try {
                    URLDecoder.decode(pair.substring(needle.length), "UTF-8")
                } catch (_: Throwable) {
                    pair.substring(needle.length)
                }
            }
            if (amp < 0) break
            start = amp + 1
        }
        return null
    }

    @JvmStatic
    fun buildTokenForm(identifier: String, password: String): String {
        return "grant_type=password&username=" + encode(identifier) + "&password=" + encode(password)
    }

    @JvmStatic
    fun basicHeader(clientId: String, clientSecret: String): String {
        val raw = (clientId + ":" + clientSecret).toByteArray(StandardCharsets.UTF_8)
        return "Basic " + Base64.getEncoder().encodeToString(raw)
    }

    @JvmStatic
    fun jsonStringField(json: String, key: String): String {
        val jJson = json as java.lang.String
        val needle = "\"" + key + "\""
        val keyIdx = (jJson as java.lang.String).indexOf(needle) as Int
        if (keyIdx < 0) return ""
        var i = keyIdx + needle.length
        val len = jJson.length
        while (i < len && jJson[i] != ':') i++
        i++
        while (i < len && jJson[i] == ' ') i++
        if (i >= len || json[i] != '"') return ""
        i++
        var out = ""
        while (i < len) {
            val c = json[i]
            if (c == '"') return out
            if (c == '\\' && i + 1 < len) {
                out += json[i + 1]
                i += 2
            } else {
                out += c
                i++
            }
        }
        return out
    }

    @JvmStatic
    fun jsonIntField(json: String, key: String, fallback: Int): Int {
        val raw = jsonNumberField(json, key)
        return try {
            if (raw.isEmpty()) fallback else raw.toInt()
        } catch (_: Throwable) {
            fallback
        }
    }

    @JvmStatic
    fun parseTokenJson(json: String, fallbackUserId: String): Token? {
        val access = jsonStringField(json, "access_token")
        if (access.isEmpty()) return null
        val expires = jsonIntField(json, "expires_in", 3600)
        return Token(
            accessToken = access,
            expiresIn = if (expires > 0) expires else 3600,
            userId = fallbackUserId,
            issuedAtSeconds = System.currentTimeMillis() / 1000L
        )
    }

    @JvmStatic
    fun loginSuccessJson(userId: String): String {
        val safeId = if (userId.isEmpty()) "" else userId
        return "{\"userId\":\"" + escape(safeId) + "\",\"modhash\":\"\",\"sessionCookie\":\"\"}"
    }

    @JvmStatic
    fun accessTokenSuccessJson(token: String, expiresIn: Int, expiryTs: Long): String {
        return "{\"access_token\":\"" + escape(token) + "\"," +
            "\"expires_in\":" + expiresIn + ",\"expiry_ts\":" + expiryTs + "}"
    }

    private fun jsonNumberField(json: String, key: String): String {
        val jJson = json as java.lang.String
        val needle = "\"" + key + "\""
        val keyIdx = (jJson as java.lang.String).indexOf(needle) as Int
        if (keyIdx < 0) return ""
        var i = keyIdx + needle.length
        val len = jJson.length
        while (i < len && json[i] != ':') i++
        i++
        while (i < len && json[i] == ' ') i++
        val start = i
        while (i < len && json[i] >= '0' && json[i] <= '9') i++
        return json.substring(start, i)
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun escape(value: String): String {
        var out = ""
        var i = 0
        while (i < value.length) {
            val c = value[i]
            if (c == '"' || c == '\\') out += '\\'
            out += c
            i++
        }
        return out
    }
}

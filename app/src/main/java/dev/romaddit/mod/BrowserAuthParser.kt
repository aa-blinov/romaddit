package dev.romaddit.mod

import java.nio.charset.StandardCharsets

/**
 * Pure-Java parsers for cookies, JWT claims, and /api/v1/me JSON fields used by
 * BrowserLogin. Avoids kotlin.text.StringsKt and kotlin.collections helpers so
 * the R8 payload stays compatible with Reddit's stripped kotlin-stdlib.
 */
object BrowserAuthParser {
    class JwtInfo(
        @JvmField val sub: String,
        @JvmField val exp: Long,
        @JvmField val isAuthenticatedUser: Boolean
    )

    @JvmStatic
    fun extractCookie(cookieHeader: String?, name: String?): String? {
        if (cookieHeader == null || name == null) return null
        val jName = name as java.lang.String
        if (jName.length == 0) return null
        val jHeader = cookieHeader as java.lang.String
        val totalLen = jHeader.length
        var pos = 0
        while (pos < totalLen) {
            var end = jHeader.indexOf(';'.code, pos)
            if (end < 0) end = totalLen
            val part = jHeader.substring(pos, end) as java.lang.String
            val trimmed = part.trim() as java.lang.String
            val eq = trimmed.indexOf('='.code)
            if (eq > 0) {
                val key = (trimmed.substring(0, eq) as java.lang.String).trim() as java.lang.String
                if (key.equals(jName)) {
                    val value = (trimmed.substring(eq + 1) as java.lang.String).trim() as java.lang.String
                    if (value.length > 0) {
                        return value as String
                    }
                    return null
                }
            }
            pos = end + 1
        }
        return null
    }

    @JvmStatic
    fun isThreePartJwt(token: String?): Boolean {
        if (token == null) return false
        val jTok = token as java.lang.String
        val firstDot = jTok.indexOf('.'.code)
        if (firstDot <= 0) return false
        val secondDot = jTok.indexOf('.'.code, firstDot + 1)
        if (secondDot <= firstDot + 1) return false
        val thirdDot = jTok.indexOf('.'.code, secondDot + 1)
        return thirdDot < 0 && secondDot < jTok.length - 1
    }

    @JvmStatic
    fun parseJwtInfo(token: String?): JwtInfo? {
        if (token == null || !isThreePartJwt(token)) return null
        val jTok = token as java.lang.String
        val firstDot = jTok.indexOf('.'.code)
        val secondDot = jTok.indexOf('.'.code, firstDot + 1)
        val payloadB64 = jTok.substring(firstDot + 1, secondDot) as java.lang.String
        val bytes = decodeBase64Url(payloadB64 as String) ?: return null
        val json = String(bytes, StandardCharsets.UTF_8)
        val sub = extractJsonString(json, "sub") ?: ""
        val exp = extractJsonLong(json, "exp")
        val jSub = sub as java.lang.String
        val isAuth = jSub.startsWith("t2_") && jSub.length > 3
        return JwtInfo(sub, exp, isAuth)
    }

    @JvmStatic
    fun extractJsonString(json: String?, key: String?): String? {
        if (json == null || key == null) return null
        val valueStart = findJsonValueStart(json, key)
        if (valueStart < 0) return null
        val jJson = json as java.lang.String
        if (jJson[valueStart] != '"') return null
        val sb = StringBuilder()
        var i = valueStart + 1
        val len = jJson.length
        while (i < len) {
            val c = jJson[i]
            if (c == '\\') {
                if (i + 1 >= len) return null
                val next = jJson[i + 1]
                if (next == '"' || next == '\\' || next == '/') {
                    sb.append(next)
                    i += 2
                } else if (next == 'n') {
                    sb.append('\n')
                    i += 2
                } else if (next == 'r') {
                    sb.append('\r')
                    i += 2
                } else if (next == 't') {
                    sb.append('\t')
                    i += 2
                } else if (next == 'u' && i + 5 < len) {
                    val hex = jJson.substring(i + 2, i + 6)
                    val code = parseHex(hex)
                    if (code >= 0) {
                        sb.append(code.toChar())
                    }
                    i += 6
                } else {
                    sb.append(next)
                    i += 2
                }
            } else if (c == '"') {
                return sb.toString()
            } else {
                sb.append(c)
                i++
            }
        }
        return null
    }

    @JvmStatic
    fun extractJsonLong(json: String?, key: String?): Long {
        if (json == null || key == null) return 0L
        val valueStart = findJsonValueStart(json, key)
        if (valueStart < 0) return 0L
        val jJson = json as java.lang.String
        val len = jJson.length
        var i = valueStart
        var negative = false
        if (i < len && jJson[i] == '-') {
            negative = true
            i++
        }
        var value = 0L
        var sawDigit = false
        while (i < len) {
            val c = jJson[i]
            if (c in '0'..'9') {
                sawDigit = true
                value = value * 10L + (c - '0').toLong()
                i++
            } else {
                break
            }
        }
        if (!sawDigit) return 0L
        return if (negative) -value else value
    }

    @JvmStatic
    fun isLocalMockUrl(url: String?): Boolean {
        if (url == null) return false
        val jUrl = (url as java.lang.String).toLowerCase(java.util.Locale.US) as java.lang.String
        return jUrl.startsWith("http://127.0.0.1") ||
            jUrl.startsWith("http://10.0.2.2") ||
            jUrl.startsWith("http://localhost")
    }

    @JvmStatic
    fun isAuthPageUrl(url: String?): Boolean {
        if (url == null) return true
        val jUrl = (url as java.lang.String).toLowerCase(java.util.Locale.US) as java.lang.String
        return jUrl.indexOf("/login") >= 0 || jUrl.indexOf("/register") >= 0
    }

    private fun findJsonValueStart(json: String, key: String): Int {
        val jJson = json as java.lang.String
        val needle = "\"" + key + "\""
        val needleLen = (needle as java.lang.String).length
        val len = jJson.length
        var searchFrom = 0
        while (searchFrom < len) {
            val idx = jJson.indexOf(needle, searchFrom)
            if (idx < 0) return -1
            var afterKey = idx + needleLen
            while (afterKey < len && isWhitespace(jJson[afterKey])) {
                afterKey++
            }
            if (afterKey < len && jJson[afterKey] == ':') {
                var valIdx = afterKey + 1
                while (valIdx < len && isWhitespace(jJson[valIdx])) {
                    valIdx++
                }
                return if (valIdx < len) valIdx else -1
            }
            searchFrom = idx + needleLen
        }
        return -1
    }

    private fun isWhitespace(c: Char): Boolean =
        c == ' ' || c == '\t' || c == '\n' || c == '\r'

    private fun parseHex(hex: String): Int {
        val jHex = hex as java.lang.String
        var out = 0
        var i = 0
        while (i < jHex.length) {
            val c = jHex[i]
            val d = when {
                c in '0'..'9' -> c - '0'
                c in 'a'..'f' -> 10 + (c - 'a')
                c in 'A'..'F' -> 10 + (c - 'A')
                else -> return -1
            }
            out = (out shl 4) or d
            i++
        }
        return out
    }

    private fun decodeBase64Url(input: String): ByteArray? {
        val jIn = input as java.lang.String
        val len = jIn.length
        if (len == 0) return null
        val out = ByteArray((len * 3) / 4 + 3)
        var outPos = 0
        var buf = 0
        var bits = 0
        var i = 0
        while (i < len) {
            val c = jIn[i]
            i++
            if (c == '=' || isWhitespace(c)) continue
            val v = base64UrlValue(c)
            if (v < 0) return null
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out[outPos] = ((buf shr bits) and 0xFF).toByte()
                outPos++
            }
        }
        val result = ByteArray(outPos)
        var j = 0
        while (j < outPos) {
            result[j] = out[j]
            j++
        }
        return result
    }

    private fun base64UrlValue(c: Char): Int = when {
        c in 'A'..'Z' -> c - 'A'
        c in 'a'..'z' -> 26 + (c - 'a')
        c in '0'..'9' -> 52 + (c - '0')
        c == '-' || c == '+' -> 62
        c == '_' || c == '/' -> 63
        else -> -1
    }
}

package dev.romaddit.mod

import java.util.Locale

/**
 * Pure-Java parser helpers for Redgifs slugs, sentinel URLs, and v2 API JSON payloads.
 * Avoids kotlin.text.* helpers so payload bytecode has zero host R8-shrunk stdlib deps.
 */
object RedgifsParser {
    const val SENTINEL_PREFIX = "https://api.redgifs.com/romaddit-resolve/"

    private val SUFFIXES_TO_STRIP = arrayOf(
        ".mp4",
        ".gif",
        ".webm",
        ".jpg",
        ".jpeg",
        "-mobile",
        "-silent",
        "-poster",
        "-large",
        "-small",
        "-size_restricted",
        "-sd",
        "-hd"
    )

    class GifInfo(
        @JvmField val hdUrl: String?,
        @JvmField val sdUrl: String?,
        @JvmField val hasAudio: Boolean
    ) {
        fun bestUrl(): String? = hdUrl ?: sdUrl
    }

    @JvmStatic
    fun isRedgifsDomain(domain: String?): Boolean {
        if (domain == null) return false
        val lower = (domain as java.lang.String).toLowerCase(Locale.ROOT) as java.lang.String
        return lower.indexOf("redgifs") >= 0
    }

    @JvmStatic
    fun buildSentinelUrl(slug: String): String = SENTINEL_PREFIX + slug + ".mp4"

    @JvmStatic
    fun extractSlugFromSentinel(uri: String?): String? {
        if (uri == null) return null
        val jUri = uri as java.lang.String
        if (!jUri.startsWith(SENTINEL_PREFIX)) return null
        var raw = jUri.substring(SENTINEL_PREFIX.length) as java.lang.String
        val qIdx = raw.indexOf('?'.code)
        if (qIdx >= 0) raw = raw.substring(0, qIdx) as java.lang.String
        val hIdx = raw.indexOf('#'.code)
        if (hIdx >= 0) raw = raw.substring(0, hIdx) as java.lang.String
        if (raw.endsWith(".mp4")) {
            raw = raw.substring(0, raw.length - 4) as java.lang.String
        }
        return normalizeSlug(raw.toString())
    }

    @JvmStatic
    fun extractSlugFromPathOrUrl(raw: String?): String? {
        if (raw == null) return null
        var j = (raw as java.lang.String).trim() as java.lang.String
        if (j.length == 0) return null

        val qIdx = j.indexOf('?'.code)
        if (qIdx >= 0) j = j.substring(0, qIdx) as java.lang.String
        val hIdx = j.indexOf('#'.code)
        if (hIdx >= 0) j = j.substring(0, hIdx) as java.lang.String

        while (j.length > 0 && j[j.length - 1] == '/') {
            j = j.substring(0, j.length - 1) as java.lang.String
        }
        val lastSlash = j.lastIndexOf('/'.code)
        val segment = if (lastSlash >= 0) j.substring(lastSlash + 1) else j.toString()
        var lower = (segment as java.lang.String).toLowerCase(Locale.ROOT) as java.lang.String

        var changed = true
        while (changed) {
            changed = false
            var i = 0
            while (i < SUFFIXES_TO_STRIP.size) {
                val suf = SUFFIXES_TO_STRIP[i]
                if (lower.endsWith(suf)) {
                    lower = lower.substring(0, lower.length - suf.length) as java.lang.String
                    changed = true
                }
                i++
            }
        }
        return normalizeSlug(lower.toString())
    }

    private fun normalizeSlug(candidate: String): String? {
        val j = (candidate as java.lang.String).toLowerCase(Locale.ROOT) as java.lang.String
        val len = j.length
        if (len < 3 || len > 80) return null
        var hasLetter = false
        var i = 0
        while (i < len) {
            val c = j[i]
            val isLetter = c in 'a'..'z'
            if (isLetter) hasLetter = true
            val ok = isLetter || (c in '0'..'9')
            if (!ok) return null
            i++
        }
        return if (hasLetter || len in 6..24) j.toString() else null
    }

    @JvmStatic
    fun isDashManifestUrl(url: String?): Boolean {
        if (url == null) return false
        var j = (url as java.lang.String).trim() as java.lang.String
        val qIdx = j.indexOf('?'.code)
        if (qIdx >= 0) j = j.substring(0, qIdx) as java.lang.String
        val hIdx = j.indexOf('#'.code)
        if (hIdx >= 0) j = j.substring(0, hIdx) as java.lang.String
        val lower = j.toLowerCase(Locale.ROOT) as java.lang.String
        return lower.endsWith(".mpd")
    }

    @JvmStatic
    fun extractMp4FromDashManifest(mpdXml: String?, manifestUrl: String?): String? {
        if (mpdXml == null) return null
        val orig = mpdXml as java.lang.String
        val lower = orig.toLowerCase(Locale.ROOT) as java.lang.String
        val len = lower.length
        var bestCandidate: String? = null
        var bestScore = -1
        var pos = 0
        while (pos < len) {
            val tagStart = lower.indexOf("<baseurl", pos)
            if (tagStart < 0) break
            val afterName = tagStart + 8
            if (afterName >= len) break
            val nextCh = lower[afterName]
            if (nextCh != '>' && !isWs(nextCh)) {
                pos = afterName
                continue
            }
            val openEnd = lower.indexOf('>'.code, afterName)
            if (openEnd < 0) break
            val closeIdx = lower.indexOf("</baseurl>", openEnd + 1)
            if (closeIdx < 0) break
            val rawBody = orig.substring(openEnd + 1, closeIdx)
            val decoded = decodeXmlAmp(rawBody)
            val candidate = (decoded as java.lang.String).trim()
            if ((candidate as java.lang.String).length > 0) {
                val candLower = (candidate as java.lang.String).toLowerCase(Locale.ROOT) as java.lang.String
                var pathOnly = candLower
                val qIdx = pathOnly.indexOf('?'.code)
                if (qIdx >= 0) pathOnly = pathOnly.substring(0, qIdx) as java.lang.String
                val hIdx = pathOnly.indexOf('#'.code)
                if (hIdx >= 0) pathOnly = pathOnly.substring(0, hIdx) as java.lang.String
                if (pathOnly.endsWith(".mp4") && pathOnly.indexOf("audio") < 0) {
                    val score = scoreMp4Candidate(pathOnly)
                    if (score > bestScore) {
                        bestScore = score
                        bestCandidate = candidate
                    }
                }
            }
            pos = closeIdx + 10
        }
        val chosen = bestCandidate ?: return null
        return resolveRelativeUrl(chosen, manifestUrl)
    }

    private fun decodeXmlAmp(raw: String): String {
        val j = raw as java.lang.String
        if (j.indexOf("&amp;") < 0) return raw
        val sb = StringBuilder(j.length)
        var i = 0
        val len = j.length
        while (i < len) {
            if (i + 5 <= len && j.startsWith("&amp;", i)) {
                sb.append('&')
                i += 5
            } else {
                sb.append(j[i])
                i++
            }
        }
        return sb.toString()
    }

    private fun scoreMp4Candidate(lowerPath: java.lang.String): Int {
        val slash = lowerPath.lastIndexOf('/'.code)
        val fileName = if (slash >= 0) lowerPath.substring(slash + 1) as java.lang.String else lowerPath
        var maxNum = -1
        var cur = 0
        var inDigits = false
        var i = 0
        val len = fileName.length
        while (i < len) {
            val c = fileName[i]
            if (c in '0'..'9') {
                if (!inDigits) {
                    inDigits = true
                    cur = c - '0'
                } else if (cur <= 10000) {
                    cur = cur * 10 + (c - '0')
                }
            } else if (inDigits) {
                if (cur in 1..10000 && cur > maxNum) {
                    maxNum = cur
                }
                inDigits = false
                cur = 0
            }
            i++
        }
        if (inDigits && cur in 1..10000 && cur > maxNum) {
            maxNum = cur
        }
        return if (maxNum > 0) maxNum else 1
    }

    private fun resolveRelativeUrl(candidate: String, manifestUrl: String?): String? {
        val cLower = (candidate as java.lang.String).toLowerCase(Locale.ROOT) as java.lang.String
        if (cLower.startsWith("http://") || cLower.startsWith("https://")) {
            return candidate
        }
        if (manifestUrl == null) return null
        var base = (manifestUrl as java.lang.String).trim() as java.lang.String
        val qIdx = base.indexOf('?'.code)
        if (qIdx >= 0) base = base.substring(0, qIdx) as java.lang.String
        val hIdx = base.indexOf('#'.code)
        if (hIdx >= 0) base = base.substring(0, hIdx) as java.lang.String
        if ((candidate as java.lang.String).startsWith("/")) {
            val schemeIdx = base.indexOf("://")
            if (schemeIdx < 0) return null
            val pathSlash = base.indexOf('/'.code, schemeIdx + 3)
            val origin = if (pathSlash >= 0) base.substring(0, pathSlash) else base.toString()
            return origin + candidate
        }
        val lastSlash = base.lastIndexOf('/'.code)
        if (lastSlash < 0) return null
        return base.substring(0, lastSlash + 1) + candidate
    }

    private fun hexDigit(c: Char): Int {
        return when {
            c in '0'..'9' -> c - '0'
            c in 'a'..'f' -> c - 'a' + 10
            c in 'A'..'F' -> c - 'A' + 10
            else -> -1
        }
    }

    @JvmStatic
    fun parseTempToken(json: String?): String? {
        if (json == null) return null
        return extractJsonString(json, "token", 0, json.length)
    }

    @JvmStatic
    fun parseGifResponse(json: String?): GifInfo? {
        if (json == null) return null
        val j = json as java.lang.String
        val urlsIdx = j.indexOf("\"urls\"")
        if (urlsIdx < 0) return null
        val objStart = j.indexOf('{'.code, urlsIdx + 6)
        if (objStart < 0) return null
        val objEnd = findMatchingBrace(j, objStart)
        if (objEnd < 0) return null

        val hd = extractJsonString(json, "hd", objStart, objEnd + 1)
        val sd = extractJsonString(json, "sd", objStart, objEnd + 1)
        if (hd == null && sd == null) return null

        val hasAudio = extractJsonBoolean(json, "hasAudio", 0, j.length, true)
        return GifInfo(hd, sd, hasAudio)
    }

    private fun findMatchingBrace(j: java.lang.String, start: Int): Int {
        var depth = 0
        var inString = false
        var escaped = false
        var i = start
        val len = j.length
        while (i < len) {
            val c = j[i]
            if (inString) {
                if (escaped) {
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    inString = false
                }
            } else {
                if (c == '"') {
                    inString = true
                } else if (c == '{') {
                    depth++
                } else if (c == '}') {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return -1
    }

    private fun extractJsonString(json: String, key: String, from: Int, to: Int): String? {
        val j = json as java.lang.String
        val needle = "\"" + key + "\""
        var pos = from
        while (pos < to) {
            val idx = j.indexOf(needle, pos)
            if (idx < 0 || idx >= to) return null
            var cur = idx + needle.length
            while (cur < to && isWs(j[cur])) cur++
            if (cur >= to || j[cur] != ':') {
                pos = idx + needle.length
                continue
            }
            cur++
            while (cur < to && isWs(j[cur])) cur++
            if (cur >= to || j[cur] != '"') return null
            cur++
            val sb = StringBuilder(64)
            var escaped = false
            while (cur < to) {
                val c = j[cur]
                if (escaped) {
                    when (c) {
                        '\\' -> sb.append('\\')
                        '/' -> sb.append('/')
                        '"' -> sb.append('"')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (cur + 4 < to) {
                                val h1 = hexDigit(j[cur + 1])
                                val h2 = hexDigit(j[cur + 2])
                                val h3 = hexDigit(j[cur + 3])
                                val h4 = hexDigit(j[cur + 4])
                                if (h1 >= 0 && h2 >= 0 && h3 >= 0 && h4 >= 0) {
                                    sb.append(((h1 shl 12) or (h2 shl 8) or (h3 shl 4) or h4).toChar())
                                    cur += 4
                                } else {
                                    sb.append('u')
                                }
                            } else {
                                sb.append('u')
                            }
                        }
                        else -> sb.append(c)
                    }
                    escaped = false
                } else if (c == '\\') {
                    escaped = true
                } else if (c == '"') {
                    val out = sb.toString()
                    return if ((out as java.lang.String).length > 0) out else null
                } else {
                    sb.append(c)
                }
                cur++
            }
            return null
        }
        return null
    }

    private fun extractJsonBoolean(json: String, key: String, from: Int, to: Int, defaultVal: Boolean): Boolean {
        val j = json as java.lang.String
        val needle = "\"" + key + "\""
        var pos = from
        while (pos < to) {
            val idx = j.indexOf(needle, pos)
            if (idx < 0 || idx >= to) return defaultVal
            var cur = idx + needle.length
            while (cur < to && isWs(j[cur])) cur++
            if (cur >= to || j[cur] != ':') {
                pos = idx + needle.length
                continue
            }
            cur++
            while (cur < to && isWs(j[cur])) cur++
            if (cur + 4 <= to && j.startsWith("true", cur)) return true
            if (cur + 5 <= to && j.startsWith("false", cur)) return false
            return defaultVal
        }
        return defaultVal
    }

    private fun isWs(c: Char): Boolean = c == ' ' || c == '\t' || c == '\n' || c == '\r'
}

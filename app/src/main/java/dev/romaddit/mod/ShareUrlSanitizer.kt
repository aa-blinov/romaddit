package dev.romaddit.mod

import java.util.Arrays
import java.util.HashSet
import java.util.Locale

/**
 * Pure-JVM URL sanitizer that strips Reddit tracking parameters from shared links
 * while preserving meaningful parameters (such as context, t, sort, q) and fragments.
 * Uses only java.* APIs so injected bytecode never depends on host R8-shrunk kotlin-stdlib.
 */
object ShareUrlSanitizer {
    private val TRACKING_EXACT_KEYS: Set<String> = HashSet(
        Arrays.asList(
            "share_id",
            "rdt",
            "ref",
            "ref_source",
            "ref_campaign",
            "ref_share",
            "p",
            "correlation_id",
            "sh",
            "st"
        )
    )

    fun sanitize(rawUrl: String): String {
        val trimmed = (rawUrl as java.lang.String).trim()
        if (trimmed.isEmpty()) return rawUrl
        val lower = (trimmed as java.lang.String).toLowerCase(Locale.ROOT)
        if (!(lower as java.lang.String).startsWith("http://") && !lower.startsWith("https://")) {
            return rawUrl
        }

        val jTrimmed = trimmed as java.lang.String
        val qIdx = jTrimmed.indexOf('?'.code)
        if (qIdx < 0) return rawUrl

        val hashIdx = jTrimmed.indexOf('#'.code, qIdx)
        val base = jTrimmed.substring(0, qIdx)
        val query = if (hashIdx >= 0) jTrimmed.substring(qIdx + 1, hashIdx) else jTrimmed.substring(qIdx + 1)
        val fragment = if (hashIdx >= 0) jTrimmed.substring(hashIdx) else ""

        if (query.isEmpty()) return base + fragment

        val jQuery = query as java.lang.String
        val qLen = jQuery.length
        val kept = ArrayList<String>(4)
        var changed = false
        var start = 0
        while (start <= qLen) {
            val ampIdx = jQuery.indexOf('&'.code, start)
            val end = if (ampIdx >= 0) ampIdx else qLen
            val part = jQuery.substring(start, end)
            if (part.isEmpty()) {
                changed = true
            } else {
                val jPart = part as java.lang.String
                val eqIdx = jPart.indexOf('='.code)
                val keyRaw = if (eqIdx >= 0) jPart.substring(0, eqIdx) else part
                val key = (keyRaw as java.lang.String).toLowerCase(Locale.ROOT)
                if (isTrackingParam(key)) {
                    changed = true
                } else {
                    kept.add(part)
                }
            }
            if (ampIdx < 0) break
            start = ampIdx + 1
        }

        if (!changed) return rawUrl
        if (kept.isEmpty()) return base + fragment

        val sb = StringBuilder(base.length + query.length + fragment.length + 1)
        sb.append(base).append('?')
        var i = 0
        val sz = kept.size
        while (i < sz) {
            if (i > 0) sb.append('&')
            sb.append(kept[i])
            i++
        }
        sb.append(fragment)
        return sb.toString()
    }

    internal fun isTrackingParam(lowerKey: String): Boolean {
        if ((lowerKey as java.lang.String).startsWith("utm_")) return true
        return TRACKING_EXACT_KEYS.contains(lowerKey)
    }
}

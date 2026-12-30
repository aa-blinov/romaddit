package dev.romaddit.mod

import java.util.Arrays
import java.util.HashSet
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-JVM matcher for Reddit EventKit, ad pixel, and third-party analytics endpoints.
 * Keeps a strict allowlist of core API and media hosts checked before any block rule.
 * Uses only java.* APIs so injected bytecode never depends on host R8-shrunk kotlin-stdlib.
 */
object TelemetryUrlFilter {
    private const val HOST_ALLOW = 1
    private const val HOST_BLOCK = 2
    private const val HOST_REDDIT_CHECK_PATH = 3
    private const val MAX_HOST_CACHE = 256

    private val hostCache = ConcurrentHashMap<String, Int>(64)

    private val ALLOWLIST_HOSTS: Set<String> = HashSet(
        Arrays.asList(
            "gql.reddit.com",
            "gql-fed.reddit.com",
            "oauth.reddit.com",
            "i.redd.it",
            "v.redd.it",
            "preview.redd.it",
            "external-preview.redd.it",
            "styles.redditmedia.com",
            "www.redditstatic.com",
            "matrix.redditspace.com"
        )
    )

    private val BLOCKED_EXACT_HOSTS: Set<String> = HashSet(
        Arrays.asList(
            "events.redditmedia.com",
            "e.reddit.com",
            "alb.reddit.com",
            "w3-reporting.reddit.com",
            "pixel.redditmedia.com",
            "error-tracking.reddit.com",
            "app-measurement.com",
            "firebaselogging-pa.googleapis.com",
            "crashlyticsreports-pa.googleapis.com",
            "adservice.google.com",
            "stats.g.doubleclick.net",
            "analytics.google.com",
            "pagead2.googlesyndication.com"
        )
    )

    private val BLOCKED_HOST_SUFFIXES: Array<String> = arrayOf(
        ".events.redditmedia.com",
        ".app-measurement.com",
        ".appsflyersdk.com",
        ".appsflyer.com",
        ".branch.io",
        ".doubleclick.net",
        ".googlesyndication.com",
        ".googleadservices.com"
    )

    private val BLOCKED_ROOT_HOSTS: Set<String> = HashSet(
        Arrays.asList(
            "appsflyersdk.com",
            "appsflyer.com",
            "branch.io",
            "doubleclick.net",
            "googlesyndication.com",
            "googleadservices.com"
        )
    )

    private val BLOCKED_REDDIT_PATHS: Array<String> = arrayOf(
        "/api/v1/event",
        "/events/v1",
        "/events/v2",
        "/api/v1/pixel",
        "/pixel/",
        "/v1/events"
    )

    fun isTelemetryUrl(url: String): Boolean {
        val jUrl = (url as java.lang.String).trim() as java.lang.String
        val schemeEnd = jUrl.indexOf("://")
        if (schemeEnd < 0) return false
        val afterScheme = schemeEnd + 3
        val pathStart = jUrl.indexOf('/'.code, afterScheme)
        val queryStart = jUrl.indexOf('?'.code, afterScheme)
        val hashStart = jUrl.indexOf('#'.code, afterScheme)

        var authorityEnd = jUrl.length
        if (pathStart >= 0 && pathStart < authorityEnd) authorityEnd = pathStart
        if (queryStart >= 0 && queryStart < authorityEnd) authorityEnd = queryStart
        if (hashStart >= 0 && hashStart < authorityEnd) authorityEnd = hashStart

        var authority = jUrl.substring(afterScheme, authorityEnd) as java.lang.String
        val atIdx = authority.lastIndexOf('@'.code)
        if (atIdx >= 0) authority = authority.substring(atIdx + 1) as java.lang.String
        val colonIdx = authority.indexOf(':'.code)
        if (colonIdx >= 0) authority = authority.substring(0, colonIdx) as java.lang.String
        val host = authority.toString()
        if (host.isEmpty()) return false

        val path = if (pathStart >= 0) {
            var pEnd = jUrl.length
            if (queryStart >= pathStart && queryStart < pEnd) pEnd = queryStart
            if (hashStart >= pathStart && hashStart < pEnd) pEnd = hashStart
            jUrl.substring(pathStart, pEnd)
        } else {
            "/"
        }
        return isTelemetryHostAndPath(host, path)
    }

    fun isTelemetryHostAndPath(host: String, path: String): Boolean {
        if (host.isEmpty()) return false
        var decision = hostCache[host]
        if (decision == null) {
            decision = classifyHost(host)
            if (hostCache.size < MAX_HOST_CACHE) {
                hostCache[host] = decision
            }
        }
        if (decision == HOST_ALLOW) return false
        if (decision == HOST_BLOCK) return true
        val normalizedPath = if (path.isEmpty()) "/" else normalizeLower(path)
        val jPath = normalizedPath as java.lang.String
        var j = 0
        while (j < BLOCKED_REDDIT_PATHS.size) {
            if (jPath.startsWith(BLOCKED_REDDIT_PATHS[j])) return true
            j++
        }
        return false
    }

    private fun classifyHost(host: String): Int {
        val normalizedHost = normalizeLower(host)
        if (normalizedHost.isEmpty()) return HOST_ALLOW
        if (ALLOWLIST_HOSTS.contains(normalizedHost)) return HOST_ALLOW
        if (BLOCKED_EXACT_HOSTS.contains(normalizedHost) || BLOCKED_ROOT_HOSTS.contains(normalizedHost)) {
            return HOST_BLOCK
        }
        val jHost = normalizedHost as java.lang.String
        var i = 0
        while (i < BLOCKED_HOST_SUFFIXES.size) {
            if (jHost.endsWith(BLOCKED_HOST_SUFFIXES[i])) return HOST_BLOCK
            i++
        }
        val isRedditHost = normalizedHost == "reddit.com" || jHost.endsWith(".reddit.com") ||
            normalizedHost == "redditmedia.com" || jHost.endsWith(".redditmedia.com")
        return if (isRedditHost) HOST_REDDIT_CHECK_PATH else HOST_ALLOW
    }

    private fun normalizeLower(value: String): String {
        val len = value.length
        var i = 0
        while (i < len) {
            val c = value[i]
            if (c in 'A'..'Z') {
                return (value as java.lang.String).toLowerCase(Locale.ROOT)
            }
            i++
        }
        return value
    }
}

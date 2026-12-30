package dev.romaddit.mod

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TelemetryUrlFilterTest {
    @Test
    fun blocksRedditTelemetryAndThirdPartyTrackers() {
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://events.redditmedia.com/v1/events"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://e.reddit.com/events"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://alb.reddit.com/cr?z=1"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://w3-reporting.reddit.com/reports"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://pixel.redditmedia.com/pixel/of_destiny.png"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://error-tracking.reddit.com/api/1/store/"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://www.reddit.com/api/v1/event"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://www.reddit.com/events/v2"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://www.reddit.com/api/v1/pixel/impression"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://app-measurement.com/a"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://firebaselogging-pa.googleapis.com/v1/firelog/legacy/batchlog"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://crashlyticsreports-pa.googleapis.com/v1/firelog/legacy/batchlog"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://cdn.appsflyersdk.com/api/v6"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://api2.branch.io/v1/open"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://stats.g.doubleclick.net/r/collect"))
        assertTrue(TelemetryUrlFilter.isTelemetryUrl("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js"))
    }

    @Test
    fun allowsCoreRedditApiAndMediaHosts() {
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://gql.reddit.com/"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://gql-fed.reddit.com/"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://oauth.reddit.com/api/v1/me"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://i.redd.it/abc123.jpg"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://v.redd.it/xyz/HLSPlaylist.m3u8"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://preview.redd.it/img.png"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://www.reddit.com/r/android/"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://matrix.redditspace.com/_matrix/client/v3/sync"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://firebaseinstallations.googleapis.com/v1/projects/p/installations"))
    }

    @Test
    fun allowsAuthenticationAndPlayIntegrityEndpoints() {
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://www.reddit.com/api/v1/access_token"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://oauth.reddit.com/api/v1/access_token"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://accounts.google.com/o/oauth2/token"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://play.googleapis.com/generate_nonce"))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("https://www.googleapis.com/androidcheck/v1/attestations/attest"))
    }

    @Test
    fun matchesHostAndPathDirectly() {
        assertTrue(TelemetryUrlFilter.isTelemetryHostAndPath("events.redditmedia.com", "/v1/events"))
        assertTrue(TelemetryUrlFilter.isTelemetryHostAndPath("EVENTS.REDDITMEDIA.COM", "/V1/EVENTS"))
        assertTrue(TelemetryUrlFilter.isTelemetryHostAndPath("cdn.appsflyersdk.com", "/api/v6"))
        assertTrue(TelemetryUrlFilter.isTelemetryHostAndPath("www.reddit.com", "/API/V1/EVENT"))
        assertFalse(TelemetryUrlFilter.isTelemetryHostAndPath("gql.reddit.com", "/api/v1/event"))
        assertFalse(TelemetryUrlFilter.isTelemetryHostAndPath("GQL-FED.REDDIT.COM", "/"))
        assertFalse(TelemetryUrlFilter.isTelemetryHostAndPath("www.reddit.com", "/r/androiddev/"))
        assertFalse(TelemetryUrlFilter.isTelemetryHostAndPath("", "/events/v1"))
    }

    @Test
    fun ignoresMalformedInputs() {
        assertFalse(TelemetryUrlFilter.isTelemetryUrl(""))
        assertFalse(TelemetryUrlFilter.isTelemetryUrl("not-a-url"))
    }

    @Test
    fun cachesHostDecisionsConsistentlyAcrossRepeatedCalls() {
        repeat(3) {
            assertFalse(TelemetryUrlFilter.isTelemetryHostAndPath("gql.reddit.com", "/api/v1/event"))
            assertTrue(TelemetryUrlFilter.isTelemetryHostAndPath("events.redditmedia.com", "/anything"))
            assertTrue(TelemetryUrlFilter.isTelemetryHostAndPath("www.reddit.com", "/api/v1/event"))
            assertFalse(TelemetryUrlFilter.isTelemetryHostAndPath("www.reddit.com", "/r/android/"))
            assertFalse(TelemetryUrlFilter.isTelemetryHostAndPath("example.org", "/api/v1/event"))
        }
    }
}

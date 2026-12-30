package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.util.Base64

class BrowserAuthParserTest {
    private fun encodeB64Url(text: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(text.toByteArray(StandardCharsets.UTF_8))

    private fun makeJwt(payloadJson: String): String =
        "${encodeB64Url("{\"alg\":\"RS256\"}")}.${encodeB64Url(payloadJson)}.sig_value"

    @Test
    fun extractCookieFindsValuesWithWhitespaceAndIgnoresMissing() {
        val header = "loid=00001;  reddit_session=abc%2B123 ; token_v2=header.payload.sig; empty="
        assertEquals("abc%2B123", BrowserAuthParser.extractCookie(header, "reddit_session"))
        assertEquals("header.payload.sig", BrowserAuthParser.extractCookie(header, "token_v2"))
        assertEquals("00001", BrowserAuthParser.extractCookie(header, "loid"))
        assertNull(BrowserAuthParser.extractCookie(header, "empty"))
        assertNull(BrowserAuthParser.extractCookie(header, "missing"))
        assertNull(BrowserAuthParser.extractCookie(null, "token_v2"))
    }

    @Test
    fun parseJwtInfoDistinguishesAuthenticatedAndAnonymousTokens() {
        val authJwt = makeJwt("{\"sub\":\"t2_mockuser\",\"exp\":1900000000,\"iss\":\"reddit\"}")
        val authInfo = BrowserAuthParser.parseJwtInfo(authJwt)
        assertNotNull(authInfo)
        assertEquals("t2_mockuser", authInfo!!.sub)
        assertEquals(1900000000L, authInfo.exp)
        assertTrue(authInfo.isAuthenticatedUser)

        val loidJwt = makeJwt("{\"sub\":\"loid\",\"loid\":\"00000000abc\",\"exp\":1900000000}")
        val loidInfo = BrowserAuthParser.parseJwtInfo(loidJwt)
        assertNotNull(loidInfo)
        assertEquals("loid", loidInfo!!.sub)
        assertFalse(loidInfo.isAuthenticatedUser)

        assertFalse(BrowserAuthParser.isThreePartJwt("opaque_mock_bearer_token_123456"))
        assertNull(BrowserAuthParser.parseJwtInfo("opaque_mock_bearer_token_123456"))
        assertNull(BrowserAuthParser.parseJwtInfo("a.b"))
    }

    @Test
    fun extractJsonStringParsesMeResponse() {
        val meJson = "{\"id\":\"abc123\",\"name\":\"test_redditor\",\"verified\":true}"
        assertEquals("abc123", BrowserAuthParser.extractJsonString(meJson, "id"))
        assertEquals("test_redditor", BrowserAuthParser.extractJsonString(meJson, "name"))
        assertNull(BrowserAuthParser.extractJsonString(meJson, "missing"))
    }

    @Test
    fun isLocalMockUrlDetectsLoopbackHostsOnly() {
        assertTrue(BrowserAuthParser.isLocalMockUrl("http://10.0.2.2:18080/login"))
        assertTrue(BrowserAuthParser.isLocalMockUrl("http://127.0.0.1:9000/login"))
        assertTrue(BrowserAuthParser.isLocalMockUrl("http://localhost:8080/login"))
        assertFalse(BrowserAuthParser.isLocalMockUrl("https://www.reddit.com/login/"))
        assertFalse(BrowserAuthParser.isLocalMockUrl(null))
    }

    @Test
    fun isAuthPageUrlDetectsLoginAndRegisterPaths() {
        assertTrue(BrowserAuthParser.isAuthPageUrl("https://www.reddit.com/login/"))
        assertTrue(BrowserAuthParser.isAuthPageUrl("https://www.reddit.com/register?foo=1"))
        assertFalse(BrowserAuthParser.isAuthPageUrl("https://www.reddit.com/"))
        assertFalse(BrowserAuthParser.isAuthPageUrl("http://10.0.2.2:18080/done"))
    }
}

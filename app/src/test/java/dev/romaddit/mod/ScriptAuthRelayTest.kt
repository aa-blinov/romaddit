package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ScriptAuthRelayTest {
    @Test
    fun parsesUrlEncodedFormValues() {
        val body = "identifier=user%2Btag%40example.com&password=p%40ss%26word&recaptcha_token=abc"
        assertEquals("user+tag@example.com", ScriptAuthRelay.formValue(body, "identifier"))
        assertEquals("p@ss&word", ScriptAuthRelay.formValue(body, "password"))
        assertNull(ScriptAuthRelay.formValue(body, "missing"))
    }

    @Test
    fun buildsPasswordGrantForm() {
        assertEquals(
            "grant_type=password&username=a%2Bb%40x.com&password=p%3D1",
            ScriptAuthRelay.buildTokenForm("a+b@x.com", "p=1")
        )
    }

    @Test
    fun buildsBasicAuthorizationHeader() {
        assertEquals("Basic Y2xpZW50OnNlY3JldA==", ScriptAuthRelay.basicHeader("client", "secret"))
    }

    @Test
    fun parsesTokenResponseAndSynthesizesHostPayloads() {
        val token = ScriptAuthRelay.parseTokenJson(
            "{\"access_token\":\"tok_123\",\"expires_in\":3600,\"refresh_token\":\"ref\"}",
            "t2_abc"
        )
        assertNotNull(token)
        assertEquals("tok_123", token!!.accessToken)
        assertEquals(3600, token.expiresIn)
        assertEquals("t2_abc", token.userId)

        val login = ScriptAuthRelay.loginSuccessJson(token.userId)
        assertEquals("t2_abc", ScriptAuthRelay.jsonStringField(login, "userId"))
        val access = ScriptAuthRelay.accessTokenSuccessJson("tok_123", 3600, token.issuedAtSeconds + 3600)
        assertEquals("tok_123", ScriptAuthRelay.jsonStringField(access, "access_token"))
        assertEquals(3600, ScriptAuthRelay.jsonIntField(access, "expires_in", 0))
    }

    @Test
    fun rejectsTokenResponseWithoutAccessToken() {
        assertNull(ScriptAuthRelay.parseTokenJson("{\"error\":\"unauthorized_client\"}", ""))
    }
}

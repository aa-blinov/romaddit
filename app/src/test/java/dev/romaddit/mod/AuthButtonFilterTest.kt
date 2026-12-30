package dev.romaddit.mod

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthButtonFilterTest {
    @Test
    fun hidesNonEmailAuthDrawables() {
        assertTrue(AuthButtonFilter.shouldHideDrawableName("logo_googleg_18dp"))
        assertTrue(AuthButtonFilter.shouldHideDrawableName("icon_phone"))
        assertTrue(AuthButtonFilter.shouldHideDrawableName("icon_phone_fill_light"))
        assertTrue(AuthButtonFilter.shouldHideDrawableName("icon_key"))
        assertTrue(AuthButtonFilter.shouldHideDrawableName("icon_key_fill"))
        assertTrue(AuthButtonFilter.shouldHideDrawableName("logo_apple_dark"))
        assertTrue(AuthButtonFilter.shouldHideDrawableName("LOGO_GOOGLEG_18DP"))
    }

    @Test
    fun keepsEmailAndMagicLinkDrawables() {
        assertFalse(AuthButtonFilter.shouldHideDrawableName("icon_user"))
        assertFalse(AuthButtonFilter.shouldHideDrawableName("mail_icon_light"))
        assertFalse(AuthButtonFilter.shouldHideDrawableName("icon_link"))
        assertFalse(AuthButtonFilter.shouldHideDrawableName("icon_message"))
        assertFalse(AuthButtonFilter.shouldHideDrawableName("icon_keyboard"))
        assertFalse(AuthButtonFilter.shouldHideDrawableName(null))
        assertFalse(AuthButtonFilter.shouldHideDrawableName(""))
    }

    @Test
    fun labelFallbackMatchesNonEmailProvidersOnly() {
        assertTrue(AuthButtonFilter.shouldHideLabel("Continue with Google"))
        assertTrue(AuthButtonFilter.shouldHideLabel("Continue with Phone Number"))
        assertTrue(AuthButtonFilter.shouldHideLabel("\u041f\u0440\u043e\u0434\u043e\u043b\u0436\u0438\u0442\u044c \u0441 \u0442\u0435\u043b\u0435\u0444\u043e\u043d\u043e\u043c"))
        assertTrue(AuthButtonFilter.shouldHideLabel("Sign in with Apple"))
        assertTrue(AuthButtonFilter.shouldHideLabel("Continue with Passkey"))
        assertTrue(AuthButtonFilter.shouldHideLabel("\u0412\u043e\u0439\u0442\u0438 \u0447\u0435\u0440\u0435\u0437 \u043a\u043b\u044e\u0447 \u0434\u043e\u0441\u0442\u0443\u043f\u0430"))
        assertFalse(AuthButtonFilter.shouldHideLabel("Use Email or Username"))
        assertFalse(AuthButtonFilter.shouldHideLabel("Continue with Email"))
        assertFalse(AuthButtonFilter.shouldHideLabel("Email me a login link"))
        assertFalse(AuthButtonFilter.shouldHideLabel("Continue with Reddit"))
        assertFalse(AuthButtonFilter.shouldHideLabel(null))
    }
}

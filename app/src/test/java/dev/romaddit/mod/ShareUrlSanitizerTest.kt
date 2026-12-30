package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Test

class ShareUrlSanitizerTest {
    @Test
    fun stripsTrackingParamsAndPreservesMeaningfulParams() {
        val raw = "https://www.reddit.com/r/android/comments/abc123/post/?utm_source=share&utm_medium=android_app&utm_name=androidcss&utm_term=1&utm_content=1&share_id=xyz&context=3&t=42#comment"
        assertEquals(
            "https://www.reddit.com/r/android/comments/abc123/post/?context=3&t=42#comment",
            ShareUrlSanitizer.sanitize(raw)
        )
    }

    @Test
    fun removesQueryDelimiterWhenOnlyTrackingParamsRemain() {
        val raw = "https://www.reddit.com/r/kotlin/comments/123/?utm_source=share&rdt=9999&p=1&ref_share=abc"
        assertEquals(
            "https://www.reddit.com/r/kotlin/comments/123/",
            ShareUrlSanitizer.sanitize(raw)
        )
    }

    @Test
    fun preservesCleanAndNonHttpUrls() {
        val clean = "https://www.reddit.com/r/android/?sort=top"
        assertEquals(clean, ShareUrlSanitizer.sanitize(clean))

        val nonHttp = "reddit://r/android?utm_source=share"
        assertEquals(nonHttp, ShareUrlSanitizer.sanitize(nonHttp))

        val empty = ""
        assertEquals(empty, ShareUrlSanitizer.sanitize(empty))
    }

    @Test
    fun handlesFragmentOnlyAndTrailingQuestionMark() {
        assertEquals(
            "https://www.reddit.com/r/test/#top",
            ShareUrlSanitizer.sanitize("https://www.reddit.com/r/test/?#top")
        )
    }
}

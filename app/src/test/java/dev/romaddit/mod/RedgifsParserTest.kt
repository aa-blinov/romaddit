package dev.romaddit.mod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RedgifsParserTest {
    @Test
    fun detectsRedgifsDomain() {
        assertTrue(RedgifsParser.isRedgifsDomain("redgifs"))
        assertTrue(RedgifsParser.isRedgifsDomain("www.RedGifs.com"))
        assertTrue(RedgifsParser.isRedgifsDomain("https://v3.redgifs.com/watch/example"))
        assertFalse(RedgifsParser.isRedgifsDomain("v.redd.it"))
        assertFalse(RedgifsParser.isRedgifsDomain(null))
    }

    @Test
    fun extractsSlugsFromPathsAndUrls() {
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("/watch/ShinyBlueFox"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("/ifr/shinybluefox?autoplay=1#top"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("https://www.redgifs.com/watch/ShinyBlueFox/"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("https://thumbs4.redgifs.com/ShinyBlueFox-mobile.mp4"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("https://media.redgifs.com/ShinyBlueFox-silent.mp4?expires=123"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("https://media.redgifs.com/ShinyBlueFox-hd.webm"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("https://thumbs4.redgifs.com/ShinyBlueFox-sd.gif"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("https://thumbs4.redgifs.com/ShinyBlueFox-poster.jpg"))
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromPathOrUrl("https://thumbs4.redgifs.com/ShinyBlueFox-large.jpeg"))
        assertNull(RedgifsParser.extractSlugFromPathOrUrl(""))
        assertNull(RedgifsParser.extractSlugFromPathOrUrl("/a"))
        assertEquals("925766104934621658", RedgifsParser.extractSlugFromPathOrUrl("/watch/925766104934621658"))
        assertNull(RedgifsParser.extractSlugFromPathOrUrl("/watch/12345"))
    }

    @Test
    fun roundTripsSentinelUrl() {
        val sentinel = RedgifsParser.buildSentinelUrl("shinybluefox")
        assertEquals("https://api.redgifs.com/romaddit-resolve/shinybluefox.mp4", sentinel)
        assertEquals("shinybluefox", RedgifsParser.extractSlugFromSentinel(sentinel))
        assertNull(RedgifsParser.extractSlugFromSentinel("https://v.redd.it/abc/DASH_720.mp4"))
    }

    @Test
    fun parsesTempTokenAndGifJson() {
        val tokenJson = """{"token":"abc.def.ghi","addr":"1.2.3.4"}"""
        assertEquals("abc.def.ghi", RedgifsParser.parseTempToken(tokenJson))

        val gifJson = """
            {"gif":{"id":"shinybluefox","hasAudio":true,"urls":{"hd":"https:\/\/media.redgifs.com\/ShinyBlueFox.mp4","sd":"https:\/\/media.redgifs.com\/ShinyBlueFox-mobile.mp4"}}}
        """.trimIndent()
        val info = RedgifsParser.parseGifResponse(gifJson)
        assertNotNull(info)
        assertTrue(info!!.hasAudio)
        assertEquals("https://media.redgifs.com/ShinyBlueFox.mp4", info.hdUrl)
        assertEquals("https://media.redgifs.com/ShinyBlueFox-mobile.mp4", info.sdUrl)
        assertEquals("https://media.redgifs.com/ShinyBlueFox.mp4", info.bestUrl())

        val silentJson = """{"gif":{"hasAudio":false,"urls":{"sd":"https://media.redgifs.com/Clip-mobile.mp4"}}}"""
        val silent = RedgifsParser.parseGifResponse(silentJson)
        assertNotNull(silent)
        assertFalse(silent!!.hasAudio)
        assertEquals("https://media.redgifs.com/Clip-mobile.mp4", silent.bestUrl())

        val unicodeJson = """{"gif":{"hasAudio":true,"urls":{"hd":"https://media.redgifs.com/Signed.mp4?a=1\u0026b=2"}}}"""
        val unicode = RedgifsParser.parseGifResponse(unicodeJson)
        assertNotNull(unicode)
        assertEquals("https://media.redgifs.com/Signed.mp4?a=1&b=2", unicode!!.bestUrl())
    }

    @Test
    fun detectsDashManifestUrls() {
        assertTrue(RedgifsParser.isDashManifestUrl("https://v.redd.it/abc/DASHPlaylist.mpd"))
        assertTrue(RedgifsParser.isDashManifestUrl("https://v.redd.it/abc/DASHPlaylist.MPD?a=123#frag"))
        assertFalse(RedgifsParser.isDashManifestUrl("https://v.redd.it/abc/DASH_720.mp4?source=fallback"))
        assertFalse(RedgifsParser.isDashManifestUrl(null))
    }

    @Test
    fun extractsBestNonAudioMp4FromDashManifest() {
        val relativeMpd = """
            <MPD>
              <Period>
                <AdaptationSet contentType="video">
                  <Representation id="1"><BaseURL>CMAF_360.mp4</BaseURL></Representation>
                  <Representation id="2"><BaseURL>CMAF_720.mp4</BaseURL></Representation>
                  <Representation id="3"><BaseURL>DASH_480.mp4</BaseURL></Representation>
                </AdaptationSet>
                <AdaptationSet contentType="audio">
                  <Representation id="4"><BaseURL>CMAF_AUDIO_1280.mp4</BaseURL></Representation>
                  <Representation id="5"><BaseURL>DASH_audio.mp4</BaseURL></Representation>
                </AdaptationSet>
              </Period>
            </MPD>
        """.trimIndent()
        assertEquals(
            "https://v.redd.it/xyz/CMAF_720.mp4",
            RedgifsParser.extractMp4FromDashManifest(relativeMpd, "https://v.redd.it/xyz/DASHPlaylist.mpd?a=1&f=sd")
        )

        val absoluteMpd = """
            <MPD><Period><AdaptationSet>
              <Representation><BaseURL>https://v.redd.it/xyz/DASH_1080.mp4?sig=a&amp;exp=9</BaseURL></Representation>
            </AdaptationSet></Period></MPD>
        """.trimIndent()
        assertEquals(
            "https://v.redd.it/xyz/DASH_1080.mp4?sig=a&exp=9",
            RedgifsParser.extractMp4FromDashManifest(absoluteMpd, "https://v.redd.it/xyz/DASHPlaylist.mpd")
        )

        val rootRelativeMpd = """<MPD><BaseURL>/xyz/DASH_480.mp4</BaseURL></MPD>"""
        assertEquals(
            "https://v.redd.it/xyz/DASH_480.mp4",
            RedgifsParser.extractMp4FromDashManifest(rootRelativeMpd, "https://v.redd.it/abc/DASHPlaylist.mpd")
        )

        val audioOnlyMpd = """<MPD><BaseURL>DASH_audio.mp4</BaseURL><BaseURL>init.m4s</BaseURL></MPD>"""
        assertNull(RedgifsParser.extractMp4FromDashManifest(audioOnlyMpd, "https://v.redd.it/xyz/DASHPlaylist.mpd"))
        assertNull(RedgifsParser.extractMp4FromDashManifest("", "https://v.redd.it/xyz/DASHPlaylist.mpd"))
        assertNull(RedgifsParser.extractMp4FromDashManifest(null, "https://v.redd.it/xyz/DASHPlaylist.mpd"))
    }
}

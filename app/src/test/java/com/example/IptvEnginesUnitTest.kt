package com.example

import com.example.data.parser.M3uParser
import com.example.data.remote.XtreamApiClient
import com.example.security.UrlValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IptvEnginesUnitTest {

    @Test
    fun m3uParser_extractsLiveMoviesSeriesCountryAndRejectsUnsafeUrls() {
        val sampleM3u = """
            #EXTM3U url-tvg="https://epg.example.com/guide.xml.gz"
            #EXTINF:-1 tvg-id="mbc1.ar" tvg-logo="https://cdn.example.com/mbc1.png" group-title="SA | Entertainment",MBC 1 HD
            https://stream.example.com/live/mbc1/index.m3u8
            #EXTINF:-1 tvg-id="news.uk" tvg-country="UK" group-title="News",Sky News Live
            http://stream.example.com:8080/live/sky.ts
            #EXTINF:-1 tvg-logo="https://cdn.example.com/movie.jpg" group-title="VOD Arabic Movies",Desert Horizon 2025
            https://stream.example.com/movie/user/pass/101.mp4
            #EXTINF:-1 tvg-logo="https://cdn.example.com/series.jpg" group-title="Arabic Series",Al Hayba S02 E05
            https://stream.example.com/series/user/pass/205.mkv
            #EXTINF:-1 group-title="Malicious",Bad Link
            javascript:alert(1)
            #EXTINF:-1 group-title="Local",File Link
            file:///etc/passwd
        """.trimIndent()

        val result = M3uParser.parse(sampleM3u)

        assertEquals("https://epg.example.com/guide.xml.gz", result.epgUrl)
        assertEquals(2, result.channels.size)
        assertEquals("Saudi Arabia", result.channels[0].country)
        assertEquals("mbc1.ar", result.channels[0].epgChannelId)
        assertEquals("UK", result.channels[1].country)

        assertEquals(1, result.movies.size)
        assertEquals("2025", result.movies[0].year)

        assertEquals(1, result.episodes.size)
        assertEquals("Al Hayba", result.episodes[0].seriesName)
        assertEquals(2, result.episodes[0].seasonNumber)
        assertEquals(5, result.episodes[0].episodeNumber)
    }

    @Test
    fun urlValidator_validatesNormalizesAndRedactsSensitiveParams() {
        assertTrue(UrlValidator.isValidHttpUrl("https://tv.example.com/list.m3u8"))
        assertTrue(UrlValidator.isValidHttpUrl("http://panel.provider.com:8080/get.php"))
        assertFalse(UrlValidator.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(UrlValidator.isValidHttpUrl("file:///sdcard/list.m3u"))
        assertFalse(UrlValidator.isValidHttpUrl("http://bad.host/line\nbreak"))

        assertEquals("http://panel.test:8080", UrlValidator.normalizeServerUrl("panel.test:8080/"))
        assertEquals("https://panel.test", UrlValidator.normalizeServerUrl("https://panel.test/"))
        assertNull(UrlValidator.normalizeServerUrl("javascript:evil()"))

        val sanitized = UrlValidator.sanitizeForDisplay(
            "http://user:myPass@panel.test:8080/player_api.php?username=alice&password=secret123&action=get_live_streams"
        )
        assertFalse(sanitized.contains("secret123"))
        assertFalse(sanitized.contains("myPass"))
        assertTrue(sanitized.contains("action=get_live_streams"))
    }

    @Test
    fun xtreamApiClient_buildsValidPlayerApiAndXmltvUrls() {
        val client = XtreamApiClient()
        val apiUrl = client.buildPlayerApiUrl(
            baseUrl = "http://panel.test:8080",
            username = "demoUser",
            password = "demoPass",
            action = "get_live_streams"
        )
        assertTrue(apiUrl.startsWith("http://panel.test:8080/player_api.php?"))
        assertTrue(apiUrl.contains("username=demoUser"))
        assertTrue(apiUrl.contains("action=get_live_streams"))

        val xmltvUrl = client.buildXmltvUrl("http://panel.test:8080", "demoUser", "demoPass")
        assertTrue(xmltvUrl.startsWith("http://panel.test:8080/xmltv.php?"))
    }
}

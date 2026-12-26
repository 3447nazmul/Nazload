package com.nazneurallabs.nazload

import com.nazneurallabs.nazload.data.Urls
import com.nazneurallabs.nazload.data.formatSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlsTest {

    @Test
    fun extractFromShareText() {
        assertEquals(
            "https://youtu.be/abc123",
            Urls.extractFirstUrl("Watch this! https://youtu.be/abc123 via YouTube")
        )
        assertEquals(
            "https://www.tiktok.com/@user/video/123",
            Urls.extractFirstUrl("https://www.tiktok.com/@user/video/123.")
        )
        assertNull(Urls.extractFirstUrl("no link here"))
        assertNull(Urls.extractFirstUrl(null))
        assertNull(Urls.extractFirstUrl(""))
    }

    @Test
    fun browsableUrl() {
        assertEquals("https://m.youtube.com", Urls.toBrowsableUrl("m.youtube.com"))
        assertEquals(
            "https://www.google.com/search?q=lofi+beats",
            Urls.toBrowsableUrl("lofi beats")
        )
        assertEquals(
            "https://example.com/video",
            Urls.toBrowsableUrl("https://example.com/video")
        )
    }

    @Test
    fun siteLabels() {
        assertEquals("YouTube", Urls.siteLabel("https://m.youtube.com/watch?v=x"))
        assertEquals("YouTube", Urls.siteLabel("https://youtu.be/x"))
        assertEquals("TikTok", Urls.siteLabel("https://www.tiktok.com/@u/video/1"))
        assertEquals("Facebook", Urls.siteLabel("https://fb.watch/abc"))
        assertEquals("X", Urls.siteLabel("https://x.com/user/status/1"))
    }

    @Test
    fun sizeFormatting() {
        assertEquals("0 B", formatSize(0))
        assertEquals("512 B", formatSize(512))
        assertEquals("52.4 MB", formatSize(54_945_382))
        assertEquals("1.0 GB", formatSize(1_073_741_824))
    }

    @Test
    fun stripPlaylist() {
        assertEquals(
            "https://m.youtube.com/watch?v=abc123",
            Urls.stripPlaylistParams(
                "https://m.youtube.com/watch?v=abc123&list=RDabc123&index=3&start_radio=1"
            )
        )
        assertEquals(
            "https://www.tiktok.com/@u/video/1",
            Urls.stripPlaylistParams("https://www.tiktok.com/@u/video/1")
        )
    }

    @Test
    fun schemelessShortLinks() {
        assertEquals(
            "https://vt.tiktok.com/abc123/",
            Urls.extractFirstUrl("dekho vt.tiktok.com/abc123/ moja")
        )
        assertEquals(
            "https://youtu.be/xyz789",
            Urls.extractFirstUrl("youtu.be/xyz789")
        )
    }

    @Test
    fun privateHosts() {
        assertEquals(true, Urls.isPrivateHost("https://192.168.1.1/admin"))
        assertEquals(true, Urls.isPrivateHost("http://localhost:8080/x"))
        assertEquals(false, Urls.isPrivateHost("https://m.youtube.com/watch?v=x"))
    }

    @Test
    fun videoPageHeuristic() {
        assertEquals(true, Urls.isLikelyVideoPage("https://m.youtube.com/watch?v=x"))
        assertEquals(true, Urls.isLikelyVideoPage("https://m.youtube.com/shorts/abc"))
        assertEquals(false, Urls.isLikelyVideoPage("https://m.youtube.com/results?search_query=song"))
        assertEquals(false, Urls.isLikelyVideoPage("https://m.youtube.com/"))
        assertEquals(true, Urls.isLikelyVideoPage("https://www.tiktok.com/@u/video/123"))
        assertEquals(true, Urls.isLikelyVideoPage("https://www.instagram.com/reel/abc/"))
    }
}

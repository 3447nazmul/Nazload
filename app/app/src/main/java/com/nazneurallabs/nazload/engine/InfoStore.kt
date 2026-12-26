package com.nazneurallabs.nazload.engine

import android.content.Context
import android.webkit.CookieManager
import com.nazneurallabs.nazload.data.Urls
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.io.File

/**
 * Fetches and caches video info JSON. The browser prefetches when a
 * video page is detected, so tapping Download opens the quality
 * panel instantly from cache instead of waiting for extraction.
 */
object InfoStore {
    private val cache = LinkedHashMap<String, String>()
    private val inFlight = mutableSetOf<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun cached(url: String): String? =
        synchronized(cache) { cache[Urls.stripPlaylistParams(url)] }

    /** Background prefetch; no-op if cached or already fetching. */
    fun prefetch(context: Context, url: String) {
        val clean = Urls.stripPlaylistParams(url)
        synchronized(cache) {
            if (cache.containsKey(clean) || inFlight.contains(clean)) return
            inFlight += clean
        }
        scope.launch {
            try {
                fetch(context, clean)
            } catch (e: Exception) {
                // Prefetch is best-effort; the sheet will retry.
            } finally {
                synchronized(cache) { inFlight -= clean }
            }
        }
    }

    /** Blocking fetch (call on IO). Returns raw info JSON. */
    private fun diskFile(context: Context, url: String): java.io.File {
        val key = url.hashCode().toString()
        val dir = java.io.File(context.cacheDir, "info-cache")
        dir.mkdirs()
        return java.io.File(dir, key)
    }

    fun fetch(context: Context, url: String): String {
        val clean = Urls.stripPlaylistParams(url)
        cached(clean)?.let { return it }
        val disk = diskFile(context, clean)
        if (disk.exists() &&
            System.currentTimeMillis() - disk.lastModified() < 6 * 3600_000L
        ) {
            val json = disk.readText()
            synchronized(cache) { cache[clean] = json }
            return json
        }
        val json = try {
            fetchOnce(context, clean)
        } catch (e: Exception) {
            // TikTok rate-limits shared mobile IPs (status code 0);
            // one delayed retry often succeeds.
            if (clean.contains("tiktok")) {
                Thread.sleep(2500)
                fetchOnce(context, clean)
            } else throw e
        }
        runCatching { disk.writeText(json) }
        synchronized(cache) {
            cache[clean] = json
            while (cache.size > 20) cache.remove(cache.keys.first())
        }
        return json
    }

    fun resolveRedirect(url: String): String {
        return try {
            var current = url
            repeat(5) {
                val conn = java.net.URL(current)
                    .openConnection() as java.net.HttpURLConnection
                conn.instanceFollowRedirects = false
                conn.connectTimeout = 8000
                conn.readTimeout = 8000
                conn.setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36"
                )
                val code = conn.responseCode
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (code in 300..399 && location != null) {
                    current = location
                } else return current
            }
            current
        } catch (e: Exception) {
            url
        }
    }

    private fun fetchOnce(context: Context, url: String): String {
        val target =
            if (url.contains("tiktok")) resolveRedirect(url) else url
        val request = YoutubeDLRequest(target)
        request.addOption("--dump-single-json")
        request.addOption("--no-playlist")
        request.addOption("--socket-timeout", "8")
        request.addOption("--extractor-retries", "1")
        if (!url.contains("tiktok")) request.addOption("--force-ipv4")
        request.addOption("--no-check-formats")
        request.addOption(
            "--extractor-args", "youtube:skip=translated_subs,hls,initial_data"
        )
        if (url.contains("tiktok")) {
            request.addOption("--legacy-server-connect")
        }
        Cookies.attach(context, target, request)
        val out = YoutubeDL.getInstance()
            .execute(request, "info-${System.nanoTime()}").out
        return out.lineSequence().lastOrNull { it.trimStart().startsWith("{") }
            ?: throw IllegalStateException("No video info returned")
    }
}

/**
 * Passes the built-in browser's cookies for a site to yt-dlp, so
 * sites the user signed into inside NazLoad (Instagram, Facebook)
 * can download. Cookies stay on the device, app-private, and are
 * only attached for the matching site.
 */
object Cookies {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    fun attach(context: Context, url: String, request: YoutubeDLRequest) {
        val host = runCatching { java.net.URI(url).host ?: "" }
            .getOrDefault("").lowercase()
        val loginSite = listOf("instagram", "facebook", "fb.watch", "tiktok")
            .any { host.contains(it) }
        if (!loginSite) return
        val file = cookieFile(context, url) ?: return
        request.addOption("--cookies", file.absolutePath)
        request.addOption("--add-header", "User-Agent:$UA")
    }

    private fun cookieFile(context: Context, url: String): File? {
        val host = runCatching { java.net.URI(url).host ?: "" }
            .getOrDefault("").lowercase()
        if (host.isBlank()) return null
        val manager = CookieManager.getInstance()
        manager.flush()
        val raw = manager.getCookie(url) ?: return null
        if (raw.isBlank()) return null
        val domain = "." + host.removePrefix("www.").removePrefix("m.")
        val lines = StringBuilder("# Netscape HTTP Cookie File\n")
        for (pair in raw.split(";")) {
            val parts = pair.trim().split("=", limit = 2)
            if (parts.size != 2 || parts[0].isBlank()) continue
            lines.append(domain).append("\tTRUE\t/\tTRUE\t")
                .append(4102444800L).append('\t')
                .append(parts[0].trim()).append('\t')
                .append(parts[1].trim()).append('\n')
        }
        val file = File(context.filesDir, "cookies.txt")
        file.writeText(lines.toString())
        return file
    }
}

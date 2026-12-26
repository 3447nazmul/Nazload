package com.nazneurallabs.nazload.engine

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.nazneurallabs.nazload.data.Library
import com.nazneurallabs.nazload.data.LibraryItem
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * TikTok photo posts: yt-dlp cannot read them, so fetch the page
 * and pull the image URLs out of its embedded data.
 */
object TikTokPhoto {

    fun isPhotoUrl(url: String): Boolean =
        url.contains("tiktok.com", true) && url.contains("/photo/", true)

    fun fetchImages(pageUrl: String): List<String> {
        val conn = URL(pageUrl).openConnection() as HttpURLConnection
        conn.setRequestProperty(
            "User-Agent",
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 " +
                "(KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"
        )
        conn.connectTimeout = 12000
        conn.readTimeout = 12000
        conn.instanceFollowRedirects = true
        val html = conn.inputStream.bufferedReader().use { it.readText() }
        // Real photo list lives in imagePost.images[].imageURL.
        val clean = html.replace("\\u002F", "/")
            .replace("\\/", "/")
        val start = clean.indexOf("\"imagePost\"")
        if (start >= 0) {
            val section = clean.substring(
                start, minOf(clean.length, start + 200000)
            )
            val urls = LinkedHashSet<String>()
            Regex(
                "\"imageURL\"\\s*:\\s*\\{[^}]*" +
                    "\"urlList\"\\s*:\\s*\\[\\s*" +
                    "\"(https://[^\"]+)\""
            ).findAll(section).forEach {
                urls.add(unescape(it.groupValues[1]))
            }
            if (urls.isNotEmpty()) {
                val seenIds = HashSet<String>()
                return urls.filter {
                    val id = it.substringBefore("?")
                        .substringAfterLast("/")
                        .substringBefore(".")
                        .substringBefore("~")
                    seenIds.add(id)
                }.take(35)
            }
        }
        // Fallback: og:image only (one real cover, no junk).
        val og = Regex(
            "property=\"og:image\" content=\"([^\"]+)\""
        ).find(html)?.groupValues?.get(1)
        return if (og != null) listOf(unescape(og)) else emptyList()
    }

    private fun unescape(s: String): String =
        s.replace("\\u002F", "/").replace("&amp;", "&")

    /** Downloads one image into Pictures/NazLoad and the library. */
    fun downloadImage(context: Context, imageUrl: String, title: String): Boolean {
        return try {
            val conn = URL(imageUrl).openConnection() as HttpURLConnection
            conn.setRequestProperty("User-Agent", "Mozilla/5.0")
            conn.connectTimeout = 12000
            conn.readTimeout = 20000
            val bytes = conn.inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) return false
            val name = "NazLoad_${System.currentTimeMillis()}.jpg"
            val path: String
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        Environment.DIRECTORY_PICTURES + "/NazLoad"
                    )
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
                ) ?: return false
                context.contentResolver.openOutputStream(uri)
                    ?.use { it.write(bytes) } ?: return false
                path = uri.toString()
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_PICTURES
                    ), "NazLoad"
                ).apply { mkdirs() }
                val file = File(dir, name)
                file.writeBytes(bytes)
                path = file.absolutePath
            }
            Library.add(
                context,
                LibraryItem(
                    id = UUID.randomUUID().toString(),
                    title = title.ifBlank { "TikTok photo" },
                    filePath = path,
                    sizeBytes = bytes.size.toLong(),
                    qualityLabel = "Image",
                    sourceSite = "tiktok.com",
                    thumbnailUrl = imageUrl,
                    finishedAtMs = System.currentTimeMillis(),
                    durationSec = 0
                )
            )
            true
        } catch (e: Exception) {
            false
        }
    }
}

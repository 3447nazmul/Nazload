package com.nazneurallabs.nazload.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** One completed download, as shown in Files and Recent Downloads. */
data class LibraryItem(
    val id: String,
    val title: String,
    val filePath: String,
    val sizeBytes: Long,
    val qualityLabel: String,
    val sourceSite: String,
    val thumbnailUrl: String?,
    val finishedAtMs: Long,
    val durationSec: Int = 0,
    val inVault: Boolean = false
)

/**
 * Local index of completed downloads (JSON in app-private storage).
 * The media files themselves live in Downloads/NazLoad.
 */
object Library {
    private val lock = Any()

    private fun indexFile(context: Context): File =
        File(context.filesDir, "library.json")

    fun load(context: Context): List<LibraryItem> {
        val file = indexFile(context)
        if (!file.exists()) return emptyList()
        return try {
            val array = JSONArray(file.readText())
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                LibraryItem(
                    id = o.optString("id"),
                    title = o.optString("title"),
                    filePath = o.optString("path"),
                    sizeBytes = o.optLong("size"),
                    qualityLabel = o.optString("quality"),
                    sourceSite = o.optString("site"),
                    thumbnailUrl = o.optString("thumb").ifBlank { null },
                    finishedAtMs = o.optLong("finishedAt"),
                    durationSec = o.optInt("duration"),
                    inVault = o.optBoolean("vault", false)
                )
            }.sortedByDescending { it.finishedAtMs }
        } catch (e: Exception) {
            emptyList()
        }
    }

    fun add(context: Context, item: LibraryItem) {
        synchronized(lock) {
            val items = load(context).filter { it.id != item.id } + item
            save(context, items)
        }
    }

    fun remove(context: Context, id: String) {
        synchronized(lock) {
            save(context, load(context).filter { it.id != id })
        }
    }

    private fun save(context: Context, items: List<LibraryItem>) {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("title", item.title)
                    .put("path", item.filePath)
                    .put("size", item.sizeBytes)
                    .put("quality", item.qualityLabel)
                    .put("site", item.sourceSite)
                    .put("thumb", item.thumbnailUrl ?: "")
                    .put("finishedAt", item.finishedAtMs)
                    .put("duration", item.durationSec)
                .put("vault", item.inVault)
            )
        }
        // Atomic write: temp file + rename, so a kill mid-write can
        // never corrupt the whole download history.
        val target = indexFile(context)
        val temp = File(context.filesDir, "library.json.tmp")
        temp.writeText(array.toString())
        if (!temp.renameTo(target)) {
            target.writeText(array.toString())
            temp.delete()
        }
    }
}

/** "52.4 MB" style size label. */
fun formatSize(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    var value = bytes.toDouble()
    var unit = 0
    while (value >= 1024 && unit < units.lastIndex) {
        value /= 1024
        unit++
    }
    return if (unit == 0) "$bytes B"
    else String.format("%.1f %s", value, units[unit])
}

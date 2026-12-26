package com.nazneurallabs.nazload.engine

import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo

/** One selectable row in the quality popup. */
data class QualityOption(
    val label: String,
    val sizeBytes: Long?,
    val selector: String,
    val isAudio: Boolean,
    val audioKbps: Int? = null
)

/**
 * Builds the quality popup options from real format data.
 * Sizes are estimates from the site's own format metadata and are
 * shown as such; unknown sizes stay unknown (null), never invented.
 */
object FormatOptions {

    data class Fmt(
        val height: Int,
        val vcodec: String?,
        val acodec: String?,
        val tbr: Int,
        val abr: Int,
        val fileSize: Long,
        val fileSizeApproximate: Long
    )

    fun build(info: VideoInfo): List<QualityOption> = buildCore(
        durationSec = info.duration,
        formats = (info.formats ?: arrayListOf()).map {
            Fmt(it.height, it.vcodec, it.acodec, it.tbr, it.abr,
                it.fileSize, it.fileSizeApproximate)
        },
        fallbackSize = info.fileSize.takeIf { it > 0 }
            ?: info.fileSizeApproximate.takeIf { it > 0 }
    )

    fun buildFromJson(json: org.json.JSONObject): List<QualityOption> {
        val arr = json.optJSONArray("formats")
        val formats = mutableListOf<Fmt>()
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val f = arr.optJSONObject(i) ?: continue
                formats += Fmt(
                    height = f.optInt("height", 0),
                    vcodec = f.optString("vcodec").ifBlank { null },
                    acodec = f.optString("acodec").ifBlank { null },
                    tbr = f.optDouble("tbr", 0.0).toInt(),
                    abr = f.optDouble("abr", 0.0).toInt(),
                    fileSize = f.optLong("filesize", 0L),
                    fileSizeApproximate = f.optLong("filesize_approx", 0L)
                )
            }
        }
        return buildCore(
            durationSec = json.optInt("duration", 0),
            formats = formats,
            fallbackSize = json.optLong("filesize", 0L).takeIf { it > 0 }
                ?: json.optLong("filesize_approx", 0L).takeIf { it > 0 }
        )
    }

    private fun buildCore(
        durationSec: Int,
        formats: List<Fmt>,
        fallbackSize: Long?
    ): List<QualityOption> {
        val options = mutableListOf<QualityOption>()

        // Audio rows first, like the design.
        for (kbps in listOf(128, 320)) {
            val size = if (durationSec > 0) kbps * 1000L / 8 * durationSec else null
            options += QualityOption(
                label = if (kbps == 128) "MP3 Audio • 128kbps"
                else "MP3 High Quality • 320kbps",
                sizeBytes = size,
                selector = "bestaudio/best",
                isAudio = true,
                audioKbps = kbps
            )
        }

        val bestAudioSize = formats
            .filter { isAudioOnly(it) }
            .maxByOrNull { it.abr }
            ?.let { sizeOf(it, durationSec) }

        val heights = formats
            .filter { hasVideo(it) && it.height > 0 }
            .map { it.height }
            .distinct()
            .sortedDescending()

        if (heights.isEmpty()) {
            options += QualityOption(
                label = "Best quality",
                sizeBytes = fallbackSize,
                selector = "best",
                isAudio = false
            )
            return options
        }

        for (height in heights) {
            val atHeight = formats
                .filter { hasVideo(it) && it.height == height }
            val bestAtHeight = atHeight.maxByOrNull { it.tbr }
            // Prefer real sizes the site reports; tbr estimates of
            // premium formats overshoot badly (190 MB shown vs
            // 58 MB downloaded). Use the smallest reported size at
            // this height, else the bitrate estimate.
            val reported = atHeight.mapNotNull {
                it.fileSize.takeIf { v -> v > 0 }
                    ?: it.fileSizeApproximate.takeIf { v -> v > 0 }
            }
            val videoSize = reported.minOrNull()
                ?: bestAtHeight?.let { sizeOf(it, durationSec) }
            val needsAudio = bestAtHeight != null && !hasAudio(bestAtHeight)
            val total = when {
                videoSize == null -> null
                needsAudio && bestAudioSize != null -> videoSize + bestAudioSize
                else -> videoSize
            }
            options += QualityOption(
                label = "${height}p${qualityName(height)}",
                sizeBytes = total,
                selector = "bv*[height<=$height]+ba/" +
                    "b[height<=$height]/b",
                isAudio = false
            )
        }
        return options
    }

    private fun qualityName(height: Int): String = when {
        height >= 2160 -> " 4K"
        height >= 1440 -> " QHD"
        height >= 1080 -> " Full HD"
        height >= 720 -> " HD"
        height >= 480 -> " SD"
        else -> ""
    }

    private fun hasVideo(f: Fmt): Boolean =
        !f.vcodec.isNullOrBlank() && f.vcodec != "none"

    private fun hasAudio(f: Fmt): Boolean =
        !f.acodec.isNullOrBlank() && f.acodec != "none"

    private fun isAudioOnly(f: Fmt): Boolean = !hasVideo(f) && hasAudio(f)

    /**
     * Size from the site's own metadata first; when the site gives
     * none (common for some YouTube formats), estimate from bitrate,
     * then from a typical bitrate for the height. Shown with "~".
     */
    private fun sizeOf(f: Fmt, durationSec: Int): Long? {
        f.fileSize.takeIf { it > 0 }?.let { return it }
        f.fileSizeApproximate.takeIf { it > 0 }?.let { return it }
        if (durationSec <= 0) return null
        if (f.tbr > 0) return f.tbr * 1000L / 8 * durationSec
        if (f.abr > 0) return f.abr * 1000L / 8 * durationSec
        val typicalKbps = when {
            f.height >= 2160 -> 16000
            f.height >= 1440 -> 8000
            f.height >= 1080 -> 3500
            f.height >= 720 -> 1800
            f.height >= 480 -> 900
            f.height >= 360 -> 500
            f.height >= 240 -> 250
            f.height > 0 -> 120
            else -> return null
        }
        return typicalKbps * 1000L / 8 * durationSec
    }
}

/** Parses yt-dlp progress lines like "[download] 45.2% of 52.40MiB at 5.80MiB/s ETA 00:05". */
object ProgressParser {
    private val SPEED = Regex("""at\s+([\d.]+)\s*([KMGT]?i?B)/s""")
    private val TOTAL = Regex("""of\s+~?([\d.]+)\s*([KMGT]?i?B)""")
    // aria2c: "[#a1b2c3 10MiB/50MiB(20%) CN:16 DL:5.0MiB ETA:8s]"
    private val ARIA = Regex(
        """\[#\w+\s+([\d.]+)([KMGT]?i?B)/([\d.]+)([KMGT]?i?B)\((\d+)%\).*?DL:([\d.]+)([KMGT]?i?B)(?:\s+ETA:(\d+)s)?"""
    )

    data class AriaProgress(
        val percent: Float,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val speedBytesPerSec: Long,
        val etaSeconds: Long?
    )

    fun parseAria2c(line: String): AriaProgress? {
        val m = ARIA.find(line) ?: return null
        val g = m.groupValues
        return AriaProgress(
            percent = g[5].toFloatOrNull() ?: return null,
            downloadedBytes = toBytes(g[1].toDoubleOrNull() ?: return null, g[2]),
            totalBytes = toBytes(g[3].toDoubleOrNull() ?: return null, g[4]),
            speedBytesPerSec = toBytes(g[6].toDoubleOrNull() ?: return null, g[7]),
            etaSeconds = g[8].toLongOrNull()
        )
    }

    fun speedBytesPerSec(line: String): Long? {
        val m = SPEED.find(line) ?: return null
        return toBytes(m.groupValues[1].toDoubleOrNull() ?: return null, m.groupValues[2])
    }

    fun totalBytes(line: String): Long? {
        val m = TOTAL.find(line) ?: return null
        return toBytes(m.groupValues[1].toDoubleOrNull() ?: return null, m.groupValues[2])
    }

    private fun toBytes(value: Double, unit: String): Long {
        val multiplier = when (unit.uppercase()) {
            "B" -> 1.0
            "KB" -> 1_000.0
            "KIB" -> 1_024.0
            "MB" -> 1_000_000.0
            "MIB" -> 1_048_576.0
            "GB" -> 1_000_000_000.0
            "GIB" -> 1_073_741_824.0
            else -> 1.0
        }
        return (value * multiplier).toLong()
    }
}

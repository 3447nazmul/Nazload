package com.nazneurallabs.nazload

import com.nazneurallabs.nazload.engine.FormatOptions
import com.nazneurallabs.nazload.engine.ProgressParser
import com.yausername.youtubedl_android.mapper.VideoFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FormatOptionsTest {

    private fun format(
        height: Int = 0,
        vcodec: String? = null,
        acodec: String? = null,
        abr: Int = 0,
        tbr: Int = 0,
        fileSize: Long = 0
    ): VideoFormat {
        // VideoFormat fields are set by Jackson in production; in tests
        // set them reflectively to keep the pure logic verifiable.
        val f = VideoFormat()
        fun set(name: String, value: Any?) {
            val field = VideoFormat::class.java.getDeclaredField(name)
            field.isAccessible = true
            field.set(f, value)
        }
        set("height", height)
        set("vcodec", vcodec)
        set("acodec", acodec)
        set("abr", abr)
        set("tbr", tbr)
        set("fileSize", fileSize)
        return f
    }

    private fun info(duration: Int, formats: List<VideoFormat>): VideoInfo {
        val info = VideoInfo()
        fun set(name: String, value: Any?) {
            val field = VideoInfo::class.java.getDeclaredField(name)
            field.isAccessible = true
            field.set(info, value)
        }
        set("duration", duration)
        set("formats", ArrayList(formats))
        return info
    }

    @Test
    fun buildsAudioAndVideoOptions() {
        val info = info(
            duration = 255,
            formats = listOf(
                format(vcodec = "none", acodec = "mp4a", abr = 128, fileSize = 4_000_000),
                format(height = 1080, vcodec = "avc1", acodec = "none", tbr = 2500, fileSize = 50_000_000),
                format(height = 720, vcodec = "avc1", acodec = "none", tbr = 1200, fileSize = 24_000_000),
                format(height = 360, vcodec = "avc1", acodec = "mp4a", tbr = 500, fileSize = 8_000_000)
            )
        )
        val options = FormatOptions.build(info)
        // 2 audio + 3 video heights
        assertEquals(5, options.size)
        assertTrue(options[0].isAudio && options[0].audioKbps == 128)
        assertTrue(options[1].isAudio && options[1].audioKbps == 320)
        // MP3 size estimate: 128kbps * 255s / 8
        assertEquals(128_000L / 8 * 255, options[0].sizeBytes)
        assertEquals("1080p Full HD", options[2].label)
        // video-only 1080p size includes best audio
        assertEquals(54_000_000L, options[2].sizeBytes)
        assertEquals("720p HD", options[3].label)
        assertEquals("360p", options[4].label)
        // combined format needs no extra audio size
        assertEquals(8_000_000L, options[4].sizeBytes)
    }

    @Test
    fun fallsBackToBestQuality() {
        val options = FormatOptions.build(info(duration = 60, formats = emptyList()))
        assertEquals(3, options.size)
        assertEquals("Best quality", options[2].label)
    }

    @Test
    fun progressParsing() {
        val line = "[download]  45.2% of   52.40MiB at    5.80MiB/s ETA 00:05"
        assertEquals((5.80 * 1_048_576).toLong(), ProgressParser.speedBytesPerSec(line))
        assertEquals((52.40 * 1_048_576).toLong(), ProgressParser.totalBytes(line))
        assertEquals(null, ProgressParser.speedBytesPerSec("[info] something else"))
    }
}

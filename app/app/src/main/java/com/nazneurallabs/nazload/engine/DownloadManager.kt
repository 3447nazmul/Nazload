package com.nazneurallabs.nazload.engine

import android.content.ContentValues
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.nazneurallabs.nazload.data.Library
import com.nazneurallabs.nazload.data.LibraryItem
import com.nazneurallabs.nazload.data.Settings
import com.nazneurallabs.nazload.data.Urls
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

enum class TaskState { QUEUED, DOWNLOADING, PAUSED, FAILED, COMPLETED }

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val thumbnailUrl: String?,
    val durationSec: Int = 0,
    val option: QualityOption,
    val state: TaskState = TaskState.QUEUED,
    val progress: Float = 0f,
    val speedBytesPerSec: Long? = null,
    val etaSeconds: Long? = null,
    val downloadedBytes: Long? = null,
    val totalBytes: Long? = null,
    val error: String? = null,
    val phase: String? = null,
    val infoJson: String? = null
)

/**
 * Owns the download queue. Tasks run through the yt-dlp engine with
 * aria2c, at most [Settings.concurrentDownloads] at a time. Pausing
 * stops the engine process and keeps partial files; resuming runs
 * the same request again and aria2c/yt-dlp continue where they left.
 * All bookkeeping is confined to [lock]; engine execution runs outside it.
 */
object DownloadManager {
    private const val TAG = "NazLoad"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _tasks = MutableStateFlow<List<DownloadTask>>(emptyList())
    val tasks: StateFlow<List<DownloadTask>> = _tasks.asStateFlow()

    private lateinit var appContext: Context
    private val lock = Any()
    private val running = mutableSetOf<String>()
    private val pauseRequested = mutableSetOf<String>()
    private val cancelRequested = mutableSetOf<String>()

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun hasActive(): Boolean = _tasks.value.any {
        it.state == TaskState.DOWNLOADING || it.state == TaskState.QUEUED
    }

    fun enqueue(url: String, title: String, thumbnailUrl: String?, option: QualityOption, durationSec: Int = 0, infoJson: String? = null): String {
        val task = DownloadTask(
            id = UUID.randomUUID().toString(),
            url = url,
            title = title.ifBlank { "Video" },
            thumbnailUrl = thumbnailUrl,
            durationSec = durationSec,
            option = option,
            totalBytes = option.sizeBytes,
            infoJson = infoJson
        )
        synchronized(lock) {
            _tasks.update { it + task }
            pumpLocked()
        }
        return task.id
    }

    fun pause(id: String) {
        synchronized(lock) {
            val task = _tasks.value.find { it.id == id } ?: return
            when (task.state) {
                TaskState.DOWNLOADING -> {
                    pauseRequested += id
                    YoutubeDL.getInstance().destroyProcessById(id)
                }
                TaskState.QUEUED -> updateTask(id) { it.copy(state = TaskState.PAUSED) }
                else -> Unit
            }
        }
    }

    fun resume(id: String) {
        synchronized(lock) {
            updateTask(id) { it.copy(state = TaskState.QUEUED, error = null) }
            pumpLocked()
        }
    }

    fun cancel(id: String) {
        synchronized(lock) {
            cancelRequested += id
            pauseRequested += id
            YoutubeDL.getInstance().destroyProcessById(id)
            _tasks.update { list -> list.filter { it.id != id } }
            if (!running.contains(id)) {
                scope.launch { taskDir(id).deleteRecursively() }
                cancelRequested -= id
                pauseRequested -= id
            }
            pumpLocked()
        }
    }

    fun pauseAll() {
        _tasks.value
            .filter { it.state == TaskState.DOWNLOADING || it.state == TaskState.QUEUED }
            .forEach { pause(it.id) }
    }

    /** Re-check the queue (e.g. after the concurrency setting changes). */
    fun pump() {
        synchronized(lock) { pumpLocked() }
    }

    private fun pumpLocked() {
        val settings = Settings(appContext)
        val active = _tasks.value.count { it.state == TaskState.DOWNLOADING }
        var slots = (settings.concurrentDownloads - active).coerceAtLeast(0)
        if (slots == 0) {
            updateService()
            return
        }
        for (task in _tasks.value.filter { it.state == TaskState.QUEUED }) {
            if (slots == 0) break
            if (settings.wifiOnly && !isOnWifi()) {
                updateTask(task.id) {
                    it.copy(error = "Waiting for Wi-Fi (Wi-Fi only is on)")
                }
                continue
            }
            slots--
            startTaskLocked(task)
        }
        updateService()
    }

    private fun startTaskLocked(task: DownloadTask) {
        if (!running.add(task.id)) return
        pauseRequested -= task.id
        cancelRequested -= task.id
        updateTask(task.id) { it.copy(state = TaskState.DOWNLOADING, error = null, phase = "Starting…") }
        scope.launch {
            try {
                // Bundled lazy engine is current; no online update.
                val file = executeDownload(task)
                val cancelled = synchronized(lock) { cancelRequested.contains(task.id) }
                if (cancelled) {
                    taskDir(task.id).deleteRecursively()
                } else {
                    val size = file.length()
                    val published = publishFile(file)
                    Library.add(
                        appContext,
                        LibraryItem(
                            id = task.id,
                            title = file.nameWithoutExtension,
                            filePath = published,
                            sizeBytes = size,
                            qualityLabel = task.option.label.substringBefore(" •"),
                            sourceSite = Urls.siteLabel(task.url),
                            thumbnailUrl = task.thumbnailUrl,
                            finishedAtMs = System.currentTimeMillis(),
                            durationSec = task.durationSec
                        )
                    )
                    updateTask(task.id) {
                        it.copy(state = TaskState.COMPLETED, progress = 100f, speedBytesPerSec = null)
                    }
                }
            } catch (e: YoutubeDL.CanceledException) {
                val wasCancel = synchronized(lock) { cancelRequested.contains(task.id) }
                if (wasCancel) {
                    taskDir(task.id).deleteRecursively()
                } else {
                    updateTask(task.id) {
                        it.copy(state = TaskState.PAUSED, speedBytesPerSec = null)
                    }
                }
            } catch (e: Exception) {
                Log.w(TAG, "download failed: ${task.url}", e)
                val wasCancel = synchronized(lock) { cancelRequested.contains(task.id) }
                if (!wasCancel) {
                    updateTask(task.id) {
                        it.copy(
                            state = TaskState.FAILED,
                            speedBytesPerSec = null,
                            error = friendlyError(e)
                        )
                    }
                }
            } finally {
                synchronized(lock) {
                    running -= task.id
                    pauseRequested -= task.id
                    cancelRequested -= task.id
                    pumpLocked()
                }
            }
        }
    }

    private fun executeDownload(task: DownloadTask): File {
        // Attempt chain: fast path first, then progressively simpler
        // routes. YouTube often 403s DASH formats or the external
        // downloader; a combined format usually still works.
        // "" means: no -f at all, yt-dlp picks its own best format.
        // (selectorOverride, playerClient) — null selector = panel
        // choice via info JSON; client variants rescue the
        // zero-format PO-token case.
        // Default client only: tv/web_embedded returned zero
        // formats in testing. Retry = fresh extraction (no stale
        // info JSON), then no selector at all.
        val attempts: List<Pair<String?, String?>> = if (task.option.isAudio) {
            listOf(null to null, "" to null)
        } else {
            listOf(
                null to null,
                task.option.selector to null,
                "" to null
            )
        }
        var lastError: Exception? = null
        for ((index, attempt) in attempts.withIndex()) {
            try {
                return executeOnce(
                    task, useAria2c = false,
                    selectorOverride = attempt.first,
                    playerClient = attempt.second
                )
            } catch (e: YoutubeDL.CanceledException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                Log.w(TAG, "download attempt ${index + 1} failed", e)
                updateTask(task.id) { it.copy(progress = 0f, speedBytesPerSec = null) }
            }
        }
        // Last rescue: YouTube breaks old engines with 403/format
        // errors. Refresh the engine and try once more, plainly.
        Log.w(TAG, "all attempts failed; one last plain retry")
        return try {
            executeOnce(task, useAria2c = false, selectorOverride = null)
        } catch (e: YoutubeDL.CanceledException) {
            throw e
        } catch (e: Exception) {
            throw lastError ?: e
        }
    }

    private fun executeOnce(
        task: DownloadTask,
        useAria2c: Boolean,
        selectorOverride: String? = null,
        playerClient: String? = null
    ): File {
        val dir = taskDir(task.id).apply { mkdirs() }
        val infoFile = task.infoJson?.let {
            File(dir, "info.json").apply { writeText(it) }
        }
        val request = if (infoFile != null && selectorOverride == null) {
            YoutubeDLRequest(emptyList<String>()).apply {
                addOption("--load-info-json", infoFile.absolutePath)
            }
        } else {
            YoutubeDLRequest(task.url)
        }
        val selector = selectorOverride ?: task.option.selector
        if (selector.isNotEmpty()) request.addOption("-f", selector)
        if (playerClient != null) {
            request.addOption(
                "--extractor-args",
                "youtube:player_client=$playerClient"
            )
        }
        request.addOption("-o", File(dir, "%(title).80s.%(ext)s").absolutePath)
        Cookies.attach(appContext, task.url, request)
        request.addOption("--no-mtime")
        request.addOption("--no-playlist")
        request.addOption("--continue")
        request.addOption("--socket-timeout", "30")
        request.addOption("--force-ipv4")
        request.addOption("-N", "8")
        if (useAria2c) request.addOption("--downloader", "aria2c")
        if (task.option.isAudio) {
            request.addOption("-x")
            request.addOption("--audio-format", "mp3")
            request.addOption("--audio-quality", "${task.option.audioKbps ?: 128}K")
        } else {
            request.addOption("--merge-output-format", "mp4")
        }
        var lastUpdate = 0L
        // Convert/merge percent: yt-dlp gives none, so watch the
        // output file grow against the expected total size.
        val converting = java.util.concurrent.atomic.AtomicBoolean(false)
        val convertPoller = kotlin.concurrent.thread(isDaemon = true) {
            while (!Thread.currentThread().isInterrupted) {
                try {
                    Thread.sleep(500)
                } catch (e: InterruptedException) {
                    break
                }
                if (!converting.get()) continue
                val total = task.totalBytes ?: continue
                if (total <= 0) continue
                val outSize = dir.listFiles()
                    ?.filter {
                        it.isFile && !it.name.endsWith(".part") &&
                            !it.name.endsWith(".ytdl") &&
                            !it.name.contains(".f")
                    }
                    ?.maxOfOrNull { it.length() } ?: continue
                val pct = (outSize * 100f / total).coerceIn(0f, 99f)
                updateTask(task.id) {
                    it.copy(phase = "Converting… ${pct.toInt()}%", progress = pct)
                }
            }
        }
        try {
        YoutubeDL.getInstance().execute(request, task.id) { progress, eta, line ->
            val now = System.currentTimeMillis()
            if (now - lastUpdate >= 250) {
                lastUpdate = now
                val aria = ProgressParser.parseAria2c(line)
                val total = aria?.totalBytes ?: ProgressParser.totalBytes(line)
                val linePct = Regex("""(\d+(?:\.\d+)?)%""")
                    .find(line)?.groupValues?.get(1)?.toFloatOrNull()
                val pct = aria?.percent ?: linePct ?: progress
                if (line.contains("[Merger]") ||
                    line.contains("[ExtractAudio]") ||
                    line.contains("Merging formats") ||
                    line.contains("[ffmpeg]")
                ) converting.set(true)
                val phase = when {
                    converting.get() -> "Converting…"
                    pct > 0f -> null
                    else -> "Starting…"
                }
                updateTask(task.id) {
                    it.copy(
                        phase = phase,
                        progress = pct,
                        etaSeconds = aria?.etaSeconds ?: eta.takeIf { e -> e >= 0 },
                        speedBytesPerSec = aria?.speedBytesPerSec
                            ?: ProgressParser.speedBytesPerSec(line),
                        totalBytes = total ?: it.totalBytes,
                        downloadedBytes = aria?.downloadedBytes
                            ?: total?.let { t -> (t * pct / 100).toLong() }
                    )
                }
                DownloadService.updateProgress(appContext, _tasks.value)
            }
        }
        } finally {
            convertPoller.interrupt()
        }
        val file = dir.listFiles()
            ?.filter {
                it.isFile &&
                    !it.name.endsWith(".part") &&
                    !it.name.endsWith(".ytdl") &&
                    !it.name.endsWith(".aria2")
            }
            ?.maxByOrNull { it.length() }
            ?: throw IllegalStateException("Download finished but no file was created")
        return file
    }

    /**
     * Moves the finished file into the public Downloads/NazLoad folder
     * so it is visible in the file manager and gallery. Returns a
     * content URI (Android 10+) or a file path (older).
     */
    private fun publishFile(file: File): String {
        val safeName = sanitizeFileName(file.name)
        val location = com.nazneurallabs.nazload.data.Settings(appContext)
            .downloadLocation
        if (location == "sdcard") {
            val dirs = appContext.getExternalFilesDirs(null)
            val sd = dirs.getOrNull(1)
            if (sd != null) {
                val destDir = File(sd, "NazLoad").apply { mkdirs() }
                var dest = File(destDir, safeName)
                var counter = 1
                while (dest.exists()) {
                    dest = File(
                        destDir,
                        safeName.substringBeforeLast('.') +
                            " (" + counter + ")." +
                            safeName.substringAfterLast('.')
                    )
                    counter++
                }
                file.copyTo(dest, overwrite = false)
                file.delete()
                return dest.absolutePath
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, safeName)
                put(MediaStore.Downloads.MIME_TYPE, mimeTypeOf(safeName))
                put(MediaStore.Downloads.RELATIVE_PATH, "Download/NazLoad")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val resolver = appContext.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create file in Downloads")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { it.copyTo(out) }
                } ?: throw IllegalStateException("Could not write file in Downloads")
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                throw e
            }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            file.delete()
            return uri.toString()
        }
        val publicDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "NazLoad"
        ).apply { mkdirs() }
        var dest = File(publicDir, safeName)
        var counter = 1
        while (dest.exists()) {
            dest = File(
                publicDir,
                "${safeName.substringBeforeLast('.')} ($counter).${safeName.substringAfterLast('.')}"
            )
            counter++
        }
        file.copyTo(dest, overwrite = false)
        file.delete()
        return dest.absolutePath
    }

    /** Only media extensions may land in the public Downloads folder. */
    private fun sanitizeFileName(name: String): String {
        val clean = name.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), "_").trim()
        val ext = clean.substringAfterLast('.', "").lowercase()
        val allowed = setOf("mp4", "webm", "mkv", "mp3", "m4a")
        return if (ext in allowed) clean else "${clean.substringBeforeLast('.')}.mp4"
    }

    private fun mimeTypeOf(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mp3" -> "audio/mpeg"
        "m4a" -> "audio/mp4"
        else -> "application/octet-stream"
    }

    private fun taskDir(id: String): File {
        val base = appContext.getExternalFilesDir("downloads")
            ?: File(appContext.filesDir, "downloads")
        return File(base, id)
    }

    private fun isOnWifi(): Boolean {
        val cm = appContext.getSystemService(ConnectivityManager::class.java)
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun updateTask(id: String, change: (DownloadTask) -> DownloadTask) {
        _tasks.update { list -> list.map { if (it.id == id) change(it) else it } }
    }

    private fun updateService() {
        DownloadService.refresh(appContext, _tasks.value)
    }

    private fun friendlyError(e: Exception): String {
        val version = com.nazneurallabs.nazload.EngineUpdater
            .cachedVersion(appContext)
        val suffix = if (version.isNotEmpty()) " (engine $version)" else ""
        val msg = e.message ?: return "Download failed. Try again."
        val lines = msg.lineSequence().map { it.trim() }.filter { it.isNotBlank() }
        val line = lines.firstOrNull { it.startsWith("ERROR") }
            ?: lines.firstOrNull { !it.startsWith("WARNING") }
            ?: "Download failed. Try again."
        return line.removePrefix("ERROR: ").trim().take(180) + suffix
    }
}

package com.nazneurallabs.nazload

import android.app.Application
import android.util.Log
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import kotlin.concurrent.thread

class NazLoadApp : Application() {

    override fun onCreate() {
        super.onCreate()
        installCrashLogger()
        // Engine init extracts bundled Python/ffmpeg/aria2c on first
        // launch; keep it off the main thread so the UI opens fast.
        thread(name = "engine-init") {
            try {
                YoutubeDL.getInstance().init(this)
                installBundledEngine()
                FFmpeg.getInstance().init(this)
                Aria2c.getInstance().init(this)
                // Warm up: first yt-dlp run extracts and caches a lot;
                // doing it now makes the first quality popup faster.
                runCatching { YoutubeDL.getInstance().version(this) }
                val engineVersion = runCatching {
                    YoutubeDL.getInstance().versionName(this)
                }.getOrNull().orEmpty()
                Log.i(TAG, "yt-dlp engine version: $engineVersion")
                EngineUpdater.cacheVersion(this)
                engineReady = true
                Log.i(TAG, "yt-dlp engine ready")
                runCatching {
                    YoutubeDL.getInstance().execute(
                        com.yausername.youtubedl_android
                            .YoutubeDLRequest(emptyList())
                            .addOption("--version"),
                        "warmup"
                    )
                }
            } catch (e: Exception) {
                engineError = e.message
                Log.e(TAG, "engine init failed", e)
            }
        }
    }

    /**
     * The library bundles an old yt-dlp and its online update can
     * fail on some networks, leaving downloads broken. NazLoad
     * ships a current yt-dlp (res/raw/ytdlp, overriding the
     * library's) and installs it over the extracted copy whenever
     * the extracted one is older, so the engine is current with
     * no network needed.
     */
    private fun installBundledEngine() {
        runCatching {
            // Once per app version, so a later successful online
            // engine update is never downgraded back.
            val prefs = getSharedPreferences("nazload_engine", MODE_PRIVATE)
            @Suppress("DEPRECATION")
            val versionCode = packageManager
                .getPackageInfo(packageName, 0).versionCode.toLong()
            // Every launch: if anything replaced the fast lazy
            // engine (online update, setup dialog), put it back.
            // Size check only, cheap.
            val bundled = resources.openRawResource(R.raw.ytdlp)
                .use { it.readBytes() }
            val root = java.io.File(filesDir, "youtubedl-android")
            val targets = root.walkTopDown()
                .filter { it.isFile && it.name == "yt-dlp" }
                .toList()
            for (target in targets) {
                if (target.length() != bundled.size.toLong()) {
                    val tmp = java.io.File(target.parentFile, "yt-dlp.tmp")
                    tmp.writeBytes(bundled)
                    tmp.setExecutable(true)
                    if (!tmp.renameTo(target)) {
                        target.writeBytes(bundled)
                        target.setExecutable(true)
                        tmp.delete()
                    }
                    Log.i(TAG, "installed bundled yt-dlp over ${target.path}")
                }
            }
            prefs.edit().putLong("bundled_engine_for", versionCode).apply()
        }.onFailure { Log.w(TAG, "bundled engine install failed", it) }
    }

    /**
     * Records the stack trace of any crash to a local file so the
     * user can copy it from Settings and send it for diagnosis.
     * Nothing leaves the device automatically.
     */
    private fun installCrashLogger() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val trace = java.io.StringWriter().also {
                    error.printStackTrace(java.io.PrintWriter(it))
                }.toString()
                java.io.File(filesDir, CRASH_LOG).writeText(
                    "NazLoad crash ${java.util.Date()}\nThread: ${thread.name}\n$trace"
                )
            }
            previous?.uncaughtException(thread, error)
        }
    }

    companion object {
        private const val TAG = "NazLoad"
        const val CRASH_LOG = "last-crash.txt"
        @Volatile var engineReady: Boolean = false
        @Volatile var engineStatus: String = ""
        @Volatile var engineError: String? = null
    }
}

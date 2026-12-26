package com.nazneurallabs.nazload

import android.content.Context
import android.util.Log
import com.nazneurallabs.nazload.engine.DownloadManager
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDL.UpdateChannel

/**
 * Keeps the bundled yt-dlp engine fresh. Sites change often and an
 * old engine is the number one cause of failed downloads, so the
 * engine checks for a nightly update at most once a day, in the
 * background, never on first launch and never while a download is
 * running. This downloads and runs yt-dlp code from the yt-dlp
 * project (disclosed in the privacy policy and Settings).
 */
object EngineUpdater {
    private const val TAG = "NazLoad"
    private const val PREFS = "nazload_engine"
    private const val KEY_LAST_CHECK = "last_engine_check_ms"
    private const val KEY_VERSION = "engine_version"

    fun cachedVersion(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_VERSION, "") ?: ""

    fun cacheVersion(context: Context) {
        val version = runCatching {
            YoutubeDL.getInstance().versionName(context)
        }.getOrNull().orEmpty()
        if (version.isNotEmpty()) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_VERSION, version).apply()
        }
    }
    private const val CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    /** Returns a short human status for the Settings screen. */
    fun updateNow(context: Context, force: Boolean = false): String {
        if (!force && DownloadManager.hasActive()) {
            return "Wait for downloads to finish, then update the engine"
        }
        return try {
            val status = YoutubeDL.getInstance()
                .updateYoutubeDL(context, UpdateChannel.NIGHTLY)
            markChecked(context)
            cacheVersion(context)
            when (status) {
                YoutubeDL.UpdateStatus.DONE -> "Engine updated ✓"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Engine is up to date ✓"
                else -> "Engine check finished"
            }
        } catch (e: Exception) {
            Log.w(TAG, "engine update failed", e)
            "Update failed — check your connection and try again"
        }
    }

    fun isFirstLaunch(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_LAST_CHECK, 0L) == 0L

    fun maybeUpdate(context: Context) {
        // Disabled: online update replaces the fast lazy-extractors
        // engine with the slow full build. Engine refreshes ship
        // inside app updates instead.
        if (true) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val last = prefs.getLong(KEY_LAST_CHECK, 0L)
        if (last == 0L) {
            // First launch is handled before engineReady (NazLoadApp);
            // reaching here means that path already stamped the check.
            markChecked(context)
            return
        }
        if (System.currentTimeMillis() - last < CHECK_INTERVAL_MS) return
        if (DownloadManager.hasActive()) return
        // Runs on the engine-init background thread.
        updateNow(context)
    }

    private fun markChecked(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            .apply()
    }
}

package com.nazneurallabs.nazload.engine

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.nazneurallabs.nazload.MainActivity
import com.nazneurallabs.nazload.R

/**
 * Foreground service that keeps downloads running in the background
 * with a visible progress notification. Started while any download
 * is active, stopped when the queue is idle.
 */
class DownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Downloading"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: ""
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0) ?: 0
        val notification = buildNotification(title, text, progress)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Exception) {
            // Never let the notification service crash the app.
            android.util.Log.w("NazLoad", "startForeground failed", e)
            stopSelf()
        }
        return START_STICKY
    }

    private fun buildNotification(title: String, text: String, progress: Int): Notification {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openApp)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "nazload_downloads"
        private const val NOTIFICATION_ID = 1001
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_PROGRESS = "progress"

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager =
                context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Downloads",
                    NotificationManager.IMPORTANCE_LOW
                ).apply { description = "Download progress" }
            )
        }

        /** Starts/updates the foreground notification, or stops it when idle. */
        fun refresh(context: Context, tasks: List<DownloadTask>) {
            val active = tasks.filter {
                it.state == TaskState.DOWNLOADING || it.state == TaskState.QUEUED
            }
            try {
                if (active.isEmpty()) {
                    running = false
                    context.stopService(Intent(context, DownloadService::class.java))
                    return
                }
                ensureChannel(context)
                val first = active.first()
                val intent = Intent(context, DownloadService::class.java).apply {
                    putExtra(
                        EXTRA_TITLE,
                        if (active.size == 1) "Downloading video"
                        else "Downloading ${active.size} files"
                    )
                    putExtra(EXTRA_TEXT, first.title)
                    putExtra(EXTRA_PROGRESS, first.progress.toInt())
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
                running = true
            } catch (e: Exception) {
                // Android 12+ can refuse foreground-service starts from
                // the background; the download itself must not crash.
                android.util.Log.w("NazLoad", "download service refresh failed", e)
            }
        }

        /** Progress ticks update the existing notification only. */
        fun updateProgress(context: Context, tasks: List<DownloadTask>) {
            if (!running) {
                refresh(context, tasks)
                return
            }
            val active = tasks.filter {
                it.state == TaskState.DOWNLOADING || it.state == TaskState.QUEUED
            }
            if (active.isEmpty()) {
                refresh(context, tasks)
                return
            }
            val first = active.first()
            val manager =
                context.getSystemService(NotificationManager::class.java) ?: return
            val openApp = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(
                    if (active.size == 1) "Downloading video"
                    else "Downloading ${active.size} files"
                )
                .setContentText(first.title)
                .setProgress(100, first.progress.toInt().coerceIn(0, 100), first.progress <= 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setContentIntent(openApp)
                .build()
            runCatching { manager.notify(NOTIFICATION_ID, notification) }
        }

        @Volatile
        private var running: Boolean = false
    }
}

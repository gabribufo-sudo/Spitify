package com.gabribu.spitify.data.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.gabribu.spitify.R

/**
 * Foreground service keeping active offline track downloads alive cleanly with `dataSync` type.
 * All start/stop and foreground transitions are guarded so older APIs (down to 24) and OS
 * background-start restrictions never crash the app.
 */
class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel()
        val trackTitle = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0)?.coerceIn(0, 100) ?: 0
        val contentTitle = trackTitle ?: getString(R.string.dl_control_title)

        val notification = NotificationCompat.Builder(this, TrackDownloadManager.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentTitle)
            .setProgress(100, progress, progress == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .build()

        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    FOREGROUND_NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(FOREGROUND_NOTIFICATION_ID, notification)
            }
            true
        }.getOrDefault(false)

        if (!started) {
            runCatching { stopSelf() }
        }
        return START_NOT_STICKY
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val manager = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                TrackDownloadManager.CHANNEL_ID,
                "Downloads",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Download progress and status notifications"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val FOREGROUND_NOTIFICATION_ID = 0x444C0001
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_PROGRESS = "extra_progress"

        fun start(context: Context, title: String? = null, progressPercent: Int = 0) {
            runCatching {
                val intent = Intent(context, DownloadForegroundService::class.java).apply {
                    if (!title.isNullOrBlank()) putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_PROGRESS, progressPercent.coerceIn(0, 100))
                }
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, DownloadForegroundService::class.java))
            }
        }
    }
}


package com.gabribu.spitify.data.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.gabribu.spitify.R
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Foreground service keeping active offline track downloads alive cleanly with `dataSync` type.
 * All start/stop and foreground transitions are guarded so Play Store builds (where the service
 * and permission are stripped), older APIs (down to 24), and OS background-start restrictions
 * never crash the app.
 */
class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureNotificationChannel(this)
        val trackTitle = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, 0)?.coerceIn(0, 100) ?: 0
        val notification = buildNotification(this, trackTitle, progress)

        // Always promote to foreground first so Android's startForegroundService() contract is
        // satisfied even if ACTION_STOP arrived while the service start was still queued.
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

        if (!started || intent?.action == ACTION_STOP) {
            isStarted.set(false)
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
            runCatching { stopSelf(startId) }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isStarted.set(false)
        super.onDestroy()
    }

    companion object {
        private const val FOREGROUND_NOTIFICATION_ID = 0x444C0001
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_PROGRESS = "extra_progress"
        private const val ACTION_STOP = "com.gabribu.spitify.action.STOP_DOWNLOAD_FGS"
        private const val NOTIFY_THROTTLE_MS = 300L

        private val isStarted = AtomicBoolean(false)
        private val lastNotifyMs = AtomicLong(0L)

        fun isAvailable(context: Context): Boolean {
            val intent = Intent(context, DownloadForegroundService::class.java)
            if (context.packageManager.resolveService(intent, 0) == null) return false
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.FOREGROUND_SERVICE_DATA_SYNC,
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }
            return true
        }

        private fun buildNotification(
            context: Context,
            title: String?,
            progressPercent: Int,
        ): Notification {
            val progress = progressPercent.coerceIn(0, 100)
            val contentTitle = title?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.dl_control_title)
            return NotificationCompat.Builder(context, TrackDownloadManager.CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(context.getString(R.string.app_name))
                .setContentText(contentTitle)
                .setProgress(100, progress, progress == 0)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .build()
        }

        private fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            runCatching {
                val manager = context.getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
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

        fun start(context: Context, title: String? = null, progressPercent: Int = 0) {
            if (!isAvailable(context)) return
            val clamped = progressPercent.coerceIn(0, 100)
            if (isStarted.compareAndSet(false, true)) {
                val started = runCatching {
                    val intent = Intent(context, DownloadForegroundService::class.java).apply {
                        if (!title.isNullOrBlank()) putExtra(EXTRA_TITLE, title)
                        putExtra(EXTRA_PROGRESS, clamped)
                    }
                    ContextCompat.startForegroundService(context, intent)
                    true
                }.getOrDefault(false)
                if (!started) isStarted.set(false)
                return
            }

            // Already started: update the notification directly (throttled) instead of spamming
            // startForegroundService() on every OkHttp progress chunk.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            val now = SystemClock.uptimeMillis()
            val prev = lastNotifyMs.get()
            if (clamped < 100 && now - prev < NOTIFY_THROTTLE_MS) return
            if (!lastNotifyMs.compareAndSet(prev, now)) return
            runCatching {
                ensureNotificationChannel(context)
                val manager = context.getSystemService(NOTIFICATION_SERVICE) as? NotificationManager
                    ?: return
                manager.notify(FOREGROUND_NOTIFICATION_ID, buildNotification(context, title, clamped))
            }
        }

        fun stop(context: Context) {
            if (!isStarted.compareAndSet(true, false)) return
            val stopIntent = Intent(context, DownloadForegroundService::class.java).setAction(ACTION_STOP)
            val sent = runCatching {
                context.startService(stopIntent)
                true
            }.getOrDefault(false)
            if (!sent) {
                runCatching { context.stopService(Intent(context, DownloadForegroundService::class.java)) }
            }
        }
    }
}

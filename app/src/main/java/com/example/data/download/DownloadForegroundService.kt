package com.example.data.download

import android.app.ActivityManager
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
import com.example.MainActivity
import com.example.R

class DownloadForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pendingStart = false
        val action = intent?.action
        if (action == ACTION_STOP || shouldStopAfterStart) {
            shouldStopAfterStart = false
            if (!isForegroundRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val fallback = buildProgressNotification(this, "MediaVault", "Finishing download…", 100)
                promoteForegroundSafe(fallback)
            }
            stopForegroundSafe()
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Downloading media…"
        val subtitle = intent?.getStringExtra(EXTRA_SUBTITLE) ?: "MediaVault background transfer"
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
        val notification = buildProgressNotification(this, title, subtitle, progress)
        if (!promoteForegroundSafe(notification)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (shouldStopAfterStart) {
            shouldStopAfterStart = false
            stopForegroundSafe()
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun promoteForegroundSafe(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundRunning = true
            true
        } catch (_: Throwable) {
            isForegroundRunning = false
            false
        }
    }

    private fun stopForegroundSafe() {
        isForegroundRunning = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        shouldStopAfterStart = false
        pendingStart = false
        stopForegroundSafe()
        stopSelf()
    }

    override fun onDestroy() {
        isForegroundRunning = false
        pendingStart = false
        shouldStopAfterStart = false
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "mediavault_downloads"
        const val COMPLETE_CHANNEL_ID = "mediavault_downloads_complete"
        const val NOTIFICATION_ID = 2001
        const val ACTION_UPDATE = "com.example.action.UPDATE_DOWNLOAD_FGS"
        const val ACTION_STOP = "com.example.action.STOP_DOWNLOAD_FGS"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_SUBTITLE = "extra_subtitle"
        const val EXTRA_PROGRESS = "extra_progress"

        @Volatile
        private var isForegroundRunning = false

        @Volatile
        private var pendingStart = false

        @Volatile
        private var shouldStopAfterStart = false

        private fun isAppInForeground(context: Context): Boolean {
            return runCatching {
                val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
                    ?: return@runCatching false
                val myPkg = context.packageName
                am.runningAppProcesses?.any { proc ->
                    proc.processName == myPkg &&
                        proc.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
                } == true
            }.getOrDefault(false)
        }

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_ID,
                            "Active Downloads",
                            NotificationManager.IMPORTANCE_LOW
                        ).apply {
                            description = "Shows progress while MediaVault downloads audio and video files"
                            setShowBadge(false)
                        }
                    )
                }
                if (nm.getNotificationChannel(COMPLETE_CHANNEL_ID) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            COMPLETE_CHANNEL_ID,
                            "Completed Downloads",
                            NotificationManager.IMPORTANCE_DEFAULT
                        ).apply {
                            description = "Notifies when a download finishes"
                        }
                    )
                }
            }
        }

        fun buildProgressNotification(
            context: Context,
            title: String,
            subtitle: String,
            progressPercent: Int
        ): Notification {
            ensureChannel(context)
            val launchIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(title)
                .setContentText(subtitle)
                .setOnlyAlertOnce(true)
                .setOngoing(true)
                .setContentIntent(launchIntent)
                .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent < 0)
                .build()
        }

        fun startOrUpdate(context: Context, title: String, subtitle: String, progressPercent: Int) {
            val appCtx = context.applicationContext
            shouldStopAfterStart = false
            val notification = buildProgressNotification(appCtx, title, subtitle, progressPercent)
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

            if (isForegroundRunning) {
                runCatching { nm?.notify(NOTIFICATION_ID, notification) }
                return
            }
            if (pendingStart) {
                runCatching { nm?.notify(NOTIFICATION_ID, notification) }
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isAppInForeground(appCtx)) {
                // Avoid ForegroundServiceStartNotAllowedException while app is backgrounded/screen-off
                runCatching { nm?.notify(NOTIFICATION_ID, notification) }
                return
            }

            val intent = Intent(appCtx, DownloadForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_SUBTITLE, subtitle)
                putExtra(EXTRA_PROGRESS, progressPercent)
            }
            runCatching {
                pendingStart = true
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appCtx.startForegroundService(intent)
                } else {
                    appCtx.startService(intent)
                }
            }.onFailure {
                pendingStart = false
                runCatching { nm?.notify(NOTIFICATION_ID, notification) }
            }
        }

        fun stop(context: Context) {
            val appCtx = context.applicationContext
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            runCatching { nm?.cancel(NOTIFICATION_ID) }

            if (isForegroundRunning) {
                isForegroundRunning = false
                shouldStopAfterStart = false
                runCatching {
                    appCtx.stopService(Intent(appCtx, DownloadForegroundService::class.java))
                }
            } else if (pendingStart) {
                // Let onStartCommand promote and immediately stop cleanly to avoid ForegroundServiceDidNotStartInTimeException
                shouldStopAfterStart = true
            }
        }

        fun showCompletedNotification(context: Context, title: String, sizeLabel: String, success: Boolean) {
            val appCtx = context.applicationContext
            ensureChannel(appCtx)
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val launchIntent = PendingIntent.getActivity(
                appCtx,
                1,
                Intent(appCtx, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val notification = NotificationCompat.Builder(appCtx, COMPLETE_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_download)
                .setContentTitle(if (success) "Download Complete" else "Download Failed")
                .setContentText(if (success) "$title • $sizeLabel" else title)
                .setAutoCancel(true)
                .setContentIntent(launchIntent)
                .build()
            runCatching {
                nm.notify((System.currentTimeMillis() % 100000).toInt() + 3000, notification)
            }
        }
    }
}

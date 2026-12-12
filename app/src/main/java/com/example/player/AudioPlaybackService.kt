package com.example.player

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
import com.example.MediaVaultApp
import com.example.R

class AudioPlaybackService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        pendingStart = false
        val controller = (application as? MediaVaultApp)?.container?.audioPlaybackController
        when (intent?.action) {
            ACTION_TOGGLE -> {
                controller?.togglePlayPause()
                val title = controller?.state?.value?.currentItem?.title ?: "MediaVault Audio"
                val playing = controller?.state?.value?.isPlaying == true
                if (!promoteForeground(title, playing)) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                shouldStopAfterStart = false
                controller?.stopAndClear()
                if (!isForegroundRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    promoteForeground("MediaVault Audio", false)
                }
                stopForegroundSafe()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                if (shouldStopAfterStart) {
                    shouldStopAfterStart = false
                    if (!isForegroundRunning && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        promoteForeground("MediaVault Audio", false)
                    }
                    stopForegroundSafe()
                    stopSelf()
                    return START_NOT_STICKY
                }
                val title = intent?.getStringExtra(EXTRA_TITLE) ?: "Playing Audio"
                val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, true) ?: true
                if (!promoteForeground(title, isPlaying)) {
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun promoteForeground(title: String, isPlaying: Boolean): Boolean {
        val notification = buildNotification(this, title, isPlaying)
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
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
        const val CHANNEL_ID = "mediavault_audio_playback"
        const val NOTIFICATION_ID = 2045
        const val ACTION_PLAY = "com.example.action.AUDIO_PLAY"
        const val ACTION_TOGGLE = "com.example.action.AUDIO_TOGGLE"
        const val ACTION_STOP = "com.example.action.AUDIO_STOP"
        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        @Volatile
        private var isForegroundRunning = false

        @Volatile
        private var pendingStart = false

        @Volatile
        private var shouldStopAfterStart = false

        fun isRunning(): Boolean = isForegroundRunning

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
                            "Background Audio Player",
                            NotificationManager.IMPORTANCE_LOW
                        ).apply {
                            description = "Controls for background music and audio playback"
                            setShowBadge(false)
                        }
                    )
                }
            }
        }

        fun buildNotification(context: Context, title: String, isPlaying: Boolean): Notification {
            ensureChannel(context)
            val launchIntent = PendingIntent.getActivity(
                context,
                10,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val serviceFlags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            val toggleIntent = PendingIntent.getService(
                context,
                11,
                Intent(context, AudioPlaybackService::class.java).apply { action = ACTION_TOGGLE },
                serviceFlags
            )
            val stopIntent = PendingIntent.getService(
                context,
                12,
                Intent(context, AudioPlaybackService::class.java).apply { action = ACTION_STOP },
                serviceFlags
            )

            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_music)
                .setContentTitle(title)
                .setContentText(if (isPlaying) "Playing in background" else "Paused")
                .setOngoing(isPlaying)
                .setOnlyAlertOnce(true)
                .setContentIntent(launchIntent)
                .addAction(
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                    if (isPlaying) "Pause" else "Play",
                    toggleIntent
                )
                .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
                .build()
        }

        fun update(context: Context, title: String, isPlaying: Boolean) {
            val appCtx = context.applicationContext
            shouldStopAfterStart = false
            val notification = buildNotification(appCtx, title, isPlaying)
            val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

            if (isForegroundRunning || pendingStart) {
                runCatching { nm?.notify(NOTIFICATION_ID, notification) }
                return
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !isAppInForeground(appCtx)) {
                return
            }

            val intent = Intent(appCtx, AudioPlaybackService::class.java).apply {
                action = ACTION_PLAY
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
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
                    appCtx.stopService(Intent(appCtx, AudioPlaybackService::class.java))
                }
            } else if (pendingStart) {
                shouldStopAfterStart = true
            }
        }
    }
}

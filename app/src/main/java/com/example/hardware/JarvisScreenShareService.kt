package com.example.hardware

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.example.MainActivity

private const val CHANNEL_ID = "jarvis_screen_share_channel"
private const val NOTIF_ID = 9924

class JarvisScreenShareService : Service() {

    companion object {
        const val ACTION_START_SCREEN_SHARE = "com.example.action.START_SCREEN_SHARE"
        const val ACTION_STOP_SCREEN_SHARE = "com.example.action.STOP_SCREEN_SHARE"
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP_SCREEN_SHARE) {
            JarvisScreenShareManager.stopSharing(context = null)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            stopSelf()
            return START_NOT_STICKY
        }

        createNotificationChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }

        JarvisScreenShareManager.initializeProjectionAfterForeground(applicationContext)
        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "JARVIS Screen Share",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Active while sharing your screen with JARVIS"
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java)
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, JarvisScreenShareService::class.java).apply {
            action = ACTION_STOP_SCREEN_SHARE
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }

        return builder
            .setContentTitle("JARVIS Screen Share Active")
            .setContentText("JARVIS can see your screen when you ask. Tap Stop anytime.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setContentIntent(openPending)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_media_pause,
                    "Stop Sharing",
                    stopPending
                ).build()
            )
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        JarvisScreenShareManager.stopSharing(context = null)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

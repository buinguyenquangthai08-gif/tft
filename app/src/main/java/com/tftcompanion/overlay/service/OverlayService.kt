package com.tftcompanion.overlay.service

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
import android.provider.Settings
import com.tftcompanion.overlay.R
import com.tftcompanion.overlay.overlay.OverlayController
import com.tftcompanion.overlay.ui.MainActivity

/**
 * Foreground Service tối giản (chỉ specialUse — tuyệt đối KHÔNG dùng MediaProjection).
 * Giữ bong bóng nổi hoạt động ổn định song song với TFT Mobile, RAM < 40 MB PSS.
 */
class OverlayService : Service() {

    private var overlayController: OverlayController? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundSpecialUse()
                if (overlayController == null) {
                    overlayController = OverlayController(this).also { it.showBubble() }
                }
                isRunning = true
                onStateChanged?.invoke(true)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        overlayController?.destroy()
        overlayController = null
        isRunning = false
        onStateChanged?.invoke(false)
        super.onDestroy()
    }

    private fun startForegroundSpecialUse() {
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notif)
        }
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, OverlayService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay_badge)
            .setContentTitle("TFT Companion (Offline)")
            .setContentText("Chạm bong bóng để tick thế trận & xem bài Top 1")
            .setContentIntent(openIntent)
            .addAction(
                Notification.Action.Builder(null, "Tắt", stopIntent).build()
            )
            .setOngoing(true)
            .build()
    }

    companion object {
        const val ACTION_START = "com.tftcompanion.overlay.START"
        const val ACTION_STOP = "com.tftcompanion.overlay.STOP"
        private const val CHANNEL_ID = "tft_overlay_offline"
        private const val NOTIFICATION_ID = 1901

        @Volatile
        var isRunning: Boolean = false
            private set

        @Volatile
        var onStateChanged: ((Boolean) -> Unit)? = null

        fun start(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply { action = ACTION_START }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, OverlayService::class.java).apply { action = ACTION_STOP }
            context.startService(intent)
        }
    }
}

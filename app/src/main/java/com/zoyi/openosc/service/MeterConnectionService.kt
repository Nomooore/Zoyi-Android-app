package com.zoyi.openosc.service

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
import androidx.core.content.ContextCompat
import com.zoyi.openosc.MainActivity
import com.zoyi.openosc.R

/**
 * Foreground Service keeping the meter connection (USB / Wi-Fi / BLE) alive
 * in the background and displaying live status/readings in the notification bar.
 */
class MeterConnectionService : Service() {

    companion object {
        private const val CHANNEL_ID = "zoyi_meter_connection"
        private const val NOTIF_ID = 1001
        private const val ACTION_UPDATE = "com.zoyi.openosc.ACTION_UPDATE_NOTIF"
        private const val ACTION_STOP = "com.zoyi.openosc.ACTION_STOP_NOTIF"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_TEXT = "text"

        fun update(context: Context, connected: Boolean, title: String = "", text: String = "") {
            try {
                if (!connected) {
                    context.stopService(Intent(context, MeterConnectionService::class.java))
                    return
                }
                val intent = Intent(context, MeterConnectionService::class.java).apply {
                    action = ACTION_UPDATE
                    putExtra(EXTRA_TITLE, title)
                    putExtra(EXTRA_TEXT, text)
                }
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // Ignore if background start is restricted before notification permission
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val title = intent?.getStringExtra(EXTRA_TITLE) ?: "ZOYI OpenOSC Połączono"
        val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Połączenie aktywne"
        val notification = buildNotification(title, text)

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIF_ID, notification)
            }
        } catch (_: SecurityException) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    private fun ensureChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) == null) {
            val ch = NotificationChannel(
                CHANNEL_ID,
                "Połączenie z miernikiem ZOYI",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Utrzymuje połączenie z miernikiem i wyświetla bieżący tryb lub pomiar"
                setShowBadge(false)
            }
            nm.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(title: String, text: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(pi)
            .build()
    }
}

package com.sharencare.app.service

import android.app.*
import android.content.Intent
import android.os.Binder
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.sharencare.app.MainActivity
import com.sharencare.app.R
import com.sharencare.app.ShareNCareApp
import com.sharencare.app.ui.navigation.Screen
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class SessionForegroundService : Service() {

    inner class SessionBinder : Binder() {
        fun getService() = this@SessionForegroundService
    }

    private val binder = SessionBinder()
    private var sessionId: String? = null

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                sessionId = intent.getStringExtra(EXTRA_SESSION_ID)
                val peerName = intent.getStringExtra(EXTRA_PEER_NAME) ?: "Device"
                startForeground(NOTIFICATION_ID, buildNotification(peerName))
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun buildNotification(peerName: String): Notification {
        val tapIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("navigate_to", sessionId?.let { Screen.ActiveSession.withId(it) })
        }
        val tapPendingIntent = PendingIntent.getActivity(
            this, 0, tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, ShareNCareApp.CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_session_active))
            .setContentText("Connected to $peerName — Tap to manage")
            .setOngoing(true)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setContentIntent(tapPendingIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    fun updateNotification(peerName: String, remainingTime: String?) {
        val notificationManager = getSystemService(NotificationManager::class.java)
        val text = if (remainingTime != null) {
            "Connected to $peerName — $remainingTime remaining"
        } else {
            "Connected to $peerName"
        }
        val notification = NotificationCompat.Builder(this, ShareNCareApp.CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_session_active))
            .setContentText(text)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val ACTION_START = "ACTION_START_SESSION"
        const val ACTION_STOP = "ACTION_STOP_SESSION"
        const val EXTRA_SESSION_ID = "EXTRA_SESSION_ID"
        const val EXTRA_PEER_NAME = "EXTRA_PEER_NAME"
        const val NOTIFICATION_ID = 1001
    }
}

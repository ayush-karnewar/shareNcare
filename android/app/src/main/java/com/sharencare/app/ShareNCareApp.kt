package com.sharencare.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class ShareNCareApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java)

        val sessionChannel = NotificationChannel(
            CHANNEL_SESSION,
            getString(R.string.notification_channel_session),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_session_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(sessionChannel)
    }

    companion object {
        const val CHANNEL_SESSION = "share_n_care_session"
    }
}

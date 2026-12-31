package com.sharencare.app.service

import android.app.*
import android.content.Intent
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Binder
import android.os.IBinder
import android.util.DisplayMetrics
import android.view.Surface
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.sharencare.app.R
import com.sharencare.app.ShareNCareApp
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MediaProjectionService : Service() {

    inner class ProjectionBinder : Binder() {
        fun getService() = this@MediaProjectionService
    }

    private val binder = ProjectionBinder()
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var projectionManager: MediaProjectionManager? = null

    override fun onBind(intent: Intent?): IBinder = binder

    override fun onCreate() {
        super.onCreate()
        projectionManager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_PROJECTION -> {
                startForeground(NOTIFICATION_ID, buildNotification())
                // MediaProjection token is passed in after user consent via startActivityForResult
            }
            ACTION_STOP_PROJECTION -> {
                stopProjection()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    fun startProjection(
        resultCode: Int,
        data: Intent,
        surface: Surface,
        width: Int,
        height: Int,
        dpi: Int
    ) {
        mediaProjection = projectionManager?.getMediaProjection(resultCode, data)
        mediaProjection?.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stopProjection()
            }
        }, null)

        virtualDisplay = mediaProjection?.createVirtualDisplay(
            "ShareNCareCapture",
            width, height, dpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            surface, null, null
        )
    }

    fun stopProjection() {
        virtualDisplay?.release()
        virtualDisplay = null
        mediaProjection?.stop()
        mediaProjection = null
    }

    fun isProjecting() = mediaProjection != null && virtualDisplay != null

    fun getScreenDimensions(): Pair<Int, Int> {
        val windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val metrics = windowManager.currentWindowMetrics
        return Pair(metrics.bounds.width(), metrics.bounds.height())
    }

    fun getScreenDpi(): Int {
        val dm = DisplayMetrics()
        @Suppress("DEPRECATION")
        (getSystemService(WINDOW_SERVICE) as WindowManager).defaultDisplay.getMetrics(dm)
        return dm.densityDpi
    }

    private fun buildNotification(): Notification {
        return NotificationCompat.Builder(this, ShareNCareApp.CHANNEL_SESSION)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Screen sharing active")
            .setContentText("Your screen is being shared in Share N Care")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    companion object {
        const val ACTION_START_PROJECTION = "ACTION_START_PROJECTION"
        const val ACTION_STOP_PROJECTION = "ACTION_STOP_PROJECTION"
        const val NOTIFICATION_ID = 1002
    }
}

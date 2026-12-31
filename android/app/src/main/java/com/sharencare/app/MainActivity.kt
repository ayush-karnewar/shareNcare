package com.sharencare.app

import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.sharencare.app.service.DeviceLockReceiver
import com.sharencare.app.service.ShareNAccessibilityService
import com.sharencare.app.ui.navigation.ShareNCareNavHost
import com.sharencare.app.ui.screens.incoming.SessionManager
import com.sharencare.app.ui.theme.ShareNCareTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var lockReceiver: DeviceLockReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ShareNCareTheme {
                ShareNCareNavHost()
            }
        }

        registerLockReceiver()
    }

    private fun registerLockReceiver() {
        lockReceiver = DeviceLockReceiver(
            onLocked = {
                // Revoke session immediately on screen lock
                ShareNAccessibilityService.revokeSession()
                SessionManager.clearActiveSession()
            }
        )
        registerReceiver(lockReceiver, IntentFilter(android.content.Intent.ACTION_SCREEN_OFF))
    }

    override fun onDestroy() {
        super.onDestroy()
        lockReceiver?.let {
            try { unregisterReceiver(it) } catch (_: Exception) {}
        }
    }
}

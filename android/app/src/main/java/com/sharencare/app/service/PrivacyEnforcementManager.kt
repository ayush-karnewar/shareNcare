package com.sharencare.app.service

import android.content.Context
import android.util.Log
import com.sharencare.app.data.local.dao.AppPrivacyDao
import com.sharencare.app.data.webrtc.PrivacyProtocol
import com.sharencare.app.data.webrtc.WebRtcManager
import com.sharencare.app.domain.model.PrivacyMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Monitors foreground app changes via AccessibilityService events and enforces
 * the host's privacy configuration during active sessions.
 *
 * LIMITATIONS (documented per requirement FR-38):
 * - Foreground app detection is best-effort. Rapid app switching may briefly
 *   expose content before this manager reacts.
 * - FLAG_SECURE content produces black frames automatically via MediaProjection
 *   — no intervention needed or attempted here.
 * - This manager does NOT attempt to bypass any Android security mechanism.
 */
@Singleton
class PrivacyEnforcementManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appPrivacyDao: AppPrivacyDao,
    private val webRtcManager: WebRtcManager
) {
    private val TAG = "PrivacyEnforcement"

    private var privacyMode = PrivacyMode.STANDARD
    private var sessionActive = false
    private var currentlyRestricted = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun startMonitoring(mode: PrivacyMode) {
        privacyMode = mode
        sessionActive = true
        Log.d(TAG, "Privacy monitoring started. Mode: $mode")

        // Hook into AccessibilityService foreground app callback
        ShareNAccessibilityService.getInstance()?.onForegroundAppChanged = { packageName ->
            scope.launch { handleForegroundAppChange(packageName) }
        }
    }

    fun stopMonitoring() {
        sessionActive = false
        currentlyRestricted = false
        ShareNAccessibilityService.getInstance()?.onForegroundAppChanged = null
        Log.d(TAG, "Privacy monitoring stopped")
    }

    private suspend fun handleForegroundAppChange(packageName: String?) {
        if (!sessionActive || packageName == null) return

        val isRestricted = when (privacyMode) {
            PrivacyMode.STANDARD -> false
            PrivacyMode.ALLOWLIST -> {
                // Restricted if NOT in allowlist
                val config = appPrivacyDao.getByPackage(packageName)
                config == null || !config.viewAllowed
            }
            PrivacyMode.BLOCKLIST -> {
                // Restricted if explicitly in blocklist with view=false
                val config = appPrivacyDao.getByPackage(packageName)
                config != null && !config.viewAllowed
            }
        }

        if (isRestricted && !currentlyRestricted) {
            currentlyRestricted = true
            Log.d(TAG, "Restricting: $packageName")

            // 1. Revoke remote input immediately
            ShareNAccessibilityService.revokeSession()

            // 2. Send privacy restricted message over DataChannel
            val appName = try {
                context.packageManager.getApplicationLabel(
                    context.packageManager.getApplicationInfo(packageName, 0)
                ).toString()
            } catch (e: Exception) { packageName }

            webRtcManager.sendDataChannelMessage(
                PrivacyProtocol.encodeRestricted(packageName, appName)
            )

            Log.d(TAG, "Privacy restriction applied for $packageName")

        } else if (!isRestricted && currentlyRestricted) {
            currentlyRestricted = false
            Log.d(TAG, "Lifting restriction for $packageName")

            // Re-authorize with current session permissions
            // The session manager will re-apply permissions
            webRtcManager.sendDataChannelMessage(PrivacyProtocol.encodeAllowed())
        }
    }

    fun updatePrivacyMode(mode: PrivacyMode) {
        privacyMode = mode
    }

    fun isCurrentlyRestricted() = currentlyRestricted

    fun destroy() {
        scope.cancel()
        stopMonitoring()
    }
}

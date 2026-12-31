package com.sharencare.app.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.sharencare.app.ui.screens.incoming.SessionManager

/**
 * Receives ACTION_SCREEN_OFF and terminates any active session.
 *
 * Registered programmatically in MainActivity (not in Manifest) so it only
 * fires while the app process is alive — which is correct: we cannot and
 * should not disconnect a session we don't know about.
 *
 * Per requirement FR-44: "Auto-disconnect when device is locked."
 */
class DeviceLockReceiver(
    private val onLocked: () -> Unit
) : BroadcastReceiver() {

    private val TAG = "DeviceLockReceiver"

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_SCREEN_OFF) {
            if (SessionManager.hasActiveSession()) {
                Log.i(TAG, "Device locked — terminating active session")
                onLocked()
            }
        }
    }
}

package com.sharencare.app.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.sharencare.app.data.webrtc.InputEvent
import com.sharencare.app.data.webrtc.InputEventType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Accessibility service for dispatching authorized remote input.
 *
 * IMPORTANT: This service only processes input events when:
 *   1. An active session exists (sessionActive = true)
 *   2. The incoming session ID matches the authorized session
 *   3. The specific permission flag is enabled by the host
 *
 * The host can revoke all access by calling revokeSession().
 */
class ShareNAccessibilityService : AccessibilityService() {

    companion object {
        private const val TAG = "ShareNAccessibility"

        // Singleton access — safe because only one instance exists
        private var instance: ShareNAccessibilityService? = null

        fun getInstance(): ShareNAccessibilityService? = instance

        // Shared state — set by SessionManager
        private val _isSessionActive = MutableStateFlow(false)
        val isSessionActive: StateFlow<Boolean> = _isSessionActive.asStateFlow()

        private var authorizedSessionId: String? = null
        private var permissionsSnapshot = PermissionsSnapshot()

        fun authorizeSession(sessionId: String, permissions: PermissionsSnapshot) {
            authorizedSessionId = sessionId
            permissionsSnapshot = permissions
            _isSessionActive.value = true
            Log.d(TAG, "Session authorized: $sessionId")
        }

        fun revokeSession() {
            authorizedSessionId = null
            permissionsSnapshot = PermissionsSnapshot()
            _isSessionActive.value = false
            Log.d(TAG, "Session revoked")
        }

        fun updatePermissions(permissions: PermissionsSnapshot) {
            permissionsSnapshot = permissions
        }

        fun isEnabled(): Boolean = instance != null
    }

    data class PermissionsSnapshot(
        val touch: Boolean = false,
        val textInput: Boolean = false,
        val navigation: Boolean = false
    )

    private val _foregroundPackage = MutableStateFlow<String?>(null)
    val foregroundPackage: StateFlow<String?> = _foregroundPackage.asStateFlow()

    // Callback for foreground app changes (privacy monitoring)
    var onForegroundAppChanged: ((String?) -> Unit)? = null

    override fun onServiceConnected() {
        instance = this
        Log.d(TAG, "Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (pkg != _foregroundPackage.value) {
                _foregroundPackage.value = pkg
                onForegroundAppChanged?.invoke(pkg)
            }
        }
    }

    override fun onInterrupt() {
        Log.d(TAG, "Accessibility service interrupted")
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        revokeSession()
        return super.onUnbind(intent)
    }

    // ----- Input Dispatching -----

    fun dispatchInputEvent(
        event: InputEvent,
        screenWidth: Int,
        screenHeight: Int
    ): Boolean {
        // Validate session
        if (!_isSessionActive.value) {
            Log.w(TAG, "Rejected input: no active session")
            return false
        }
        if (event.sessionId != authorizedSessionId) {
            Log.w(TAG, "Rejected input: session ID mismatch")
            return false
        }

        return when (event.type) {
            InputEventType.TAP -> {
                if (!permissionsSnapshot.touch) return false
                val x = event.x * screenWidth
                val y = event.y * screenHeight
                dispatchTap(x, y)
            }
            InputEventType.SWIPE -> {
                if (!permissionsSnapshot.touch) return false
                val x1 = event.x * screenWidth
                val y1 = event.y * screenHeight
                val x2 = event.x2 * screenWidth
                val y2 = event.y2 * screenHeight
                dispatchSwipe(x1, y1, x2, y2, event.durationMs)
            }
            InputEventType.LONG_PRESS -> {
                if (!permissionsSnapshot.touch) return false
                val x = event.x * screenWidth
                val y = event.y * screenHeight
                dispatchLongPress(x, y)
            }
            InputEventType.SCROLL -> {
                if (!permissionsSnapshot.touch) return false
                val x1 = event.x * screenWidth
                val y1 = event.y * screenHeight
                val x2 = event.x2 * screenWidth
                val y2 = event.y2 * screenHeight
                dispatchSwipe(x1, y1, x2, y2, 300)
            }
            InputEventType.TEXT_INPUT -> {
                if (!permissionsSnapshot.textInput) return false
                dispatchTextInput(event.text)
            }
            InputEventType.BACK -> {
                if (!permissionsSnapshot.navigation) return false
                performGlobalAction(GLOBAL_ACTION_BACK)
            }
            InputEventType.HOME -> {
                if (!permissionsSnapshot.navigation) return false
                performGlobalAction(GLOBAL_ACTION_HOME)
            }
        }
    }

    private fun dispatchTap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 100)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun dispatchSwipe(x1: Float, y1: Float, x2: Float, y2: Float, durationMs: Long): Boolean {
        val path = Path().apply {
            moveTo(x1, y1)
            lineTo(x2, y2)
        }
        val duration = durationMs.coerceIn(50, 2000)
        val stroke = GestureDescription.StrokeDescription(path, 0, duration)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun dispatchLongPress(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 1000)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    private fun dispatchTextInput(text: String): Boolean {
        val focusedNode = findFocusedInputNode(rootInActiveWindow) ?: return false
        val args = Bundle().apply {
            putString(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        return focusedNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)
    }

    private fun findFocusedInputNode(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? {
        node ?: return null
        if (node.isFocused && node.isEditable) return node
        for (i in 0 until node.childCount) {
            val child = node.getChild(i)
            val result = findFocusedInputNode(child)
            if (result != null) return result
        }
        return null
    }
}

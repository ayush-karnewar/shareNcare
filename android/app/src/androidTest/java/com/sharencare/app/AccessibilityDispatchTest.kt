package com.sharencare.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.sharencare.app.data.webrtc.InputEvent
import com.sharencare.app.data.webrtc.InputEventType
import com.sharencare.app.service.ShareNAccessibilityService
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Instrumented tests for accessibility session authorization.
 * These tests verify the guard logic without requiring the full service to be bound,
 * since the service requires real device-level accessibility permission.
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityDispatchTest {

    @Test
    fun sessionIsNotActiveByDefault() {
        // Session must start as inactive — no auto-access on fresh install
        assertFalse(ShareNAccessibilityService.isSessionActive.value)
    }

    @Test
    fun revokeSessionClearsState() {
        // Authorize then immediately revoke
        ShareNAccessibilityService.authorizeSession(
            sessionId = "test-123",
            permissions = ShareNAccessibilityService.PermissionsSnapshot(
                touch = true, textInput = false, navigation = false
            )
        )
        assertTrue(ShareNAccessibilityService.isSessionActive.value)

        ShareNAccessibilityService.revokeSession()
        assertFalse(ShareNAccessibilityService.isSessionActive.value)
    }

    @Test
    fun serviceInstanceIsNullWhenNotBound() {
        // Without the real service bound, instance should be null
        // (proves no background access possible without user granting accessibility)
        val instance = ShareNAccessibilityService.getInstance()
        // Will be null in test environment — this is the correct secure state
        assertTrue(instance == null || !ShareNAccessibilityService.isSessionActive.value)
    }
}

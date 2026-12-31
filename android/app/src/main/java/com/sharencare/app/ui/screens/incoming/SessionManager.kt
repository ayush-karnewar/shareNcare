package com.sharencare.app.ui.screens.incoming

import com.sharencare.app.domain.model.ConnectionRequest
import com.sharencare.app.domain.model.SessionConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * In-process singleton that holds live session state shared between
 * the SignalingClient, ViewModels, and Services.
 *
 * Not persisted — cleared on process death, which is intentional
 * (no auto-restore after reboot per requirement FR-46).
 */
object SessionManager {

    // Pending incoming request (host side)
    var pendingRequest: ConnectionRequest? = null

    // Active session config
    private val _activeSession = MutableStateFlow<SessionConfig?>(null)
    val activeSession: StateFlow<SessionConfig?> = _activeSession.asStateFlow()

    fun setActiveSession(config: SessionConfig) {
        _activeSession.value = config
    }

    fun clearActiveSession() {
        _activeSession.value = null
        pendingRequest = null
    }

    fun hasActiveSession() = _activeSession.value != null
}

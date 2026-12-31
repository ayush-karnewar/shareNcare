package com.sharencare.app.ui.screens.active

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.local.dao.SessionHistoryDao
import com.sharencare.app.data.remote.signaling.SignalingClient
import com.sharencare.app.data.remote.signaling.SignalingMessage
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.Result
import com.sharencare.app.domain.model.*
import com.sharencare.app.service.SessionForegroundService
import com.sharencare.app.ui.screens.incoming.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class ActiveSessionUiState(
    val config: SessionConfig? = null,
    val remainingSeconds: Int = -1,         // -1 = unlimited
    val elapsedSeconds: Int = 0,
    val isPaused: Boolean = false,
    val networkStats: NetworkStats? = null,
    val permissions: SessionPermissions = SessionPermissions(),
    val isEnding: Boolean = false,
    val sessionEnded: Boolean = false,
    val endReason: EndReason? = null,
    val showExtendDialog: Boolean = false,
    val extensionMinutes: Int = 15
)

@HiltViewModel
class ActiveSessionViewModel @Inject constructor(
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository,
    private val signalingClient: SignalingClient,
    private val sessionHistoryDao: SessionHistoryDao,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(ActiveSessionUiState())
    val uiState: StateFlow<ActiveSessionUiState> = _uiState.asStateFlow()

    private var timerJob: Job? = null
    private var statsJob: Job? = null

    fun loadSession(sessionId: String) {
        val config = SessionManager.activeSession.value ?: return
        if (config.sessionId != sessionId) return

        val durationSecs = when (config.duration.type) {
            DurationType.FIVE_MINUTES -> 300
            DurationType.FIFTEEN_MINUTES -> 900
            DurationType.THIRTY_MINUTES -> 1800
            DurationType.ONE_HOUR -> 3600
            DurationType.CUSTOM -> config.duration.valueSeconds
            DurationType.UNLIMITED -> -1
        }

        _uiState.update {
            it.copy(
                config = config,
                remainingSeconds = durationSecs,
                permissions = config.permissions
            )
        }

        startTimer()
        observeSignaling()
        startServiceNotification(config)
    }

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (isActive) {
                delay(1000)
                _uiState.update { state ->
                    val newElapsed = state.elapsedSeconds + 1
                    val newRemaining = if (state.remainingSeconds > 0)
                        (state.remainingSeconds - 1).coerceAtLeast(0)
                    else state.remainingSeconds

                    // 2-minute warning
                    if (newRemaining == 120) {
                        // TODO: show notification
                    }

                    // Auto-expire
                    if (newRemaining == 0) {
                        viewModelScope.launch { endSession(EndReason.EXPIRED) }
                    }

                    state.copy(elapsedSeconds = newElapsed, remainingSeconds = newRemaining)
                }
            }
        }
    }

    private fun observeSignaling() {
        viewModelScope.launch {
            signalingClient.messages.collect { message ->
                when (message) {
                    is SignalingMessage.Disconnected -> {
                        endSession(EndReason.NETWORK_ERROR)
                    }
                    is SignalingMessage.SessionEnd -> {
                        val reason = when (message.reason) {
                            "ctrl_disconnect" -> EndReason.CONTROLLER_DISCONNECT
                            else -> EndReason.NETWORK_ERROR
                        }
                        endSession(reason)
                    }
                    else -> {}
                }
            }
        }
    }

    fun pauseSharing() {
        _uiState.update { it.copy(isPaused = !it.isPaused) }
        // TODO: signal WebRTC video track enabled/disabled
    }

    fun updatePermissions(permissions: SessionPermissions) {
        viewModelScope.launch {
            val config = _uiState.value.config ?: return@launch
            _uiState.update { it.copy(permissions = permissions) }

            // Notify accessibility service immediately
            com.sharencare.app.service.ShareNAccessibilityService.updatePermissions(
                com.sharencare.app.service.ShareNAccessibilityService.PermissionsSnapshot(
                    touch = permissions.touch,
                    textInput = permissions.textInput,
                    navigation = permissions.navigation
                )
            )

            // Sync to backend
            val token = keystoreRepo.getSessionToken() ?: return@launch
            connectionRepository.updatePermissions(config.sessionId, token, permissions)

            // Notify controller via signaling
            signalingClient.sendPermissionsUpdate(
                mapOf(
                    "view" to !permissions.viewOnly,
                    "touch" to permissions.touch,
                    "text_input" to permissions.textInput,
                    "navigation" to permissions.navigation,
                    "clipboard" to permissions.clipboard,
                    "app_access" to permissions.appAccess
                )
            )
        }
    }

    fun showExtendDialog() = _uiState.update { it.copy(showExtendDialog = true) }
    fun hideExtendDialog() = _uiState.update { it.copy(showExtendDialog = false) }

    fun extendSession(additionalMinutes: Int) {
        _uiState.update {
            val current = if (it.remainingSeconds < 0) 0 else it.remainingSeconds
            it.copy(
                remainingSeconds = current + (additionalMinutes * 60),
                showExtendDialog = false
            )
        }
    }

    fun disconnectImmediately() {
        viewModelScope.launch { endSession(EndReason.HOST_DISCONNECT) }
    }

    private suspend fun endSession(reason: EndReason) {
        if (_uiState.value.isEnding || _uiState.value.sessionEnded) return

        _uiState.update { it.copy(isEnding = true) }

        val config = _uiState.value.config
        timerJob?.cancel()
        statsJob?.cancel()

        // Revoke accessibility
        com.sharencare.app.service.ShareNAccessibilityService.revokeSession()

        // Signal controller
        signalingClient.sendSessionEnd(
            when (reason) {
                EndReason.HOST_DISCONNECT -> "host_disconnect"
                EndReason.EXPIRED -> "expired"
                EndReason.DEVICE_LOCKED -> "locked"
                else -> "host_disconnect"
            }
        )
        signalingClient.disconnect()

        // Update DB
        config?.let {
            val now = System.currentTimeMillis()
            sessionHistoryDao.insert(
                com.sharencare.app.data.local.entities.SessionHistoryEntity(
                    id = it.sessionId,
                    peerDeviceId = it.controllerDeviceId,
                    peerNickname = it.controllerNickname,
                    role = "host",
                    startedAt = it.startedAt,
                    endedAt = now,
                    durationSecs = _uiState.value.elapsedSeconds,
                    endReason = reason.name
                )
            )
        }

        // End backend session
        config?.let {
            val token = keystoreRepo.getSessionToken()
            if (token != null) {
                connectionRepository.endSession(it.sessionId, token)
            }
        }

        // Stop foreground service
        context.stopService(Intent(context, com.sharencare.app.service.SessionForegroundService::class.java))
        context.stopService(Intent(context, com.sharencare.app.service.MediaProjectionService::class.java))

        SessionManager.clearActiveSession()

        _uiState.update { it.copy(isEnding = false, sessionEnded = true, endReason = reason) }
    }

    private fun startServiceNotification(config: SessionConfig) {
        val intent = Intent(context, SessionForegroundService::class.java).apply {
            action = SessionForegroundService.ACTION_START
            putExtra(SessionForegroundService.EXTRA_SESSION_ID, config.sessionId)
            putExtra(SessionForegroundService.EXTRA_PEER_NAME, config.controllerNickname)
        }
        context.startForegroundService(intent)
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        statsJob?.cancel()
    }
}

package com.sharencare.app.ui.screens.connect

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.Result
import com.sharencare.app.domain.model.*
import com.sharencare.app.ui.screens.incoming.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class ConnectUiState(
    val codeInput: String = "",
    val codeError: String? = null,
    val hostNickname: String? = null,
    val isConnecting: Boolean = false,
    val connectingStatus: String = "",   // diagnostic status shown to user
    val sessionId: String? = null,
    val error: String? = null
)

@HiltViewModel
class ConnectViewModel @Inject constructor(
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository
) : ViewModel() {

    private val TAG = "ConnectVM"
    private val POLL_INTERVAL_MS = 3_000L
    private val TIMEOUT_MS       = 120_000L   // 2 minutes max wait

    private val _uiState = MutableStateFlow(ConnectUiState())
    val uiState: StateFlow<ConnectUiState> = _uiState.asStateFlow()

    private var validateJob: Job? = null
    private var pollJob: Job? = null

    // ── Code input ────────────────────────────────────────────────────────────

    fun onCodeChanged(code: String) {
        _uiState.update { it.copy(codeInput = code, codeError = null, hostNickname = null) }
        if (code.length == 6) {
            validateJob?.cancel()
            validateJob = viewModelScope.launch {
                delay(400)
                validateCode(code)
            }
        }
    }

    private suspend fun validateCode(code: String) {
        Log.d(TAG, "Validating code: $code")
        when (val result = connectionRepository.validateCode(code)) {
            is Result.Success -> _uiState.update { it.copy(hostNickname = result.data) }
            is Result.Error   -> {
                if (result.code == 400)
                    _uiState.update { it.copy(codeError = "Code is invalid or expired") }
            }
        }
    }

    // ── Connect (Step 1 of 3) ─────────────────────────────────────────────────

    fun connect() {
        val code = _uiState.value.codeInput
        if (code.length != 6) {
            _uiState.update { it.copy(codeError = "Enter a 6-character code") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isConnecting = true, error = null, connectingStatus = "Sending request…") }

            val deviceId = keystoreRepo.getDeviceId() ?: run {
                _uiState.update { it.copy(isConnecting = false, error = "Device not registered. Please restart the app.") }
                return@launch
            }
            val nickname = keystoreRepo.getDeviceNickname()

            // Step 1: Send connection request
            Log.d(TAG, "Step 1: Sending connection request, code=$code, deviceId=$deviceId")
            when (val result = connectionRepository.sendConnectionRequest(code, deviceId, nickname)) {
                is Result.Success -> {
                    val requestId = result.data
                    Log.d(TAG, "Step 1 OK: requestId=$requestId")
                    _uiState.update { it.copy(connectingStatus = "Waiting for host to approve…") }
                    // Step 2: Poll for acceptance
                    startPollingForAcceptance(requestId, deviceId)
                }
                is Result.Error -> {
                    Log.e(TAG, "Step 1 FAILED: ${result.message} (code=${result.code})")
                    _uiState.update {
                        it.copy(
                            isConnecting = false,
                            connectingStatus = "",
                            error = when (result.code) {
                                429  -> "Too many attempts. Please wait a minute."
                                400  -> "Code is invalid or expired."
                                404  -> "Your device is not registered. Please restart the app."
                                else -> result.message
                            }
                        )
                    }
                }
            }
        }
    }

    // ── Poll for host response (Step 2 of 3) ──────────────────────────────────

    private fun startPollingForAcceptance(requestId: String, deviceId: String) {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            Log.d(TAG, "Step 2: Polling for acceptance — requestId=$requestId")

            val deadline = System.currentTimeMillis() + TIMEOUT_MS

            while (isActive && System.currentTimeMillis() < deadline) {
                try {
                    when (val result = connectionRepository.pollRequestStatus(requestId, deviceId)) {
                        is Result.Success -> {
                            val body = result.data
                            Log.d(TAG, "Step 2: status=${body.status}")
                            when (body.status) {
                                "pending" -> {
                                    // Still waiting — keep polling
                                    val remaining = ((deadline - System.currentTimeMillis()) / 1000).toInt()
                                    _uiState.update { it.copy(connectingStatus = "Waiting for host… (${remaining}s)") }
                                }
                                "accepted" -> {
                                    Log.d(TAG, "Step 2 OK: Session accepted — sessionId=${body.sessionId}")
                                    handleAccepted(body)
                                    return@launch
                                }
                                "rejected" -> {
                                    Log.d(TAG, "Step 2: Request rejected by host")
                                    _uiState.update {
                                        it.copy(isConnecting = false, connectingStatus = "",
                                            error = "Connection was rejected by the host.")
                                    }
                                    return@launch
                                }
                                "expired" -> {
                                    Log.d(TAG, "Step 2: Request expired")
                                    _uiState.update {
                                        it.copy(isConnecting = false, connectingStatus = "",
                                            error = "Request expired. The host did not respond in time.")
                                    }
                                    return@launch
                                }
                                else -> {
                                    Log.w(TAG, "Step 2: Unknown status: ${body.status}")
                                }
                            }
                        }
                        is Result.Error -> {
                            Log.w(TAG, "Step 2: Poll error: ${result.message}")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Step 2: Poll exception: ${e.message}")
                }
                delay(POLL_INTERVAL_MS)
            }

            // Timeout reached
            if (_uiState.value.isConnecting) {
                Log.w(TAG, "Step 2: Timeout — host did not respond")
                _uiState.update {
                    it.copy(isConnecting = false, connectingStatus = "",
                        error = "Host did not respond within 2 minutes.")
                }
            }
        }
    }

    // ── Handle accepted session (Step 3) ──────────────────────────────────────

    private suspend fun handleAccepted(body: com.sharencare.app.data.remote.api.PollStatusResponse) {
        val sessionId    = body.sessionId    ?: return
        val sessionToken = body.sessionToken ?: return

        // Store session token securely
        keystoreRepo.storeSessionToken(sessionToken)

        // Parse permissions from backend response
        val perms = body.permissions?.let { p ->
            SessionPermissions(
                viewOnly    = p["view"] == false,
                touch       = p["touch"] == true,
                textInput   = p["text_input"] == true,
                navigation  = p["navigation"] == true,
                clipboard   = p["clipboard"] == true,
                appAccess   = p["app_access"] == true
            )
        } ?: SessionPermissions()

        // Parse TURN credentials
        val turn = body.turnCredentials?.let { t ->
            @Suppress("UNCHECKED_CAST")
            TurnCredentials(
                urls       = t.urls,
                username   = t.username,
                credential = t.credential
            )
        }

        val config = SessionConfig(
            sessionId           = sessionId,
            sessionToken        = sessionToken,
            hostDeviceId        = "",
            controllerDeviceId  = keystoreRepo.getDeviceId() ?: "",
            controllerNickname  = keystoreRepo.getDeviceNickname(),
            permissions         = perms,
            duration            = SessionDuration(DurationType.UNLIMITED),
            startedAt           = System.currentTimeMillis(),
            turnCredentials     = turn
        )

        SessionManager.setActiveSession(config)
        Log.d(TAG, "Step 3: SessionConfig stored, navigating to viewer")

        _uiState.update {
            it.copy(isConnecting = false, connectingStatus = "", sessionId = sessionId)
        }
    }

    fun cancelConnect() {
        pollJob?.cancel()
        pollJob = null
        _uiState.update { it.copy(isConnecting = false, connectingStatus = "", error = null) }
    }

    fun clearError() = _uiState.update { it.copy(error = null) }

    override fun onCleared() {
        super.onCleared()
        pollJob?.cancel()
        validateJob?.cancel()
    }
}

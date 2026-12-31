package com.sharencare.app.ui.screens.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.remote.signaling.SignalingClient
import com.sharencare.app.data.remote.signaling.SignalingMessage
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.Result
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConnectUiState(
    val codeInput: String = "",
    val codeError: String? = null,
    val hostNickname: String? = null,
    val isConnecting: Boolean = false,
    val sessionId: String? = null,
    val error: String? = null
)

@HiltViewModel
class ConnectViewModel @Inject constructor(
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository,
    private val signalingClient: SignalingClient
) : ViewModel() {

    private val _uiState = MutableStateFlow(ConnectUiState())
    val uiState: StateFlow<ConnectUiState> = _uiState.asStateFlow()

    private var validateJob: kotlinx.coroutines.Job? = null

    fun onCodeChanged(code: String) {
        _uiState.update { it.copy(codeInput = code, codeError = null, hostNickname = null) }
        if (code.length == 6) {
            validateJob?.cancel()
            validateJob = viewModelScope.launch {
                kotlinx.coroutines.delay(400) // debounce
                validateCode(code)
            }
        }
    }

    private suspend fun validateCode(code: String) {
        when (val result = connectionRepository.validateCode(code)) {
            is Result.Success -> {
                _uiState.update { it.copy(hostNickname = result.data) }
            }
            is Result.Error -> {
                if (result.code == 400) {
                    _uiState.update { it.copy(codeError = "Code is invalid or expired") }
                }
            }
        }
    }

    fun connect() {
        val code = _uiState.value.codeInput
        if (code.length != 6) {
            _uiState.update { it.copy(codeError = "Enter a 6-character code") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isConnecting = true, error = null) }

            val deviceId = keystoreRepo.getDeviceId() ?: run {
                _uiState.update { it.copy(isConnecting = false, error = "Device not registered") }
                return@launch
            }
            val nickname = keystoreRepo.getDeviceNickname()

            when (val result = connectionRepository.sendConnectionRequest(code, deviceId, nickname)) {
                is Result.Success -> {
                    // Request sent — now listen on signaling for session acceptance
                    val requestId = result.data
                    listenForSessionAcceptance(deviceId, requestId)
                }
                is Result.Error -> {
                    _uiState.update {
                        it.copy(
                            isConnecting = false,
                            error = when (result.code) {
                                429 -> "Too many attempts. Please wait."
                                400 -> "Invalid or expired code."
                                else -> result.message
                            }
                        )
                    }
                }
            }
        }
    }

    private fun listenForSessionAcceptance(deviceId: String, requestId: String) {
        val backendUrl = com.sharencare.app.BuildConfig.BACKEND_URL
            .replace("https://", "wss://")
            .replace("http://", "ws://")

        // Connect to signaling with device token to receive acceptance
        signalingClient.connect(backendUrl, "device_$deviceId")

        viewModelScope.launch {
            // Set a timeout
            val timeoutJob = launch {
                kotlinx.coroutines.delay(90_000) // 90 second wait for host to respond
                if (_uiState.value.isConnecting) {
                    _uiState.update {
                        it.copy(isConnecting = false, error = "Host did not respond. Try again.")
                    }
                }
            }

            signalingClient.messages.collect { message ->
                when (message) {
                    is SignalingMessage.SessionEnd -> {
                        if (message.reason == "rejected") {
                            timeoutJob.cancel()
                            _uiState.update {
                                it.copy(isConnecting = false, error = "Connection was rejected by host.")
                            }
                        }
                    }
                    is SignalingMessage.Offer -> {
                        // Session accepted — sessionId comes via first signaling message
                        timeoutJob.cancel()
                        // The sessionId is stored in the keystore by this point
                        val storedToken = keystoreRepo.getSessionToken()
                        if (storedToken != null) {
                            _uiState.update {
                                it.copy(isConnecting = false, sessionId = requestId)
                            }
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    fun clearError() = _uiState.update { it.copy(error = null) }
}

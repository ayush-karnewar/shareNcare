package com.sharencare.app.ui.screens.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.BuildConfig
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.remote.signaling.SignalingClient
import com.sharencare.app.data.remote.signaling.SignalingMessage
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.DeviceRepository
import com.sharencare.app.data.repository.Result
import com.sharencare.app.domain.model.ConnectionCode
import com.sharencare.app.domain.model.ConnectionRequest
import com.sharencare.app.domain.model.DeviceInfo
import com.sharencare.app.ui.screens.incoming.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject

data class HomeUiState(
    val deviceInfo: DeviceInfo? = null,
    val connectionCode: ConnectionCode? = null,
    val isGeneratingCode: Boolean = false,
    val isOnline: Boolean = false,
    val pendingRequestId: String? = null,
    val error: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val deviceRepository: DeviceRepository,
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository,
    private val signalingClient: SignalingClient
) : ViewModel() {

    private val TAG = "HomeVM"
    private val POLL_INTERVAL_MS = 3_000L

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private var pollJob: Job? = null

    init {
        viewModelScope.launch {
            loadDeviceInfoAndCode()
        }
    }

    private suspend fun loadDeviceInfoAndCode() {
        // Step 1: Register / load device
        Log.d(TAG, "Step 1: Loading device info")
        var info = deviceRepository.getDeviceInfo()
        if (info == null) {
            val nickname = keystoreRepo.getDeviceNickname()
            Log.d(TAG, "Step 1: No cached device — registering with backend")
            when (val r = deviceRepository.registerDevice(nickname)) {
                is Result.Success -> {
                    info = r.data
                    Log.d(TAG, "Step 1: Registered — code=${info.deviceCode}, id=${info.deviceId}")
                }
                is Result.Error -> {
                    Log.e(TAG, "Step 1 FAILED: ${r.message}")
                    _uiState.update { it.copy(error = "Registration failed: ${r.message}") }
                    return
                }
            }
        } else {
            Log.d(TAG, "Step 1: Cached device — code=${info.deviceCode}")
        }
        _uiState.update { it.copy(deviceInfo = info) }

        // Step 2: Generate connection code
        generateCode()

        // Step 3: Start polling for incoming requests
        startPolling()
    }

    fun generateCode() {
        viewModelScope.launch {
            val deviceId = keystoreRepo.getDeviceId() ?: return@launch
            Log.d(TAG, "Step 2: Generating connection code for $deviceId")
            _uiState.update { it.copy(isGeneratingCode = true) }
            when (val result = connectionRepository.generateConnectionCode(deviceId)) {
                is Result.Success -> {
                    Log.d(TAG, "Step 2: Code = ${result.data.code}")
                    _uiState.update { it.copy(connectionCode = result.data, isGeneratingCode = false) }
                }
                is Result.Error -> {
                    Log.e(TAG, "Step 2 FAILED: ${result.message}")
                    _uiState.update { it.copy(isGeneratingCode = false, error = result.message) }
                }
            }
        }
    }

    /**
     * Step 3: REST polling for incoming connection requests.
     * Polls GET /api/v1/poll/requests?device_id=xxx every 3 seconds.
     * On finding a pending request, stores it and navigates to the approval screen.
     * No WebSocket needed for this phase.
     */
    private fun startPolling() {
        pollJob?.cancel()
        pollJob = viewModelScope.launch {
            val deviceId = keystoreRepo.getDeviceId() ?: return@launch
            Log.d(TAG, "Step 3: Starting REST poll for device $deviceId")
            _uiState.update { it.copy(isOnline = true) }

            while (isActive) {
                try {
                    when (val result = connectionRepository.pollPendingRequests(deviceId)) {
                        is Result.Success -> {
                            val requests = result.data
                            if (requests.isNotEmpty()) {
                                val first = requests.first()
                                // Only surface if not already handling one
                                if (_uiState.value.pendingRequestId == null) {
                                    Log.d(TAG, "Step 3: Incoming request from ${first.controllerNickname} (id=${first.requestId})")
                                    SessionManager.pendingRequest = ConnectionRequest(
                                        requestId = first.requestId,
                                        controllerDeviceId = first.controllerDeviceId,
                                        controllerNickname = first.controllerNickname,
                                        receivedAt = first.createdAt
                                    )
                                    _uiState.update { it.copy(pendingRequestId = first.requestId) }
                                }
                            }
                        }
                        is Result.Error -> {
                            Log.w(TAG, "Step 3: Poll error: ${result.message}")
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Step 3: Poll exception: ${e.message}")
                }
                delay(POLL_INTERVAL_MS)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
        _uiState.update { it.copy(isOnline = false) }
    }

    fun clearPendingRequest() = _uiState.update { it.copy(pendingRequestId = null) }
    fun clearError() = _uiState.update { it.copy(error = null) }

    fun formatDeviceCode(code: String): String {
        return if (code.length == 9)
            "${code.substring(0, 3)}-${code.substring(3, 6)}-${code.substring(6)}"
        else code
    }

    override fun onCleared() {
        super.onCleared()
        stopPolling()
    }
}

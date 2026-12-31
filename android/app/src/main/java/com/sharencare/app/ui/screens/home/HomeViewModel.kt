package com.sharencare.app.ui.screens.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.remote.signaling.SignalingClient
import com.sharencare.app.data.remote.signaling.SignalingMessage
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.DeviceRepository
import com.sharencare.app.data.repository.Result
import com.sharencare.app.domain.model.ConnectionCode
import com.sharencare.app.domain.model.DeviceInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val deviceInfo: DeviceInfo? = null,
    val connectionCode: ConnectionCode? = null,
    val isGeneratingCode: Boolean = false,
    val isConnectedToSignaling: Boolean = false,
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

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            loadDeviceInfo()
            generateCode()
        }
        observeSignaling()
    }

    private suspend fun loadDeviceInfo() {
        // Try local first
        var info = deviceRepository.getDeviceInfo()

        // If not registered yet, register now
        if (info == null) {
            Log.d("HomeVM", "No local device info, registering...")
            val nickname = keystoreRepo.getDeviceNickname()
            when (val result = deviceRepository.registerDevice(nickname)) {
                is Result.Success -> info = result.data
                is Result.Error   -> {
                    Log.e("HomeVM", "Registration failed: ${result.message}")
                    _uiState.update { it.copy(error = "Could not reach server: ${result.message}") }
                    return
                }
            }
        }

        _uiState.update { it.copy(deviceInfo = info) }
        Log.d("HomeVM", "Device loaded: ${info?.deviceCode}")
    }

    fun generateCode() {
        viewModelScope.launch {
            val deviceId = keystoreRepo.getDeviceId()
            if (deviceId == null) {
                Log.w("HomeVM", "generateCode called before device registered")
                return@launch
            }

            _uiState.update { it.copy(isGeneratingCode = true) }

            when (val result = connectionRepository.generateConnectionCode(deviceId)) {
                is Result.Success -> {
                    _uiState.update {
                        it.copy(connectionCode = result.data, isGeneratingCode = false)
                    }
                }
                is Result.Error -> {
                    Log.e("HomeVM", "Code generation failed: ${result.message}")
                    _uiState.update {
                        it.copy(isGeneratingCode = false, error = result.message)
                    }
                }
            }
        }
    }

    private fun observeSignaling() {
        viewModelScope.launch {
            signalingClient.messages.collect { message ->
                when (message) {
                    is SignalingMessage.Connected    -> _uiState.update { it.copy(isConnectedToSignaling = true) }
                    is SignalingMessage.Disconnected -> _uiState.update { it.copy(isConnectedToSignaling = false) }
                    else -> {}
                }
            }
        }
    }

    fun clearError() = _uiState.update { it.copy(error = null) }

    fun formatDeviceCode(code: String): String {
        return if (code.length == 9)
            "${code.substring(0,3)}-${code.substring(3,6)}-${code.substring(6)}"
        else code
    }
}

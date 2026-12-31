package com.sharencare.app.ui.screens.permissions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.local.entities.SessionHistoryEntity
import com.sharencare.app.data.local.dao.SessionHistoryDao
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.Result
import com.sharencare.app.domain.model.*
import com.sharencare.app.ui.screens.incoming.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

data class SessionPermissionsUiState(
    val controllerNickname: String? = null,
    val controllerDeviceId: String? = null,
    val selectedDuration: DurationType = DurationType.FIFTEEN_MINUTES,
    val customMinutes: Int = 30,
    val viewOnly: Boolean = true,
    val touchEnabled: Boolean = false,
    val textInputEnabled: Boolean = false,
    val navigationEnabled: Boolean = false,
    val clipboardEnabled: Boolean = false,
    val appAccessEnabled: Boolean = false,
    val isStarting: Boolean = false,
    val sessionId: String? = null,
    val error: String? = null
)

@HiltViewModel
class SessionPermissionsViewModel @Inject constructor(
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository,
    private val sessionHistoryDao: SessionHistoryDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(SessionPermissionsUiState())
    val uiState: StateFlow<SessionPermissionsUiState> = _uiState.asStateFlow()

    fun loadRequest(requestId: String) {
        val pending = SessionManager.pendingRequest
        if (pending?.requestId == requestId) {
            _uiState.update {
                it.copy(
                    controllerNickname = pending.controllerNickname,
                    controllerDeviceId = pending.controllerDeviceId
                )
            }
        }
    }

    fun onDurationSelected(type: DurationType) = _uiState.update { it.copy(selectedDuration = type) }
    fun onCustomMinutesChanged(m: Int) = _uiState.update { it.copy(customMinutes = m) }
    fun onViewOnlyChanged(v: Boolean) = _uiState.update {
        it.copy(viewOnly = v,
            touchEnabled = if (v) false else it.touchEnabled,
            textInputEnabled = if (v) false else it.textInputEnabled,
            navigationEnabled = if (v) false else it.navigationEnabled,
            clipboardEnabled = if (v) false else it.clipboardEnabled)
    }
    fun onTouchChanged(v: Boolean) = _uiState.update { it.copy(touchEnabled = v) }
    fun onTextInputChanged(v: Boolean) = _uiState.update { it.copy(textInputEnabled = v) }
    fun onNavigationChanged(v: Boolean) = _uiState.update { it.copy(navigationEnabled = v) }
    fun onClipboardChanged(v: Boolean) = _uiState.update { it.copy(clipboardEnabled = v) }
    fun clearError() = _uiState.update { it.copy(error = null) }

    fun startSession(requestId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isStarting = true, error = null) }

            val hostId = keystoreRepo.getDeviceId() ?: run {
                _uiState.update { it.copy(isStarting = false, error = "Device not registered") }
                return@launch
            }

            val state = _uiState.value
            val permissions = SessionPermissions(
                viewOnly = state.viewOnly,
                touch = state.touchEnabled,
                textInput = state.textInputEnabled,
                navigation = state.navigationEnabled,
                clipboard = state.clipboardEnabled,
                appAccess = state.appAccessEnabled
            )
            val duration = when (state.selectedDuration) {
                DurationType.CUSTOM -> SessionDuration(DurationType.CUSTOM, state.customMinutes * 60)
                else -> SessionDuration(state.selectedDuration)
            }

            when (val result = connectionRepository.acceptConnection(requestId, hostId, permissions, duration)) {
                is Result.Success -> {
                    val config = result.data.copy(
                        controllerDeviceId = state.controllerDeviceId ?: "",
                        controllerNickname = state.controllerNickname ?: "Unknown"
                    )
                    SessionManager.setActiveSession(config)

                    // Record in history
                    sessionHistoryDao.insert(
                        SessionHistoryEntity(
                            id = config.sessionId,
                            peerDeviceId = config.controllerDeviceId,
                            peerNickname = config.controllerNickname,
                            role = "host",
                            startedAt = System.currentTimeMillis(),
                            endedAt = null,
                            durationSecs = null,
                            endReason = null
                        )
                    )

                    _uiState.update { it.copy(isStarting = false, sessionId = config.sessionId) }
                }
                is Result.Error -> {
                    _uiState.update { it.copy(isStarting = false, error = result.message) }
                }
            }
        }
    }
}

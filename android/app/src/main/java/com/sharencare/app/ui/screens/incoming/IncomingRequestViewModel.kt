package com.sharencare.app.ui.screens.incoming

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.local.dao.TrustedContactDao
import com.sharencare.app.data.repository.ConnectionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class IncomingRequestUiState(
    val requestId: String = "",
    val controllerDeviceId: String? = null,
    val controllerNickname: String? = null,
    val isTrustedContact: Boolean = false,
    val isLoading: Boolean = false
)

@HiltViewModel
class IncomingRequestViewModel @Inject constructor(
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository,
    private val trustedContactDao: TrustedContactDao
) : ViewModel() {

    private val _uiState = MutableStateFlow(IncomingRequestUiState())
    val uiState: StateFlow<IncomingRequestUiState> = _uiState.asStateFlow()

    // In a real implementation this comes from the signaling push notification
    // For now we store a pending request in a shared singleton (SessionManager)
    fun loadRequest(requestId: String) {
        viewModelScope.launch {
            val pending = SessionManager.pendingRequest
            if (pending != null && pending.requestId == requestId) {
                val trusted = trustedContactDao.getByDeviceId(pending.controllerDeviceId) != null
                _uiState.update {
                    it.copy(
                        requestId = requestId,
                        controllerDeviceId = pending.controllerDeviceId,
                        controllerNickname = pending.controllerNickname,
                        isTrustedContact = trusted
                    )
                }
            }
        }
    }

    fun reject(requestId: String) {
        viewModelScope.launch {
            val hostId = keystoreRepo.getDeviceId() ?: return@launch
            connectionRepository.rejectConnection(requestId, hostId)
            SessionManager.pendingRequest = null
        }
    }
}

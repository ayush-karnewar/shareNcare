package com.sharencare.app.ui.screens.settings

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.repository.DeviceRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val nickname: String = "My Device",
    val deviceCode: String? = null,
    val darkTheme: Boolean = true,
    val defaultQuality: String = "720p",
    val accessibilityEnabled: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val autoDisconnectOnLock: Boolean = true
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val keystoreRepo: KeystoreRepository,
    private val deviceRepository: DeviceRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val info = deviceRepository.getDeviceInfo()
            val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
            val a11yEnabled = am.isEnabled && am.installedAccessibilityServiceList
                .any { it.id.contains(context.packageName) }

            _uiState.update {
                it.copy(
                    nickname = info?.nickname ?: "My Device",
                    deviceCode = info?.deviceCode,
                    accessibilityEnabled = a11yEnabled
                )
            }
        }
    }

    fun updateNickname(nickname: String) {
        viewModelScope.launch {
            deviceRepository.updateNickname(nickname)
            _uiState.update { it.copy(nickname = nickname) }
        }
    }

    fun setDarkTheme(dark: Boolean) {
        _uiState.update { it.copy(darkTheme = dark) }
        // TODO: persist to DataStore and apply AppCompatDelegate
    }

    fun setAutoDisconnectOnLock(enabled: Boolean) {
        _uiState.update { it.copy(autoDisconnectOnLock = enabled) }
        // TODO: persist to DataStore
    }
}

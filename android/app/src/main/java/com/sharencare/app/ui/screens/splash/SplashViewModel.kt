package com.sharencare.app.ui.screens.splash

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.repository.DeviceRepository
import com.sharencare.app.data.repository.Result
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val keystoreRepo: KeystoreRepository,
    private val deviceRepository: DeviceRepository
) : ViewModel() {

    // null = still loading, true = show onboarding, false = go to home
    private val _shouldShowOnboarding = MutableStateFlow<Boolean?>(null)
    val shouldShowOnboarding: StateFlow<Boolean?> = _shouldShowOnboarding.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                // Always attempt registration — idempotent if already registered
                val result = deviceRepository.getOrRegisterDevice()
                when (result) {
                    is Result.Success -> Log.d("SplashVM", "Device ready: ${result.data.deviceCode}")
                    is Result.Error   -> Log.e("SplashVM", "Registration failed: ${result.message}")
                }
            } catch (e: Exception) {
                Log.e("SplashVM", "Registration exception: ${e.message}")
            }

            val onboardingDone = try {
                keystoreRepo.isOnboardingDone()
            } catch (e: Exception) { false }

            _shouldShowOnboarding.value = !onboardingDone
        }
    }
}

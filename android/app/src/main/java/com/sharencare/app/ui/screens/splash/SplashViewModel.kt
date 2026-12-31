package com.sharencare.app.ui.screens.splash

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.repository.DeviceRepository
import com.sharencare.app.data.repository.Result
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import javax.inject.Inject

@HiltViewModel
class SplashViewModel @Inject constructor(
    private val keystoreRepo: KeystoreRepository,
    private val deviceRepository: DeviceRepository
) : ViewModel() {

    private val _shouldShowOnboarding = MutableStateFlow<Boolean?>(null)
    val shouldShowOnboarding: StateFlow<Boolean?> = _shouldShowOnboarding.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                // 10-second timeout — if network is slow, fall back to cache
                withTimeout(10_000L) {
                    deviceRepository.getOrRegisterDevice()
                }
            } catch (e: TimeoutCancellationException) {
                Log.w("SplashVM", "Registration timed out — using cached device if available")
            } catch (e: Exception) {
                Log.e("SplashVM", "Registration error: ${e.message}")
            }

            val onboardingDone = try {
                keystoreRepo.isOnboardingDone()
            } catch (e: Exception) { false }

            _shouldShowOnboarding.value = !onboardingDone
        }
    }
}

package com.sharencare.app.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.keystore.KeystoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val keystoreRepo: KeystoreRepository
) : ViewModel() {

    fun completeOnboarding() {
        viewModelScope.launch {
            keystoreRepo.setOnboardingDone()
        }
    }
}

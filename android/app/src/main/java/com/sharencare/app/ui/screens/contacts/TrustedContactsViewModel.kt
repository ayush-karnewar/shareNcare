package com.sharencare.app.ui.screens.contacts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.local.dao.TrustedContactDao
import com.sharencare.app.data.local.entities.TrustedContactEntity
import com.sharencare.app.domain.model.TrustedContact
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class TrustedContactsViewModel @Inject constructor(
    private val trustedContactDao: TrustedContactDao
) : ViewModel() {

    val contacts = trustedContactDao.getAll().map { list ->
        list.map { entity ->
            TrustedContact(
                deviceId = entity.deviceId,
                nickname = entity.nickname,
                addedAt = entity.addedAt,
                lastConnected = entity.lastConnected
            )
        }
    }

    fun addContact(deviceId: String, nickname: String) {
        viewModelScope.launch {
            trustedContactDao.insert(
                TrustedContactEntity(
                    deviceId = deviceId,
                    nickname = nickname,
                    addedAt = System.currentTimeMillis(),
                    lastConnected = null
                )
            )
        }
    }

    fun removeContact(deviceId: String) {
        viewModelScope.launch { trustedContactDao.delete(deviceId) }
    }
}

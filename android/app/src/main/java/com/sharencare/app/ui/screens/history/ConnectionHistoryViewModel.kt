package com.sharencare.app.ui.screens.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.data.local.dao.SessionHistoryDao
import com.sharencare.app.domain.model.SessionHistoryEntry
import com.sharencare.app.domain.model.SessionRole
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ConnectionHistoryViewModel @Inject constructor(
    private val sessionHistoryDao: SessionHistoryDao
) : ViewModel() {

    val history = sessionHistoryDao.getAllHistory().map { list ->
        list.map { entity ->
            SessionHistoryEntry(
                id = entity.id,
                peerDeviceId = entity.peerDeviceId,
                peerNickname = entity.peerNickname,
                role = if (entity.role == "host") SessionRole.HOST else SessionRole.CONTROLLER,
                startedAt = entity.startedAt,
                endedAt = entity.endedAt,
                durationSecs = entity.durationSecs,
                endReason = entity.endReason
            )
        }
    }

    fun deleteEntry(id: String) {
        viewModelScope.launch { sessionHistoryDao.delete(id) }
    }

    fun clearHistory() {
        viewModelScope.launch { sessionHistoryDao.clearAll() }
    }
}

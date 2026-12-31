package com.sharencare.app.data.repository

import com.sharencare.app.data.local.dao.SessionHistoryDao
import com.sharencare.app.data.local.entities.SessionHistoryEntity
import com.sharencare.app.domain.model.SessionHistoryEntry
import com.sharencare.app.domain.model.SessionRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SessionHistoryRepository @Inject constructor(
    private val dao: SessionHistoryDao
) {
    val recentHistory: Flow<List<SessionHistoryEntry>> =
        dao.getRecentHistory(50).map { list ->
            list.map { it.toDomain() }
        }

    val allHistory: Flow<List<SessionHistoryEntry>> =
        dao.getAllHistory().map { list ->
            list.map { it.toDomain() }
        }

    suspend fun record(entry: SessionHistoryEntity) = dao.insert(entry)

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun clearAll() = dao.clearAll()

    private fun SessionHistoryEntity.toDomain() = SessionHistoryEntry(
        id          = id,
        peerDeviceId = peerDeviceId,
        peerNickname = peerNickname,
        role        = if (role == "host") SessionRole.HOST else SessionRole.CONTROLLER,
        startedAt   = startedAt,
        endedAt     = endedAt,
        durationSecs = durationSecs,
        endReason   = endReason
    )
}

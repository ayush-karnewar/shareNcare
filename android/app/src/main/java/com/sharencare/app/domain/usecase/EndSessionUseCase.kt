package com.sharencare.app.domain.usecase

import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.local.dao.SessionHistoryDao
import com.sharencare.app.data.local.entities.SessionHistoryEntity
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.domain.model.EndReason
import com.sharencare.app.domain.model.SessionConfig
import com.sharencare.app.service.ShareNAccessibilityService
import com.sharencare.app.ui.screens.incoming.SessionManager
import javax.inject.Inject

class EndSessionUseCase @Inject constructor(
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository,
    private val sessionHistoryDao: SessionHistoryDao
) {
    suspend operator fun invoke(
        config: SessionConfig,
        reason: EndReason,
        elapsedSecs: Int
    ) {
        // 1. Revoke accessibility immediately
        ShareNAccessibilityService.revokeSession()

        // 2. Persist history
        val now = System.currentTimeMillis()
        sessionHistoryDao.insert(
            SessionHistoryEntity(
                id           = config.sessionId,
                peerDeviceId = config.controllerDeviceId.ifBlank { config.hostDeviceId },
                peerNickname = config.controllerNickname,
                role         = "host",
                startedAt    = config.startedAt,
                endedAt      = now,
                durationSecs = elapsedSecs,
                endReason    = reason.name
            )
        )

        // 3. Backend cleanup
        val token = keystoreRepo.getSessionToken()
        if (token != null) {
            connectionRepository.endSession(config.sessionId, token)
        }

        // 4. Clear in-memory session
        SessionManager.clearActiveSession()
    }
}

package com.sharencare.app.domain.usecase

import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.repository.Result
import com.sharencare.app.domain.model.ConnectionCode
import javax.inject.Inject

class GenerateConnectionCodeUseCase @Inject constructor(
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository
) {
    suspend operator fun invoke(): Result<ConnectionCode> {
        val deviceId = keystoreRepo.getDeviceId()
            ?: return Result.Error("Device not registered")
        return connectionRepository.generateConnectionCode(deviceId)
    }
}

package com.sharencare.app.data.repository

import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.remote.api.RegisterDeviceRequest
import com.sharencare.app.data.remote.api.ShareNCareApiService
import com.sharencare.app.domain.model.DeviceInfo
import javax.inject.Inject
import javax.inject.Singleton

sealed class Result<out T> {
    data class Success<T>(val data: T) : Result<T>()
    data class Error(val message: String, val code: Int = -1) : Result<Nothing>()
}

@Singleton
class DeviceRepository @Inject constructor(
    private val api: ShareNCareApiService,
    private val keystoreRepo: KeystoreRepository
) {
    suspend fun getOrRegisterDevice(): Result<DeviceInfo> {
        val existingCode = keystoreRepo.getDeviceCode()
        val existingId = keystoreRepo.getDeviceId()
        val nickname = keystoreRepo.getDeviceNickname()

        if (existingCode != null && existingId != null) {
            return Result.Success(DeviceInfo(existingCode, existingId, nickname))
        }

        return registerDevice(nickname)
    }

    suspend fun registerDevice(nickname: String): Result<DeviceInfo> {
        return try {
            val fingerprint = keystoreRepo.generateDeviceFingerprint()
            val response = api.registerDevice(
                RegisterDeviceRequest(deviceFingerprint = fingerprint, nickname = nickname)
            )
            if (response.isSuccessful) {
                val body = response.body()!!
                keystoreRepo.setDeviceCode(body.deviceCode)
                keystoreRepo.setDeviceId(body.deviceId)
                keystoreRepo.setDeviceNickname(nickname)
                Result.Success(DeviceInfo(body.deviceCode, body.deviceId, nickname))
            } else {
                Result.Error("Registration failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun getDeviceInfo(): DeviceInfo? {
        val code = keystoreRepo.getDeviceCode() ?: return null
        val id = keystoreRepo.getDeviceId() ?: return null
        val nickname = keystoreRepo.getDeviceNickname()
        return DeviceInfo(code, id, nickname)
    }

    suspend fun updateNickname(nickname: String) {
        keystoreRepo.setDeviceNickname(nickname)
    }
}

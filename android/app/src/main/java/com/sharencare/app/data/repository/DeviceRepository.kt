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
    /**
     * Always calls the backend register endpoint (idempotent — same fingerprint
     * returns the same device_id). This ensures the local cache stays in sync
     * even after a backend switch or fresh install.
     */
    suspend fun getOrRegisterDevice(): Result<DeviceInfo> {
        val nickname = keystoreRepo.getDeviceNickname()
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
                // Always update local cache with what the backend returns
                keystoreRepo.setDeviceCode(body.deviceCode)
                keystoreRepo.setDeviceId(body.deviceId)
                keystoreRepo.setDeviceNickname(nickname)
                Result.Success(DeviceInfo(body.deviceCode, body.deviceId, nickname))
            } else {
                // Backend failed — fall back to cached value if available
                val cachedCode = keystoreRepo.getDeviceCode()
                val cachedId   = keystoreRepo.getDeviceId()
                if (cachedCode != null && cachedId != null) {
                    Result.Success(DeviceInfo(cachedCode, cachedId, nickname))
                } else {
                    Result.Error("Registration failed: ${response.code()}", response.code())
                }
            }
        } catch (e: Exception) {
            // Network error — fall back to cache so the app stays usable offline
            val cachedCode = keystoreRepo.getDeviceCode()
            val cachedId   = keystoreRepo.getDeviceId()
            if (cachedCode != null && cachedId != null) {
                Result.Success(DeviceInfo(cachedCode, cachedId, nickname))
            } else {
                Result.Error("Network error: ${e.message}")
            }
        }
    }

    suspend fun getDeviceInfo(): DeviceInfo? {
        val code = keystoreRepo.getDeviceCode() ?: return null
        val id   = keystoreRepo.getDeviceId()   ?: return null
        val nickname = keystoreRepo.getDeviceNickname()
        return DeviceInfo(code, id, nickname)
    }

    suspend fun updateNickname(nickname: String) {
        keystoreRepo.setDeviceNickname(nickname)
    }
}

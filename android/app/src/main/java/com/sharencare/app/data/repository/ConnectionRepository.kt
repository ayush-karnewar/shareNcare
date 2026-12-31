package com.sharencare.app.data.repository

import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.remote.api.*
import com.sharencare.app.domain.model.*
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConnectionRepository @Inject constructor(
    private val api: ShareNCareApiService,
    private val keystoreRepo: KeystoreRepository
) {
    private fun bearerToken(deviceId: String) = "Bearer device_$deviceId"

    suspend fun generateConnectionCode(deviceId: String): Result<ConnectionCode> {
        return try {
            val response = api.generateCode(
                token = bearerToken(deviceId),
                request = GenerateCodeRequest(deviceId = deviceId)
            )
            if (response.isSuccessful) {
                val body = response.body()!!
                // Parse ISO8601 to millis (simplified)
                val expiresAt = System.currentTimeMillis() + (body.ttlSeconds * 1000L)
                Result.Success(ConnectionCode(body.code, expiresAt, body.ttlSeconds))
            } else {
                Result.Error("Code generation failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun validateCode(code: String): Result<String?> {
        return try {
            val response = api.validateCode(ValidateCodeRequest(code = code))
            if (response.isSuccessful) {
                val body = response.body()!!
                if (body.valid) Result.Success(body.hostNickname)
                else Result.Error("Invalid or expired code", 400)
            } else {
                Result.Error("Validation failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun sendConnectionRequest(
        code: String,
        controllerDeviceId: String,
        controllerNickname: String
    ): Result<String> {
        return try {
            val response = api.sendConnectionRequest(
                token = bearerToken(controllerDeviceId),
                request = ConnectRequest(
                    code = code,
                    controllerDeviceId = controllerDeviceId,
                    controllerNickname = controllerNickname
                )
            )
            if (response.isSuccessful) {
                Result.Success(response.body()!!.requestId)
            } else {
                Result.Error("Connection request failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun acceptConnection(
        requestId: String,
        hostDeviceId: String,
        permissions: SessionPermissions,
        duration: SessionDuration
    ): Result<SessionConfig> {
        return try {
            val response = api.respondToConnection(
                token = bearerToken(hostDeviceId),
                request = ConnectRespondRequest(
                    requestId = requestId,
                    accept = true,
                    permissions = permissions.toDto(),
                    duration = duration.toDto()
                )
            )
            if (response.isSuccessful) {
                val body = response.body()!!
                val turn = body.turnCredentials?.let {
                    TurnCredentials(it.urls, it.username, it.credential)
                }
                // Session token stored securely
                body.sessionToken?.let { keystoreRepo.storeSessionToken(it) }

                Result.Success(
                    SessionConfig(
                        sessionId = body.sessionId ?: "",
                        sessionToken = body.sessionToken ?: "",
                        hostDeviceId = hostDeviceId,
                        controllerDeviceId = "",
                        controllerNickname = "",
                        permissions = permissions,
                        duration = duration,
                        startedAt = System.currentTimeMillis(),
                        turnCredentials = turn
                    )
                )
            } else {
                Result.Error("Accept failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun rejectConnection(requestId: String, hostDeviceId: String): Result<Unit> {
        return try {
            val response = api.respondToConnection(
                token = bearerToken(hostDeviceId),
                request = ConnectRespondRequest(
                    requestId = requestId,
                    accept = false,
                    permissions = null,
                    duration = null
                )
            )
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Reject failed: ${response.code()}", response.code())
        } catch (e: Exception) {
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun endSession(sessionId: String, sessionToken: String): Result<Unit> {
        return try {
            val response = api.endSession("Bearer $sessionToken", sessionId)
            keystoreRepo.clearSessionToken()
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("End session failed: ${response.code()}", response.code())
        } catch (e: Exception) {
            keystoreRepo.clearSessionToken()
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun updatePermissions(
        sessionId: String,
        sessionToken: String,
        permissions: SessionPermissions
    ): Result<Unit> {
        return try {
            val response = api.updatePermissions(
                "Bearer $sessionToken",
                sessionId,
                UpdatePermissionsRequest(permissions.toDto())
            )
            if (response.isSuccessful) Result.Success(Unit)
            else Result.Error("Update permissions failed: ${response.code()}", response.code())
        } catch (e: Exception) {
            Result.Error("Network error: ${e.message}")
        }
    }

    // ----- Extension Mappers -----

    private fun SessionPermissions.toDto() = PermissionsDto(
        view = !viewOnly,
        touch = touch,
        textInput = textInput,
        navigation = navigation,
        clipboard = clipboard,
        appAccess = appAccess
    )

    private fun SessionDuration.toDto() = DurationDto(
        type = when (type) {
            DurationType.FIVE_MINUTES -> "minutes"
            DurationType.FIFTEEN_MINUTES -> "minutes"
            DurationType.THIRTY_MINUTES -> "minutes"
            DurationType.ONE_HOUR -> "minutes"
            DurationType.CUSTOM -> "custom"
            DurationType.UNLIMITED -> "unlimited"
        },
        value = when (type) {
            DurationType.FIVE_MINUTES -> 5
            DurationType.FIFTEEN_MINUTES -> 15
            DurationType.THIRTY_MINUTES -> 30
            DurationType.ONE_HOUR -> 60
            DurationType.CUSTOM -> valueSeconds / 60
            DurationType.UNLIMITED -> 0
        }
    )
}

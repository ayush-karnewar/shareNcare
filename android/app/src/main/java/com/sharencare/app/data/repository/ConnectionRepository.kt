package com.sharencare.app.data.repository

import android.util.Log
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
    private val TAG = "ConnectionRepo"

    // No prefix — the backend doesn't validate these tokens currently;
    // kept as a placeholder for future JWT-based device auth
    private fun bearerToken(deviceId: String) = "Bearer $deviceId"

    // ── Connection codes ──────────────────────────────────────────────────────

    suspend fun generateConnectionCode(deviceId: String): Result<ConnectionCode> {
        return try {
            Log.d(TAG, "Generating connection code for device $deviceId")
            val response = api.generateCode(
                token = bearerToken(deviceId),
                request = GenerateCodeRequest(deviceId = deviceId)
            )
            if (response.isSuccessful) {
                val body = response.body()!!
                val expiresAt = System.currentTimeMillis() + (body.ttlSeconds * 1000L)
                Log.d(TAG, "Code generated: ${body.code}, expires in ${body.ttlSeconds}s")
                Result.Success(ConnectionCode(body.code, expiresAt, body.ttlSeconds))
            } else {
                Log.e(TAG, "Code generation failed: HTTP ${response.code()}")
                Result.Error("Code generation failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Code generation exception: ${e.message}")
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun validateCode(code: String): Result<String?> {
        return try {
            Log.d(TAG, "Validating code: $code")
            val response = api.validateCode(ValidateCodeRequest(code = code))
            if (response.isSuccessful) {
                val body = response.body()!!
                if (body.valid) {
                    Log.d(TAG, "Code valid, host: ${body.hostNickname}")
                    Result.Success(body.hostNickname)
                } else {
                    Log.d(TAG, "Code invalid/expired")
                    Result.Error("Invalid or expired code", 400)
                }
            } else {
                Result.Error("Validation failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Validation exception: ${e.message}")
            Result.Error("Network error: ${e.message}")
        }
    }

    // ── Connection requests ───────────────────────────────────────────────────

    suspend fun sendConnectionRequest(
        code: String,
        controllerDeviceId: String,
        controllerNickname: String
    ): Result<String> {
        return try {
            Log.d(TAG, "Sending connection request with code $code")
            val response = api.sendConnectionRequest(
                token = bearerToken(controllerDeviceId),
                request = ConnectRequest(
                    code = code,
                    controllerDeviceId = controllerDeviceId,
                    controllerNickname = controllerNickname
                )
            )
            if (response.isSuccessful) {
                val requestId = response.body()!!.requestId
                Log.d(TAG, "Connection request sent, requestId=$requestId")
                Result.Success(requestId)
            } else {
                Log.e(TAG, "Connection request failed: HTTP ${response.code()}")
                Result.Error("Connection request failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Connection request exception: ${e.message}")
            Result.Error("Network error: ${e.message}")
        }
    }

    // ── Polling ───────────────────────────────────────────────────────────────

    /**
     * HOST: poll for pending connection requests.
     * Returns list of PendingRequestItem or empty list.
     */
    suspend fun pollPendingRequests(deviceId: String): Result<List<PendingRequestItem>> {
        return try {
            val response = api.pollPendingRequests(deviceId)
            if (response.isSuccessful) {
                val items = response.body()?.requests ?: emptyList()
                if (items.isNotEmpty()) Log.d(TAG, "Poll: ${items.size} pending request(s)")
                Result.Success(items)
            } else {
                Result.Error("Poll failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Result.Error("Poll network error: ${e.message}")
        }
    }

    /**
     * CONTROLLER: poll for the status of a sent request.
     * Returns PollStatusResponse with status = pending | accepted | rejected | expired
     */
    suspend fun pollRequestStatus(requestId: String, deviceId: String): Result<PollStatusResponse> {
        return try {
            val response = api.pollRequestStatus(requestId, deviceId)
            if (response.isSuccessful) {
                val body = response.body()!!
                Log.d(TAG, "Poll status: ${body.status} for request $requestId")
                Result.Success(body)
            } else {
                Result.Error("Poll status failed: ${response.code()}", response.code())
            }
        } catch (e: Exception) {
            Result.Error("Poll status network error: ${e.message}")
        }
    }

    // ── Accept / Reject ───────────────────────────────────────────────────────

    suspend fun acceptConnection(
        requestId: String,
        hostDeviceId: String,
        permissions: SessionPermissions,
        duration: SessionDuration
    ): Result<SessionConfig> {
        return try {
            Log.d(TAG, "Accepting request=$requestId hostId=$hostDeviceId")
            val requestBody = ConnectRespondRequest(
                requestId = requestId,
                accept = true,
                permissions = permissions.toDto(),
                duration = duration.toDto()
            )
            Log.d(TAG, "Sending: requestId=${requestBody.requestId} accept=${requestBody.accept}")

            val response = api.respondToConnection(
                token = bearerToken(hostDeviceId),
                request = requestBody
            )

            if (response.isSuccessful) {
                val body = response.body()!!
                val turn = body.turnCredentials?.let {
                    TurnCredentials(it.urls, it.username, it.credential)
                }
                body.sessionToken?.let { keystoreRepo.storeSessionToken(it) }
                Log.d(TAG, "Accept OK: sessionId=${body.sessionId}")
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
                // Parse the actual error message from the backend response body
                val errorBody = try {
                    response.errorBody()?.string() ?: ""
                } catch (e: Exception) { "" }
                val backendMessage = try {
                    com.google.gson.Gson().fromJson(errorBody, ApiError::class.java)?.message
                        ?: errorBody.take(200)
                } catch (e: Exception) { errorBody.take(200) }
                Log.e(TAG, "Accept FAILED: HTTP ${response.code()} — $backendMessage (requestId=$requestId)")
                Result.Error("Accept failed (${response.code()}): $backendMessage", response.code())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Accept exception: ${e.message}")
            Result.Error("Network error: ${e.message}")
        }
    }

    suspend fun rejectConnection(requestId: String, hostDeviceId: String): Result<Unit> {
        return try {
            Log.d(TAG, "Rejecting request $requestId")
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

    // ── Session ───────────────────────────────────────────────────────────────

    suspend fun endSession(sessionId: String, sessionToken: String): Result<Unit> {
        return try {
            Log.d(TAG, "Ending session $sessionId")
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

    // ── Mappers ───────────────────────────────────────────────────────────────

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
            DurationType.FIVE_MINUTES     -> "minutes"
            DurationType.FIFTEEN_MINUTES  -> "minutes"
            DurationType.THIRTY_MINUTES   -> "minutes"
            DurationType.ONE_HOUR         -> "minutes"
            DurationType.CUSTOM           -> "custom"
            DurationType.UNLIMITED        -> "unlimited"
        },
        value = when (type) {
            DurationType.FIVE_MINUTES     -> 5
            DurationType.FIFTEEN_MINUTES  -> 15
            DurationType.THIRTY_MINUTES   -> 30
            DurationType.ONE_HOUR         -> 60
            DurationType.CUSTOM           -> valueSeconds / 60
            DurationType.UNLIMITED        -> 0
        }
    )
}

package com.sharencare.app.data.remote.api

import retrofit2.Response
import retrofit2.http.*

interface ShareNCareApiService {

    @POST("api/v1/devices/register")
    suspend fun registerDevice(
        @Body request: RegisterDeviceRequest
    ): Response<RegisterDeviceResponse>

    @POST("api/v1/codes/generate")
    suspend fun generateCode(
        @Header("Authorization") token: String,
        @Body request: GenerateCodeRequest
    ): Response<GenerateCodeResponse>

    @POST("api/v1/codes/validate")
    suspend fun validateCode(
        @Body request: ValidateCodeRequest
    ): Response<ValidateCodeResponse>

    @POST("api/v1/connect/request")
    suspend fun sendConnectionRequest(
        @Header("Authorization") token: String,
        @Body request: ConnectRequest
    ): Response<ConnectRequestResponse>

    @POST("api/v1/connect/respond")
    suspend fun respondToConnection(
        @Header("Authorization") token: String,
        @Body request: ConnectRespondRequest
    ): Response<ConnectRespondResponse>

    @GET("api/v1/sessions/{sessionId}")
    suspend fun getSession(
        @Header("Authorization") token: String,
        @Path("sessionId") sessionId: String
    ): Response<SessionResponse>

    @DELETE("api/v1/sessions/{sessionId}")
    suspend fun endSession(
        @Header("Authorization") token: String,
        @Path("sessionId") sessionId: String
    ): Response<Unit>

    @PATCH("api/v1/sessions/{sessionId}/permissions")
    suspend fun updatePermissions(
        @Header("Authorization") token: String,
        @Path("sessionId") sessionId: String,
        @Body request: UpdatePermissionsRequest
    ): Response<Unit>

    @PATCH("api/v1/sessions/{sessionId}/duration")
    suspend fun updateDuration(
        @Header("Authorization") token: String,
        @Path("sessionId") sessionId: String,
        @Body request: UpdateDurationRequest
    ): Response<Unit>

    @GET("api/v1/health")
    suspend fun health(): Response<HealthResponse>

    // ── Polling ──────────────────────────────────────────────────────────────

    @GET("api/v1/poll/requests")
    suspend fun pollPendingRequests(
        @Query("device_id") deviceId: String
    ): Response<PollRequestsResponse>

    @GET("api/v1/poll/status")
    suspend fun pollRequestStatus(
        @Query("request_id") requestId: String,
        @Query("device_id") deviceId: String
    ): Response<PollStatusResponse>

    @DELETE("api/v1/poll/requests/{requestId}")
    suspend fun cancelRequest(
        @Path("requestId") requestId: String,
        @Query("device_id") deviceId: String
    ): Response<Unit>
}

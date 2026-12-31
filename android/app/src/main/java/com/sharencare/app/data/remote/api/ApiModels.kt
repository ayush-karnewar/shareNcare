package com.sharencare.app.data.remote.api

import com.google.gson.annotations.SerializedName

// --- Requests ---

data class RegisterDeviceRequest(
    @SerializedName("device_fingerprint") val deviceFingerprint: String,
    @SerializedName("nickname") val nickname: String
)

data class GenerateCodeRequest(
    @SerializedName("device_id") val deviceId: String
)

data class ValidateCodeRequest(
    @SerializedName("code") val code: String
)

data class ConnectRequest(
    @SerializedName("code") val code: String,
    @SerializedName("controller_device_id") val controllerDeviceId: String,
    @SerializedName("controller_nickname") val controllerNickname: String
)

data class ConnectRespondRequest(
    @SerializedName("request_id") val requestId: String,
    @SerializedName("accept") val accept: Boolean,
    @SerializedName("permissions") val permissions: PermissionsDto?,
    @SerializedName("duration") val duration: DurationDto?
)

data class PermissionsDto(
    @SerializedName("view") val view: Boolean,
    @SerializedName("touch") val touch: Boolean,
    @SerializedName("text_input") val textInput: Boolean,
    @SerializedName("navigation") val navigation: Boolean,
    @SerializedName("clipboard") val clipboard: Boolean,
    @SerializedName("app_access") val appAccess: Boolean
)

data class DurationDto(
    @SerializedName("type") val type: String,
    @SerializedName("value") val value: Int
)

data class UpdatePermissionsRequest(
    @SerializedName("permissions") val permissions: PermissionsDto
)

data class UpdateDurationRequest(
    @SerializedName("new_duration") val newDuration: DurationDto
)

// --- Responses ---

data class RegisterDeviceResponse(
    @SerializedName("device_code") val deviceCode: String,
    @SerializedName("device_id") val deviceId: String,
    @SerializedName("created") val created: Boolean
)

data class GenerateCodeResponse(
    @SerializedName("code") val code: String,
    @SerializedName("expires_at") val expiresAt: String,
    @SerializedName("ttl_seconds") val ttlSeconds: Int
)

data class ValidateCodeResponse(
    @SerializedName("valid") val valid: Boolean,
    @SerializedName("host_nickname") val hostNickname: String?
)

data class ConnectRequestResponse(
    @SerializedName("request_id") val requestId: String,
    @SerializedName("status") val status: String
)

data class ConnectRespondResponse(
    @SerializedName("session_id") val sessionId: String?,
    @SerializedName("session_token") val sessionToken: String?,
    @SerializedName("turn_credentials") val turnCredentials: TurnCredentialsDto?
)

data class TurnCredentialsDto(
    @SerializedName("urls") val urls: List<String>,
    @SerializedName("username") val username: String,
    @SerializedName("credential") val credential: String
)

data class SessionResponse(
    @SerializedName("session_id") val sessionId: String,
    @SerializedName("state") val state: String,
    @SerializedName("started_at") val startedAt: String?,
    @SerializedName("ended_at") val endedAt: String?
)

data class HealthResponse(
    @SerializedName("status") val status: String,
    @SerializedName("version") val version: String,
    @SerializedName("db") val db: String
)

// ── Polling responses ─────────────────────────────────────────────────────────

data class PendingRequestItem(
    @SerializedName("request_id") val requestId: String,
    @SerializedName("controller_device_id") val controllerDeviceId: String,
    @SerializedName("controller_nickname") val controllerNickname: String,
    @SerializedName("created_at") val createdAt: Long
)

data class PollRequestsResponse(
    @SerializedName("requests") val requests: List<PendingRequestItem>
)

data class PollStatusResponse(
    @SerializedName("status") val status: String,       // pending | accepted | rejected | expired
    @SerializedName("session_id") val sessionId: String?,
    @SerializedName("session_token") val sessionToken: String?,
    @SerializedName("turn_credentials") val turnCredentials: TurnCredentialsDto?,
    @SerializedName("permissions") val permissions: Map<String, Boolean>?,
    @SerializedName("duration_config") val durationConfig: Map<String, Any>?
)

data class ApiError(
    @SerializedName("error") val error: String,
    @SerializedName("message") val message: String,
    @SerializedName("retry_after") val retryAfter: Int?
)

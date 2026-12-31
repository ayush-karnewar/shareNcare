package com.sharencare.app.domain.model

import android.graphics.drawable.Drawable

// ----- Device -----
data class DeviceInfo(
    val deviceCode: String,      // 9-digit persistent ID
    val deviceId: String,        // UUID from backend
    val nickname: String
)

// ----- Connection Codes -----
data class ConnectionCode(
    val code: String,
    val expiresAt: Long,         // epoch millis
    val ttlSeconds: Int
)

// ----- Connection Request -----
data class ConnectionRequest(
    val requestId: String,
    val controllerDeviceId: String,
    val controllerNickname: String,
    val receivedAt: Long
)

// ----- Session -----
data class SessionConfig(
    val sessionId: String,
    val sessionToken: String,
    val hostDeviceId: String,
    val controllerDeviceId: String,
    val controllerNickname: String,
    val permissions: SessionPermissions,
    val duration: SessionDuration,
    val startedAt: Long,
    val turnCredentials: TurnCredentials?
)

data class SessionPermissions(
    val viewOnly: Boolean = true,
    val touch: Boolean = false,
    val textInput: Boolean = false,
    val navigation: Boolean = false,
    val clipboard: Boolean = false,
    val appAccess: Boolean = false
)

data class SessionDuration(
    val type: DurationType,
    val valueSeconds: Int = 0   // 0 = unlimited
)

enum class DurationType {
    FIVE_MINUTES,
    FIFTEEN_MINUTES,
    THIRTY_MINUTES,
    ONE_HOUR,
    CUSTOM,
    UNLIMITED
}

data class TurnCredentials(
    val urls: List<String>,
    val username: String,
    val credential: String
)

// ----- Network -----
data class NetworkStats(
    val latencyMs: Int,
    val bitrateKbps: Int,
    val packetLossPercent: Float,
    val connectionType: ConnectionType
)

enum class ConnectionType { P2P, RELAY, DISCONNECTED }

// ----- Privacy -----
enum class PrivacyMode { STANDARD, ALLOWLIST, BLOCKLIST }

data class AppInfo(
    val packageName: String,
    val appName: String,
    val icon: Drawable?,
    val viewAllowed: Boolean = true,
    val controlAllowed: Boolean = true
)

data class PrivacyConfig(
    val mode: PrivacyMode,
    val apps: List<AppInfo>
)

// ----- History -----
data class SessionHistoryEntry(
    val id: String,
    val peerDeviceId: String,
    val peerNickname: String?,
    val role: SessionRole,
    val startedAt: Long,
    val endedAt: Long?,
    val durationSecs: Int?,
    val endReason: String?
)

enum class SessionRole { HOST, CONTROLLER }

// ----- Contacts -----
data class TrustedContact(
    val deviceId: String,
    val nickname: String,
    val addedAt: Long,
    val lastConnected: Long?
)

// ----- Streaming -----
enum class StreamQuality(val label: String, val maxWidth: Int, val maxHeight: Int, val maxBitrate: Int) {
    LOW("360p", 640, 360, 500_000),
    MEDIUM("480p", 854, 480, 1_000_000),
    HIGH("720p", 1280, 720, 2_500_000),
    ULTRA("1080p", 1920, 1080, 5_000_000)
}

// ----- Session State -----
sealed class SessionState {
    object Idle : SessionState()
    object Connecting : SessionState()
    data class Active(val config: SessionConfig, val stats: NetworkStats?) : SessionState()
    data class PrivacyRestricted(val config: SessionConfig) : SessionState()
    data class Ended(val reason: EndReason) : SessionState()
    data class Error(val message: String) : SessionState()
}

enum class EndReason {
    HOST_DISCONNECT,
    CONTROLLER_DISCONNECT,
    EXPIRED,
    DEVICE_LOCKED,
    PERMISSION_REVOKED,
    NETWORK_ERROR,
    REJECTED
}

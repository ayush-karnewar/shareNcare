package com.sharencare.app.data.local.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "session_history")
data class SessionHistoryEntity(
    @PrimaryKey val id: String,
    val peerDeviceId: String,
    val peerNickname: String?,
    val role: String,                // "host" | "controller"
    val startedAt: Long,
    val endedAt: Long?,
    val durationSecs: Int?,
    val endReason: String?
)

@Entity(tableName = "trusted_contacts")
data class TrustedContactEntity(
    @PrimaryKey val deviceId: String,
    val nickname: String,
    val addedAt: Long,
    val lastConnected: Long?
)

@Entity(tableName = "app_privacy_config")
data class AppPrivacyConfigEntity(
    @PrimaryKey val packageName: String,
    val appName: String,
    val viewAllowed: Boolean,
    val controlAllowed: Boolean,
    val updatedAt: Long
)

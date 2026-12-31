package com.sharencare.app.data.webrtc

import com.google.gson.Gson
import java.util.UUID

/**
 * Protocol for sending touch/input events over WebRTC DataChannel.
 * All messages include a nonce for replay prevention.
 */

enum class InputEventType {
    TAP, SWIPE, SCROLL, LONG_PRESS, TEXT_INPUT, BACK, HOME
}

data class InputEvent(
    val type: InputEventType,
    val x: Float = 0f,       // normalized 0.0–1.0
    val y: Float = 0f,
    val x2: Float = 0f,      // end point for swipe
    val y2: Float = 0f,
    val text: String = "",
    val durationMs: Long = 0,
    val sessionId: String,
    val nonce: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis()
)

object RemoteInputProtocol {
    private val gson = Gson()

    fun encode(event: InputEvent): ByteArray = gson.toJson(event).toByteArray(Charsets.UTF_8)

    fun decode(bytes: ByteArray): InputEvent? = try {
        gson.fromJson(String(bytes, Charsets.UTF_8), InputEvent::class.java)
    } catch (e: Exception) {
        null
    }
}

data class PrivacyStatusMessage(
    val type: String = "privacy_status",
    val restricted: Boolean,
    val packageName: String?,
    val appName: String?,
    val timestamp: Long = System.currentTimeMillis()
)

object PrivacyProtocol {
    private val gson = Gson()

    fun encodeRestricted(packageName: String?, appName: String?): ByteArray =
        gson.toJson(PrivacyStatusMessage(restricted = true, packageName = packageName, appName = appName))
            .toByteArray(Charsets.UTF_8)

    fun encodeAllowed(): ByteArray =
        gson.toJson(PrivacyStatusMessage(restricted = false, packageName = null, appName = null))
            .toByteArray(Charsets.UTF_8)

    fun decode(bytes: ByteArray): PrivacyStatusMessage? = try {
        val str = String(bytes, Charsets.UTF_8)
        if (str.contains("\"privacy_status\"")) {
            gson.fromJson(str, PrivacyStatusMessage::class.java)
        } else null
    } catch (e: Exception) {
        null
    }
}

package com.sharencare.app.data.remote.signaling

import android.util.Log
import com.google.gson.Gson
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import okhttp3.*
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed class SignalingMessage {
    // WebRTC signaling
    data class Offer(val sdp: String, val nonce: String) : SignalingMessage()
    data class Answer(val sdp: String, val nonce: String) : SignalingMessage()
    data class IceCandidate(
        val candidate: String,
        val sdpMid: String?,
        val sdpMLineIndex: Int,
        val nonce: String
    ) : SignalingMessage()
    // Session control
    data class PermissionsUpdate(val permissions: Map<String, Boolean>) : SignalingMessage()
    data class SessionEnd(val reason: String) : SignalingMessage()
    data class PrivacyEvent(val restricted: Boolean, val app: String?) : SignalingMessage()
    data class Heartbeat(val timestamp: Long) : SignalingMessage()
    // Pre-session (host channel)
    data class IncomingRequest(
        val requestId: String,
        val controllerDeviceId: String,
        val controllerNickname: String
    ) : SignalingMessage()
    data class SessionAccepted(
        val sessionId: String,
        val sessionToken: String,
        val turnCredentials: Map<String, Any?>?
    ) : SignalingMessage()
    // Connection lifecycle
    data class Error(val message: String) : SignalingMessage()
    object Disconnected : SignalingMessage()
    object Connected : SignalingMessage()
}

data class SignalingEnvelope(
    val type: String,
    val payload: Map<String, Any?> = emptyMap(),
    val nonce: String = UUID.randomUUID().toString(),
    val timestamp: Long = System.currentTimeMillis()
)

@Singleton
class SignalingClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val gson: Gson
) {
    private val TAG = "SignalingClient"

    private var webSocket: WebSocket? = null
    private val _messages = MutableSharedFlow<SignalingMessage>(replay = 0, extraBufferCapacity = 64)
    val messages: SharedFlow<SignalingMessage> = _messages.asSharedFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var heartbeatJob: Job? = null

    /**
     * Connect to the pre-session device channel.
     * Used by the HOST to receive incoming connection requests.
     * URL: wss://…/ws/device/{deviceId}
     */
    fun connectDevice(backendUrl: String, deviceId: String) {
        val wsUrl = backendUrl
            .replace("https://", "wss://")
            .replace("http://", "ws://")
            .trimEnd('/') + "/ws/device/$deviceId"
        Log.d(TAG, "Connecting device channel: $wsUrl")
        connectToUrl(wsUrl)
    }

    /**
     * Connect to the session signaling channel.
     * Used by BOTH host and controller after session is accepted.
     * URL: wss://…/ws/signal/{sessionToken}
     */
    fun connectSession(backendUrl: String, sessionToken: String) {
        val wsUrl = backendUrl
            .replace("https://", "wss://")
            .replace("http://", "ws://")
            .trimEnd('/') + "/ws/signal/$sessionToken"
        Log.d(TAG, "Connecting session channel")
        connectToUrl(wsUrl)
    }

    /**
     * Legacy connect — kept for backward compatibility with ConnectViewModel.
     * Routes to the correct endpoint based on token prefix.
     */
    fun connect(backendUrl: String, token: String) {
        // token is always a session JWT for the session channel
        connectSession(backendUrl, token)
    }

    private fun connectToUrl(url: String) {
        // Close existing connection first
        webSocket?.close(1000, "Reconnecting")
        webSocket = null
        stopHeartbeat()

        val request = Request.Builder().url(url).build()
        webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d(TAG, "WebSocket connected to $url")
                scope.launch { _messages.emit(SignalingMessage.Connected) }
                startHeartbeat()
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                scope.launch { handleMessage(text) }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.e(TAG, "WebSocket failure: ${t.message} (code=${response?.code})")
                scope.launch { _messages.emit(SignalingMessage.Error(t.message ?: "Connection failed")) }
                stopHeartbeat()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d(TAG, "WebSocket closed: $code $reason")
                scope.launch { _messages.emit(SignalingMessage.Disconnected) }
                stopHeartbeat()
            }
        })
    }

    private suspend fun handleMessage(text: String) {
        try {
            val envelope = gson.fromJson(text, SignalingEnvelope::class.java)
            Log.d(TAG, "Received: type=${envelope.type}")

            val msg: SignalingMessage = when (envelope.type) {
                "offer" -> SignalingMessage.Offer(
                    sdp = envelope.payload["sdp"] as? String ?: return,
                    nonce = envelope.nonce
                )
                "answer" -> SignalingMessage.Answer(
                    sdp = envelope.payload["sdp"] as? String ?: return,
                    nonce = envelope.nonce
                )
                "ice_candidate" -> SignalingMessage.IceCandidate(
                    candidate = envelope.payload["candidate"] as? String ?: return,
                    sdpMid = envelope.payload["sdpMid"] as? String,
                    sdpMLineIndex = (envelope.payload["sdpMLineIndex"] as? Double)?.toInt() ?: 0,
                    nonce = envelope.nonce
                )
                "permissions_update" -> {
                    @Suppress("UNCHECKED_CAST")
                    val perms = envelope.payload["permissions"] as? Map<String, Boolean> ?: emptyMap()
                    SignalingMessage.PermissionsUpdate(perms)
                }
                "session_end" -> SignalingMessage.SessionEnd(
                    reason = envelope.payload["reason"] as? String ?: "unknown"
                )
                "privacy_event" -> SignalingMessage.PrivacyEvent(
                    restricted = envelope.payload["restricted"] as? Boolean ?: true,
                    app = envelope.payload["app"] as? String
                )
                "heartbeat" -> SignalingMessage.Heartbeat(
                    timestamp = (envelope.payload["timestamp"] as? Double)?.toLong()
                        ?: System.currentTimeMillis()
                )
                "incoming_request" -> SignalingMessage.IncomingRequest(
                    requestId = envelope.payload["request_id"] as? String ?: return,
                    controllerDeviceId = envelope.payload["controller_device_id"] as? String ?: return,
                    controllerNickname = envelope.payload["controller_nickname"] as? String ?: "Unknown"
                )
                "session_accepted" -> {
                    @Suppress("UNCHECKED_CAST")
                    SignalingMessage.SessionAccepted(
                        sessionId = envelope.payload["session_id"] as? String ?: return,
                        sessionToken = envelope.payload["session_token"] as? String ?: return,
                        turnCredentials = envelope.payload["turn_credentials"] as? Map<String, Any?>
                    )
                }
                else -> {
                    Log.w(TAG, "Unknown message type: ${envelope.type}")
                    return
                }
            }
            _messages.emit(msg)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse signaling message: ${e.message} raw=$text")
        }
    }

    fun sendOffer(sdp: String) = send("offer", mapOf("sdp" to sdp))
    fun sendAnswer(sdp: String) = send("answer", mapOf("sdp" to sdp))
    fun sendIceCandidate(candidate: String, sdpMid: String?, sdpMLineIndex: Int) =
        send("ice_candidate", mapOf(
            "candidate" to candidate,
            "sdpMid" to sdpMid,
            "sdpMLineIndex" to sdpMLineIndex
        ))
    fun sendPermissionsUpdate(permissions: Map<String, Boolean>) =
        send("permissions_update", mapOf("permissions" to permissions))
    fun sendSessionEnd(reason: String) = send("session_end", mapOf("reason" to reason))
    fun sendPrivacyEvent(restricted: Boolean, app: String?) =
        send("privacy_event", mapOf("restricted" to restricted, "app" to app))

    private fun send(type: String, payload: Map<String, Any?>) {
        val envelope = SignalingEnvelope(
            type = type,
            payload = payload,
            nonce = UUID.randomUUID().toString(),
            timestamp = System.currentTimeMillis()
        )
        val json = gson.toJson(envelope)
        webSocket?.send(json)
    }

    private fun startHeartbeat() {
        heartbeatJob = scope.launch {
            while (isActive) {
                delay(20_000)
                send("heartbeat", mapOf("timestamp" to System.currentTimeMillis()))
            }
        }
    }

    private fun stopHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    fun disconnect() {
        stopHeartbeat()
        webSocket?.close(1000, "Session ended")
        webSocket = null
    }

    fun isConnected() = webSocket != null
}

package com.sharencare.app.ui.screens.viewer

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sharencare.app.BuildConfig
import com.sharencare.app.data.keystore.KeystoreRepository
import com.sharencare.app.data.remote.signaling.SignalingClient
import com.sharencare.app.data.remote.signaling.SignalingMessage
import com.sharencare.app.data.repository.ConnectionRepository
import com.sharencare.app.data.webrtc.*
import com.sharencare.app.domain.model.*
import com.sharencare.app.ui.screens.incoming.SessionManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.webrtc.*
import javax.inject.Inject

data class RemoteViewerUiState(
    val peerName: String = "Host",
    val isConnected: Boolean = false,
    val isPrivacyRestricted: Boolean = false,
    val restrictedAppName: String? = null,
    val permissions: SessionPermissions = SessionPermissions(),
    val networkStats: NetworkStats? = null,
    val quality: String = "720p",
    val sessionEnded: Boolean = false
)

@HiltViewModel
class RemoteViewerViewModel @Inject constructor(
    private val webRtcManager: WebRtcManager,
    private val signalingClient: SignalingClient,
    private val connectionRepository: ConnectionRepository,
    private val keystoreRepo: KeystoreRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(RemoteViewerUiState())
    val uiState: StateFlow<RemoteViewerUiState> = _uiState.asStateFlow()

    private var sessionConfig: SessionConfig? = null
    private var screenWidth = 1080
    private var screenHeight = 1920
    private var dragStartOffset: Offset? = null
    private var statsJob: Job? = null
    private var currentQualityIndex = 2 // HIGH (720p) default

    private val qualities = StreamQuality.entries.toTypedArray()

    fun getEglBaseContext(): EglBase.Context {
        val eglBase = EglBase.create()
        return eglBase.getEglBaseContext()
    }

    fun initSession(sessionId: String) {
        val config = SessionManager.activeSession.value ?: return
        sessionConfig = config
        _uiState.update { it.copy(peerName = config.hostDeviceId, permissions = config.permissions) }

        webRtcManager.initialize()
        webRtcManager.createPeerConnection(
            stunServerUrl = BuildConfig.STUN_SERVER,
            turnCredentials = config.turnCredentials,
            isOffer = true  // Controller is the offerer
        )

        // Listen for WebRTC events
        viewModelScope.launch {
            webRtcManager.events.filterNotNull().collect { event ->
                when (event) {
                    is WebRtcEvent.LocalSdpReady -> {
                        signalingClient.sendOffer(event.sdp.description)
                    }
                    is WebRtcEvent.IceCandidateReady -> {
                        signalingClient.sendIceCandidate(
                            event.candidate.sdp,
                            event.candidate.sdpMid,
                            event.candidate.sdpMLineIndex
                        )
                    }
                    is WebRtcEvent.RemoteVideoTrackAdded -> {
                        _uiState.update { it.copy(isConnected = true) }
                    }
                    is WebRtcEvent.ConnectionStateChanged -> {
                        when (event.state) {
                            PeerConnection.PeerConnectionState.CONNECTED -> {
                                _uiState.update { it.copy(isConnected = true) }
                                startStatsPolling()
                            }
                            PeerConnection.PeerConnectionState.FAILED,
                            PeerConnection.PeerConnectionState.DISCONNECTED -> {
                                _uiState.update { it.copy(sessionEnded = true) }
                            }
                            else -> {}
                        }
                    }
                    is WebRtcEvent.DataChannelMessage -> {
                        handleDataChannelMessage(event.message)
                    }
                    else -> {}
                }
            }
        }

        // Connect signaling and create offer
        val backendWs = BuildConfig.BACKEND_URL
            .replace("https://", "wss://")
            .replace("http://", "ws://")
        signalingClient.connect(backendWs, config.sessionToken)

        viewModelScope.launch {
            signalingClient.messages.collect { message ->
                handleSignalingMessage(message)
            }
        }

        viewModelScope.launch {
            delay(500) // Wait for signaling connection
            val offer = webRtcManager.createOffer()
            offer?.let { signalingClient.sendOffer(it.description) }
        }
    }

    private suspend fun handleSignalingMessage(message: SignalingMessage) {
        when (message) {
            is SignalingMessage.Answer -> {
                val sdp = SessionDescription(SessionDescription.Type.ANSWER, message.sdp)
                webRtcManager.setRemoteDescription(sdp)
            }
            is SignalingMessage.IceCandidate -> {
                val candidate = IceCandidate(message.sdpMid, message.sdpMLineIndex, message.candidate)
                webRtcManager.addIceCandidate(candidate)
            }
            is SignalingMessage.PermissionsUpdate -> {
                val p = message.permissions
                val updated = SessionPermissions(
                    viewOnly = p["view"] == false,
                    touch = p["touch"] == true,
                    textInput = p["text_input"] == true,
                    navigation = p["navigation"] == true,
                    clipboard = p["clipboard"] == true,
                    appAccess = p["app_access"] == true
                )
                _uiState.update { it.copy(permissions = updated) }
            }
            is SignalingMessage.SessionEnd -> {
                _uiState.update { it.copy(sessionEnded = true) }
            }
            is SignalingMessage.PrivacyEvent -> {
                _uiState.update {
                    it.copy(
                        isPrivacyRestricted = message.restricted,
                        restrictedAppName = message.app
                    )
                }
            }
            else -> {}
        }
    }

    private fun handleDataChannelMessage(bytes: ByteArray) {
        val privacyMsg = PrivacyProtocol.decode(bytes)
        if (privacyMsg != null) {
            _uiState.update {
                it.copy(
                    isPrivacyRestricted = privacyMsg.restricted,
                    restrictedAppName = privacyMsg.appName
                )
            }
        }
    }

    fun attachRenderer(renderer: SurfaceViewRenderer) {
        // Will be called when remote video track arrives
        viewModelScope.launch {
            webRtcManager.events.filterNotNull().collect { event ->
                if (event is WebRtcEvent.RemoteVideoTrackAdded) {
                    event.track.addSink(renderer)
                }
            }
        }
    }

    fun onTap(offset: Offset) {
        val config = sessionConfig ?: return
        if (!_uiState.value.permissions.touch) return
        if (_uiState.value.isPrivacyRestricted) return

        val event = InputEvent(
            type = InputEventType.TAP,
            x = offset.x / screenWidth,
            y = offset.y / screenHeight,
            sessionId = config.sessionId
        )
        webRtcManager.sendDataChannelMessage(RemoteInputProtocol.encode(event))
    }

    fun onLongPress(offset: Offset) {
        val config = sessionConfig ?: return
        if (!_uiState.value.permissions.touch) return
        if (_uiState.value.isPrivacyRestricted) return

        val event = InputEvent(
            type = InputEventType.LONG_PRESS,
            x = offset.x / screenWidth,
            y = offset.y / screenHeight,
            durationMs = 800,
            sessionId = config.sessionId
        )
        webRtcManager.sendDataChannelMessage(RemoteInputProtocol.encode(event))
    }

    fun onDrag(currentPos: Offset, delta: Offset) {
        if (dragStartOffset == null) dragStartOffset = currentPos - delta
    }

    fun onDragEnd() {
        val config = sessionConfig ?: return
        val start = dragStartOffset ?: return
        if (!_uiState.value.permissions.touch) {
            dragStartOffset = null
            return
        }

        // Will be populated by the last drag position
        dragStartOffset = null
    }

    fun cycleQuality() {
        currentQualityIndex = (currentQualityIndex + 1) % qualities.size
        val q = qualities[currentQualityIndex]
        _uiState.update { it.copy(quality = q.label) }
        webRtcManager.applyQualityConstraints(q)
    }

    fun disconnect() {
        viewModelScope.launch {
            signalingClient.sendSessionEnd("ctrl_disconnect")
            signalingClient.disconnect()
            val config = sessionConfig
            if (config != null) {
                val token = keystoreRepo.getSessionToken()
                if (token != null) {
                    connectionRepository.endSession(config.sessionId, token)
                }
            }
            webRtcManager.release()
            SessionManager.clearActiveSession()
            _uiState.update { it.copy(sessionEnded = true) }
        }
    }

    private fun startStatsPolling() {
        statsJob = viewModelScope.launch {
            while (isActive) {
                delay(2000)
                webRtcManager.getConnectionStats { stats ->
                    val latency = ((stats["roundTripTime"] as? Double)?.times(1000))?.toInt() ?: 0
                    _uiState.update {
                        it.copy(networkStats = NetworkStats(
                            latencyMs = latency,
                            bitrateKbps = 0,
                            packetLossPercent = 0f,
                            connectionType = ConnectionType.P2P
                        ))
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        statsJob?.cancel()
        webRtcManager.release()
    }
}

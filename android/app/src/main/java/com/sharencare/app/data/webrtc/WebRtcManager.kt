package com.sharencare.app.data.webrtc

import android.content.Context
import android.util.Log
import com.sharencare.app.domain.model.StreamQuality
import com.sharencare.app.domain.model.TurnCredentials
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.webrtc.*
import javax.inject.Inject
import javax.inject.Singleton

sealed class WebRtcEvent {
    data class LocalSdpReady(val sdp: SessionDescription) : WebRtcEvent()
    data class IceCandidateReady(val candidate: IceCandidate) : WebRtcEvent()
    data class RemoteVideoTrackAdded(val track: VideoTrack) : WebRtcEvent()
    data class DataChannelMessage(val message: ByteArray) : WebRtcEvent()
    data class ConnectionStateChanged(val state: PeerConnection.PeerConnectionState) : WebRtcEvent()
    data class Error(val message: String) : WebRtcEvent()
    object DataChannelOpen : WebRtcEvent()
}

@Singleton
class WebRtcManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val TAG = "WebRtcManager"

    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var localVideoTrack: VideoTrack? = null
    private var localVideoSource: VideoSource? = null
    private var dataChannel: DataChannel? = null
    private var videoCapturer: VideoCapturer? = null

    private val _events = MutableStateFlow<WebRtcEvent?>(null)
    val events: StateFlow<WebRtcEvent?> = _events.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    // Shared callback for data channel messages (set externally)
    var onDataChannelMessage: ((ByteArray) -> Unit)? = null

    fun initialize() {
        val options = PeerConnectionFactory.InitializationOptions.builder(context)
            .setEnableInternalTracer(false)
            .createInitializationOptions()
        PeerConnectionFactory.initialize(options)

        val eglBase = EglBase.create()
        peerConnectionFactory = PeerConnectionFactory.builder()
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.getEglBaseContext()))
            .setVideoEncoderFactory(
                DefaultVideoEncoderFactory(eglBase.getEglBaseContext(), true, true)
            )
            .createPeerConnectionFactory()
    }

    fun createPeerConnection(
        stunServerUrl: String,
        turnCredentials: TurnCredentials?,
        isOffer: Boolean
    ) {
        val iceServers = buildList {
            add(PeerConnection.IceServer.builder(stunServerUrl).createIceServer())
            turnCredentials?.urls?.forEach { url ->
                add(
                    PeerConnection.IceServer.builder(url)
                        .setUsername(turnCredentials.username)
                        .setPassword(turnCredentials.credential)
                        .createIceServer()
                )
            }
        }

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        peerConnection = peerConnectionFactory?.createPeerConnection(
            rtcConfig,
            createPeerConnectionObserver()
        )

        if (isOffer) {
            // Controller side: create data channel for receiving input commands
            // (commands flow Controller→Host, but channel created by offerer)
            val dcInit = DataChannel.Init().apply {
                ordered = true
                negotiated = false
            }
            dataChannel = peerConnection?.createDataChannel("input", dcInit)
            dataChannel?.registerObserver(createDataChannelObserver())
        }
    }

    fun setLocalVideoTrack(videoTrack: VideoTrack) {
        localVideoTrack = videoTrack
        peerConnection?.addTrack(videoTrack, listOf("video_stream"))
    }

    suspend fun createOffer(): SessionDescription? {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
        }
        return try {
            suspendCancellableCoroutine { cont ->
                peerConnection?.createOffer(object : SdpObserver {
                    override fun onCreateSuccess(sdp: SessionDescription?) {
                        if (sdp == null) { cont.resume(null) {}; return }
                        peerConnection?.setLocalDescription(object : SdpObserver {
                            override fun onSetSuccess() = cont.resume(sdp) {}
                            override fun onSetFailure(err: String?) = cont.resume(null) {}
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onCreateFailure(p0: String?) {}
                        }, sdp)
                    }
                    override fun onCreateFailure(err: String?) = cont.resume(null) {}
                    override fun onSetSuccess() {}
                    override fun onSetFailure(p0: String?) {}
                }, constraints)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create offer: ${e.message}")
            null
        }
    }

    suspend fun createAnswer(): SessionDescription? {
        val constraints = MediaConstraints()
        return try {
            suspendCancellableCoroutine { cont ->
                peerConnection?.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(sdp: SessionDescription?) {
                        if (sdp == null) { cont.resume(null) {}; return }
                        peerConnection?.setLocalDescription(object : SdpObserver {
                            override fun onSetSuccess() = cont.resume(sdp) {}
                            override fun onSetFailure(err: String?) = cont.resume(null) {}
                            override fun onCreateSuccess(p0: SessionDescription?) {}
                            override fun onCreateFailure(p0: String?) {}
                        }, sdp)
                    }
                    override fun onCreateFailure(err: String?) = cont.resume(null) {}
                    override fun onSetSuccess() {}
                    override fun onSetFailure(p0: String?) {}
                }, constraints)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to create answer: ${e.message}")
            null
        }
    }

    suspend fun setRemoteDescription(sdp: SessionDescription) {
        try {
            suspendCancellableCoroutine<Unit> { cont ->
                peerConnection?.setRemoteDescription(object : SdpObserver {
                    override fun onSetSuccess() = cont.resume(Unit) {}
                    override fun onSetFailure(err: String?) = cont.resume(Unit) {}
                    override fun onCreateSuccess(p0: SessionDescription?) {}
                    override fun onCreateFailure(p0: String?) {}
                }, sdp)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to set remote description: ${e.message}")
        }
    }

    fun addIceCandidate(candidate: IceCandidate) {
        peerConnection?.addIceCandidate(candidate)
    }

    fun sendDataChannelMessage(data: ByteArray) {
        val buffer = DataChannel.Buffer(java.nio.ByteBuffer.wrap(data), true)
        dataChannel?.send(buffer)
    }

    fun getConnectionStats(callback: (Map<String, Any>) -> Unit) {
        peerConnection?.getStats { report ->
            val stats = mutableMapOf<String, Any>()
            report.statsMap.values.forEach { stat ->
                if (stat.type == "candidate-pair" && stat.members.containsKey("state")) {
                    if (stat.members["state"] == "succeeded") {
                        stats["roundTripTime"] = stat.members["currentRoundTripTime"] ?: 0.0
                        stats["bytesSent"] = stat.members["bytesSent"] ?: 0L
                        stats["bytesReceived"] = stat.members["bytesReceived"] ?: 0L
                    }
                }
                if (stat.type == "inbound-rtp") {
                    stats["packetsLost"] = stat.members["packetsLost"] ?: 0
                    stats["framesDecoded"] = stat.members["framesDecoded"] ?: 0
                }
            }
            callback(stats)
        }
    }

    private fun createPeerConnectionObserver() = object : PeerConnection.Observer {
        override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
        override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {}
        override fun onIceConnectionReceivingChange(receiving: Boolean) {}
        override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}

        override fun onIceCandidate(candidate: IceCandidate?) {
            candidate?.let {
                scope.launch { _events.emit(WebRtcEvent.IceCandidateReady(it)) }
            }
        }

        override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}

        override fun onAddStream(stream: MediaStream?) {}

        override fun onRemoveStream(stream: MediaStream?) {}

        override fun onDataChannel(channel: DataChannel?) {
            // Host side receives the data channel from controller
            channel?.let {
                dataChannel = it
                it.registerObserver(createDataChannelObserver())
            }
        }

        override fun onRenegotiationNeeded() {}

        override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
            val track = receiver?.track()
            if (track is VideoTrack) {
                scope.launch { _events.emit(WebRtcEvent.RemoteVideoTrackAdded(track)) }
            }
        }

        override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
            newState?.let {
                scope.launch { _events.emit(WebRtcEvent.ConnectionStateChanged(it)) }
            }
        }
    }

    private fun createDataChannelObserver() = object : DataChannel.Observer {
        override fun onBufferedAmountChange(previousAmount: Long) {}

        override fun onStateChange() {
            if (dataChannel?.state() == DataChannel.State.OPEN) {
                scope.launch { _events.emit(WebRtcEvent.DataChannelOpen) }
            }
        }

        override fun onMessage(buffer: DataChannel.Buffer?) {
            buffer?.let {
                val bytes = ByteArray(it.data.remaining())
                it.data.get(bytes)
                scope.launch { _events.emit(WebRtcEvent.DataChannelMessage(bytes)) }
                onDataChannelMessage?.invoke(bytes)
            }
        }
    }

    fun applyQualityConstraints(quality: StreamQuality) {
        val params = peerConnection?.senders
            ?.firstOrNull { it.track()?.kind() == MediaStreamTrack.VIDEO_TRACK_KIND }
            ?.parameters
        params?.let {
            it.encodings.forEach { encoding ->
                encoding.maxBitrateBps = quality.maxBitrate
                encoding.maxFramerate = 30
                encoding.scaleResolutionDownBy =
                    if (quality == StreamQuality.ULTRA) 1.0 else
                    if (quality == StreamQuality.HIGH) 1.5 else
                    if (quality == StreamQuality.MEDIUM) 2.0 else 3.0
            }
            peerConnection?.senders
                ?.firstOrNull { s -> s.track()?.kind() == MediaStreamTrack.VIDEO_TRACK_KIND }
                ?.parameters = it
        }
    }

    fun release() {
        dataChannel?.close()
        dataChannel = null
        localVideoTrack?.dispose()
        localVideoSource?.dispose()
        videoCapturer?.dispose()
        peerConnection?.close()
        peerConnection = null
        peerConnectionFactory?.dispose()
        peerConnectionFactory = null
        scope.cancel()
    }
}

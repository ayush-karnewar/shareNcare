@file:Suppress("unused", "MemberVisibilityCanBePrivate")

package org.webrtc

import android.content.Context
import java.nio.ByteBuffer

// ── EglBase ──────────────────────────────────────────────────────────────────
interface EglBase {
    interface Context
    fun getEglBaseContext(): Context
    fun release()
    companion object {
        @JvmStatic fun create(): EglBase = object : EglBase {
            override fun getEglBaseContext(): Context = object : Context {}
            override fun release() {}
        }
    }
}

// ── SessionDescription ────────────────────────────────────────────────────────
class SessionDescription(val type: Type, val description: String) {
    enum class Type { OFFER, PRANSWER, ANSWER, ROLLBACK;
        fun canonicalForm() = name.lowercase()
        companion object { @JvmStatic fun fromCanonicalForm(s: String) = valueOf(s.uppercase()) }
    }
}

// ── IceCandidate ──────────────────────────────────────────────────────────────
class IceCandidate(val sdpMid: String?, val sdpMLineIndex: Int, val sdp: String)

// ── MediaConstraints ──────────────────────────────────────────────────────────
class MediaConstraints {
    data class KeyValuePair(val key: String, val value: String)
    val mandatory: MutableList<KeyValuePair> = mutableListOf()
    val optional: MutableList<KeyValuePair> = mutableListOf()
}

// ── SdpObserver ───────────────────────────────────────────────────────────────
interface SdpObserver {
    fun onCreateSuccess(sdp: SessionDescription?)
    fun onSetSuccess()
    fun onCreateFailure(error: String?)
    fun onSetFailure(error: String?)
}

// ── MediaStreamTrack ──────────────────────────────────────────────────────────
abstract class MediaStreamTrack {
    abstract fun kind(): String
    abstract fun id(): String
    var enabled: Boolean = true
    fun dispose() {}
    companion object {
        const val VIDEO_TRACK_KIND = "video"
        const val AUDIO_TRACK_KIND = "audio"
    }
}

// ── VideoTrack ────────────────────────────────────────────────────────────────
interface VideoSink { fun onFrame(frame: VideoFrame) }
class VideoFrame(val buffer: Any?, val rotation: Int, val timestampNs: Long) { fun release() {} }
class VideoTrack(private val trackId: String) : MediaStreamTrack() {
    override fun kind() = VIDEO_TRACK_KIND
    override fun id() = trackId
    fun addSink(sink: VideoSink) {}
    fun removeSink(sink: VideoSink) {}
}

// ── VideoSource / VideoEncoder / VideoDecoder ─────────────────────────────────
class VideoSource(isScreencast: Boolean) { fun dispose() {} }
class DefaultVideoEncoderFactory(ctx: EglBase.Context?, enableIntelVp8Encoder: Boolean, enableH264HighProfile: Boolean)
class DefaultVideoDecoderFactory(ctx: EglBase.Context?)

// ── AudioTrack ────────────────────────────────────────────────────────────────
class AudioTrack(private val trackId: String) : MediaStreamTrack() {
    override fun kind() = AUDIO_TRACK_KIND
    override fun id() = trackId
}

// ── MediaStream ───────────────────────────────────────────────────────────────
class MediaStream(id: String) {
    val videoTracks: MutableList<VideoTrack> = mutableListOf()
    val audioTracks: MutableList<AudioTrack> = mutableListOf()
}

// ── RtpReceiver / RtpSender ───────────────────────────────────────────────────
class RtpParameters {
    val encodings: MutableList<Encoding> = mutableListOf()
    class Encoding {
        var maxBitrateBps: Int? = null
        var maxFramerate: Int? = null
        var scaleResolutionDownBy: Double? = null
    }
}
class RtpReceiver { fun track(): MediaStreamTrack? = null }
class RtpSender {
    fun track(): MediaStreamTrack? = null
    var parameters: RtpParameters = RtpParameters()
}

// ── DataChannel ───────────────────────────────────────────────────────────────
class DataChannel(id: Int) {
    enum class State { CONNECTING, OPEN, CLOSING, CLOSED }
    class Buffer(val data: ByteBuffer, val binary: Boolean)
    class Init {
        var ordered: Boolean = true
        var negotiated: Boolean = false
        var id: Int = -1
    }
    interface Observer {
        fun onBufferedAmountChange(previousAmount: Long)
        fun onStateChange()
        fun onMessage(buffer: Buffer?)
    }
    fun registerObserver(observer: Observer) {}
    fun unregisterObserver() {}
    fun send(buffer: Buffer): Boolean = false
    fun close() {}
    fun state(): State = State.CLOSED
    fun dispose() {}
    val label: String = ""
}

// ── PeerConnection ────────────────────────────────────────────────────────────
class PeerConnection(config: RTCConfiguration, observer: Observer) {
    enum class SignalingState { STABLE, HAVE_LOCAL_OFFER, HAVE_LOCAL_PRANSWER, HAVE_REMOTE_OFFER, HAVE_REMOTE_PRANSWER, CLOSED }
    enum class IceConnectionState { NEW, CHECKING, CONNECTED, COMPLETED, FAILED, DISCONNECTED, CLOSED, COUNT }
    enum class IceGatheringState { NEW, GATHERING, COMPLETE }
    enum class PeerConnectionState { NEW, CONNECTING, CONNECTED, DISCONNECTED, FAILED, CLOSED }
    enum class BundlePolicy { BALANCED, MAXBUNDLE, MAXCOMPAT }
    enum class RtcpMuxPolicy { NEGOTIATE, REQUIRE }
    enum class IceTransportsType { NONE, RELAY, NOHOST, ALL }
    enum class ContinualGatheringPolicy { GATHER_ONCE, GATHER_CONTINUALLY }
    enum class SdpSemantics { PLAN_B, UNIFIED_PLAN }
    enum class TcpCandidatePolicy { ENABLED, DISABLED }
    enum class KeyType { RSA, ECDSA }

    interface Observer {
        fun onSignalingChange(state: SignalingState?)
        fun onIceConnectionChange(state: IceConnectionState?)
        fun onIceConnectionReceivingChange(receiving: Boolean)
        fun onIceGatheringChange(state: IceGatheringState?)
        fun onIceCandidate(candidate: IceCandidate?)
        fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?)
        fun onAddStream(stream: MediaStream?)
        fun onRemoveStream(stream: MediaStream?)
        fun onDataChannel(channel: DataChannel?)
        fun onRenegotiationNeeded()
        fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?)
        fun onConnectionChange(state: PeerConnectionState?) {}
    }

    class IceServer private constructor(val urls: List<String>, val username: String, val password: String) {
        class Builder(private val url: String) {
            private var username = ""
            private var password = ""
            fun setUsername(u: String) = apply { username = u }
            fun setPassword(p: String) = apply { password = p }
            fun createIceServer() = IceServer(listOf(url), username, password)
        }
        companion object {
            @JvmStatic fun builder(url: String) = Builder(url)
        }
    }

    class RTCConfiguration(val iceServers: List<IceServer>) {
        var iceTransportsType = IceTransportsType.ALL
        var bundlePolicy = BundlePolicy.BALANCED
        var rtcpMuxPolicy = RtcpMuxPolicy.NEGOTIATE
        var continualGatheringPolicy = ContinualGatheringPolicy.GATHER_ONCE
        var sdpSemantics = SdpSemantics.UNIFIED_PLAN
    }

    val senders: List<RtpSender> = emptyList()
    val receivers: List<RtpReceiver> = emptyList()

    fun createOffer(observer: SdpObserver, constraints: MediaConstraints) {}
    fun createAnswer(observer: SdpObserver, constraints: MediaConstraints) {}
    fun setLocalDescription(observer: SdpObserver, sdp: SessionDescription) {}
    fun setRemoteDescription(observer: SdpObserver, sdp: SessionDescription) {}
    fun addIceCandidate(candidate: IceCandidate): Boolean = false
    fun addTrack(track: MediaStreamTrack, streamIds: List<String>): RtpSender = RtpSender()
    fun createDataChannel(label: String, init: DataChannel.Init): DataChannel = DataChannel(0)
    fun getStats(callback: (RTCStatsReport) -> Unit) {}
    fun close() {}
    fun dispose() {}
}

// ── RTCStatsReport ────────────────────────────────────────────────────────────
class RTCStatsReport(val timestampUs: Long) {
    val statsMap: Map<String, RTCStats> = emptyMap()
}
class RTCStats(val id: String, val type: String, val timestampUs: Double, val members: Map<String, Any>)

// ── PeerConnectionFactory ─────────────────────────────────────────────────────
class PeerConnectionFactory private constructor() {
    class InitializationOptions private constructor(val context: Context, val enableInternalTracer: Boolean) {
        class Builder(private val context: Context) {
            private var tracing = false
            fun setEnableInternalTracer(enable: Boolean) = apply { tracing = enable }
            fun createInitializationOptions() = InitializationOptions(context, tracing)
        }
        companion object { @JvmStatic fun builder(ctx: Context) = Builder(ctx) }
    }

    class Builder {
        fun setVideoDecoderFactory(f: DefaultVideoDecoderFactory?) = this
        fun setVideoEncoderFactory(f: DefaultVideoEncoderFactory?) = this
        fun createPeerConnectionFactory() = PeerConnectionFactory()
    }

    fun createPeerConnection(config: PeerConnection.RTCConfiguration, observer: PeerConnection.Observer): PeerConnection =
        PeerConnection(config, observer)
    fun createVideoSource(isScreencast: Boolean): VideoSource = VideoSource(isScreencast)
    fun createVideoTrack(id: String, source: VideoSource): VideoTrack = VideoTrack(id)
    fun dispose() {}

    companion object {
        @JvmStatic fun initialize(options: InitializationOptions) {}
        @JvmStatic fun builder() = Builder()
    }
}

// ── SurfaceViewRenderer ───────────────────────────────────────────────────────
class SurfaceViewRenderer(context: Context) : android.view.SurfaceView(context), VideoSink {
    override fun onFrame(frame: VideoFrame) {}
    fun init(ctx: EglBase.Context?, rendererEvents: Any?) {}
    fun setMirror(mirror: Boolean) {}
    fun setEnableHardwareScaler(enable: Boolean) {}
    fun release() {}
}

// ── VideoCapturer ─────────────────────────────────────────────────────────────
interface VideoCapturer {
    fun dispose()
}

// ── ScreenCapturerAndroid (placeholder) ───────────────────────────────────────
class ScreenCapturerAndroid(intent: android.content.Intent, callback: MediaProjection.Callback?) : VideoCapturer {
    class MediaProjection { abstract class Callback { open fun onStop() {} } }
    override fun dispose() {}
}

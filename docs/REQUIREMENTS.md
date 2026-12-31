# Share N Care — Requirements Specification

## 1. Overview
Share N Care is a consent-based, Android-to-Android remote access application that allows two devices to connect over the internet for screen sharing and authorized remote interaction. No root access is required.

## 2. Functional Requirements

### 2.1 Identity & Pairing
- FR-01: Each device generates a persistent 9-digit numeric device ID stored in Android Keystore.
- FR-02: The host generates a cryptographically secure 6-digit alphanumeric temporary connection code (TTL: 10 minutes, single-use).
- FR-03: Codes can be copied to clipboard or shared via Android share sheet.
- FR-04: QR code generation and scanning for connection pairing.
- FR-05: Controller enters a connection code to initiate a session request.
- FR-06: Host receives a connection request screen showing controller device ID and nickname.
- FR-07: Host must explicitly accept or reject every incoming request.
- FR-08: Codes are invalidated after first use or expiry.

### 2.2 Connection
- FR-09: WebRTC peer-to-peer connection with STUN/TURN fallback.
- FR-10: TURN relay when direct P2P fails (different NAT/carrier networks).
- FR-11: Signaling via WebSocket (FastAPI backend, TLS).
- FR-12: Works across Wi-Fi, mobile data, different countries.
- FR-13: Rate limit connection attempts (5 attempts / minute per IP).
- FR-14: Automatic reconnection within the same authorized session on network interruption.

### 2.3 Screen Sharing
- FR-15: Real-time screen streaming via MediaProjection API + WebRTC video track.
- FR-16: Portrait and landscape support with adaptive resolution (360p/480p/720p/1080p).
- FR-17: Adaptive bitrate and frame rate (10–30 fps).
- FR-18: Controller views full-screen remote display with pinch-to-zoom.

### 2.4 Remote Interaction
- FR-19: Touch events (tap, swipe, scroll, long press) translated to MotionEvents via AccessibilityService.
- FR-20: Text input via AccessibilityService.
- FR-21: Back and Home navigation where permitted.
- FR-22: Coordinate mapping between controller display and host screen resolution.
- FR-23: Remote interaction only active during explicitly approved session.

### 2.5 Session Duration
- FR-24: Pre-session duration options: 5 min, 15 min, 30 min, 1 hour, custom, unlimited.
- FR-25: Synchronized countdown displayed on both devices.
- FR-26: 2-minute expiry notification on host.
- FR-27: Auto-disconnect on expiry.
- FR-28: Host can extend or shorten duration mid-session.
- FR-29: Expiry enforced locally on host device.
- FR-30: "No limit" does not persist across reboots or new sessions.

### 2.6 Application Privacy
- FR-31: Searchable list of installed apps with icons.
- FR-32: Three modes: Allowlist, Blocklist, Standard.
- FR-33: Separate view/control permissions per app where enforceable.
- FR-34: On restricted/unknown foreground app: suspend input, attempt frame suppression, show privacy message on controller.
- FR-35: Honor FLAG_SECURE — do not attempt to bypass.
- FR-36: Protect permission dialogs, auth screens, payment screens.
- FR-37: Use Android single-app sharing (Android 14+) where available.
- FR-38: Document that foreground app detection is best-effort, not a guaranteed boundary.

### 2.7 Granular Permissions
- FR-39: Per-session permissions: View only, Touch, Text Input, Navigation, App Access, Clipboard.
- FR-40: Sensitive permissions (Text Input, Clipboard, Navigation) disabled by default.
- FR-41: Host can modify permissions during active session; revocations are immediate.

### 2.8 Session Controls
- FR-42: Persistent foreground service notification on host during session.
- FR-43: Host control panel: device name, duration, remaining time, network quality, pause, disable input, modify permissions, extend, disconnect.
- FR-44: Auto-disconnect on device lock.
- FR-45: Auto-disconnect on authorization revoke or expiry.
- FR-46: No auto-restore after reboot.

### 2.9 Additional Features
- FR-47: Trusted contacts list.
- FR-48: Recent connections and history (Room DB).
- FR-49: Device nickname.
- FR-50: Dark/light theme.
- FR-51: Network statistics overlay.
- FR-52: Streaming quality selector.

## 3. Non-Functional Requirements
- NFR-01: Minimum Android 10 (API 29), target API 35.
- NFR-02: No root required.
- NFR-03: All signaling traffic TLS-encrypted.
- NFR-04: WebRTC DTLS-SRTP for media.
- NFR-05: Session tokens bound to authorized participants, short-lived.
- NFR-06: Android Keystore for sensitive credentials.
- NFR-07: No screen recordings, keystrokes, or private content stored on backend.
- NFR-08: No silent/background access.
- NFR-09: All permissions requested transparently with explanation.
- NFR-10: Backend supports horizontal scaling via Docker.

## 4. Out of Scope
- iOS support
- Desktop clients
- File transfer (future feature)
- Audio sharing (future feature)

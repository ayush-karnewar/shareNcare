# Share N Care — System Design Document

## 1. Architecture Overview

```
┌─────────────────────────────────────────────────────────────────┐
│                        Android App (APK)                        │
│  ┌──────────────┐  ┌──────────────┐  ┌───────────────────────┐  │
│  │  Compose UI  │  │  ViewModels  │  │   Domain Use Cases    │  │
│  │  (Screens)   │◄─┤  (MVVM)      │◄─┤   (Business Logic)    │  │
│  └──────────────┘  └──────┬───────┘  └──────────┬────────────┘  │
│                           │                     │               │
│  ┌────────────────────────▼─────────────────────▼────────────┐  │
│  │                    Data Layer                              │  │
│  │  ┌──────────────┐  ┌──────────────┐  ┌────────────────┐  │  │
│  │  │  Room DB     │  │  WebRTC Mgr  │  │  Signaling     │  │  │
│  │  │  (History)   │  │  (P2P Media) │  │  Client (WS)   │  │  │
│  │  └──────────────┘  └──────────────┘  └────────────────┘  │  │
│  │  ┌──────────────┐  ┌──────────────┐  ┌────────────────┐  │  │
│  │  │  Keystore    │  │  Media       │  │  Accessibility │  │  │
│  │  │  Repository  │  │  Projection  │  │  Service       │  │  │
│  │  └──────────────┘  └──────────────┘  └────────────────┘  │  │
│  └───────────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────┘
                              │ WSS / HTTPS
┌─────────────────────────────▼───────────────────────────────────┐
│                     Backend (Docker)                             │
│  ┌──────────────┐  ┌──────────────┐  ┌───────────────────────┐  │
│  │  Nginx HTTPS │  │  FastAPI     │  │  PostgreSQL           │  │
│  │  (Reverse    │─►│  (REST +     │◄─┤  (Devices, Sessions,  │  │
│  │   Proxy)     │  │   WebSocket) │  │   Codes, History)     │  │
│  └──────────────┘  └──────────────┘  └───────────────────────┘  │
│                           │                                      │
│  ┌────────────────────────▼──────────────────────────────────┐  │
│  │                   Coturn TURN Server                       │  │
│  │  (STUN: 3478/UDP, TURN: 3478/UDP+TCP, TLS: 5349)         │  │
│  └───────────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────┘
```

## 2. Android Module Structure

```
app/
├── ui/                    # Compose screens + ViewModels
│   ├── splash/
│   ├── onboarding/
│   ├── home/
│   ├── connect/
│   ├── incoming/
│   ├── permissions/
│   ├── privacy/
│   ├── viewer/
│   ├── session/
│   ├── contacts/
│   ├── history/
│   └── settings/
├── domain/                # Use cases + models
│   ├── usecase/
│   └── model/
├── data/
│   ├── local/             # Room DB
│   ├── remote/            # API + WebSocket clients
│   ├── webrtc/            # WebRTC manager
│   ├── keystore/          # Keystore repository
│   └── repository/        # Repository implementations
├── service/
│   ├── SessionForegroundService.kt
│   ├── ShareNAccessibilityService.kt
│   └── MediaProjectionService.kt
└── di/                    # Hilt modules
```

## 3. Connection Flow

```
Controller                  Backend                     Host
    │                          │                          │
    │──── POST /devices/reg ──►│                          │
    │◄─── {device_id} ─────────│                          │
    │                          │◄──── POST /devices/reg ──│
    │                          │───── {device_id} ────────►│
    │                          │                          │
    │──── GET /codes/generate ─►│ (host requests code)    │
    │                          │◄─── POST /codes/generate ─│
    │                          │───── {code, ttl} ────────►│
    │                          │                          │
    │──── POST /connect ───────►│                          │
    │     {code, controller_id} │                          │
    │                          │── WS push to host ───────►│
    │                          │  {request, controller_id} │
    │                          │                          │
    │                          │◄── POST /connect/accept ──│
    │                          │───── session_token ──────►│
    │◄─── session_token ────────│                          │
    │                          │                          │
    │──── WS /ws/{token} ──────►│◄─── WS /ws/{token} ──────│
    │◄─────────── WebRTC Signaling (SDP/ICE) ─────────────►│
    │                          │                          │
    │◄═══════════════ P2P WebRTC (DTLS-SRTP) ═════════════►│
```

## 4. WebRTC Media Pipeline

```
Host Device
  MediaProjection → VirtualDisplay → SurfaceTexture
  → VideoSource (libwebrtc) → VideoEncoder (H.264/VP8)
  → RTPSender → DTLS-SRTP → Network

Controller Device
  Network → DTLS-SRTP → RTPReceiver
  → VideoDecoder → SurfaceView (Compose)
  → User input → DataChannel → Host
  → AccessibilityService → MotionEvent dispatch
```

## 5. Privacy Enforcement Architecture

```
AppMonitorService (Accessibility)
  → Foreground app change event
  → Check against privacy config (Allowlist/Blocklist)
  → If restricted:
      1. Pause DataChannel input processing
      2. Blank video frame / signal suppression to WebRTC
      3. Send PRIVACY_RESTRICTED message on DataChannel
      4. Display overlay on controller

FLAG_SECURE pages:
  → MediaProjection captures black frame automatically
  → No bypass attempted
```

## 6. Security Architecture

```
Credential Storage:
  device_id      → Android Keystore (persistent)
  session_token  → Android Keystore (ephemeral, cleared on session end)
  
Transport:
  Signaling      → WSS (TLS 1.3)
  API            → HTTPS (TLS 1.3)
  Media          → DTLS-SRTP (WebRTC built-in)
  
Session tokens:
  → JWT (HS256), 2-hour max lifetime
  → Bound to {controller_id, host_id, session_id}
  → Validated by host before every remote action
  
Anti-abuse:
  → Rate limit: 5 connection attempts / min / IP
  → Code brute-force: lockout after 10 wrong attempts
  → Replay prevention: nonce per DataChannel message
```

# Share N Care — Testing Matrix

## Unit Tests (run without device)

### Android — `./gradlew test`

| Test File | Covers |
|-----------|--------|
| `SessionPermissionsTest` | Default permission state, flag isolation |
| `RemoteInputProtocolTest` | JSON encode/decode round-trip, malformed input |
| `SessionDurationTest` | Duration mapping, countdown, expiry threshold |
| `SignalingClientTest` | Envelope serialization, nonce uniqueness |

### Backend — `pytest`

| Test File | Covers |
|-----------|--------|
| `test_security.py` | Code generation, device codes, JWT round-trip, TURN credentials |
| `test_codes.py` | Schema validation, code uppercasing, length bounds |
| `test_schemas.py` | Pydantic defaults, permission security defaults |
| `test_connection_manager.py` | WebSocket registry, broadcast exclusion, dead connection pruning |
| `test_health.py` | Health endpoint integration |

---

## Instrumented Tests (require connected Android device or emulator, API ≥ 29)

### `./gradlew connectedAndroidTest`

| Test File | Covers |
|-----------|--------|
| `DatabaseTest` | Room insert/retrieve/delete for all three DAOs |
| `AccessibilityDispatchTest` | Session authorization guards, revoke clears state |

---

## Manual Test Scenarios

The following require two physical Android devices (or one device + emulator) and a running backend.

### Connection

| Scenario | Expected Result |
|----------|----------------|
| Same Wi-Fi, both devices | P2P connection established via STUN |
| Different Wi-Fi networks | TURN relay used, connection established |
| Mobile data (one or both) | TURN relay used |
| Wrong connection code | Error shown, no session created |
| Expired connection code (wait 10 min) | "Code is invalid or expired" |
| Host rejects request | Controller sees rejection message |
| 6+ connection attempts in 1 minute | 429 rate limit returned |

### Session

| Scenario | Expected Result |
|----------|----------------|
| Host locks device mid-session | Session ends immediately, controller sees disconnect |
| Session timer reaches 0 | Auto-disconnect on both devices |
| Host disconnects via button | Controller sees "Host ended session" |
| Controller disconnects | Host sees "Controller disconnected" |
| Host changes permissions mid-session | Controller permissions update within 1 second |
| Host enables View Only mid-session | Controller touch/input stops immediately |

### Privacy

| Scenario | Expected Result |
|----------|----------------|
| Open banking app (FLAG_SECURE) | Controller sees black frame automatically |
| Open blocked app in BLOCKLIST mode | Controller sees privacy overlay, input suspended |
| Return to allowed app | Stream resumes, input re-enabled |
| Open unknown app in ALLOWLIST mode | Treated as blocked (not in allowlist) |

### Screen Sharing

| Scenario | Expected Result |
|----------|----------------|
| Rotate host device | Stream adapts to new orientation |
| Switch stream quality | Bitrate/resolution change applies within 2s |
| Network interruption (airplane mode off/on) | Auto-reconnect within same session |
| Long session (1+ hour) | Heartbeat keeps connection alive |

---

## Manufacturer-Specific Notes

### Samsung (One UI)
- Battery optimisation must be disabled for the app to maintain background connections.
- Accessibility services may be killed by "Sleeping apps" management. Document and prompt user.

### Xiaomi (MIUI)
- "Autostart" permission required for foreground service to persist.
- Background activity restriction in Security app must be disabled.

### OnePlus (OxygenOS)
- "Battery optimisation" → "Don't optimise" required.
- Aggressive background process kill on older OxygenOS (≤12) may terminate the service.

### Google Pixel
- Standard Android behaviour. No known additional restrictions.

### Motorola
- Generally standard. `ACTION_SCREEN_OFF` broadcast received normally.

**None of these restrictions are bypassed. They are documented and surfaced to the user via the Settings screen.**

---

## Known Limitations (not bugs)

1. **Foreground app detection is best-effort.** On all manufacturers, switching apps extremely quickly (< 100 ms) may briefly expose the incoming app before the AccessibilityEvent fires. This is an Android platform limitation. The privacy overlay appears as soon as the event is received.

2. **FLAG_SECURE bypass is not attempted.** Banking apps, password managers, and other apps using `FLAG_SECURE` will produce a black frame via `MediaProjection` automatically. This is correct behaviour.

3. **Accessibility service on locked devices.** Android prevents the AccessibilityService from dispatching gestures on the lock screen. The device-lock auto-disconnect (FR-44) ensures sessions end before this becomes relevant.

4. **Multi-process WebSocket scaling.** The current `ConnectionManager` is in-process. For deployments with more than one API replica, Redis Pub/Sub must be added.

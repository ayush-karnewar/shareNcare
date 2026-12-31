# Share N Care — API Contracts

Base URL: `https://<server>/api/v1`
All endpoints require `Content-Type: application/json`
Authenticated endpoints require `Authorization: Bearer <session_token>`

---

## Device Registration

### POST /devices/register
Register or re-register a device.

**Request:**
```json
{
  "device_fingerprint": "sha256_of_device_id_seed",
  "nickname": "My Phone"
}
```
**Response 200:**
```json
{
  "device_code": "123456789",
  "device_id": "uuid",
  "created": true
}
```

---

## Connection Codes

### POST /codes/generate
Host generates a temporary connection code.

**Request:** `Authorization: Bearer <device_registration_token>`
```json
{ "device_id": "uuid" }
```
**Response 200:**
```json
{
  "code": "A3X7K2",
  "expires_at": "2026-12-29T12:10:00Z",
  "ttl_seconds": 600
}
```

### POST /codes/validate
Validate a code without consuming it (optional pre-check).
```json
{ "code": "A3X7K2" }
```
**Response 200:**
```json
{ "valid": true, "host_nickname": "Alice's Phone" }
```

---

## Connection Requests

### POST /connect/request
Controller sends a connection request.
```json
{
  "code": "A3X7K2",
  "controller_device_id": "uuid",
  "controller_nickname": "Bob's Phone"
}
```
**Response 200:**
```json
{ "request_id": "uuid", "status": "pending" }
```

### POST /connect/respond
Host accepts or rejects.
```json
{
  "request_id": "uuid",
  "accept": true,
  "permissions": {
    "view": true,
    "touch": false,
    "text_input": false,
    "navigation": false,
    "clipboard": false,
    "app_access": false
  },
  "duration": { "type": "minutes", "value": 30 }
}
```
**Response 200 (accepted):**
```json
{
  "session_id": "uuid",
  "session_token": "jwt...",
  "turn_credentials": {
    "urls": ["turn:server:3478"],
    "username": "temp_user",
    "credential": "temp_pass"
  }
}
```

---

## WebSocket Signaling

### WS /ws/signal/{session_token}
Bidirectional WebRTC signaling channel.

**Message envelope:**
```json
{
  "type": "offer|answer|ice_candidate|permissions_update|session_end|heartbeat|privacy_event",
  "payload": { ... },
  "nonce": "random_uuid",
  "timestamp": 1700000000
}
```

**offer payload:** `{ "sdp": "..." }`
**answer payload:** `{ "sdp": "..." }`
**ice_candidate payload:** `{ "candidate": "...", "sdpMid": "...", "sdpMLineIndex": 0 }`
**permissions_update payload:** `{ "permissions": { ... } }`
**session_end payload:** `{ "reason": "host_disconnect|expired|locked" }`
**privacy_event payload:** `{ "restricted": true, "app": "com.example" }`

---

## Session Management

### GET /sessions/{session_id}
Get session state. Requires session token.

### DELETE /sessions/{session_id}
End a session. Requires session token.

### PATCH /sessions/{session_id}/duration
Extend/modify duration. Host only.
```json
{ "new_duration": { "type": "minutes", "value": 60 } }
```

### PATCH /sessions/{session_id}/permissions
Update permissions. Host only.
```json
{ "permissions": { "touch": true, "text_input": false } }
```

---

## Health

### GET /health
```json
{ "status": "ok", "version": "1.0.0", "db": "connected" }
```

---

## Error Responses
```json
{
  "error": "RATE_LIMITED | CODE_EXPIRED | CODE_INVALID | UNAUTHORIZED | SESSION_NOT_FOUND",
  "message": "Human-readable description",
  "retry_after": 60
}
```

## HTTP Status Codes
- 200: Success
- 400: Bad request / validation error
- 401: Unauthorized
- 404: Not found
- 429: Rate limited
- 500: Server error

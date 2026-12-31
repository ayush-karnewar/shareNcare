# Share N Care — Database Schema

## Backend (PostgreSQL)

```sql
-- Registered devices
CREATE TABLE devices (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    device_code     CHAR(9) UNIQUE NOT NULL,        -- 9-digit ID
    nickname        VARCHAR(64),
    push_token      TEXT,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    last_seen       TIMESTAMPTZ DEFAULT NOW()
);

-- Temporary connection codes
CREATE TABLE connection_codes (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code            VARCHAR(8) UNIQUE NOT NULL,     -- 6-char alphanumeric
    host_device_id  UUID NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
    created_at      TIMESTAMPTZ DEFAULT NOW(),
    expires_at      TIMESTAMPTZ NOT NULL,           -- NOW() + 10 minutes
    used            BOOLEAN DEFAULT FALSE,
    used_at         TIMESTAMPTZ
);
CREATE INDEX idx_codes_expires ON connection_codes(expires_at);
CREATE INDEX idx_codes_code ON connection_codes(code);

-- Sessions
CREATE TABLE sessions (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    host_device_id  UUID NOT NULL REFERENCES devices(id),
    ctrl_device_id  UUID NOT NULL REFERENCES devices(id),
    session_token   TEXT NOT NULL,                  -- JWT
    state           VARCHAR(16) DEFAULT 'pending',  -- pending/active/ended
    started_at      TIMESTAMPTZ,
    ended_at        TIMESTAMPTZ,
    end_reason      VARCHAR(32),                    -- expired/host_disconnect/ctrl_disconnect/locked/revoked
    duration_config JSONB,                          -- {type, seconds}
    permissions     JSONB,                          -- {view, touch, text, nav, clipboard, app_access}
    created_at      TIMESTAMPTZ DEFAULT NOW()
);

-- Rate limiting
CREATE TABLE rate_limit_log (
    id              BIGSERIAL PRIMARY KEY,
    ip_address      INET NOT NULL,
    action          VARCHAR(32) NOT NULL,
    created_at      TIMESTAMPTZ DEFAULT NOW()
);
CREATE INDEX idx_rl_ip_action_time ON rate_limit_log(ip_address, action, created_at);

-- Cleanup old logs periodically
```

## Android Local (Room)

```sql
-- Session history
CREATE TABLE session_history (
    id              TEXT PRIMARY KEY,
    peer_device_id  TEXT NOT NULL,
    peer_nickname   TEXT,
    role            TEXT NOT NULL,          -- 'host' | 'controller'
    started_at      INTEGER NOT NULL,       -- epoch millis
    ended_at        INTEGER,
    duration_secs   INTEGER,
    end_reason      TEXT
);

-- Trusted contacts
CREATE TABLE trusted_contacts (
    device_id       TEXT PRIMARY KEY,
    nickname        TEXT NOT NULL,
    added_at        INTEGER NOT NULL,
    last_connected  INTEGER
);

-- App privacy config
CREATE TABLE app_privacy_config (
    package_name    TEXT PRIMARY KEY,
    app_name        TEXT NOT NULL,
    view_allowed    INTEGER NOT NULL DEFAULT 1,   -- 0/1
    control_allowed INTEGER NOT NULL DEFAULT 1,
    updated_at      INTEGER NOT NULL
);

-- Privacy mode setting stored in DataStore (not Room)
-- privacy_mode: "STANDARD" | "ALLOWLIST" | "BLOCKLIST"
```

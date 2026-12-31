-- Share N Care D1 Schema
-- Migration: 0001_initial_schema

CREATE TABLE IF NOT EXISTS devices (
    id           TEXT PRIMARY KEY,          -- UUID v4
    device_code  TEXT UNIQUE NOT NULL,      -- 9-digit numeric
    nickname     TEXT NOT NULL DEFAULT 'My Device',
    fp_key       TEXT UNIQUE NOT NULL,      -- SHA-256 of device fingerprint
    created_at   INTEGER NOT NULL,          -- epoch ms
    last_seen    INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_devices_fp_key ON devices(fp_key);
CREATE INDEX IF NOT EXISTS idx_devices_code   ON devices(device_code);

CREATE TABLE IF NOT EXISTS connection_codes (
    id             TEXT PRIMARY KEY,
    code           TEXT UNIQUE NOT NULL,
    host_device_id TEXT NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
    created_at     INTEGER NOT NULL,
    expires_at     INTEGER NOT NULL,        -- epoch ms
    used           INTEGER NOT NULL DEFAULT 0,
    used_at        INTEGER
);

CREATE INDEX IF NOT EXISTS idx_codes_code    ON connection_codes(code);
CREATE INDEX IF NOT EXISTS idx_codes_expires ON connection_codes(expires_at);

CREATE TABLE IF NOT EXISTS connection_requests (
    id             TEXT PRIMARY KEY,
    code           TEXT NOT NULL,
    host_device_id TEXT NOT NULL REFERENCES devices(id),
    ctrl_device_id TEXT NOT NULL REFERENCES devices(id),
    ctrl_nickname  TEXT,
    state          TEXT NOT NULL DEFAULT 'pending',  -- pending/accepted/rejected
    created_at     INTEGER NOT NULL,
    responded_at   INTEGER
);

CREATE TABLE IF NOT EXISTS sessions (
    id             TEXT PRIMARY KEY,
    host_device_id TEXT NOT NULL REFERENCES devices(id),
    ctrl_device_id TEXT NOT NULL REFERENCES devices(id),
    session_token  TEXT NOT NULL,
    state          TEXT NOT NULL DEFAULT 'active',   -- active/ended
    started_at     INTEGER NOT NULL,
    ended_at       INTEGER,
    end_reason     TEXT,
    permissions    TEXT,                             -- JSON string
    duration_config TEXT,                            -- JSON string
    created_at     INTEGER NOT NULL
);

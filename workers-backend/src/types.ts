export interface Env {
  // D1 database binding
  DB: D1Database;
  // Durable Object binding
  SIGNALING_HUB: DurableObjectNamespace;
  // Env vars
  SECRET_KEY: string;
  TURN_SECRET: string;
  ENVIRONMENT: string;
  CODE_TTL_SECONDS: string;
  CODE_LENGTH: string;
  JWT_EXPIRE_MINUTES: string;
  TURN_SERVER_URL: string;
  TURN_SERVER_TLS_URL: string;
  STUN_SERVER_URL: string;
}

export interface DeviceRow {
  id: string;
  device_code: string;
  nickname: string;
  fp_key: string;
  created_at: number;
  last_seen: number;
}

export interface ConnectionCodeRow {
  id: string;
  code: string;
  host_device_id: string;
  created_at: number;
  expires_at: number;
  used: number;
  used_at: number | null;
}

export interface ConnectionRequestRow {
  id: string;
  code: string;
  host_device_id: string;
  ctrl_device_id: string;
  ctrl_nickname: string | null;
  state: string;
  created_at: number;
  responded_at: number | null;
}

export interface SessionRow {
  id: string;
  host_device_id: string;
  ctrl_device_id: string;
  session_token: string;
  state: string;
  started_at: number;
  ended_at: number | null;
  end_reason: string | null;
  permissions: string | null;
  duration_config: string | null;
  created_at: number;
}

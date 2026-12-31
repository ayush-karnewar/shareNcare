import { Hono } from 'hono';
import { Env, ConnectionCodeRow, DeviceRow } from '../types';
import {
  generateUUID, createSessionToken, generateTurnCredentials
} from '../security';
import { checkRateLimit, apiError } from '../middleware';

const connect = new Hono<{ Bindings: Env }>();

connect.post('/request', async (c) => {
  const ip = c.req.header('CF-Connecting-IP') ?? 'unknown';
  if (!checkRateLimit(`connect:${ip}`, 5)) {
    return apiError('Too many connection attempts', 'RATE_LIMITED', 429, 60);
  }

  let body: { code?: string; controller_device_id?: string; controller_nickname?: string };
  try {
    const raw = (await c.req.text()).replace(/^\uFEFF/, '').trim();
    body = JSON.parse(raw);
  } catch {
    return apiError('Invalid JSON body', 'BAD_REQUEST', 400);
  }

  const { code, controller_device_id, controller_nickname = 'Unknown' } = body;
  if (!code || !controller_device_id) {
    return apiError('code and controller_device_id required', 'VALIDATION_ERROR', 400);
  }

  // Validate code
  const codeRow = await c.env.DB
    .prepare('SELECT * FROM connection_codes WHERE code = ? AND used = 0 AND expires_at > ?')
    .bind(code.toUpperCase(), Date.now())
    .first<ConnectionCodeRow>();
  if (!codeRow) return apiError('Code is invalid or expired', 'CODE_INVALID', 400);

  // Validate controller device
  const ctrlDevice = await c.env.DB
    .prepare('SELECT id FROM devices WHERE id = ?')
    .bind(controller_device_id).first<DeviceRow>();
  if (!ctrlDevice) return apiError('Controller device not found', 'NOT_FOUND', 404);

  // Create request record
  const requestId = generateUUID();
  const now = Date.now();
  await c.env.DB
    .prepare('INSERT INTO connection_requests (id, code, host_device_id, ctrl_device_id, ctrl_nickname, state, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)')
    .bind(requestId, code.toUpperCase(), codeRow.host_device_id, controller_device_id, controller_nickname, 'pending', now)
    .run();

  // Push to host via Durable Object signaling hub
  const hostId = codeRow.host_device_id;
  const hubId = c.env.SIGNALING_HUB.idFromName(`device:${hostId}`);
  const hub = c.env.SIGNALING_HUB.get(hubId);
  await hub.fetch('https://hub/push', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      type: 'incoming_request',
      payload: {
        request_id: requestId,
        controller_device_id: controller_device_id,
        controller_nickname: controller_nickname,
      },
      nonce: crypto.randomUUID(),
      timestamp: Date.now(),
    })
  });

  return c.json({ request_id: requestId, status: 'pending' });
});

connect.post('/respond', async (c) => {
  let body: {
    request_id?: string;
    accept?: boolean;
    permissions?: Record<string, boolean>;
    duration?: { type: string; value: number };
  };
  try {
    // Strip BOM if present and trim whitespace before parsing
    const raw = (await c.req.text()).replace(/^\uFEFF/, '').trim();
    body = JSON.parse(raw);
  } catch (e) {
    console.log(`[connect/respond] JSON parse error: ${e}`);
    return apiError('Invalid JSON body', 'BAD_REQUEST', 400);
  }

  const { request_id, accept, permissions, duration } = body;
  if (!request_id || accept === undefined) {
    return apiError('request_id and accept required', 'VALIDATION_ERROR', 400);
  }

  console.log(`[connect/respond] request_id=${request_id} accept=${accept}`);

  // Look up request — also allow 'pending' or recently-updated states
  const req = await c.env.DB
    .prepare('SELECT * FROM connection_requests WHERE id = ?')
    .bind(request_id)
    .first<{ id: string; code: string; host_device_id: string; ctrl_device_id: string; ctrl_nickname: string; state: string }>();

  console.log(`[connect/respond] DB lookup result: ${req ? `found state=${req.state}` : 'NOT FOUND'}`);

  if (!req) {
    return apiError(`Request ${request_id} not found in database`, 'REQUEST_NOT_FOUND', 404);
  }
  if (req.state !== 'pending') {
    return apiError(`Request is in state '${req.state}', expected 'pending'`, 'REQUEST_NOT_PENDING', 409);
  }

  const now = Date.now();
  await c.env.DB
    .prepare('UPDATE connection_requests SET state = ?, responded_at = ? WHERE id = ?')
    .bind(accept ? 'accepted' : 'rejected', now, request_id).run();

  if (!accept) {
    // Notify controller of rejection
    const ctrlHubId = c.env.SIGNALING_HUB.idFromName(`device:${req.ctrl_device_id}`);
    const ctrlHub = c.env.SIGNALING_HUB.get(ctrlHubId);
    await ctrlHub.fetch('https://hub/push', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        type: 'session_end',
        payload: { reason: 'rejected' },
        nonce: crypto.randomUUID(),
        timestamp: Date.now(),
      })
    });
    return c.json({});
  }

  // Mark code as used
  await c.env.DB
    .prepare('UPDATE connection_codes SET used = 1, used_at = ? WHERE code = ?')
    .bind(now, req.code).run();

  // Create session
  const sessionId = generateUUID();
  const expireMinutes = parseInt(c.env.JWT_EXPIRE_MINUTES || '120');
  const token = await createSessionToken(
    c.env.SECRET_KEY, sessionId, req.host_device_id, req.ctrl_device_id, expireMinutes
  );

  await c.env.DB
    .prepare('INSERT INTO sessions (id, host_device_id, ctrl_device_id, session_token, state, started_at, permissions, duration_config, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)')
    .bind(
      sessionId, req.host_device_id, req.ctrl_device_id, token, 'active', now,
      permissions ? JSON.stringify(permissions) : null,
      duration ? JSON.stringify(duration) : null,
      now
    ).run();

  // Generate TURN credentials
  const turn = await generateTurnCredentials(
    c.env.TURN_SECRET, req.ctrl_device_id,
    c.env.TURN_SERVER_URL, c.env.TURN_SERVER_TLS_URL
  );

  // Notify controller with session token
  const ctrlHubId = c.env.SIGNALING_HUB.idFromName(`device:${req.ctrl_device_id}`);
  const ctrlHub = c.env.SIGNALING_HUB.get(ctrlHubId);
  await ctrlHub.fetch('https://hub/push', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      type: 'session_accepted',
      payload: {
        session_id: sessionId,
        session_token: token,
        turn_credentials: turn,
      },
      nonce: crypto.randomUUID(),
      timestamp: Date.now(),
    })
  });

  return c.json({ session_id: sessionId, session_token: token, turn_credentials: turn });
});

export default connect;

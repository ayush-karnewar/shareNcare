/**
 * Polling endpoints — REST-based pairing flow.
 *
 * HOST polls:   GET /api/v1/poll/requests?device_id=xxx
 *   → returns pending connection requests addressed to this host
 *
 * CONTROLLER polls: GET /api/v1/poll/status?request_id=xxx&device_id=xxx
 *   → returns whether the host accepted/rejected the request
 *
 * These endpoints are the reliable fallback (and primary path) for pairing.
 * WebSocket is only used for WebRTC signaling after the host accepts.
 */

import { Hono } from 'hono';
import { Env } from '../types';
import { checkRateLimit, apiError } from '../middleware';

const polling = new Hono<{ Bindings: Env }>();

// ── Host polls for pending requests ──────────────────────────────────────────

polling.get('/requests', async (c) => {
  const deviceId = c.req.query('device_id');
  if (!deviceId) return apiError('device_id required', 'VALIDATION_ERROR', 400);

  const device = await c.env.DB
    .prepare('SELECT id FROM devices WHERE id = ?')
    .bind(deviceId).first<{ id: string }>();
  if (!device) return apiError('Device not found', 'NOT_FOUND', 404);

  const ip = c.req.header('CF-Connecting-IP') ?? 'unknown';
  if (!checkRateLimit(`poll-host:${ip}`, 60)) {
    return apiError('Too many requests', 'RATE_LIMITED', 429, 10);
  }

  // Return pending requests created within last 10 minutes
  // NOTE: do NOT auto-expire here — the host may be slow to respond
  // Expiry is enforced only on the status poll (controller side)
  const tenMinutesAgo = Date.now() - 10 * 60 * 1000;
  const rows = await c.env.DB
    .prepare(`
      SELECT cr.id, cr.ctrl_device_id, cr.ctrl_nickname, cr.created_at
      FROM connection_requests cr
      WHERE cr.host_device_id = ?
        AND cr.state = 'pending'
        AND cr.created_at > ?
      ORDER BY cr.created_at DESC
      LIMIT 10
    `)
    .bind(deviceId, tenMinutesAgo)
    .all<{ id: string; ctrl_device_id: string; ctrl_nickname: string; created_at: number }>();

  return c.json({
    requests: (rows.results ?? []).map(r => ({
      request_id: r.id,
      controller_device_id: r.ctrl_device_id,
      controller_nickname: r.ctrl_nickname || 'Unknown',
      created_at: r.created_at,
    }))
  });
});

// ── Controller polls for request status ──────────────────────────────────────

polling.get('/status', async (c) => {
  const requestId = c.req.query('request_id');
  const deviceId  = c.req.query('device_id');
  if (!requestId || !deviceId) {
    return apiError('request_id and device_id required', 'VALIDATION_ERROR', 400);
  }

  const ip = c.req.header('CF-Connecting-IP') ?? 'unknown';
  if (!checkRateLimit(`poll-ctrl:${ip}`, 60)) {
    return apiError('Too many requests', 'RATE_LIMITED', 429, 10);
  }

  const row = await c.env.DB
    .prepare(`
      SELECT cr.state, cr.responded_at,
             s.id AS session_id, s.session_token, s.permissions, s.duration_config
      FROM connection_requests cr
      LEFT JOIN sessions s ON s.host_device_id = cr.host_device_id
                           AND s.ctrl_device_id = cr.ctrl_device_id
                           AND s.state = 'active'
      WHERE cr.id = ? AND cr.ctrl_device_id = ?
      LIMIT 1
    `)
    .bind(requestId, deviceId)
    .first<{
      state: string;
      responded_at: number | null;
      session_id: string | null;
      session_token: string | null;
      permissions: string | null;
      duration_config: string | null;
    }>();

  if (!row) return apiError('Request not found', 'NOT_FOUND', 404);

  // Check if expired (pending > 5 minutes with no response)
  if (row.state === 'pending') {
    const tenMinutesAgo = Date.now() - 10 * 60 * 1000;
    const reqRow = await c.env.DB
      .prepare('SELECT created_at FROM connection_requests WHERE id = ?')
      .bind(requestId).first<{ created_at: number }>();
    if (reqRow && reqRow.created_at < tenMinutesAgo) {
      await c.env.DB
        .prepare("UPDATE connection_requests SET state = 'expired' WHERE id = ? AND state = 'pending'")
        .bind(requestId).run();
      return c.json({ status: 'expired' });
    }
  }

  if (row.state === 'pending') {
    return c.json({ status: 'pending' });
  }

  if (row.state === 'rejected' || row.state === 'expired') {
    return c.json({ status: row.state });
  }

  if (row.state === 'accepted' && row.session_id && row.session_token) {
    // Also fetch TURN credentials
    const { generateTurnCredentials } = await import('../security');
    const turn = await generateTurnCredentials(
      c.env.TURN_SECRET, deviceId,
      c.env.TURN_SERVER_URL, c.env.TURN_SERVER_TLS_URL
    );
    return c.json({
      status: 'accepted',
      session_id: row.session_id,
      session_token: row.session_token,
      turn_credentials: turn,
      permissions: row.permissions ? JSON.parse(row.permissions) : null,
      duration_config: row.duration_config ? JSON.parse(row.duration_config) : null,
    });
  }

  return c.json({ status: row.state });
});

// ── Host cancels a pending request ────────────────────────────────────────────

polling.delete('/requests/:requestId', async (c) => {
  const requestId = c.req.param('requestId');
  const deviceId  = c.req.query('device_id');
  if (!deviceId) return apiError('device_id required', 'VALIDATION_ERROR', 400);

  await c.env.DB
    .prepare("UPDATE connection_requests SET state = 'rejected', responded_at = ? WHERE id = ? AND host_device_id = ? AND state = 'pending'")
    .bind(Date.now(), requestId, deviceId).run();

  return new Response(null, { status: 204 });
});

export default polling;

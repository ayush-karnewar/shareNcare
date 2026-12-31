import { Hono } from 'hono';
import { Env, SessionRow } from '../types';
import { verifySessionToken } from '../security';
import { apiError } from '../middleware';

const sessions = new Hono<{ Bindings: Env }>();

// Helper — extract and verify session token, return payload or null
async function getSessionPayload(c: { req: { header: (k: string) => string | undefined }; env: Env }) {
  const auth = c.req.header('Authorization');
  if (!auth?.startsWith('Bearer ')) return null;
  return verifySessionToken(c.env.SECRET_KEY, auth.slice(7));
}

sessions.get('/:sessionId', async (c) => {
  const payload = await getSessionPayload(c);
  if (!payload) return apiError('Unauthorized', 'UNAUTHORIZED', 401);
  if (payload.sub !== c.req.param('sessionId')) {
    return apiError('Token does not match session', 'UNAUTHORIZED', 401);
  }

  const session = await c.env.DB
    .prepare('SELECT * FROM sessions WHERE id = ?')
    .bind(c.req.param('sessionId'))
    .first<SessionRow>();
  if (!session) return apiError('Session not found', 'SESSION_NOT_FOUND', 404);

  return c.json({
    session_id: session.id,
    state: session.state,
    started_at: new Date(session.started_at).toISOString(),
    ended_at: session.ended_at ? new Date(session.ended_at).toISOString() : null,
  });
});

sessions.delete('/:sessionId', async (c) => {
  const payload = await getSessionPayload(c);
  if (!payload) return apiError('Unauthorized', 'UNAUTHORIZED', 401);

  const session = await c.env.DB
    .prepare('SELECT * FROM sessions WHERE id = ? AND state = ?')
    .bind(c.req.param('sessionId'), 'active')
    .first<SessionRow>();
  if (!session) return apiError('Session not found or already ended', 'SESSION_NOT_FOUND', 404);

  await c.env.DB
    .prepare('UPDATE sessions SET state = ?, ended_at = ?, end_reason = ? WHERE id = ?')
    .bind('ended', Date.now(), 'disconnect', session.id).run();

  // Notify both sides via Durable Object hub
  const msg = JSON.stringify({ type: 'session_end', payload: { reason: 'ended' }, nonce: crypto.randomUUID(), timestamp: Date.now() });
  for (const deviceId of [session.host_device_id, session.ctrl_device_id]) {
    const hubId = c.env.SIGNALING_HUB.idFromName(session.id);
    const hub = c.env.SIGNALING_HUB.get(hubId);
    await hub.fetch('https://hub/broadcast', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: msg,
    }).catch(() => {});
  }

  return new Response(null, { status: 204 });
});

sessions.patch('/:sessionId/permissions', async (c) => {
  const payload = await getSessionPayload(c);
  if (!payload) return apiError('Unauthorized', 'UNAUTHORIZED', 401);

  const session = await c.env.DB
    .prepare('SELECT * FROM sessions WHERE id = ? AND state = ?')
    .bind(c.req.param('sessionId'), 'active')
    .first<SessionRow>();
  if (!session) return apiError('Session not found', 'SESSION_NOT_FOUND', 404);

  if (session.host_device_id !== payload.host) {
    return apiError('Only the host can update permissions', 'FORBIDDEN', 403);
  }

  const body = await c.req.json<{ permissions: Record<string, boolean> }>();
  await c.env.DB
    .prepare('UPDATE sessions SET permissions = ? WHERE id = ?')
    .bind(JSON.stringify(body.permissions), session.id).run();

  // Relay to session participants
  const hubId = c.env.SIGNALING_HUB.idFromName(session.id);
  const hub = c.env.SIGNALING_HUB.get(hubId);
  await hub.fetch('https://hub/broadcast', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({
      type: 'permissions_update',
      payload: { permissions: body.permissions },
      nonce: crypto.randomUUID(),
      timestamp: Date.now(),
    }),
  }).catch(() => {});

  return new Response(null, { status: 204 });
});

sessions.patch('/:sessionId/duration', async (c) => {
  const payload = await getSessionPayload(c);
  if (!payload) return apiError('Unauthorized', 'UNAUTHORIZED', 401);

  const session = await c.env.DB
    .prepare('SELECT * FROM sessions WHERE id = ? AND state = ?')
    .bind(c.req.param('sessionId'), 'active')
    .first<SessionRow>();
  if (!session) return apiError('Session not found', 'SESSION_NOT_FOUND', 404);

  if (session.host_device_id !== payload.host) {
    return apiError('Only the host can update duration', 'FORBIDDEN', 403);
  }

  const body = await c.req.json<{ new_duration: { type: string; value: number } }>();
  await c.env.DB
    .prepare('UPDATE sessions SET duration_config = ? WHERE id = ?')
    .bind(JSON.stringify(body.new_duration), session.id).run();

  return new Response(null, { status: 204 });
});

export default sessions;

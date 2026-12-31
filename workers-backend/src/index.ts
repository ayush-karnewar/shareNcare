/**
 * Share N Care — Cloudflare Workers Backend
 *
 * Entry point. Mounts all API routes and the WebSocket signaling endpoint.
 * Uses Hono for routing, D1 for persistence, Durable Objects for signaling.
 */

import { Hono } from 'hono';
import { Env } from './types';
import { corsMiddleware } from './middleware';
import devices from './routes/devices';
import codes from './routes/codes';
import connect from './routes/connect';
import sessions from './routes/sessions';

// Re-export Durable Object class (required by Cloudflare Workers runtime)
export { SignalingHub } from './durable/SignalingHub';

const app = new Hono<{ Bindings: Env }>();

// Global CORS
app.use('*', corsMiddleware);

// Health check
app.get('/api/v1/health', async (c) => {
  let dbStatus = 'connected';
  try {
    await c.env.DB.prepare('SELECT 1').first();
  } catch {
    dbStatus = 'error';
  }
  return c.json({ status: 'ok', version: '1.0.0', db: dbStatus });
});

// API routes
app.route('/api/v1/devices', devices);
app.route('/api/v1/codes', codes);
app.route('/api/v1/connect', connect);
app.route('/api/v1/sessions', sessions);

// WebSocket signaling — upgrade to Durable Object
app.get('/ws/signal/:sessionToken', async (c) => {
  const sessionToken = c.req.param('sessionToken');
  if (!sessionToken) return c.json({ error: 'Missing session token' }, 400);

  const upgradeHeader = c.req.header('Upgrade');
  if (!upgradeHeader || upgradeHeader !== 'websocket') {
    return c.json({ error: 'Expected WebSocket upgrade' }, 426);
  }

  const { verifySessionToken } = await import('./security');
  const payload = await verifySessionToken(c.env.SECRET_KEY, sessionToken);
  if (!payload) {
    return new Response('Invalid session token', { status: 401 });
  }

  const hubId = c.env.SIGNALING_HUB.idFromName(payload.sub);
  const hub = c.env.SIGNALING_HUB.get(hubId);
  return hub.fetch(c.req.raw);
});

// WebSocket device channel — pre-session incoming request delivery
app.get('/ws/device/:deviceId', async (c) => {
  const deviceId = c.req.param('deviceId');
  if (!deviceId) return c.json({ error: 'Missing device ID' }, 400);

  const upgradeHeader = c.req.header('Upgrade');
  if (!upgradeHeader || upgradeHeader !== 'websocket') {
    return c.json({ error: 'Expected WebSocket upgrade' }, 426);
  }

  const hubId = c.env.SIGNALING_HUB.idFromName(deviceId);
  const hub = c.env.SIGNALING_HUB.get(hubId);
  return hub.fetch(c.req.raw);
});

// 404
app.notFound((c) => c.json({ error: 'NOT_FOUND', message: 'Route not found' }, 404));

// Global error handler
app.onError((err, c) => {
  console.error('Unhandled error:', err);
  return c.json({ error: 'INTERNAL_ERROR', message: 'Internal server error' }, 500);
});

export default app;

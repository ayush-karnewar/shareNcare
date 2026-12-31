import { Hono } from 'hono';
import { Env, DeviceRow } from '../types';
import { generateDeviceCode, generateUUID, sha256Hex } from '../security';
import { checkRateLimit, apiError } from '../middleware';

const devices = new Hono<{ Bindings: Env }>();

devices.post('/register', async (c) => {
  const ip = c.req.header('CF-Connecting-IP') ?? 'unknown';
  if (!checkRateLimit(`reg:${ip}`, 20)) {
    return apiError('Too many requests', 'RATE_LIMITED', 429, 60);
  }

  let body: { device_fingerprint?: string; nickname?: string };
  try {
    body = await c.req.json();
  } catch {
    return apiError('Invalid JSON', 'BAD_REQUEST', 400);
  }

  const { device_fingerprint, nickname = 'My Device' } = body;
  if (!device_fingerprint || device_fingerprint.length < 10) {
    return apiError('device_fingerprint required (min 10 chars)', 'VALIDATION_ERROR', 400);
  }

  const fpKey = (await sha256Hex(device_fingerprint)).slice(0, 32);

  // Look up existing device
  const existing = await c.env.DB
    .prepare('SELECT * FROM devices WHERE fp_key = ?')
    .bind(fpKey)
    .first<DeviceRow>();

  if (existing) {
    await c.env.DB
      .prepare('UPDATE devices SET nickname = ?, last_seen = ? WHERE id = ?')
      .bind(nickname, Date.now(), existing.id)
      .run();
    return c.json({ device_code: existing.device_code, device_id: existing.id, created: false });
  }

  // Generate unique 9-digit code
  let code = '';
  for (let i = 0; i < 20; i++) {
    const candidate = generateDeviceCode();
    const dup = await c.env.DB
      .prepare('SELECT id FROM devices WHERE device_code = ?')
      .bind(candidate).first();
    if (!dup) { code = candidate; break; }
  }
  if (!code) code = generateDeviceCode();

  const id = generateUUID();
  const now = Date.now();
  await c.env.DB
    .prepare('INSERT INTO devices (id, device_code, nickname, fp_key, created_at, last_seen) VALUES (?, ?, ?, ?, ?, ?)')
    .bind(id, code, nickname, fpKey, now, now)
    .run();

  return c.json({ device_code: code, device_id: id, created: true }, 201);
});

export default devices;

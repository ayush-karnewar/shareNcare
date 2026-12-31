import { Hono } from 'hono';
import { Env, ConnectionCodeRow, DeviceRow } from '../types';
import { generateConnectionCode, generateUUID } from '../security';
import { checkRateLimit, apiError } from '../middleware';

const codes = new Hono<{ Bindings: Env }>();

codes.post('/generate', async (c) => {
  const ip = c.req.header('CF-Connecting-IP') ?? 'unknown';
  if (!checkRateLimit(`codegen:${ip}`, 10)) {
    return apiError('Too many requests', 'RATE_LIMITED', 429, 60);
  }

  let body: { device_id?: string };
  try { body = await c.req.json(); }
  catch { return apiError('Invalid JSON', 'BAD_REQUEST', 400); }

  const { device_id } = body;
  if (!device_id) return apiError('device_id required', 'VALIDATION_ERROR', 400);

  const device = await c.env.DB
    .prepare('SELECT id FROM devices WHERE id = ?')
    .bind(device_id).first<DeviceRow>();
  if (!device) return apiError('Device not found', 'NOT_FOUND', 404);

  // Invalidate old codes
  await c.env.DB
    .prepare('UPDATE connection_codes SET used = 1 WHERE host_device_id = ? AND used = 0')
    .bind(device_id).run();

  const ttl = parseInt(c.env.CODE_TTL_SECONDS || '600');
  const length = parseInt(c.env.CODE_LENGTH || '6');

  let code = '';
  for (let i = 0; i < 20; i++) {
    const candidate = generateConnectionCode(length);
    const dup = await c.env.DB
      .prepare('SELECT id FROM connection_codes WHERE code = ? AND used = 0')
      .bind(candidate).first();
    if (!dup) { code = candidate; break; }
  }
  if (!code) code = generateConnectionCode(length);

  const id = generateUUID();
  const now = Date.now();
  const expiresAt = now + ttl * 1000;

  await c.env.DB
    .prepare('INSERT INTO connection_codes (id, code, host_device_id, created_at, expires_at, used) VALUES (?, ?, ?, ?, ?, 0)')
    .bind(id, code, device_id, now, expiresAt).run();

  return c.json({ code, expires_at: new Date(expiresAt).toISOString(), ttl_seconds: ttl });
});

codes.post('/validate', async (c) => {
  let body: { code?: string };
  try { body = await c.req.json(); }
  catch { return apiError('Invalid JSON', 'BAD_REQUEST', 400); }

  const { code } = body;
  if (!code || code.length < 4) return apiError('code required', 'VALIDATION_ERROR', 400);

  const row = await c.env.DB
    .prepare('SELECT cc.*, d.nickname FROM connection_codes cc JOIN devices d ON d.id = cc.host_device_id WHERE cc.code = ? AND cc.used = 0 AND cc.expires_at > ?')
    .bind(code.toUpperCase(), Date.now())
    .first<ConnectionCodeRow & { nickname: string }>();

  if (!row) return c.json({ valid: false });
  return c.json({ valid: true, host_nickname: row.nickname });
});

export default codes;

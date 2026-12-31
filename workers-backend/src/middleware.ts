import { Context, Next } from 'hono';
import { Env } from './types';
import { verifySessionToken } from './security';

// ── CORS ─────────────────────────────────────────────────────────────────────

export function corsHeaders() {
  return {
    'Access-Control-Allow-Origin': '*',
    'Access-Control-Allow-Methods': 'GET, POST, PATCH, DELETE, OPTIONS',
    'Access-Control-Allow-Headers': 'Content-Type, Authorization',
  };
}

export async function corsMiddleware(c: Context, next: Next): Promise<Response | void> {
  if (c.req.method === 'OPTIONS') {
    return new Response(null, { status: 204, headers: corsHeaders() });
  }
  await next();
  Object.entries(corsHeaders()).forEach(([k, v]) => c.res.headers.set(k, v));
}

// ── Rate limiting (in-memory per isolate, resets on cold start) ───────────────

const rateLimitMap = new Map<string, { count: number; resetAt: number }>();

export function checkRateLimit(key: string, maxPerMinute: number): boolean {
  const now = Date.now();
  const entry = rateLimitMap.get(key);
  if (!entry || entry.resetAt < now) {
    rateLimitMap.set(key, { count: 1, resetAt: now + 60_000 });
    return true;
  }
  if (entry.count >= maxPerMinute) return false;
  entry.count++;
  return true;
}

// ── Auth ─────────────────────────────────────────────────────────────────────

export async function requireSession(c: Context<{ Bindings: Env }>, next: Next): Promise<Response | void> {
  const auth = c.req.header('Authorization');
  if (!auth?.startsWith('Bearer ')) {
    return c.json({ error: 'UNAUTHORIZED', message: 'Missing Authorization header' }, 401);
  }
  const token = auth.slice(7);
  const payload = await verifySessionToken(c.env.SECRET_KEY, token);
  if (!payload) {
    return c.json({ error: 'UNAUTHORIZED', message: 'Invalid or expired session token' }, 401);
  }
  // Store payload in request for downstream handlers
  (c as unknown as { _sessionPayload: typeof payload })._sessionPayload = payload;
  await next();
}

// ── Error responses ───────────────────────────────────────────────────────────

export function apiError(message: string, error: string, status: number, retryAfter?: number) {
  const body: Record<string, unknown> = { error, message };
  if (retryAfter) body.retry_after = retryAfter;
  return Response.json(body, { status });
}

/**
 * Security utilities — JWT (HS256 via Web Crypto), code generation, TURN credentials.
 * Uses only Web Crypto API (available in Cloudflare Workers).
 */

const CODE_ALPHABET = 'ABCDEFGHJKMNPQRSTUVWXYZ23456789'; // no 0/O/1/I/L

export function generateConnectionCode(length = 6): string {
  const arr = new Uint8Array(length);
  crypto.getRandomValues(arr);
  return Array.from(arr)
    .map(b => CODE_ALPHABET[b % CODE_ALPHABET.length])
    .join('');
}

export function generateDeviceCode(): string {
  const digits = new Uint8Array(9);
  crypto.getRandomValues(digits);
  // First digit 1-9
  const first = (digits[0] % 9) + 1;
  const rest = Array.from(digits.slice(1)).map(b => b % 10).join('');
  return `${first}${rest}`;
}

export function generateUUID(): string {
  return crypto.randomUUID();
}

// ── JWT (HS256) ──────────────────────────────────────────────────────────────

function base64url(buf: ArrayBuffer): string {
  return btoa(String.fromCharCode(...new Uint8Array(buf)))
    .replace(/\+/g, '-').replace(/\//g, '_').replace(/=/g, '');
}

function base64urlDecode(str: string): ArrayBuffer {
  const padded = str.replace(/-/g, '+').replace(/_/g, '/');
  const binary = atob(padded);
  const buf = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) buf[i] = binary.charCodeAt(i);
  return buf.buffer;
}

async function hmacSign(secret: string, data: string): Promise<string> {
  const key = await crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(secret),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['sign']
  );
  const sig = await crypto.subtle.sign('HMAC', key, new TextEncoder().encode(data));
  return base64url(sig);
}

async function hmacVerify(secret: string, data: string, sig: string): Promise<boolean> {
  const key = await crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(secret),
    { name: 'HMAC', hash: 'SHA-256' },
    false,
    ['verify']
  );
  const sigBuf = base64urlDecode(sig);
  return crypto.subtle.verify('HMAC', key, sigBuf, new TextEncoder().encode(data));
}

export async function createSessionToken(
  secret: string,
  sessionId: string,
  hostDeviceId: string,
  ctrlDeviceId: string,
  expireMinutes: number
): Promise<string> {
  const header = base64url(new TextEncoder().encode(JSON.stringify({ alg: 'HS256', typ: 'JWT' })).buffer as ArrayBuffer);
  const exp = Math.floor(Date.now() / 1000) + expireMinutes * 60;
  const payload = base64url(new TextEncoder().encode(JSON.stringify({
    sub: sessionId, host: hostDeviceId, ctrl: ctrlDeviceId,
    exp, iat: Math.floor(Date.now() / 1000), type: 'session'
  })).buffer as ArrayBuffer);
  const sig = await hmacSign(secret, `${header}.${payload}`);
  return `${header}.${payload}.${sig}`;
}

export async function verifySessionToken(
  secret: string,
  token: string
): Promise<{ sub: string; host: string; ctrl: string; exp: number } | null> {
  try {
    const parts = token.split('.');
    if (parts.length !== 3) return null;
    const valid = await hmacVerify(secret, `${parts[0]}.${parts[1]}`, parts[2]);
    if (!valid) return null;
    const payload = JSON.parse(new TextDecoder().decode(base64urlDecode(parts[1])));
    if (payload.exp < Math.floor(Date.now() / 1000)) return null;
    if (payload.type !== 'session') return null;
    return payload;
  } catch {
    return null;
  }
}

// ── TURN credentials (coturn REST API method) ─────────────────────────────────

export async function generateTurnCredentials(
  secret: string,
  deviceId: string,
  turnUrl: string,
  turnTlsUrl: string
): Promise<{ urls: string[]; username: string; credential: string }> {
  const expiry = Math.floor(Date.now() / 1000) + 86400;
  const username = `${expiry}:${deviceId}`;
  const key = await crypto.subtle.importKey(
    'raw',
    new TextEncoder().encode(secret),
    { name: 'HMAC', hash: 'SHA-1' },
    false,
    ['sign']
  );
  const sig = await crypto.subtle.sign('HMAC', key, new TextEncoder().encode(username));
  const credential = btoa(String.fromCharCode(...new Uint8Array(sig)));
  return { urls: [turnUrl, turnTlsUrl], username, credential };
}

// ── SHA-256 fingerprint ───────────────────────────────────────────────────────

export async function sha256Hex(input: string): Promise<string> {
  const buf = await crypto.subtle.digest('SHA-256', new TextEncoder().encode(input));
  return Array.from(new Uint8Array(buf)).map(b => b.toString(16).padStart(2, '0')).join('');
}

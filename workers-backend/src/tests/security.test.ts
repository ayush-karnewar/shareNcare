import { describe, it, expect } from 'vitest';
import {
  generateConnectionCode,
  generateDeviceCode,
  createSessionToken,
  verifySessionToken,
  generateTurnCredentials,
  sha256Hex,
} from '../security';

describe('generateConnectionCode', () => {
  it('returns correct length', () => {
    expect(generateConnectionCode(6)).toHaveLength(6);
  });

  it('never includes ambiguous characters', () => {
    for (let i = 0; i < 200; i++) {
      const code = generateConnectionCode(6);
      expect(code).not.toMatch(/[0OIL1]/);
    }
  });

  it('produces unique codes', () => {
    const codes = new Set(Array.from({ length: 200 }, () => generateConnectionCode(6)));
    expect(codes.size).toBe(200);
  });
});

describe('generateDeviceCode', () => {
  it('is 9 digits', () => {
    const code = generateDeviceCode();
    expect(code).toHaveLength(9);
    expect(/^\d{9}$/.test(code)).toBe(true);
  });

  it('never starts with 0', () => {
    for (let i = 0; i < 50; i++) {
      expect(generateDeviceCode()[0]).not.toBe('0');
    }
  });
});

describe('JWT session tokens', () => {
  const secret = 'test-secret-key-32-chars-xxxxxxxx';

  it('round-trips correctly', async () => {
    const token = await createSessionToken(secret, 'sess-1', 'host-1', 'ctrl-1', 120);
    const payload = await verifySessionToken(secret, token);
    expect(payload).not.toBeNull();
    expect(payload!.sub).toBe('sess-1');
    expect(payload!.host).toBe('host-1');
    expect(payload!.ctrl).toBe('ctrl-1');
  });

  it('rejects wrong secret', async () => {
    const token = await createSessionToken(secret, 'sess-1', 'h', 'c', 120);
    const payload = await verifySessionToken('wrong-secret', token);
    expect(payload).toBeNull();
  });

  it('rejects expired token', async () => {
    const token = await createSessionToken(secret, 'sess-1', 'h', 'c', -1);
    const payload = await verifySessionToken(secret, token);
    expect(payload).toBeNull();
  });

  it('rejects malformed token', async () => {
    expect(await verifySessionToken(secret, 'not.a.token')).toBeNull();
    expect(await verifySessionToken(secret, '')).toBeNull();
    expect(await verifySessionToken(secret, 'a.b')).toBeNull();
  });
});

describe('TURN credentials', () => {
  it('returns username, credential and urls', async () => {
    const creds = await generateTurnCredentials(
      'turn-secret', 'device-123',
      'turn:test.com:3478', 'turns:test.com:5349'
    );
    expect(creds.username).toContain('device-123');
    expect(creds.credential).toBeTruthy();
    expect(creds.urls).toHaveLength(2);
    // Username format: <expiry>:<deviceId>
    const [expiry] = creds.username.split(':');
    expect(parseInt(expiry)).toBeGreaterThan(Date.now() / 1000);
  });
});

describe('sha256Hex', () => {
  it('produces consistent 64-char hex', async () => {
    const h = await sha256Hex('test-input');
    expect(h).toHaveLength(64);
    expect(/^[0-9a-f]+$/.test(h)).toBe(true);
    expect(await sha256Hex('test-input')).toBe(h);
  });

  it('different inputs produce different hashes', async () => {
    const h1 = await sha256Hex('input-a');
    const h2 = await sha256Hex('input-b');
    expect(h1).not.toBe(h2);
  });
});

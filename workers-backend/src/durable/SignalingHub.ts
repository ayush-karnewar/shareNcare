/**
 * SignalingHub — Cloudflare Durable Object (WebSocket Hibernation API)
 *
 * Uses the Hibernation API (state.acceptWebSocket / webSocketMessage /
 * webSocketClose) which is required for new_sqlite_classes DOs on the free plan.
 *
 * One instance per device ID (pre-session) or session ID (active session).
 * Relays signaling messages between participants. No SDP is stored.
 */

export class SignalingHub implements DurableObject {
  private state: DurableObjectState;

  private static ALLOWED_TYPES = new Set([
    'offer', 'answer', 'ice_candidate', 'permissions_update',
    'session_end', 'privacy_event', 'heartbeat',
    'incoming_request', 'session_accepted', 'ping', 'pong',
  ]);

  constructor(state: DurableObjectState) {
    this.state = state;
  }

  // ── Hibernation API handlers ─────────────────────────────────────────────

  async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer): Promise<void> {
    const raw = typeof message === 'string' ? message : new TextDecoder().decode(message);
    let envelope: { type?: string; nonce?: string } = {};
    try {
      envelope = JSON.parse(raw);
    } catch {
      return;
    }

    const type = envelope.type;
    if (!type || !SignalingHub.ALLOWED_TYPES.has(type)) return;
    // Nonce required for client-originated messages (not server push)
    const serverPushTypes = new Set(['incoming_request', 'session_accepted']);
    if (!serverPushTypes.has(type) && !envelope.nonce) return;

    if (type === 'ping') {
      ws.send(JSON.stringify({ type: 'pong', nonce: crypto.randomUUID(), timestamp: Date.now() }));
      return;
    }

    if (type === 'session_end') {
      this.broadcast(raw, null);
      return;
    }

    this.broadcast(raw, ws);
  }

  async webSocketClose(ws: WebSocket, code: number, reason: string): Promise<void> {
    ws.close(code, reason);
    this.broadcast(JSON.stringify({
      type: 'session_end',
      payload: { reason: 'peer_disconnected' },
      nonce: crypto.randomUUID(),
      timestamp: Date.now(),
    }), ws);
  }

  async webSocketError(ws: WebSocket, error: unknown): Promise<void> {
    ws.close(1011, 'WebSocket error');
  }

  // ── HTTP fetch handler ───────────────────────────────────────────────────

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const upgradeHeader = request.headers.get('Upgrade');

    // WebSocket upgrade
    if (upgradeHeader === 'websocket') {
      const { 0: client, 1: server } = new WebSocketPair();
      // Hibernation API — events come via webSocketMessage/Close/Error methods
      this.state.acceptWebSocket(server);
      return new Response(null, { status: 101, webSocket: client });
    }

    // HTTP push — Worker sends a message to all connected sockets for this DO
    if (url.pathname.endsWith('/push') && request.method === 'POST') {
      const msg = await request.text();
      this.broadcast(msg, null);
      return new Response('ok');
    }

    // HTTP broadcast — same as push, used by session management routes
    if (url.pathname.endsWith('/broadcast') && request.method === 'POST') {
      const msg = await request.text();
      this.broadcast(msg, null);
      return new Response('ok');
    }

    return new Response('Not found', { status: 404 });
  }

  // ── Helpers ──────────────────────────────────────────────────────────────

  private broadcast(message: string, exclude: WebSocket | null): void {
    const sockets = this.state.getWebSockets();
    for (const ws of sockets) {
      if (ws === exclude) continue;
      try {
        ws.send(message);
      } catch {
        // Socket already closed — hibernation handles cleanup automatically
      }
    }
  }
}

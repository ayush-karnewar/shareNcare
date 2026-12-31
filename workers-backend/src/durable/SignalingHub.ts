/**
 * SignalingHub — Cloudflare Durable Object
 *
 * One instance per session ID (or device ID for pre-session device channel).
 * Manages WebSocket connections and relays signaling messages between participants.
 *
 * Message types relayed: offer, answer, ice_candidate, permissions_update,
 *                        session_end, privacy_event, heartbeat
 * Message types blocked: anything not in the allowlist.
 *
 * No SDP content is stored — only relayed.
 * No screen/audio data passes through this object.
 */

export class SignalingHub implements DurableObject {
  private sessions: Map<WebSocket, { id: string }> = new Map();
  private state: DurableObjectState;

  private static ALLOWED_TYPES = new Set([
    'offer', 'answer', 'ice_candidate', 'permissions_update',
    'session_end', 'privacy_event', 'heartbeat',
    'incoming_request', 'session_accepted', 'ping', 'pong',
  ]);

  constructor(state: DurableObjectState) {
    this.state = state;
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const isWebSocket = request.headers.get('Upgrade') === 'websocket';

    // WebSocket upgrade — accept on any path that reaches this DO
    if (isWebSocket) {
      return this.handleWebSocket(request);
    }

    // HTTP push (from Worker — deliver message to all connected WebSockets)
    if (url.pathname.endsWith('/push') && request.method === 'POST') {
      const msg = await request.text();
      this.broadcast(msg, null);
      return new Response('ok');
    }

    // HTTP broadcast (relay to all, used by session management)
    if (url.pathname.endsWith('/broadcast') && request.method === 'POST') {
      const msg = await request.text();
      this.broadcast(msg, null);
      return new Response('ok');
    }

    return new Response('Not found', { status: 404 });
  }

  private handleWebSocket(request: Request): Response {
    const upgradeHeader = request.headers.get('Upgrade');
    if (!upgradeHeader || upgradeHeader !== 'websocket') {
      return new Response('Expected WebSocket upgrade', { status: 426 });
    }

    const { 0: client, 1: server } = new WebSocketPair();
    this.state.acceptWebSocket(server);

    const connId = crypto.randomUUID();
    this.sessions.set(server, { id: connId });

    server.addEventListener('message', (event) => {
      this.handleMessage(server, event.data as string);
    });

    server.addEventListener('close', () => {
      this.sessions.delete(server);
      // Notify remaining participant of disconnect
      this.broadcast(JSON.stringify({
        type: 'session_end',
        payload: { reason: 'peer_disconnected' },
        nonce: crypto.randomUUID(),
        timestamp: Date.now(),
      }), server);
    });

    server.addEventListener('error', () => {
      this.sessions.delete(server);
    });

    return new Response(null, { status: 101, webSocket: client });
  }

  private handleMessage(sender: WebSocket, raw: string) {
    let envelope: { type?: string; nonce?: string } = {};
    try {
      envelope = JSON.parse(raw);
    } catch {
      return; // drop malformed
    }

    const type = envelope.type;
    if (!type || !SignalingHub.ALLOWED_TYPES.has(type)) return;
    if (!envelope.nonce) return; // require nonce

    if (type === 'ping') {
      sender.send(JSON.stringify({ type: 'pong', nonce: crypto.randomUUID(), timestamp: Date.now() }));
      return;
    }

    if (type === 'session_end') {
      // Broadcast to all including sender, then close all
      this.broadcast(raw, null);
      return;
    }

    // Relay to all other participants
    this.broadcast(raw, sender);
  }

  private broadcast(message: string, exclude: WebSocket | null) {
    for (const [ws] of this.sessions) {
      if (ws !== exclude) {
        try { ws.send(message); } catch { this.sessions.delete(ws); }
      }
    }
  }
}

// Brio Party Server. Speaks the Listen Together protocol of backend/README.md, so existing apps need no change.
import { DurableObject } from 'cloudflare:workers';
import { invitePage } from './invite.ts';
import { Budget, IDLE_MS, MAX_AGE_MS, type Member, Party, Refusal, type RoomState, control, errorFrame, newRoom } from './party.ts';
import { type Identity, type Track, identity, isCode, isObject, newCode, normaliseCode, randomHex, sha256, whole } from './safe.ts';

interface Env {
  ROOMS: DurableObjectNamespace<PartyRoom>;
  LOBBY: DurableObjectNamespace<Lobby>;
  CREATE_LIMIT: RateLimit;
  JOIN_LIMIT: RateLimit;
  SOCKET_LIMIT: RateLimit;
  MAX_ROOMS: string;
  /** Per network, or one person could take them all. */
  MAX_ROOMS_EACH: string;
  GRACE_MS: string;
}

const MAX_BODY = 16 * 1024;
/** Brio sends its whole played list with the queue, so this is far above one normal message. */
const MAX_MESSAGE = 256 * 1024;
/** The old server repeated the state every 5 s on a timer. This one adds it to answers, so a quiet room can sleep. */
const RESTATE_MS = 4000;
const MAX_REFUSED = 100;
/** What one accepted message makes good again. Forgiving everything let a steady flood stay connected for ever. */
const FORGIVEN = 10;
const PROTOCOL = 'bitchord.v1';
const TOKEN_PROTOCOL = 'bitchord.token.';

type Answer = { status: number; body: object };
interface Seat {
  memberId: string;
  seenMs: number;
}

const refuse = (status: number, error: string, message: string): Answer => ({ status, body: { error, message } });
const NO_PARTY = refuse(404, 'no_such_party', 'No party with that code.');

/** One room. It sleeps while nobody sends anything, and everything it knows is in its storage. */
export class PartyRoom extends DurableObject<Env> {
  private party?: Party;
  private alarmAt: number | null = null;
  private lastNow = 0;
  private readonly graceMs: number;
  // These only matter while messages keep coming, so losing them during sleep is fine.
  private restated = new WeakMap<WebSocket, number>();
  private budgets = new Map<string, { frames: Budget; controls: Budget; refused: number }>();

  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    this.graceMs = Number(env.GRACE_MS);
    ctx.blockConcurrencyWhile(async () => {
      const room = await ctx.storage.get<RoomState>('room');
      if (!room) return;
      this.party = new Party(room, (await ctx.storage.get<Track[]>('queue')) ?? []);
      this.alarmAt = await ctx.storage.getAlarm();
      // After a restart by Cloudflare the sockets are gone, and nobody told the room.
      const lost = room.members.filter((m) => m.connected && !this.sockets(m.memberId).length);
      lost.forEach((m) => Object.assign(m, { connected: false, lastSeenMs: this.now() }));
      if (lost.length) await this.save();
    });
  }

  private sockets = (memberId?: string) => this.ctx.getWebSockets(memberId).filter((ws) => ws.readyState === WebSocket.OPEN);

  /** Never runs backwards, even when the room wakes up on another machine. */
  private now = () => (this.lastNow = Math.max(this.lastNow, Date.now(), this.party?.room.updatedAtMs ?? 0));

  private async save(queue = false) {
    if (!this.party) return;
    const next = this.party.nextCheck(this.now(), this.graceMs);
    const writes: Promise<unknown>[] = [this.ctx.storage.put('room', this.party.room)];
    if (queue) writes.push(this.ctx.storage.put('queue', this.party.queue));
    // An alarm that comes too early only looks and sets the next one, so it is moved only when something is due sooner.
    if (this.alarmAt === null || next < this.alarmAt) writes.push(this.ctx.storage.setAlarm((this.alarmAt = next)));
    await Promise.all(writes);
  }

  private send(ws: WebSocket, frame: object) {
    try {
      ws.send(JSON.stringify(frame));
    } catch {
      // It closed in the meantime; its own close event tidies up.
    }
  }

  private broadcast(frame: object) {
    const message = JSON.stringify(frame);
    for (const ws of this.sockets()) {
      try {
        ws.send(message);
      } catch {
        // As above.
      }
    }
  }

  private goodbye(memberId: string, reason: string, message?: string) {
    for (const ws of this.sockets(memberId)) {
      this.send(ws, { type: 'bye', reason, message });
      ws.close(1000, reason);
    }
  }

  private answer(work: (party: Party, now: number) => Answer): Answer {
    if (!this.party) return NO_PARTY;
    try {
      return work(this.party, this.now());
    } catch (e) {
      if (e instanceof Refusal) return refuse(e.status, e.code, e.message);
      throw e;
    }
  }

  private seat(party: Party, who: Identity, token: string, now: number, status: number): Answer {
    const joined = party.join(who, token, now);
    return { status, body: { code: party.room.code, token: joined.token, you: party.memberWire(joined.member), party: party.partyWire(now) } };
  }

  async create(code: string, who: Identity): Promise<Answer> {
    const now = this.now();
    this.party = new Party(newRoom(code, now, who.maxMembers));
    this.party.room.autoplayEnabled = who.autoplayEnabled ?? false;
    const answer = this.seat(this.party, who, '', now, 201);
    await this.save();
    return answer;
  }

  async join(who: Identity, token: string): Promise<Answer> {
    const answer = this.answer((party, now) => this.seat(party, who, token, now, 200));
    if (answer.status === 200) await this.save();
    return answer;
  }

  async preview(): Promise<Answer> {
    return this.answer((party) => ({ status: 200, body: party.previewWire() }));
  }

  async read(token: string): Promise<Answer> {
    return this.answer((party, now) => (party.authenticate(token), { status: 200, body: party.partyWire(now) }));
  }

  async leave(token: string): Promise<Answer> {
    const answer = this.answer((party, now) => {
      const { memberId } = party.authenticate(token);
      this.goodbye(memberId, 'left');
      party.remove(memberId, now);
      this.broadcast(party.membersFrame(now));
      return { status: 200, body: { ok: true } };
    });
    if (answer.status === 200) await this.save();
    return answer;
  }

  /** Only the socket comes in this way; the token was already taken out of the request by the Worker. */
  async fetch(request: Request): Promise<Response> {
    const party = this.party;
    const token = request.headers.get('x-party-token') ?? '';
    let member: Member;
    try {
      if (!party) return new Response(null, { status: 404 });
      member = party.authenticate(token);
    } catch {
      return new Response(null, { status: 401 });
    }
    const { 0: client, 1: server } = new WebSocketPair();
    const now = this.now();
    const before = this.sockets(member.memberId);
    this.ctx.acceptWebSocket(server, [member.memberId]);
    server.serializeAttachment({ memberId: member.memberId, seenMs: now } satisfies Seat);
    before.forEach((ws) => ws.close(1000, 'replaced'));
    Object.assign(member, { connected: true, lastSeenMs: now });
    this.send(server, party.welcomeFrame(member, now));
    this.broadcast(party.membersFrame(now));
    this.restated.set(server, now);
    await this.save();
    return new Response(null, { status: 101, webSocket: client });
  }

  async webSocketMessage(ws: WebSocket, message: string | ArrayBuffer) {
    const party = this.party;
    const { memberId } = ws.deserializeAttachment() as Seat;
    const member = party?.member(memberId);
    if (!party || !member) {
      this.send(ws, party ? errorFrame('bad_token', 'This device is not a member of that party.') : errorFrame('no_such_party', 'This party has ended.'));
      return ws.close(1000, 'gone');
    }
    const now = this.now();
    ws.serializeAttachment({ memberId, seenMs: now } satisfies Seat);
    member.lastSeenMs = now;

    let budget = this.budgets.get(memberId);
    if (!budget) this.budgets.set(memberId, (budget = { frames: new Budget(30, 5, now), controls: new Budget(25, 3, now), refused: 0 }));
    if (!budget.frames.spend(now)) {
      this.send(ws, errorFrame('rate_limited', 'Too many messages at once.'));
      if (++budget.refused >= MAX_REFUSED) ws.close(1008, 'too many messages');
      return;
    }
    budget.refused = Math.max(0, budget.refused - FORGIVEN);

    if (typeof message !== 'string' || message.length > MAX_MESSAGE) return this.send(ws, errorFrame('too_large', 'This message is too large.'));
    let frame: unknown;
    try {
      frame = JSON.parse(message);
    } catch {
      return;
    }
    if (!isObject(frame)) return;

    switch (frame.type) {
      case 'ping':
        this.send(ws, { type: 'pong', clientMs: whole(frame.clientMs) ?? null, serverMs: now });
        return this.restate(ws, party, now);
      case 'report':
        return this.restate(ws, party, now);
      case 'sync':
        return this.send(ws, party.stateFrame(now));
      case 'syncQueue':
        return this.send(ws, party.queueFrame(now));
      case 'control':
        break;
      default:
        return;
    }
    if (!budget.controls.spend(now)) return this.send(ws, errorFrame('rate_limited', 'Too many controls at once.'));
    const queueSeq = party.room.queueSeq;
    try {
      const done = control(party, member, frame, now);
      const queueChanged = party.room.queueSeq !== queueSeq;
      if (done.kicked) this.goodbye(done.kicked, 'kicked', 'The host removed you from this party.');
      if (queueChanged) this.broadcast(party.queueFrame(now));
      this.broadcast(party.stateFrame(now));
      if (['kick', 'setMaxMembers', 'setHostOnlyControl'].includes(frame.action as string)) this.broadcast(party.membersFrame(now));
      this.broadcast({ type: 'activity', action: frame.action, by: member.displayName, detail: done.detail, atMs: now });
      await this.save(queueChanged);
    } catch (e) {
      if (!(e instanceof Refusal)) throw e;
      this.send(ws, errorFrame(e.code, e.message));
    }
  }

  private restate(ws: WebSocket, party: Party, now: number) {
    if (now - (this.restated.get(ws) ?? 0) < RESTATE_MS) return;
    this.restated.set(ws, now);
    this.send(ws, party.stateFrame(now));
  }

  async webSocketClose(ws: WebSocket) {
    const { memberId, seenMs } = ws.deserializeAttachment() as Seat;
    try {
      ws.close(1000);
    } catch {
      // Already closed on both sides.
    }
    const member = this.party?.member(memberId);
    if (!this.party || !member?.connected || this.sockets(memberId).some((other) => other !== ws)) return;
    const now = this.now();
    // A socket that died silently has been away since its last message.
    Object.assign(member, { connected: false, lastSeenMs: now - seenMs > IDLE_MS ? seenMs : now });
    this.budgets.delete(memberId);
    this.broadcast(this.party.membersFrame(now));
    await this.save();
  }

  webSocketError(ws: WebSocket) {
    return this.webSocketClose(ws);
  }

  async alarm() {
    this.alarmAt = null;
    const party = this.party;
    if (!party) return;
    const now = this.now();
    for (const ws of this.sockets()) {
      if (now - (ws.deserializeAttachment() as Seat).seenMs < IDLE_MS) continue;
      ws.close(1001, 'idle');
      await this.webSocketClose(ws);
    }
    const { left, over } = party.sweep(now, this.graceMs);
    if (!over) {
      if (left) this.broadcast(party.membersFrame(now));
      return this.save();
    }
    this.party = undefined;
    for (const ws of this.sockets()) {
      this.send(ws, { type: 'bye', reason: 'ended', message: 'This party has ended.' });
      ws.close(1000, 'ended');
    }
    await this.env.LOBBY.getByName('lobby').release(party.room.code);
    await this.ctx.storage.deleteAll();
  }
}

/** Counts the open rooms and hands out codes nobody is using. Of who opened one it keeps a salted hash, as long as the room lives. */
export class Lobby extends DurableObject<Env> {
  constructor(ctx: DurableObjectState, env: Env) {
    super(ctx, env);
    ctx.storage.sql.exec('CREATE TABLE IF NOT EXISTS rooms (code TEXT PRIMARY KEY, until INTEGER NOT NULL, who TEXT NOT NULL) WITHOUT ROWID');
    ctx.storage.sql.exec('CREATE TABLE IF NOT EXISTS salt (value TEXT NOT NULL)');
    ctx.storage.sql.exec('INSERT INTO salt SELECT ? WHERE NOT EXISTS (SELECT 1 FROM salt)', randomHex(16));
  }

  async reserve(address: string): Promise<{ code: string } | { full: 'server' | 'address' }> {
    const { sql } = this.ctx.storage;
    const now = Date.now();
    // Every room ends by itself; this line only matters when it could not say so.
    sql.exec('DELETE FROM rooms WHERE until < ?', now);
    const who = sha256(`${sql.exec('SELECT value FROM salt').one().value} ${address}`);
    const { n, own } = sql.exec<{ n: number; own: number }>('SELECT count(*) AS n, count(CASE WHEN who = ? THEN 1 END) AS own FROM rooms', who).one();
    if (own >= Number(this.env.MAX_ROOMS_EACH)) return { full: 'address' };
    if (n >= Number(this.env.MAX_ROOMS)) return { full: 'server' };
    for (;;) {
      const code = newCode();
      if (sql.exec('INSERT OR IGNORE INTO rooms VALUES (?, ?, ?)', code, now + MAX_AGE_MS + IDLE_MS, who).rowsWritten) return { code };
    }
  }

  async release(code: string) {
    this.ctx.storage.sql.exec('DELETE FROM rooms WHERE code = ?', code);
  }
}

// ---- requests

const json = ({ status, body }: Answer) => Response.json(body, { status, headers: { 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' } });

const bearer = (request: Request) => /^Bearer +(\S+)$/i.exec(request.headers.get('authorization') ?? '')?.[1] ?? '';

/** Used only as the key of the limits and never kept. A home with IPv6 owns a whole /64, so that counts as one. */
export function addressOf(ip: string): string {
  if (!ip.includes(':')) return ip || 'local';
  const [front, back] = ip.split('::').map((part) => part.split(':').filter(Boolean));
  const zeros = back ? Array<string>(Math.max(0, 8 - front.length - back.length)).fill('0') : [];
  return [...front, ...zeros, ...(back ?? [])].slice(0, 4).join(':');
}

async function body(request: Request): Promise<Identity | Answer> {
  const reader = request.body?.getReader();
  const parts: Uint8Array[] = [];
  let size = 0;
  for (let part = await reader?.read(); part && !part.done; part = await reader?.read()) {
    if ((size += part.value.length) > MAX_BODY) {
      await reader?.cancel();
      return refuse(413, 'request_too_large', 'Request body is too large.');
    }
    parts.push(part.value);
  }
  try {
    const who = identity(JSON.parse(Buffer.concat(parts).toString('utf8')));
    return typeof who === 'string' ? refuse(422, 'validation_error', who) : who;
  } catch {
    return refuse(422, 'invalid_json', 'Malformed JSON body.');
  }
}

/**
 * Both apps retry for ever when a connection is refused, but leave by themselves when they are told over the socket
 * that the party is gone. So the socket is opened, told, and closed.
 */
function lastWord(status: number, headers: HeadersInit): Response {
  const { 0: client, 1: server } = new WebSocketPair();
  server.accept();
  server.send(JSON.stringify(status === 401 ? errorFrame('bad_token', 'This device is not a member of that party.') : errorFrame('no_such_party', 'This party has ended.')));
  server.close(1000, 'gone');
  return new Response(null, { status: 101, webSocket: client, headers });
}

async function socket(request: Request, env: Env, code: string): Promise<Response> {
  if (request.headers.get('upgrade')?.toLowerCase() !== 'websocket') return new Response('expected a websocket', { status: 426 });
  const offered = (request.headers.get('sec-websocket-protocol') ?? '').split(',').map((p) => p.trim());
  const token = bearer(request) || offered.find((p) => p.startsWith(TOKEN_PROTOCOL))?.slice(TOKEN_PROTOCOL.length);
  if (!token) return new Response('missing token', { status: 401 });
  const headers: Record<string, string> = offered.includes(PROTOCOL) ? { 'sec-websocket-protocol': PROTOCOL } : {};
  if (!isCode(code)) return lastWord(404, headers);
  const answer = await env.ROOMS.getByName(code).fetch('https://room/', { headers: { upgrade: 'websocket', 'x-party-token': token } });
  if (!answer.webSocket) return lastWord(answer.status, headers);
  return new Response(null, { status: 101, webSocket: answer.webSocket, headers });
}

async function route(request: Request, env: Env): Promise<Response> {
  const url = new URL(request.url);
  const [, a, b, c, d, more] = url.pathname.split('/');
  const where = addressOf(request.headers.get('cf-connecting-ip') ?? '');
  const within = async (limit: RateLimit) => (await limit.limit({ key: where })).success;
  const slowDown = (message: string) => json(refuse(429, 'rate_limited', message));
  const at = `${request.method} ${url.pathname}`;

  // The free address answers unencrypted too. Only a home network, where the address is a number, may be used that way.
  if (url.protocol === 'http:' && !/^([\d.]+|localhost)$/.test(url.hostname)) return json(refuse(403, 'https_required', 'Use the https:// address of this server.'));

  if (at === 'GET /healthz') return json({ status: 200, body: { ok: true, serverMs: Date.now() } });
  if (at === 'GET /api/time') return json({ status: 200, body: { serverMs: Date.now() } });
  if (at === 'GET /') return json({ status: 200, body: { service: 'brio-party-server', serverMs: Date.now() } });

  // The apps send no Origin. A page on some other site does, and has no business here.
  const origin = request.headers.get('origin');
  if (origin && origin !== url.origin) return json(refuse(403, 'origin_not_allowed', 'This server is for the apps.'));

  if (at === 'POST /api/parties') {
    if (!(await within(env.CREATE_LIMIT))) return json(refuse(429, 'create_rate_limited', 'Too many new parties at once. Please try again in a minute.'));
    const who = await body(request);
    if ('status' in who) return json(who);
    const lobby = env.LOBBY.getByName('lobby');
    const place = await lobby.reserve(where);
    // 429 and not 503: a 5xx answer makes the apps try another server, where this code means nothing.
    if ('full' in place) {
      return json(place.full === 'server'
        ? refuse(429, 'server_full', 'The party server is busy. Please try again later.')
        : refuse(429, 'create_rate_limited', 'Too many parties are open on this network. Please try again in a few minutes.'));
    }
    const { code } = place;
    try {
      return json(await env.ROOMS.getByName(code).create(code, who));
    } catch (e) {
      await lobby.release(code);
      throw e;
    }
  }

  const isParty = a === 'api' && b === 'parties' && c;
  const isSocket = a === 'ws' && b === 'parties' && c && d === undefined && request.method === 'GET';
  const isInvite = a === 'invite' && b && c === undefined && request.method === 'GET';
  if ((!isParty && !isSocket && !isInvite) || more !== undefined) return json(refuse(404, 'not_found', 'Nothing here.'));
  if (!(await within(isSocket ? env.SOCKET_LIMIT : env.JOIN_LIMIT))) return slowDown('Too many tries. Please wait a minute.');

  const code = normaliseCode(decodeURIComponent(isInvite ? b : c));
  if (isSocket) return socket(request, env, code);
  const room = isCode(code) ? env.ROOMS.getByName(code) : undefined;
  if (isInvite) return invitePage(code, url.origin, (await room?.preview())?.status === 200);
  if (!room) return json(NO_PARTY);

  const token = bearer(request);
  const action = `${request.method} ${d ?? ''}`;
  if (action === 'POST join') {
    const who = await body(request);
    return json('status' in who ? who : await room.join(who, token));
  }
  if (action === 'GET preview') return json(await room.preview());
  if (action !== 'GET ' && action !== 'POST leave') return json(refuse(404, 'not_found', 'Nothing here.'));
  if (!token) return json(refuse(401, 'unauthorized', 'Missing bearer token.'));
  return json(await (d ? room.leave(token) : room.read(token)));
}

export default {
  async fetch(request, env) {
    try {
      return await route(request, env);
    } catch (e) {
      if (e instanceof URIError) return json(NO_PARTY);
      // Above the free daily limit every room call fails. Nothing about the caller is written down.
      return json(refuse(429, 'server_busy', 'The party server is busy or has reached its free limit for today. Your music keeps playing.'));
    }
  },
} satisfies ExportedHandler<Env>;

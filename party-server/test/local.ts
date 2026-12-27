// Runs the server on this PC only, the way Cloudflare runs it, for the tests.
import { unstable_dev } from 'wrangler';

export type Frame = Record<string, any>;

export async function start(vars: Record<string, string> = {}, persistTo?: string, port?: number) {
  const worker = await unstable_dev('src/server.ts', {
    config: 'wrangler.jsonc', ip: '127.0.0.1', port, vars, logLevel: 'error', persist: Boolean(persistTo), persistTo, inspect: false,
    experimental: { disableExperimentalWarning: true },
  });
  return { base: `http://127.0.0.1:${worker.port}`, port: worker.port, stop: () => worker.stop() };
}

/** Against the real server every caller has its own true address; Cloudflare does not let anybody choose one. */
const online = Boolean(process.env.PARTY_SERVER);

let people = 0;
/** Each caller gets an address of its own, or the limits would stop the tests. */
export const newAddress = () => `10.0.${Math.floor(++people / 250)}.${people % 250}`;

const from = (ip: string): Record<string, string> => (ip ? { 'cf-connecting-ip': ip } : {});

export class Api {
  readonly base: string;
  readonly ip: string;
  constructor(base: string, ip = online ? '' : newAddress()) {
    this.base = base;
    this.ip = ip;
  }
  async call(method: string, path: string, body?: unknown, token?: string, headers: Record<string, string> = {}): Promise<{ status: number; body: Frame }> {
    const response = await fetch(this.base + path, {
      method,
      headers: { ...from(this.ip), 'content-type': 'application/json', ...(token ? { authorization: `Bearer ${token}` } : {}), ...headers },
      body: body === undefined ? undefined : typeof body === 'string' ? body : JSON.stringify(body),
    });
    const text = await response.text();
    return { status: response.status, body: text.startsWith('{') ? JSON.parse(text) : { text } };
  }
  create = (name = 'Host', more: Frame = {}) => this.call('POST', '/api/parties', { userId: `u-${name}`, deviceId: `d-${name}`, displayName: name, ...more });
  join = (code: string, name: string, token?: string) =>
    this.call('POST', `/api/parties/${code}/join`, { userId: `u-${name}`, deviceId: `d-${name}`, displayName: name }, token);
}

/** One connected app: keeps every message and can wait for one. */
export class Phone {
  readonly frames: Frame[] = [];
  readonly raw: string[] = [];
  private readonly ws: WebSocket;
  private waiting: (() => void)[] = [];
  private constructor(ws: WebSocket) {
    this.ws = ws;
    const wake = () => this.waiting.splice(0).forEach((go) => go());
    ws.addEventListener('message', (e) => (this.raw.push(String(e.data)), this.frames.push(JSON.parse(String(e.data))), wake()));
    ws.addEventListener('close', wake);
  }
  static async connect(base: string, code: string, token: string, ip = online ? '' : newAddress(), protocols?: string[]) {
    const options = { headers: { ...from(ip), ...(protocols ? {} : { authorization: `Bearer ${token}` }) }, protocols };
    const ws = new WebSocket(`${base.replace('http', 'ws')}/ws/parties/${code}`, options as never);
    const phone = new Phone(ws);
    await new Promise<void>((ok, bad) => {
      ws.addEventListener('message', () => ok());
      ws.addEventListener('error', () => bad(new Error('the connection was refused')));
    });
    return phone;
  }
  /** The server said goodbye. The local copy of Cloudflare can leave the line itself open for a while after that. */
  get closed() {
    return this.ws.readyState >= WebSocket.CLOSING;
  }
  get protocol() {
    return this.ws.protocol;
  }
  send = (frame: unknown) => this.ws.send(typeof frame === 'string' ? frame : JSON.stringify(frame));
  control = (action: string, more: Frame = {}) => this.send({ type: 'control', action, ...more });
  close = () => this.ws.close();
  async until<T>(what: string, look: () => T | undefined | false, ms = 5000): Promise<T> {
    const end = Date.now() + ms;
    for (;;) {
      const found = look();
      if (found) return found;
      const left = end - Date.now();
      if (left <= 0) throw new Error(`no ${what}; got ${this.frames.map((f) => f.type + (f.error ? ':' + f.error : '')).join(' ')}`);
      await new Promise<void>((go) => {
        const timer = setTimeout(go, Math.min(left, 50));
        this.waiting.push(() => (clearTimeout(timer), go()));
      });
    }
  }
  /** The next message of that kind which arrived after [since]. */
  next = (type: string, since = 0, fits: (f: Frame) => unknown = () => true) =>
    this.until(type, () => this.frames.slice(since).find((f) => f.type === type && fits(f)));
}

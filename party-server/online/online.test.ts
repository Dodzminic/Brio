// The server as it is online. PARTY_SERVER=https://... npm run test:online
// Everything here comes from one network, so the limits per minute count: at most 5 new parties, 30 joins. Takes about 4 minutes.
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { setTimeout as wait } from 'node:timers/promises';
import { Api, Phone } from '../test/local.ts';

const base = process.env.PARTY_SERVER!;
assert.ok(base?.startsWith('https://'), 'set PARTY_SERVER to the https address');
const tracks = (...ids: string[]) => ids.map((videoId) => ({ videoId, title: `Song ${videoId}`, artist: 'Someone' }));
const middle = (all: number[]) => all.sort((a, b) => a - b)[all.length >> 1];

async function pair() {
  const api = new Api(base);
  const made = await api.create('Hanna');
  assert.equal(made.status, 201, JSON.stringify(made.body));
  const { code, token } = made.body;
  const joined = await api.join(code, 'Gil');
  assert.equal(joined.status, 200, JSON.stringify(joined.body));
  const [host, guest] = [await Phone.connect(base, code, token), await Phone.connect(base, code, joined.body.token)];
  return { api, code: code as string, token: token as string, guestToken: joined.body.token as string, host, guest };
}

test('plain requests, encryption and refusals', async () => {
  assert.ok((await (await fetch(base + '/healthz')).text()).includes('"ok":true'));
  const plain = await fetch(base.replace('https:', 'http:') + '/healthz', { redirect: 'manual' });
  assert.equal(plain.status, 403, 'nothing works unencrypted');
  for (const path of ['/cdn-cgi/local/explorer/api', '/admin', '/api/parties', '/.env']) assert.equal((await fetch(base + path)).status, 404, path);
  const foreign = await fetch(base + '/api/parties', { method: 'POST', headers: { origin: 'https://example.com' }, body: '{}' });
  assert.equal(foreign.status, 403);
  assert.equal((await fetch(base + '/invite/ZZZZZZ')).status, 404);
  assert.equal((await new Api(base).join('ZZZZZZ', 'x')).body.error, 'no_such_party');
});

test('a party online: in step, private, awake again after sleep, limited, and gone afterwards', async (t) => {
  const { api, code, token, guestToken, host, guest } = await pair();

  // How fast a button reaches the other one, both on this PC, through Cloudflare.
  const times: number[] = [];
  for (let i = 0; i < 12; i++) {
    const [since, start] = [guest.frames.length, performance.now()];
    host.control(i % 2 ? 'pause' : 'play', { positionMs: 1000 * i });
    await guest.next('state', since, (f) => f.playback.positionMs === 1000 * i);
    times.push(performance.now() - start);
    await wait(400);
  }
  t.diagnostic(`a button reaches the other app in ${middle(times).toFixed(0)} ms (middle), ${times.at(-1)!.toFixed(0)} ms at worst`);

  // Clock.
  const trips: number[] = [];
  for (let i = 0; i < 8; i++) {
    const [since, sent] = [guest.frames.length, Date.now()];
    guest.send({ type: 'ping', clientMs: sent });
    const pong = await guest.next('pong', since);
    trips.push(Date.now() - pong.clientMs);
    await wait(250);
  }
  t.diagnostic(`round trip ${middle(trips)} ms (middle)`);

  // Privacy.
  host.control('setTrack', { track: { videoId: 'https://me:hunter2@nas.home/a.flac', title: 'x' } });
  assert.equal((await host.next('error')).error, 'invalid_track');
  host.control('setTrack', { track: { ...tracks('ok')[0], thumbnailUrl: 'https://nas.home/c?api_key=sk-secret', token: 'sk-secret' }, positionMs: 5000 });
  host.control('setQueue', { queue: [{ videoId: 'C:\\Music\\a.flac' }, ...tracks('ok', 'b')], queueIndex: 1 });
  await guest.next('activity', 0, (f) => f.action === 'setQueue');
  const everything = [...host.raw, ...guest.raw].join('\n');
  for (const secret of ['nas.home', 'hunter2', 'sk-secret', 'C:\\\\Music', token, guestToken, 'd-Gil', 'u-Gil']) assert.ok(!everything.includes(secret), secret);
  const page = await (await fetch(`${base}/invite/${code}`)).text();
  assert.ok(page.includes(`bitchord://party/${code}?server=${encodeURIComponent(base)}`) && !page.includes('Hanna'));

  // Nobody says anything for 40 s: the room is put to sleep after about 10. Then it has to know everything.
  const before = guest.frames.findLast((f) => f.type === 'state')!.playback;
  await wait(40_000);
  assert.ok(!host.closed && !guest.closed, 'the connections stay open while the room sleeps');
  let [since, start] = [guest.frames.length, performance.now()];
  host.control('pause', { positionMs: 45_000 });
  const woken = (await guest.next('state', since)).playback;
  t.diagnostic(`first button after sleep: ${(performance.now() - start).toFixed(0)} ms`);
  assert.deepEqual([woken.track.videoId, woken.positionMs, woken.seq], ['ok', 45_000, before.seq + 1]);

  // Lost and back.
  guest.close();
  await host.next('members', host.frames.length, (f) => f.members.some((m: any) => !m.connected));
  const back = await Phone.connect(base, code, guestToken);
  const { party } = await back.next('welcome');
  assert.deepEqual([party.playback.positionMs, party.queue.items.length], [45_000, 2]);

  // A flood ends that connection and nobody else's.
  const flood = setInterval(() => { for (let i = 0; i < 10; i++) if (!back.closed) back.send({ type: 'sync' }); }, 50);
  try { await back.until('close', () => back.closed, 15_000); } finally { clearInterval(flood); }
  assert.ok(!host.closed);

  // Removed for good.
  const again = await Phone.connect(base, code, guestToken);
  const { you } = await again.next('welcome');
  host.control('kick', { memberId: you.memberId });
  assert.equal((await again.next('bye')).reason, 'kicked');
  assert.equal((await api.join(code, 'Gil')).body.error, 'kicked');

  // Everybody gone: two minutes later so is the room. Then the connection itself says so, and the apps leave.
  assert.equal((await api.call('POST', `/api/parties/${code}/leave`, undefined, token)).status, 200);
  assert.equal((await api.call('GET', `/api/parties/${code}`, undefined, token)).status, 401, 'the token is worth nothing now');
  for (let i = 0; i < 16 && (await api.call('GET', `/api/parties/${code}/preview`)).status !== 404; i++) await wait(10_000);
  assert.equal((await api.call('GET', `/api/parties/${code}/preview`)).status, 404, 'the room is deleted');
  const late = await Phone.connect(base, code, token);
  assert.equal((await late.next('error')).error, 'no_such_party');
});

test('the limits per minute work online, and one network cannot take all the rooms', async (t) => {
  await wait(61_000); // the tests above used some of this minute
  const api = new Api(base);
  const made = [];
  for (let i = 0; i < 8; i++) made.push(await api.create('Hanna'));
  const rooms = made.filter((r) => r.status === 201);
  try {
    assert.ok(rooms.length <= 5, `${rooms.length} rooms from one network`);
    assert.ok(made.every((r) => r.status === 201 || (r.status === 429 && r.body.error === 'create_rate_limited')));
    t.diagnostic(`parties: ${made.map((r) => (r.status === 201 ? 'yes' : r.body.message.includes('open on this network') ? 'too many open' : 'too fast')).join(', ')}`);
    // Guessing codes. The count is Cloudflare's own and lags a little, so not exactly 30.
    const guesses = [];
    for (let i = 0; i < 60; i++) guesses.push((await api.call('GET', '/api/parties/ZZZZZZ/preview')).status);
    t.diagnostic(`guesses let through before the first refusal: ${guesses.indexOf(429)} of ${guesses.length}`);
    assert.ok(guesses.includes(429), 'guessing codes is slowed down');
  } finally {
    for (const { body } of rooms) await api.call('POST', `/api/parties/${body.code}/leave`, undefined, body.token);
  }
});

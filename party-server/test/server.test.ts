// The whole server with real connections, ported from backend/main_test.go, plus sleep, restart, limits and clean-up.
import assert from 'node:assert/strict';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { setTimeout as wait } from 'node:timers/promises';
import { Api, Phone, newAddress, start } from './local.ts';

let server: Awaited<ReturnType<typeof start>>;
before(async () => void (server = await start({ MAX_ROOMS: '500' })));
after(() => server.stop());

async function room(...names: string[]) {
  const api = new Api(server.base);
  const made = await api.create();
  assert.equal(made.status, 201);
  const { code, token } = made.body;
  const host = await Phone.connect(server.base, code, token);
  const guests = [];
  for (const name of names) {
    const joined = await new Api(server.base).join(code, name);
    assert.equal(joined.status, 200);
    guests.push({ phone: await Phone.connect(server.base, code, joined.body.token), token: joined.body.token as string, id: joined.body.you.memberId as string });
  }
  return { api, code: code as string, token: token as string, host, guests };
}
const tracks = (...ids: string[]) => ids.map((videoId) => ({ videoId, title: `Song ${videoId}`, artist: 'Someone' }));

test('plain requests answer the way the apps read them', async () => {
  const api = new Api(server.base);
  const health = await (await fetch(server.base + '/healthz')).text();
  assert.ok(health.includes('"ok":true'), 'the apps look for exactly this text');
  assert.equal((await api.call('GET', '/1324/healthz')).status, 404);
  assert.equal((await api.call('GET', '/1324')).status, 404);
  assert.equal(typeof (await api.call('GET', '/api/time')).body.serverMs, 'number');

  const made = await api.create('Host', { maxMembers: 2, autoplayEnabled: true });
  assert.equal(made.status, 201);
  const { code, token, you, party } = made.body;
  assert.match(code, /^[0-9A-HJKMNP-Z]{6}$/);
  assert.deepEqual([token.length, you.isHost, party.maxMembers, party.playback.autoplayEnabled, party.queue.items.length], [48, true, 2, true, 0]);

  const typed = `${code.slice(0, 3)}-${code.slice(3)}`.toLowerCase();
  const joined = await api.join(typed, 'Guest');
  assert.deepEqual([joined.status, joined.body.code, joined.body.party.members.length], [200, code, 2]);
  assert.deepEqual([(await api.join(code, 'Third')).status, (await api.join(code, 'Third')).body.error], [409, 'party_full']);
  assert.deepEqual([(await api.join(code, 'Host')).status, (await api.join(code, 'Host')).body.error], [401, 'rejoin_denied']);
  assert.equal((await api.join(code, 'Host', token)).body.token, token);

  assert.equal((await api.call('GET', `/api/parties/${code}`, undefined, token)).body.code, code);
  assert.equal((await api.call('GET', `/api/parties/${code}`)).status, 401);
  assert.equal((await api.call('GET', `/api/parties/${code}`, undefined, 'wrong')).body.error, 'bad_token');
  const preview = (await api.call('GET', `/api/parties/${code}/preview`)).body;
  assert.deepEqual([preview.hostName, preview.memberCount, preview.isFull, preview.playback], ['Host', 2, true, undefined]);

  assert.deepEqual((await api.call('POST', `/api/parties/${code}/leave`, undefined, joined.body.token)).body, { ok: true });
  assert.equal((await api.call('POST', `/api/parties/${code}/leave`, undefined, joined.body.token)).status, 401);
  assert.deepEqual([(await api.join('ZZZZZZ', 'x')).status, (await api.join('ZZZZZZ', 'x')).body.error], [404, 'no_such_party']);
});

test('bad requests are refused in words', async () => {
  const api = new Api(server.base);
  const { code } = (await api.create()).body;
  const path = `/api/parties/${code}/join`;
  assert.deepEqual([(await api.call('POST', path, '{')).status, (await api.call('POST', path, '{')).body.error], [422, 'invalid_json']);
  assert.equal((await api.call('POST', path, {})).body.error, 'validation_error');
  assert.equal((await api.call('POST', path, `{"x":"${'y'.repeat(17_000)}"}`)).status, 413);
  assert.equal((await api.call('POST', path, {}, undefined, { origin: 'https://evil.example' })).status, 403);
  for (const odd of ['/api/parties/%E0%A4%A', '/api/parties/..%2f..', '/invite/', '/api/parties/ABC123/other', '/ws/parties/ABC123/x']) {
    assert.ok([404, 401].includes((await api.call('GET', odd)).status), odd);
  }
  assert.equal((await api.call('GET', `/ws/parties/${code}`)).status, 426);
});

test('a connection: welcome first, then the queue before the state, for everybody', async () => {
  const { host, guests: [guest], code } = await room('Guest');
  assert.equal(host.frames[0].type, 'welcome');
  assert.deepEqual([guest.phone.frames[0].party.code, guest.phone.frames[0].you.displayName], [code, 'Guest']);
  await host.next('members', 0, (f) => f.members.length === 2 && f.members.every((m: any) => m.connected));

  host.send({ type: 'ping', clientMs: 123456789 });
  const pong = await host.next('pong');
  assert.equal(pong.clientMs, 123456789);
  assert.ok(Math.abs(pong.serverMs - Date.now()) < 2000);

  const seen = guest.phone.frames.length;
  host.control('setTrack', { track: { ...tracks('a')[0], thumbnailUrl: 'https://i.ytimg.com/vi/a/hq.jpg' }, positionMs: 1000, isPlaying: true });
  const state = await guest.phone.next('state', seen);
  assert.deepEqual([state.playback.track.videoId, state.playback.isPlaying, state.playback.startedByName, state.playback.seq], ['a', true, 'Host', 1]);
  assert.equal(state.playback.anchorMs - state.playback.updatedAtMs, 350);
  assert.equal((await guest.phone.next('activity', seen)).detail, 'Changed the song to "Song a"');

  const from = guest.phone.frames.length;
  guest.phone.control('queueAdd', { track: tracks('b')[0] });
  await guest.phone.next('activity', from);
  assert.deepEqual(guest.phone.frames.slice(from).map((f) => f.type), ['queue', 'state', 'activity']);
  host.send({ type: 'syncQueue' });
  assert.equal((await host.next('queue', 0, (f) => f.queue.items.length === 1)).queue.items[0].videoId, 'b');
  host.close();
  guest.phone.close();
});

test('the state is repeated with answers, but not with every one', async () => {
  const { host } = await room();
  for (let i = 0; i < 4; i++) host.send({ type: 'ping', clientMs: i });
  await host.until('four answers', () => host.frames.filter((f) => f.type === 'pong').length === 4);
  assert.equal(host.frames.filter((f) => f.type === 'state').length, 0);
  await wait(4100);
  host.send({ type: 'report', positionMs: 5 });
  await host.next('state');
  host.close();
});

test('browser style sign-in works and the token is not repeated', async () => {
  const { code, token } = (await new Api(server.base).create()).body;
  const phone = await Phone.connect(server.base, code, token, newAddress(), ['bitchord.v1', `bitchord.token.${token}`]);
  assert.equal(phone.protocol, 'bitchord.v1');
  await phone.next('welcome');
  phone.close();
});

test('a room that is gone says so over the connection, so the apps stop trying', async () => {
  const { code } = (await new Api(server.base).create()).body;
  for (const [where, token, error] of [['ZZZZZZ', 'x', 'no_such_party'], ['nonsense!', 'x', 'no_such_party'], [code, 'wrong', 'bad_token']]) {
    const phone = await Phone.connect(server.base, where, token);
    assert.equal((await phone.next('error')).error, error);
    await phone.until('close', () => phone.closed);
  }
});

test('the host removes somebody: told, disconnected, and kept out', async () => {
  const { host, guests: [guest], code } = await room('Guest');
  guest.phone.control('kick', { memberId: 'x' });
  assert.equal((await guest.phone.next('error')).error, 'host_only');
  host.control('kick', { memberId: guest.id });
  assert.equal((await guest.phone.next('bye')).reason, 'kicked');
  await guest.phone.until('close', () => guest.phone.closed);
  await host.next('members', 0, (f) => f.members.length === 1);
  assert.equal((await new Api(server.base).join(code, 'Guest')).body.error, 'kicked');
  host.close();
});

test('leaving passes the host role on', async () => {
  const { api, host, token, guests: [guest], code } = await room('Guest');
  await api.call('POST', `/api/parties/${code}/leave`, undefined, token);
  assert.equal((await host.next('bye')).reason, 'left');
  const members = await guest.phone.next('members', 0, (f) => f.members.length === 1);
  assert.ok(members.members[0].isHost && members.members[0].memberId === guest.id);
  guest.phone.close();
});

test('a second connection of one device replaces the first without a gap', async () => {
  const { host, guests: [guest], code } = await room('Guest');
  const again = await Phone.connect(server.base, code, guest.token);
  await guest.phone.until('close', () => guest.phone.closed);
  await again.next('welcome');
  await wait(200);
  host.send({ type: 'sync' });
  await host.next('state');
  const last = host.frames.filter((f) => f.type === 'members').at(-1)!;
  assert.ok(last.members.length === 2 && last.members.every((m: any) => m.connected));
  host.close();
  again.close();
});

test('no private address, sign-in or token reaches anybody', async () => {
  const { host, token, guests: [guest] } = await room('Guest');
  const secrets = ['nas.home', 'hunter2', 'sk-secret', 'C:\\\\Music'];
  host.control('setTrack', { track: { videoId: 'https://me:hunter2@nas.home/a.flac', title: 'x' } });
  assert.equal((await host.next('error')).error, 'invalid_track');
  host.control('setTrack', { track: { videoId: 'ok', title: 'x', thumbnailUrl: 'https://nas.home/c?api_key=sk-secret', url: 'https://nas.home/s', token: 'sk-secret' } });
  host.control('setQueue', { queue: [{ videoId: 'C:\\Music\\a.flac' }, { videoId: 'smb:nas.home/b' }, ...tracks('ok')], queueIndex: 2, secret: 'sk-secret' });
  const { queue } = await guest.phone.next('queue');
  assert.deepEqual([queue.items.map((t: any) => t.videoId), queue.index], [['ok'], 0]);
  await guest.phone.next('activity', 0, (f) => f.action === 'setQueue');
  const everything = [...host.raw, ...guest.phone.raw].join('\n');
  for (const secret of [...secrets, token, guest.token, 'd-Guest', 'u-Guest']) assert.ok(!everything.includes(secret), secret);
  host.close();
  guest.phone.close();
});

test('odd messages do no harm, and floods are stopped', async () => {
  const { host, guests: [guest] } = await room('Guest');
  for (const odd of ['', '{', 'null', '[]', '5', '{"type":5}', '{"type":"nope"}', '{"type":"control"}', '{"type":"ping","clientMs":{"a":1}}']) host.send(odd);
  assert.equal((await host.next('pong')).clientMs, null);
  host.send({ type: 'sync', filler: 'x'.repeat(300_000) });
  assert.equal((await host.next('error', 0, (f) => f.error === 'too_large')).error, 'too_large');
  // A long played list is fine.
  host.control('setQueue', { queue: Array.from({ length: 400 }, (_, i) => ({ ...tracks(`s${i}`)[0], title: 't'.repeat(200) })), queueIndex: 390 });
  const { queue } = await guest.phone.next('queue');
  assert.deepEqual([queue.items.length, queue.index, queue.items[50].videoId], [60, 50, 's390']);

  for (let i = 0; i < 200; i++) guest.phone.send({ type: 'sync' });
  await guest.phone.next('error', 0, (f) => f.error === 'rate_limited');
  await guest.phone.until('close', () => guest.phone.closed);
  assert.ok(!host.closed, 'the others stay');
  host.close();

  // Slower, so that some messages get through in between: that must not save it.
  const { host: other, guests: [slow] } = await room('Slow');
  const flood = setInterval(() => { for (let i = 0; i < 10; i++) slow.phone.send({ type: 'sync' }); }, 50);
  try { await slow.phone.until('close', () => slow.phone.closed, 8000); } finally { clearInterval(flood); }
  other.close();
});

test('too many tries from one address have to wait', async () => {
  const api = new Api(server.base);
  const made = [];
  for (let i = 0; i < 7; i++) made.push((await api.create(`H${i}`)).status);
  assert.deepEqual(made, [201, 201, 201, 201, 201, 429, 429]);
  const guess = new Api(server.base);
  const tries = await Promise.all(Array.from({ length: 40 }, () => guess.call('GET', '/api/parties/AAAAAA/preview')));
  assert.equal(tries.filter((t) => t.status === 429).length, 10);
  assert.equal((await new Api(server.base).create()).status, 201, 'others are not affected');
});

test('the invite page opens the app on this server and tells nothing else', async () => {
  const { code } = (await new Api(server.base).create('Private Name')).body;
  const get = (c: string) => fetch(`${server.base}/invite/${c}`, { headers: { 'cf-connecting-ip': newAddress() } });
  const page = await get(code);
  const html = await page.text();
  assert.equal(page.status, 200);
  assert.ok(html.includes(`href="bitchord://party/${code}?server=${encodeURIComponent(server.base)}"`));
  assert.ok(!html.includes('Private Name') && !html.includes('<script'));
  assert.match(page.headers.get('content-security-policy')!, /default-src 'none'/);
  for (const bad of ['ZZZZZZ', '%3Cscript%3E', 'abc']) {
    const missing = await get(bad);
    assert.equal(missing.status, 404);
    assert.ok(!(await missing.text()).includes('<script'));
  }
});

test('a full server refuses politely, a restart keeps the party, and an abandoned room is deleted', async () => {
  const folder = await mkdtemp(join(tmpdir(), 'brio-party-'));
  const vars = { MAX_ROOMS: '1', GRACE_MS: '4000' };
  let small = await start(vars, folder);
  try {
    const { code, token } = (await new Api(small.base).create()).body;
    const full = await new Api(small.base).create();
    assert.deepEqual([full.status, full.body.error], [429, 'server_full'], 'not a 5xx, which would send the apps to another server');
    assert.ok(!full.body.message.includes('network'));
    const phone = await Phone.connect(small.base, code, token);
    phone.control('setTrack', { track: tracks('a')[0], positionMs: 7000 });
    phone.control('setQueue', { queue: tracks('a', 'b'), queueIndex: 0 });
    const before = await phone.next('activity', 0, (f) => f.action === 'setQueue').then(() => phone.frames.findLast((f) => f.type === 'state')!);
    await small.stop();

    small = await start(vars, folder);
    const back = await Phone.connect(small.base, code, token);
    const { party, you } = await back.next('welcome');
    assert.deepEqual([party.playback.track.videoId, party.playback.anchorMs, party.playback.seq, party.queue.items.length, you.isHost], ['a', before.playback.anchorMs, before.playback.seq, 2, true]);
    back.control('pause');
    assert.equal((await back.next('state')).playback.seq, before.playback.seq + 1);

    back.close();
    await wait(1500);
    assert.equal((await new Api(small.base).call('GET', `/api/parties/${code}`, undefined, token)).body.members[0].connected, false);
    for (let i = 0; i < 12 && (await new Api(small.base).call('GET', `/api/parties/${code}/preview`)).status !== 404; i++) await wait(1000);
    assert.equal((await new Api(small.base).join(code, 'x')).body.error, 'no_such_party');
    assert.equal((await new Api(small.base).create()).status, 201, 'its place is free again');
  } finally {
    await small.stop();
    await rm(folder, { recursive: true, force: true, maxRetries: 5, retryDelay: 300 });
  }
});

test('one network cannot take all the rooms', async () => {
  const folder = await mkdtemp(join(tmpdir(), 'brio-party-'));
  const small = await start({ MAX_ROOMS: '9', MAX_ROOMS_EACH: '2', GRACE_MS: '2000' }, folder);
  const create = async (ip: string) => (await new Api(small.base, ip).create()).body;
  try {
    // One home with IPv6 owns the whole /64.
    for (const n of [1, 2]) assert.ok((await create(`2001:db8:1:1::${n}`)).code);
    assert.match((await create('2001:db8:1:1:9::1')).message, /open on this network/);
    assert.ok((await create('10.9.9.9')).code, 'others still get one');
    await wait(5000);
    assert.ok((await create('2001:db8:1:1::4')).code, 'and so do they, once theirs have ended');
  } finally {
    await small.stop();
    await rm(folder, { recursive: true, force: true, maxRetries: 5, retryDelay: 300 });
  }
});

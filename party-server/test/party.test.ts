// The rules, ported from backend/party/*_test.go, backend/codes and backend/protocol, plus what is new here.
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Budget, IDLE_MS, MAX_AGE_MS, type Member, Party, Refusal, control, newRoom } from '../src/party.ts';
import { type Track, identity, isCode, isPrivateSong, newCode, normaliseCode, picture, track } from '../src/safe.ts';

const T0 = 1_800_000_000_000;
const GRACE = 120_000;
const who = (n: string, displayName = n) => ({ userId: `u_${n}`, deviceId: `d_${n}`, displayName });
const song = (videoId: string, fromAutoplay = false): Track => ({ videoId, title: videoId.toUpperCase(), artist: '', fromAutoplay });
const songs = (...ids: string[]) => ids.map((id) => song(id));
const ids = (p: Party) => p.queue.map((t) => t.videoId).join(' ');
const refused = (code: string, work: () => unknown) => assert.throws(work, (e) => e instanceof Refusal && e.code === code);

function party(...names: string[]) {
  const p = new Party(newRoom('TEST12', T0));
  const seats = names.map((n) => p.join(who(n), '', T0));
  return { p, seats, m: seats.map((s) => s.member) as Member[] };
}
function playing(queue: string[], at = 0) {
  const { p, m } = party('host', 'guest');
  p.setTrack(m[0], song(queue[at]), 0, true, undefined, T0);
  p.setQueue(m[0], songs(...queue), at, T0);
  return { p, by: m[0], guest: m[1] };
}

test('codes: cleaned up the way people type them', () => {
  for (const [typed, code] of [['abc123', 'ABC123'], ['abc-def', 'ABCDEF'], [' 123 456 ', '123456'], ['o 1 l i', '0111'], ['OIL', '011'], ['a/b.c', 'ABC'], ['', '']]) {
    assert.equal(normaliseCode(typed), code);
  }
  assert.ok(isCode('ABCDEF'));
  for (const bad of ['', 'ABCDE', 'ABCDEFG', 'ABCDEI', 'ABCDEL', 'ABCDEO', 'abcDEF', 'ABC EF']) assert.ok(!isCode(bad), bad);
  const many = Array.from({ length: 500 }, newCode);
  assert.ok(many.every(isCode) && new Set(many).size > 495);
});

test('who is joining: required, trimmed and limited', () => {
  const ok = { userId: ' u1 ', deviceId: 'd1', displayName: ' Ann ' };
  assert.deepEqual(identity(ok), { userId: 'u1', deviceId: 'd1', displayName: 'Ann', avatarUrl: undefined, maxMembers: undefined, autoplayEnabled: undefined });
  for (const bad of [
    { userId: ' ' }, { deviceId: '' }, { displayName: '  ' }, { userId: 'x'.repeat(129) }, { deviceId: 'x'.repeat(129) }, { displayName: 'x'.repeat(81) },
    { avatarUrl: 'javascript:alert(1)' }, { avatarUrl: 'https://a/' + 'x'.repeat(1000) }, { maxMembers: 1 }, { maxMembers: 11 }, { maxMembers: 2.5 }, { maxMembers: '5' },
  ]) assert.equal(typeof identity({ ...ok, ...bad }), 'string', JSON.stringify(bad).slice(0, 60));
  for (const notOne of [null, [], 'x', 5]) assert.equal(typeof identity(notOne), 'string');
  assert.equal((identity({ ...ok, displayName: 'A\u202Enn\u0007' }) as { displayName: string }).displayName, 'A nn');
});

test('private songs, addresses and sign-ins never get in', () => {
  for (const id of [
    'content://media/1', 'file:///C:/Music/a.flac', 'smb://nas/share/a.flac', 'smb:nas/a', 'smb_1', 'webdav:https://me:secret@cloud/a', 'jellyfin:123', 'local:5',
    'https://server/stream?token=1', 'addon:x\u001Fhttps://me:pw@server/a', 'addon:x\u001Fhttps%3A%2F%2Fserver', 'C:\\Music\\a.flac', '/home/me/a.flac', '\\\\nas\\a',
  ]) {
    assert.ok(isPrivateSong(id), id);
    assert.equal(track({ videoId: id, title: 'x' }), undefined);
  }
  for (const id of ['dQw4w9WgXcQ', '-_abcdefghi', 'qobuz_12345', 'addon:5b1f\u001F12345', 'localsong12']) assert.ok(track({ videoId: id }), id);

  assert.equal(picture('https://user:pw@i.ytimg.com/a.jpg'), undefined);
  assert.equal(picture('https://jelly.home.example/Items/1/Images?api_key=secret'), undefined);
  assert.equal(picture('https://ytimg.com.evil.example/a.jpg'), undefined);
  assert.equal(picture('https://192.168.1.5/a.jpg'), undefined);
  assert.equal(picture('data:image/png;base64,AA'), undefined);
  assert.equal(picture('http://lh3.googleusercontent.com/x=w544?token=1#y'), 'https://lh3.googleusercontent.com/x=w544');
  assert.equal(picture('https://i.ytimg.com/vi/a/hq720.jpg?sqp=1&rs=2'), 'https://i.ytimg.com/vi/a/hq720.jpg?sqp=1&rs=2');

  const sent = track({ videoId: 'a', title: 'T'.repeat(999), url: 'https://secret', streamUrl: 'x', token: 'y', durationMs: 1e99, thumbnailUrl: 'https://nas/x' });
  assert.deepEqual(Object.keys(JSON.parse(JSON.stringify(sent))).sort(), ['artist', 'durationMs', 'fromAutoplay', 'title', 'videoId']);
  assert.equal(sent!.title.length, 300);
});

test('joining: the first is host, a full party refuses', () => {
  const { p, m, seats } = party('a', 'b', 'c', 'd', 'e');
  assert.deepEqual(m.map((x) => x.isHost), [true, false, false, false, false]);
  assert.equal(new Set(seats.map((s) => s.token)).size, 5);
  refused('party_full', () => p.join(who('f'), '', T0));
});

test('coming back needs the same token, and gives the same place', () => {
  const { p, m, seats } = party('host', 'guest');
  const before = JSON.stringify(p.room);
  for (const wrong of ['', 'deadbeef', seats[0].token + '0', seats[0].token.slice(1), seats[1].token]) {
    refused('rejoin_denied', () => p.join({ ...who('host'), displayName: 'Attacker' }, wrong, T0 + 5));
  }
  assert.equal(JSON.stringify(p.room), before, 'a refused try changes nothing');
  const again = p.join(who('host', 'Renamed'), seats[0].token, T0 + 5);
  assert.equal(again.member, m[0]);
  assert.equal(again.token, seats[0].token);
  assert.equal(p.room.members.length, 2);
  assert.ok(again.member.isHost && again.member.displayName === 'Renamed');
});

test('leaving ends the token; the next one who joined becomes host, connected ones first', () => {
  const { p, m, seats } = party('host', 'away', 'here');
  m[2].connected = true;
  p.remove(m[0].memberId, T0);
  assert.ok(m[2].isHost && !m[1].isHost);
  refused('bad_token', () => p.authenticate(seats[0].token));
  const back = p.join(who('host'), seats[0].token, T0);
  assert.ok(!back.member.isHost && back.token !== seats[0].token && back.member.memberId !== m[0].memberId);
});

test('nothing secret is kept or shown', () => {
  const { p, seats } = party('host', 'guest');
  const kept = JSON.stringify(p.room);
  const shown = JSON.stringify([p.partyWire(T0), p.welcomeFrame(p.room.members[0], T0), p.membersFrame(T0), p.previewWire()]);
  for (const secret of [...seats.map((s) => s.token), 'd_host', 'd_guest', 'u_host', 'u_guest']) assert.ok(!kept.includes(secret) && !shown.includes(secret), secret);
  for (const secret of [p.room.salt, p.room.members[0].tokenHash, p.room.members[0].device]) assert.ok(!shown.includes(secret));
  assert.notEqual(party('host').p.room.members[0].userId, p.room.members[0].userId, 'nobody can be followed from room to room');
  assert.deepEqual(Object.keys(p.previewWire().members[0]), ['displayName', 'avatarUrl', 'isHost']);
});

test('time: a planned start, and a position that everybody can work out', () => {
  const { p, m } = party('host');
  p.setTrack(m[0], { ...song('a'), durationMs: 10_000 }, 2000, true, undefined, T0);
  assert.equal(p.room.anchorMs, T0 + 350);
  assert.equal(p.positionAt(T0), 2000, 'not before the start');
  assert.equal(p.positionAt(T0 + 1350), 3000);
  assert.equal(p.positionAt(T0 + 60_000), 10_000, 'never past the end');
  p.pause(m[0], undefined, T0 + 1350);
  assert.equal(p.positionAt(T0 + 99_000), 3000);
  p.seek(m[0], 500, T0 + 2000);
  assert.deepEqual([p.room.anchorMs, p.positionAt(T0 + 9000), p.room.seq], [T0 + 2000, 500, 3]);
});

test('queue: at most 25 to come, and 50 played ones kept', () => {
  const { p, by } = playing(['now']);
  const batch = (n: number, from = 0) => Array.from({ length: n }, (_, i) => song(`t${from + i}`));
  assert.equal(p.add(by, batch(20), false, T0), undefined);
  assert.equal(p.add(by, batch(10, 20), false, T0), undefined);
  assert.equal(p.queue.length, 26);
  assert.equal(p.add(by, batch(1, 99), false, T0), 'queue_full');
  p.setQueue(by, [...batch(300), song('now'), ...batch(40, 500)], 300, T0);
  assert.deepEqual([p.queue.length, p.room.queueIndex, p.queue[50].videoId], [76, 50, 'now']);
});

test('queue: remove, clear and step', () => {
  const { p, by } = playing(['curr', 't1', 't2']);
  assert.ok(p.take(by, 't1', undefined, T0));
  assert.ok(!p.take(by, 'curr', undefined, T0), 'not the song that is playing');
  assert.ok(p.clear(by, T0) && !p.clear(by, T0));
  assert.equal(ids(p), 'curr');
  const two = playing(['t1', 't2']);
  assert.ok(two.p.step(two.by, 1, T0) && !two.p.step(two.by, 1, T0));
  assert.deepEqual([two.p.room.queueIndex, two.p.room.track?.videoId], [1, 't2']);
});

test('queue: move', () => {
  const { p, by } = playing(['t0', 't1', 't2', 't3']);
  assert.ok(!p.move(by, 0, 2, '', T0) && !p.move(by, 2, 0, '', T0) && !p.move(by, 1, 10, '', T0) && !p.move(by, 1, 2, 'unknown', T0));
  assert.ok(p.move(by, 1, 3, '', T0));
  assert.equal(ids(p), 't0 t2 t3 t1');
  assert.ok(p.move(by, 3, 1, '', T0));
  assert.equal(ids(p), 't0 t1 t2 t3');
  assert.ok(p.move(by, 0, 3, 't2', T0), 'the ID wins over a stale index');
  assert.equal(ids(p), 't0 t1 t3 t2');
  assert.ok(p.move(by, 2, 2, '', T0));
});

test('queue: a song that was also played before can still be moved and removed', () => {
  const { p, by } = playing(['x', 'a', 'b', 'x', 'c'], 2);
  assert.ok(p.move(by, 9, 4, 'x', T0));
  assert.equal(ids(p), 'x a b c x');
  assert.ok(p.take(by, 'x', undefined, T0));
  assert.equal(ids(p), 'x a b c');
  assert.equal(p.room.queueIndex, 2);
});

test('queue changes never touch the playback number', () => {
  const { p, by } = playing(['t0', 't1', 't2', 't3']);
  const seq = p.room.seq;
  let queueSeq = p.room.queueSeq;
  for (const change of [
    () => p.move(by, 1, 2, '', T0), () => p.add(by, songs('t4'), false, T0), () => p.take(by, 't4', undefined, T0), () => p.clear(by, T0),
  ]) {
    change();
    assert.deepEqual([p.room.seq, p.room.queueSeq], [seq, ++queueSeq]);
  }
  control(p, by, { action: 'setAutoplay', enabled: true }, T0);
  assert.deepEqual([p.room.seq, p.room.autoplayEnabled], [seq, true]);
});

test('queue: the same AutoPlay songs twice are added once; a song added by hand always', () => {
  const { p, by } = playing(['curr']);
  const batch = Array.from({ length: 10 }, (_, i) => song(`a${i}`, true));
  p.add(by, batch, false, T0);
  const seq = p.room.queueSeq;
  assert.equal(p.add(by, batch, false, T0), undefined);
  assert.deepEqual([p.queue.length, p.room.queueSeq], [11, seq]);
  p.add(by, songs('a0'), true, T0);
  assert.equal(ids(p).slice(0, 10), 'curr a0 a0');
});

test('queue: the copy next to the playing one is meant', () => {
  const { p, m } = party('host');
  p.setTrack(m[0], song('x'), 0, true, undefined, T0);
  p.setQueue(m[0], songs('x', 'a', 'x', 'b'), 2, T0);
  assert.equal(p.room.queueIndex, 2);
  p.setTrack(m[0], song('b'), 0, true, undefined, T0);
  assert.equal(p.room.queueIndex, 3);
  p.setTrack(m[0], song('x'), 0, true, undefined, T0);
  assert.equal(p.room.queueIndex, 2);
  p.setTrack(m[0], song('b'), 0, true, 0, T0);
  assert.equal(p.room.queueIndex, 3, 'an index that names another song is not trusted');
});

test('queue: private songs are left out and the index still names the playing one', () => {
  const { p, m } = party('host');
  const raw = ['smb:nas/a', 'one', 'file:///b', 'two', 'three'].map((videoId) => ({ videoId }));
  control(p, m[0], { action: 'setTrack', track: { videoId: 'two' } }, T0);
  control(p, m[0], { action: 'setQueue', queue: raw, queueIndex: 3 }, T0);
  assert.deepEqual([ids(p), p.room.queueIndex], ['one two three', 1]);
  refused('invalid_track', () => control(p, m[0], { action: 'setTrack', track: { videoId: 'smb:nas/a' } }, T0));
  refused('no_tracks', () => control(p, m[0], { action: 'queueAdd', track: { videoId: 'file:///b' } }, T0));
  assert.equal(p.room.track?.videoId, 'two');
});

test('the host decides who controls, how many join and who leaves', () => {
  const { p, by, guest } = playing(['a', 'b']);
  for (const frame of [{ action: 'setHostOnlyControl', enabled: true }, { action: 'setMaxMembers', maxMembers: 3 }, { action: 'kick', memberId: by.memberId }]) {
    refused('host_only', () => control(p, guest, frame, T0));
  }
  control(p, by, { action: 'setHostOnlyControl', enabled: true }, T0);
  assert.ok(p.partyWire(T0).hostOnlyControl);
  for (const action of ['play', 'pause', 'seek', 'setTrack', 'setQueue', 'queueAdd', 'queueRemove', 'queueClear', 'queueMove', 'next', 'previous', 'setAutoplay']) {
    refused('host_only', () => control(p, guest, { action }, T0));
  }
  control(p, by, { action: 'next' }, T0);
  refused('party_too_small', () => (p.join(who('third'), '', T0), control(p, by, { action: 'setMaxMembers', maxMembers: 2 }, T0)));
  refused('invalid_capacity', () => control(p, by, { action: 'setMaxMembers', maxMembers: 11 }, T0));
  refused('invalid_member', () => control(p, by, { action: 'kick', memberId: by.memberId }, T0));
  assert.equal(control(p, by, { action: 'kick', memberId: guest.memberId }, T0).kicked, guest.memberId);
  refused('kicked', () => p.join(who('guest', 'Other name'), '', T0));
  p.remove(by.memberId, T0);
  assert.ok(p.room.members[0].isHost && p.room.hostOnlyControl && p.mayControl(p.room.members[0]), 'the new host inherits the setting');
});

test('nonsense is refused in words and changes nothing', () => {
  const { p, by } = playing(['a']);
  const before = JSON.stringify([p.room, p.queue]);
  for (const [frame, code] of [
    [{}, 'unknown_action'], [{ action: 'constructor' }, 'unknown_action'], [{ action: 'seek' }, 'missing_position'], [{ action: 'seek', positionMs: 'NaN' }, 'missing_position'],
    [{ action: 'setTrack' }, 'invalid_track'], [{ action: 'setTrack', track: [] }, 'invalid_track'], [{ action: 'queueAdd', tracks: 'x' }, 'no_tracks'],
    [{ action: 'queueRemove' }, 'missing_track'], [{ action: 'queueRemove', index: 1e9 }, 'missing_track'], [{ action: 'queueRemove', videoId: 'z' }, 'not_found'],
    [{ action: 'queueMove' }, 'missing_indices'], [{ action: 'queueMove', fromIndex: -1, toIndex: 5 }, 'invalid_move'], [{ action: 'queueClear' }, 'no_upcoming'],
    [{ action: 'next' }, 'end_of_queue'], [{ action: 'previous' }, 'start_of_queue'], [{ action: 'setAutoplay' }, 'invalid_autoplay'],
    [{ action: 'setHostOnlyControl', enabled: 'yes' }, 'invalid_control_policy'], [{ action: 'kick' }, 'invalid_member'], [{ action: 'kick', memberId: 'z' }, 'not_found'],
  ] as const) refused(code, () => control(p, by, frame, T0));
  assert.equal(JSON.stringify([p.room, p.queue]), before);
  control(p, by, { action: 'seek', positionMs: -5 }, T0);
  assert.equal(p.room.positionMs, 0);
});

test('a room lets go of people who stay away, and ends', () => {
  const { p, m } = party('host', 'guest');
  m[0].connected = true;
  assert.equal(p.nextCheck(T0, GRACE), T0 + GRACE);
  assert.deepEqual(p.sweep(T0 + GRACE - 1, GRACE), { left: false, over: false });
  assert.deepEqual(p.sweep(T0 + GRACE, GRACE), { left: true, over: false });
  assert.equal(p.nextCheck(T0 + GRACE, GRACE), T0 + GRACE + IDLE_MS);
  assert.ok(p.sweep(T0 + MAX_AGE_MS, GRACE).over, '12 hours at most');

  const alone = party('host');
  assert.ok(alone.p.sweep(T0 + GRACE, GRACE).over, 'the last one stayed away');

  const left = party('host');
  left.p.remove(left.m[0].memberId, T0 + 10);
  assert.ok(!left.p.sweep(T0 + 20, GRACE).over, 'it waits a moment for somebody to come back');
  assert.equal(left.p.nextCheck(T0 + 20, GRACE), T0 + 10 + GRACE);
  assert.ok(left.p.join(who('host'), '', T0 + 30).member.isHost);
  left.p.remove(left.p.room.members[0].memberId, T0 + 40);
  assert.ok(left.p.sweep(T0 + 40 + GRACE, GRACE).over);
});

test('budgets: a burst, then a steady trickle', () => {
  const b = new Budget(3, 1, T0);
  assert.deepEqual([1, 2, 3, 4].map(() => b.spend(T0)), [true, true, true, false]);
  assert.ok(b.spend(T0 + 1000) && !b.spend(T0 + 1000));
});

test('the rules leave the queue in one piece whatever is thrown at them', () => {
  const { p, m } = party('host', 'guest');
  let seed = 7;
  const dice = (n: number) => (seed = (seed * 1103515245 + 12345) % 2147483648) % n;
  const actions = ['play', 'pause', 'seek', 'setTrack', 'setQueue', 'queueAdd', 'queueRemove', 'queueClear', 'queueMove', 'next', 'previous'];
  let [seq, queueSeq, done] = [0, 0, 0];
  for (let i = 0; i < 20_000; i++) {
    const list = () => Array.from({ length: dice(12) }, () => ({ videoId: `s${dice(9)}`, fromAutoplay: dice(2) === 0 }));
    const frame = {
      action: actions[dice(actions.length)], positionMs: dice(400_000), track: { videoId: `s${dice(9)}` }, queue: list(), queueIndex: dice(14) - 2,
      ...(dice(2) ? { tracks: list(), track: undefined } : {}), playNext: dice(2) === 0, index: dice(14) - 1, fromIndex: dice(14) - 1, toIndex: dice(14) - 1, ...(dice(2) ? { videoId: `s${dice(9)}` } : {}),
    };
    try {
      control(p, m[dice(2)], frame, T0 + i);
      done++;
    } catch (e) {
      assert.ok(e instanceof Refusal);
    }
    const r = p.room;
    assert.ok(r.queueIndex >= -1 && r.queueIndex < Math.max(p.queue.length, 1) && r.queueIndex <= 50, `index ${r.queueIndex} of ${p.queue.length}`);
    assert.ok(p.queue.length - 1 - r.queueIndex <= 26 && p.queue.every(Boolean));
    if (r.queueIndex >= 0) assert.equal(p.queue[r.queueIndex].videoId, r.track?.videoId);
    assert.ok(r.seq >= seq && r.queueSeq >= queueSeq);
    [seq, queueSeq] = [r.seq, r.queueSeq];
  }
  assert.ok(done > 5000);
});

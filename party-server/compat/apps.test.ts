// The apps' own party code against this server: ReChord for Android exactly as released, Brio for Windows and the iPhone as in this checkout.
import assert from 'node:assert/strict';
import { type ChildProcessWithoutNullStreams, spawn } from 'node:child_process';
import { readFileSync } from 'node:fs';
import { mkdtemp, rm } from 'node:fs/promises';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { createInterface } from 'node:readline';
import { after, before, describe, test } from 'node:test';
import { setTimeout as wait } from 'node:timers/promises';
import { type Frame, start } from '../test/local.ts';

type Kind = 'phone' | 'brio' | 'iphone';
const classpath = readFileSync(join(import.meta.dirname, 'build/classpath.txt'), 'utf8');

class App {
  private readonly run: ChildProcessWithoutNullStreams;
  private readonly answers: ((line: string) => void)[] = [];
  readonly log: string[] = [];
  constructor(kind: Kind, name: string) {
    this.run = spawn('java', ['-Xmx256m', `-Dwho=${name}`, '-cp', classpath, 'com.music.bitchord.desktop.MainKt', kind]);
    createInterface(this.run.stdout).on('line', (line) => line.startsWith('{') && this.answers.shift()?.(line));
    createInterface(this.run.stderr).on('line', (line) => this.log.push(line));
  }
  async do(command: string): Promise<Frame> {
    const answer = new Promise<string>((ok) => this.answers.push(ok));
    this.run.stdin.write(command + '\n');
    const seen = JSON.parse(await answer) as Frame;
    assert.equal(seen.failure, null, `${command}: ${seen.failure}`);
    return seen;
  }
  /** Asks until the app itself reports it. */
  async sees(what: string, fits: (s: Frame) => unknown, ms = 8000): Promise<Frame> {
    for (const end = Date.now() + ms; ; await wait(60)) {
      const seen = await this.do('state');
      if (fits(seen)) return seen;
      if (Date.now() > end) throw new Error(`the app never saw: ${what}\n${JSON.stringify(seen).slice(0, 1200)}\n${this.log.slice(-6).join('\n')}`);
    }
  }
  async fails(command: string): Promise<string> {
    const answer = new Promise<string>((ok) => this.answers.push(ok));
    this.run.stdin.write(command + '\n');
    return JSON.parse(await answer).failure;
  }
  stop = () => this.run.stdin.end();
}

let server: Awaited<ReturnType<typeof start>>;
let folder: string;
let kept: string;
const vars = { MAX_ROOMS: '50', GRACE_MS: '20000' };
/** PARTY_SERVER=https://... runs the parties on the server that is online. Stopping it is only possible here: a deployment did not cut anybody off. */
const online = process.env.PARTY_SERVER;
before(async () => {
  if (online) return void (server = { base: online, port: 443, stop: async () => {} });
  folder = await mkdtemp(join(tmpdir(), 'brio-party-apps-'));
  server = await start(vars, folder);
});
after(async () => {
  await server.stop();
  if (folder) await rm(folder, { recursive: true, force: true, maxRetries: 5, retryDelay: 300 });
});

/** The server lets one address begin five parties a minute, and all apps here have the same one: a new server counts from none. */
async function countFromNone() {
  if (online) return;
  await server.stop();
  kept = await mkdtemp(join(folder, 'next-'));
  server = await start(vars, kept);
}

const queue = (s: Frame) => s.queue.items.map((t: Frame) => t.videoId).join(' ');

async function party(hostKind: Kind, guestKind: Kind) {
  const [host, guest] = [new App(hostKind, 'Hanna'), new App(guestKind, 'Gil')];
  const online = { phone: 'CustomOnline', brio: 'ONLINE', iphone: 'SET' };
  try {
    assert.equal((await host.do(`server ${server.base}`)).result, online[hostKind], 'the custom server box accepts the address');
    assert.equal((await guest.do(`server ${server.base}`)).result, online[guestKind]);
    const code = (await host.do('create')).result as string;
    assert.match(code, /^[0-9A-HJKMNP-Z]{6}$/);
    return { host, guest, code };
  } catch (e) {
    host.stop();
    guest.stop();
    throw e;
  }
}

// In two halves: together they would try more often in a minute than the server allows one address.
const pairs: [string, Kind, Kind][] = [['the PC and phones', 'phone', 'phone'], ['the PC and phones', 'phone', 'brio'], ['the PC and phones', 'brio', 'phone'], ['with an iPhone', 'phone', 'iphone'], ['with an iPhone', 'brio', 'iphone']];
for (const half of ['the PC and phones', 'with an iPhone']) describe(half, { concurrency: true }, () => {
 before(countFromNone);
 for (const [, hostKind, guestKind] of pairs.filter(([name]) => name === half)) {
  test(`${hostKind} hosts, ${guestKind} joins`, async () => {
    const { host, guest, code } = await party(hostKind, guestKind);
    try {
      // The button on the invite page.
      const page = await (await fetch(`${server.base}/invite/${code}`)).text();
      const link = /href="(bitchord:[^"]+)"/.exec(page)![1];
      assert.equal((await guest.do(`open ${link}`)).result, guestKind === 'iphone' ? code : `${code} ${server.base} Hanna 1`);

      assert.equal((await guest.do(`join ${code}`)).result, code);
      const joined = await guest.sees('a live party with a measured clock', (s) => s.connection === 'LIVE' && s.clockSynced && s.members.length === 2);
      assert.deepEqual([joined.you.displayName, joined.you.isHost], ['Gil', false]);
      await host.sees('the guest', (s) => s.clockSynced && s.members.length === 2 && s.members.every((m: Frame) => m.connected));

      await host.do('track a 60000');
      await host.do('queue a,b,c 0');
      const heard = await guest.sees('the song and the queue', (s) => s.playback.track?.videoId === 'a' && s.playback.isPlaying && queue(s) === 'a b c');
      assert.equal(heard.playback.track.thumbnailUrl, 'https://i.ytimg.com/vi/a/hq.jpg');
      await wait(900);
      const [one, two] = await Promise.all([host.do('state'), guest.do('state')]);
      const apart = Math.abs(one.positionMs - one.atMs - (two.positionMs - two.atMs));
      assert.ok(apart < 60, `both work out the same position (${apart} ms apart)`);
      assert.ok(one.positionMs > 60_300 && one.positionMs < 63_000, `the song moves on (${one.positionMs})`);

      await guest.do('pause 65000');
      await host.sees('the pause', (s) => !s.playback.isPlaying && s.playback.positionMs === 65_000);
      await guest.do('seek 90000');
      await host.sees('the jump', (s) => s.playback.positionMs === 90_000);
      await host.do('play');
      await guest.sees('playing again', (s) => s.playback.isPlaying);
      await guest.do('add d,e');
      await guest.do('add n next');
      await host.sees('added songs', (s) => queue(s) === 'a n b c d e');
      await host.do('move 5 2 e');
      await guest.do('remove c');
      await host.sees('moved and removed', (s) => queue(s) === 'a n e b d');
      await guest.do('next');
      await host.sees('the next song', (s) => s.playback.track.videoId === 'n' && s.playback.queueIndex === 1 && s.playback.startedByName === 'Gil');
      await host.do('previous');
      await guest.sees('the song before', (s) => s.playback.track.videoId === 'a');
      await host.do('clear');
      await guest.sees('a cleared queue', (s) => queue(s) === 'a');
      await host.do('autoplay false');
      await guest.sees('AutoPlay off', (s) => !s.playback.autoplayEnabled);

      await host.do('size 3');
      await host.do('hostonly true');
      await guest.sees('the lock and the size', (s) => s.hostOnlyControl && s.maxMembers === 3);
      await guest.do('pause');
      // The phone asks and is refused in words; Brio already knows and does not ask.
      if (guestKind !== 'brio') await guest.sees('a refusal in words', (s) => /Only the host/.test(s.error));
      else await wait(500);
      assert.ok((await host.do('state')).playback.isPlaying);
      if (guestKind !== 'iphone') assert.ok((await guest.do('state')).activity.length > 5);

      // The host goes; the guest inherits the party, and can control it.
      await host.do('leave');
      const promoted = await guest.sees('being host', (s) => s.members.length === 1 && s.you.isHost);
      await guest.do('pause');
      await guest.sees('own control', (s) => !s.playback.isPlaying && s.playback.seq > promoted.playback.seq);

      // Back in, then removed: the app leaves by itself and refuses to go back.
      await host.do(`join ${code}`);
      const { you } = await host.sees('the party again', (s) => s.connection === 'LIVE' && s.members.length === 2);
      await guest.do(`kick ${you.memberId}`);
      await host.sees('having left', (s) => s.code === null && s.connection === 'OFFLINE');
      assert.match(await host.fails(`join ${code}`), /recently been (kicked|removed)/);
    } finally {
      host.stop();
      guest.stop();
    }
  });
 }
});

test('an iPhone hosts, a ReChord phone and Brio for Windows join: its player follows, and a song it does not have is named', async () => {
  await countFromNone();
  const { host, guest, code } = await party('iphone', 'phone');
  const pc = new App('brio', 'Pia');
  try {
    await pc.do(`server ${server.base}`);
    await guest.do(`join ${code}`);
    await pc.do(`join ${code}`);
    await host.sees('both guests', (s) => s.clockSynced && s.you.isHost && s.members.length === 3);
    await guest.do('track a 0');
    await guest.do('queue a,x,b 0');
    await host.sees('its own copy playing', (s) => s.hears === 'a' && s.hearsPlaying && queue(s) === 'a x b');
    // Everybody begins together, a moment after the message.
    await wait(1500);
    const [one, two] = await Promise.all([host.do('state'), pc.do('state')]);
    const apart = Math.abs(one.hearsMs - one.atMs - (two.positionMs - two.atMs));
    assert.ok(apart < 120, `the iPhone's player is where Windows has the party (${apart} ms apart)`);

    await host.do('pause');
    for (const app of [guest, pc]) await app.sees('the pause', (s) => !s.playback.isPlaying);
    await pc.do('seek 90000');
    await host.sees('the new place, still paused', (s) => s.hearsMs === 90_000 && !s.hearsPlaying);
    await host.do('play');
    await guest.sees('playing again', (s) => s.playback.isPlaying);
    await guest.do('next');
    await host.sees('a song it has no copy of', (s) => s.missing === 'x' && s.hears === null && !s.hearsPlaying);
    await host.do('next');
    for (const app of [guest, pc]) await app.sees('the last song', (s) => s.playback.track.videoId === 'b');
    await host.sees('its own copy again', (s) => s.hears === 'b' && s.missing === null);

    await host.do('hostonly true');
    await pc.sees('the lock', (s) => s.hostOnlyControl);
    const { members } = await host.do('state');
    await host.do(`kick ${members.find((m: Frame) => m.displayName === 'Pia').memberId}`);
    await pc.sees('having left', (s) => s.code === null);
    await host.do('leave');
    await guest.sees('being host', (s) => s.members.length === 1 && s.you.isHost);
    assert.match(await host.fails('join ZZZZZZ'), /party|code/i);
  } finally {
    host.stop();
    guest.stop();
    pc.stop();
  }
});

test('the server restarts: all three apps come back by themselves to the same song; when the room is gone they leave', { skip: online }, async () => {
  await countFromNone();
  const { host, guest, code } = await party('phone', 'brio');
  const third = new App('iphone', 'Ina');
  try {
    await guest.do(`join ${code}`);
    await third.do(`server ${server.base}`);
    await third.do(`join ${code}`);
    await third.sees('the party', (s) => s.connection === 'LIVE');
    await host.do('track a 5000');
    const before = await guest.sees('the song', (s) => s.playback.track?.videoId === 'a' && s.clockSynced);
    const { port } = server;
    await server.stop();
    await Promise.all([host, guest, third].map((app) => app.sees('the lost connection', (s) => s.connection !== 'LIVE' && s.code === code)));
    server = await start(vars, kept, port);
    for (const app of [host, guest, third]) {
      const back = await app.sees('the party again', (s) => s.connection === 'LIVE', 15_000);
      assert.deepEqual([back.code, back.playback.track.videoId, back.playback.anchorMs], [code, 'a', before.playback.anchorMs]);
    }
    await guest.do('seek 9000');
    await host.sees('controls still work', (s) => s.playback.positionMs === 9000);

    // A server that knows nothing of the room: the old one refused, and the apps kept trying for ever.
    await server.stop();
    server = await start(vars, await mkdtemp(join(folder, 'empty-')), port);
    for (const app of [host, guest, third]) await app.sees('having left', (s) => s.code === null, 20_000);
  } finally {
    host.stop();
    guest.stop();
    third.stop();
  }
});

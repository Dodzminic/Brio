// The rules of one room, without any network or storage. Ported from backend/party and backend/main.go, GPL-3.0.
import { type Identity, type Json, type Track, isObject, millis, randomHex, sameSecret, sha256, track, whole } from './safe.ts';

export const PLAY_LEAD_MS = 350;
export const MAX_UPCOMING = 25;
/** Songs already played that are kept, so "previous" works and the list stays small. */
export const MAX_PLAYED = 50;
export const MAX_AGE_MS = 12 * 60 * 60 * 1000;
export const IDLE_MS = 15 * 60 * 1000;
const MAX_REMOVED = 50;

export class Refusal extends Error {
  status: number;
  code: string;
  constructor(status: number, code: string, message: string) {
    super(message);
    this.status = status;
    this.code = code;
  }
}

export interface Member {
  memberId: string;
  /** Made from the ID the app sent and this room's own salt: the same person looks different in every room. */
  userId: string;
  device: string;
  tokenHash: string;
  displayName: string;
  avatarUrl?: string;
  isHost: boolean;
  connected: boolean;
  joinedAtMs: number;
  lastSeenMs: number;
}

export interface RoomState {
  code: string;
  salt: string;
  createdAtMs: number;
  maxMembers: number;
  hostOnlyControl: boolean;
  /** In the order they joined. */
  members: Member[];
  /** Devices the host removed; they stay out of this room. */
  removed: string[];
  /** When the last member left; the room waits a moment for somebody to come back. */
  emptySinceMs: number;
  track?: Track;
  queueIndex: number;
  isPlaying: boolean;
  positionMs: number;
  anchorMs: number;
  seq: number;
  queueSeq: number;
  updatedBy: string | null;
  updatedAtMs: number;
  startedBy: string | null;
  startedByName: string | null;
  autoplayEnabled: boolean;
}

export const newRoom = (code: string, now: number, maxMembers = 5): RoomState => ({
  code, salt: randomHex(16), createdAtMs: now, maxMembers, hostOnlyControl: false, members: [], removed: [], emptySinceMs: now,
  queueIndex: -1, isPlaying: false, positionMs: 0, anchorMs: now, seq: 0, queueSeq: 0,
  updatedBy: null, updatedAtMs: now, startedBy: null, startedByName: null, autoplayEnabled: false,
});

/**
 * Finds a song closest to [around]: the slot after it first (moving on), then the one before (going back), then the
 * nearest copy. A song can be in the queue twice, once played and once to come.
 */
function nearest(queue: Track[], id: string, around: number): number {
  if (queue[around + 1]?.videoId === id) return around + 1;
  if (queue[around - 1]?.videoId === id) return around - 1;
  let best = -1;
  let shortest = Infinity;
  queue.forEach((item, i) => {
    const distance = i < around ? (around - i) * 2 + 1 : i - around;
    if (item.videoId === id && distance < shortest) [best, shortest] = [i, distance];
  });
  return best;
}

export class Party {
  room: RoomState;
  queue: Track[];
  constructor(room: RoomState, queue: Track[] = []) {
    this.room = room;
    this.queue = queue;
  }

  // ---- members

  /** A device ID is not a secret, so coming back to a place needs the token that was issued with it. */
  join(who: Identity, token: string, now: number): { member: Member; token: string } {
    const { room } = this;
    const device = sha256(room.salt + who.deviceId);
    if (room.removed.includes(device)) throw new Refusal(403, 'kicked', 'The host removed you from this party.');
    const userId = sha256(room.salt + who.userId).slice(0, 32);
    const known = room.members.find((m) => m.device === device);
    if (known) {
      if (!sameSecret(known.tokenHash, sha256(token))) {
        throw new Refusal(401, 'rejoin_denied', 'This device is already in that party. Rejoin from the app it was joined from.');
      }
      Object.assign(known, { displayName: who.displayName, avatarUrl: who.avatarUrl, userId, lastSeenMs: now });
      // The same token again: a new one would lock the device out if this answer got lost.
      return { member: known, token };
    }
    if (room.members.length >= room.maxMembers) throw new Refusal(409, 'party_full', `This party is full (${room.maxMembers} devices).`);
    const issued = randomHex(24);
    const member: Member = {
      memberId: randomHex(8), userId, device, tokenHash: sha256(issued), displayName: who.displayName, avatarUrl: who.avatarUrl,
      isHost: room.members.length === 0, connected: false, joinedAtMs: now, lastSeenMs: now,
    };
    room.members.push(member);
    return { member, token: issued };
  }

  authenticate(token: string): Member {
    const hash = sha256(token);
    const member = this.room.members.find((m) => sameSecret(m.tokenHash, hash));
    if (!member) throw new Refusal(401, 'bad_token', 'This device is not a member of that party.');
    return member;
  }

  member = (id: string) => this.room.members.find((m) => m.memberId === id);

  remove(id: string, now: number): Member | undefined {
    const { members } = this.room;
    const gone = this.member(id);
    if (!gone) return undefined;
    members.splice(members.indexOf(gone), 1);
    const next = members.find((m) => m.connected) ?? members[0];
    if (gone.isHost && next) next.isHost = true;
    if (!members.length) this.room.emptySinceMs = now;
    return gone;
  }

  mayControl = (member: Member) => !this.room.hostOnlyControl || member.isHost;

  // ---- time

  /** Lets go of members who stayed away; says whether anybody left and whether the room is over. */
  sweep(now: number, graceMs: number): { left: boolean; over: boolean } {
    const gone = this.room.members.filter((m) => !m.connected && now - m.lastSeenMs >= graceMs);
    gone.forEach((m) => this.remove(m.memberId, now));
    const empty = this.room.members.length === 0 && (gone.length > 0 || now - this.room.emptySinceMs >= graceMs);
    return { left: gone.length > 0, over: empty || now - this.room.createdAtMs >= MAX_AGE_MS };
  }

  /** When the room next has something to check. Connected members are looked at too, for sockets that died silently. */
  nextCheck(now: number, graceMs: number): number {
    const away = this.room.members.filter((m) => !m.connected).map((m) => m.lastSeenMs + graceMs);
    if (!this.room.members.length) away.push(this.room.emptySinceMs + graceMs);
    return Math.max(now, Math.min(this.room.createdAtMs + MAX_AGE_MS, now + IDLE_MS, ...away));
  }

  // ---- playback

  positionAt(now: number): number {
    const { room } = this;
    if (!room.isPlaying) return room.positionMs;
    return Math.min(room.positionMs + Math.max(0, now - room.anchorMs), room.track?.durationMs ?? Infinity);
  }

  private touch(by: Member, now: number) {
    this.room.seq++;
    this.room.updatedBy = by.memberId;
    this.room.updatedAtMs = now;
  }

  private touchQueue(by: Member, now: number) {
    const { room } = this;
    const old = room.queueIndex - MAX_PLAYED;
    if (old > 0) {
      this.queue = this.queue.slice(old);
      room.queueIndex -= old;
    }
    room.queueSeq++;
    room.updatedBy = by.memberId;
    room.updatedAtMs = now;
  }

  private place(by: Member, positionMs: number, isPlaying: boolean, now: number) {
    Object.assign(this.room, { positionMs, isPlaying, anchorMs: now + (isPlaying ? PLAY_LEAD_MS : 0) });
    this.touch(by, now);
  }

  play = (by: Member, at: number | undefined, now: number) => this.place(by, at ?? this.positionAt(now), true, now);
  pause = (by: Member, at: number | undefined, now: number) => this.place(by, at ?? this.positionAt(now), false, now);
  seek = (by: Member, at: number, now: number) => this.place(by, at, this.room.isPlaying, now);

  setTrack(by: Member, song: Track, at: number, isPlaying: boolean, index: number | undefined, now: number) {
    const { room } = this;
    room.track = song;
    room.queueIndex = index !== undefined && this.queue[index]?.videoId === song.videoId ? index : nearest(this.queue, song.videoId, room.queueIndex);
    room.startedBy = by.memberId;
    room.startedByName = by.displayName;
    this.place(by, at, isPlaying, now);
  }

  step(by: Member, delta: number, now: number): boolean {
    const target = this.room.queueIndex + delta;
    if (!this.queue[target]) return false;
    this.setTrack(by, this.queue[target], 0, true, target, now);
    return true;
  }

  // ---- queue

  setQueue(by: Member, songs: Track[], index: number, now: number) {
    const { room } = this;
    // The sender's index wins when it names the playing song; searching from the top would find an already played copy.
    if (room.track && songs[index]?.videoId !== room.track.videoId) index = nearest(songs, room.track.videoId, index);
    if (!songs[index]) index = -1;
    this.queue = songs.slice(0, index < 0 ? MAX_UPCOMING + 1 : index + 1 + MAX_UPCOMING);
    room.queueIndex = index;
    this.touchQueue(by, now);
  }

  /** Returns what is wrong, or undefined when it worked. */
  add(by: Member, songs: Track[], playNext: boolean, now: number): string | undefined {
    const upcoming = this.queue.slice(this.room.queueIndex + 1);
    const room = MAX_UPCOMING - upcoming.length;
    if (room <= 0) return 'queue_full';
    // Two devices can both send the same AutoPlay songs for a moment. A song queued by hand is always kept.
    const waiting = new Set(upcoming.map((t) => t.videoId));
    const fresh = songs.filter((t) => !t.fromAutoplay || (!waiting.has(t.videoId) && waiting.add(t.videoId)));
    if (!songs.length) return 'no_tracks';
    if (!fresh.length) return undefined;
    this.queue.splice(playNext && this.room.queueIndex >= 0 ? this.room.queueIndex + 1 : this.queue.length, 0, ...fresh.slice(0, room));
    this.touchQueue(by, now);
    return undefined;
  }

  /** The copy that is still to come, then one already played; never the current song. */
  private find(id: string, hint?: number): number {
    const now = this.room.queueIndex;
    if (hint !== undefined && hint !== now && this.queue[hint]?.videoId === id) return hint;
    const ahead = this.queue.findIndex((t, i) => i > now && t.videoId === id);
    return ahead >= 0 ? ahead : this.queue.findIndex((t, i) => i < now && t.videoId === id);
  }

  take(by: Member, id: string, hint: number | undefined, now: number): boolean {
    const at = this.find(id, hint);
    if (at < 0) return false;
    this.queue.splice(at, 1);
    if (at < this.room.queueIndex) this.room.queueIndex--;
    this.touchQueue(by, now);
    return true;
  }

  clear(by: Member, now: number): boolean {
    if (this.queue.length <= this.room.queueIndex + 1) return false;
    this.queue.length = this.room.queueIndex + 1;
    this.touchQueue(by, now);
    return true;
  }

  move(by: Member, from: number, to: number, id: string, now: number): boolean {
    if (id) from = this.find(id, from);
    if (from <= this.room.queueIndex || to <= this.room.queueIndex || !this.queue[from] || !this.queue[to]) return false;
    if (from === to) return true;
    this.queue.splice(to, 0, ...this.queue.splice(from, 1));
    this.touchQueue(by, now);
    return true;
  }

  // ---- what the apps read

  memberWire = (m: Member) => ({
    memberId: m.memberId, userId: m.userId, displayName: m.displayName, avatarUrl: m.avatarUrl ?? null,
    isHost: m.isHost, connected: m.connected, joinedAtMs: m.joinedAtMs, lastSeenMs: m.lastSeenMs,
  });

  playbackWire(now: number) {
    const r = this.room;
    return {
      seq: r.seq, track: r.track ?? null, queueSeq: r.queueSeq, queueIndex: r.queueIndex, queueLength: this.queue.length,
      isPlaying: r.isPlaying, positionMs: r.positionMs, anchorMs: r.anchorMs, effectivePositionMs: this.positionAt(now),
      updatedBy: r.updatedBy, startedBy: r.startedBy, startedByName: r.startedByName, autoplayEnabled: r.autoplayEnabled, updatedAtMs: r.updatedAtMs,
    };
  }

  queueWire = () => ({ seq: this.room.queueSeq, index: this.room.queueIndex, items: this.queue });

  partyWire(now: number) {
    const { code, createdAtMs, maxMembers, hostOnlyControl, members } = this.room;
    return {
      code, createdAtMs, maxMembers, hostOnlyControl, members: members.map(this.memberWire),
      playback: this.playbackWire(now), queue: this.queueWire(), serverMs: now,
    };
  }

  /** For somebody holding only the code: who is there, and nothing about the music. */
  previewWire() {
    const { code, maxMembers, members } = this.room;
    return {
      code, hostName: members.find((m) => m.isHost)?.displayName ?? '', memberCount: members.length, maxMembers,
      isFull: members.length >= maxMembers,
      members: members.map((m) => ({ displayName: m.displayName, avatarUrl: m.avatarUrl ?? null, isHost: m.isHost })),
    };
  }

  stateFrame = (now: number) => ({ type: 'state', playback: this.playbackWire(now), serverMs: now });
  queueFrame = (now: number) => ({ type: 'queue', queue: this.queueWire(), serverMs: now });
  membersFrame = (now: number) => ({
    type: 'members', members: this.room.members.map(this.memberWire), maxMembers: this.room.maxMembers,
    hostOnlyControl: this.room.hostOnlyControl, serverMs: now,
  });
  welcomeFrame = (you: Member, now: number) => ({ type: 'welcome', you: this.memberWire(you), party: this.partyWire(now), serverMs: now });
}

export const errorFrame = (error: string, message: string) => ({ type: 'error', error, message });

/** What the host's "only I control the music" switch covers. */
const MUSIC = new Set(['play', 'pause', 'seek', 'setTrack', 'setQueue', 'queueAdd', 'queueRemove', 'queueClear', 'queueMove', 'next', 'previous', 'setAutoplay']);

/** Carries out one control. Throws a [Refusal]; returns the line for the party's activity list, and who was removed. */
export function control(party: Party, by: Member, frame: Json, now: number): { detail: string; kicked?: string } {
  const { room } = party;
  const no = (code: string, message: string) => new Refusal(400, code, message);
  const action = typeof frame.action === 'string' ? frame.action : '';
  if (MUSIC.has(action) && !party.mayControl(by)) throw no('host_only', 'Only the host can control the music in this party.');
  const hostOnly = (message: string) => {
    if (!by.isHost) throw no('host_only', message);
  };
  const at = millis(frame.positionMs);
  const songs = (list: unknown) => (Array.isArray(list) ? list.map(track) : []);

  switch (action) {
    case 'play':
      party.play(by, at, now);
      return { detail: 'Started playback' };
    case 'pause':
      party.pause(by, at, now);
      return { detail: 'Paused playback' };
    case 'seek':
      if (at === undefined) throw no('missing_position', 'seek requires positionMs');
      party.seek(by, at, now);
      return { detail: 'Changed the playback position' };
    case 'setTrack': {
      const song = track(frame.track);
      if (!song) throw no('invalid_track', 'This song cannot be shared with a party.');
      party.setTrack(by, song, at ?? 0, frame.isPlaying !== false, whole(frame.queueIndex), now);
      return { detail: song.title ? `Changed the song to "${song.title}"` : 'setTrack' };
    }
    case 'setQueue': {
      const all = songs(frame.queue);
      const index = whole(frame.queueIndex) ?? -1;
      const kept = all.filter((t) => t !== undefined);
      // Songs that cannot be shared are left out, so the index moves up by as many as stood before it.
      const place = all[index] ? all.slice(0, index).filter((t) => t !== undefined).length : -1;
      party.setQueue(by, kept, place, now);
      return { detail: `Replaced the queue with ${kept.length} tracks` };
    }
    case 'queueAdd': {
      const added = (isObject(frame.track) ? [track(frame.track)] : songs(frame.tracks)).filter((t) => t !== undefined);
      const problem = party.add(by, added, frame.playNext === true, now);
      if (problem === 'queue_full') throw no(problem, `Queue is full (maximum ${MAX_UPCOMING} upcoming songs).`);
      if (problem) throw no(problem, 'Could not add track to queue.');
      const title = added[0].title;
      return { detail: !title ? 'queueAdd' : added.length === 1 ? `Added "${title}" to the queue` : `Added "${title}" and ${added.length - 1} more to the queue` };
    }
    case 'queueRemove': {
      const hint = whole(frame.index);
      const id = typeof frame.videoId === 'string' && frame.videoId ? frame.videoId : party.queue[hint ?? -1]?.videoId;
      if (!id) throw no('missing_track', 'queueRemove requires videoId or index');
      if (!party.take(by, id, hint, now)) throw no('not_found', 'Track is not in the upcoming queue');
      return { detail: 'Removed a track from the queue' };
    }
    case 'queueClear':
      if (!party.clear(by, now)) throw no('no_upcoming', 'No upcoming tracks to clear');
      return { detail: 'Cleared upcoming tracks' };
    case 'queueMove': {
      const [from, to] = [whole(frame.fromIndex), whole(frame.toIndex)];
      if (from === undefined || to === undefined) throw no('missing_indices', 'queueMove requires fromIndex and toIndex');
      if (!party.move(by, from, to, typeof frame.videoId === 'string' ? frame.videoId : '', now)) throw no('invalid_move', 'Invalid queue move indices');
      return { detail: 'Reordered the upcoming queue' };
    }
    case 'next':
      if (!party.step(by, 1, now)) throw no('end_of_queue', 'Already at the end of the queue.');
      return { detail: 'Skipped to the next song' };
    case 'previous':
      if (!party.step(by, -1, now)) throw no('start_of_queue', 'Already at the beginning of the queue.');
      return { detail: 'Went back to the previous song' };
    case 'setAutoplay':
      if (typeof frame.enabled !== 'boolean') throw no('invalid_autoplay', 'AutoPlay must be enabled or disabled.');
      if (room.autoplayEnabled !== frame.enabled) Object.assign(room, { autoplayEnabled: frame.enabled, updatedBy: by.memberId, updatedAtMs: now });
      return { detail: 'Changed AutoPlay' };
    case 'setMaxMembers': {
      const size = whole(frame.maxMembers);
      hostOnly('Only the host can change the party size.');
      if (size === undefined || size < 2 || size > 10) throw no('invalid_capacity', 'Party size must be between 2 and 10.');
      if (size < room.members.length) throw no('party_too_small', 'Party size cannot be smaller than the current member count.');
      room.maxMembers = size;
      return { detail: 'Changed the party size' };
    }
    case 'setHostOnlyControl':
      if (typeof frame.enabled !== 'boolean') throw no('invalid_control_policy', 'Host-only control must be enabled or disabled.');
      hostOnly('Only the host can change who controls the music.');
      room.hostOnlyControl = frame.enabled;
      return { detail: 'Changed who controls the music' };
    case 'kick': {
      hostOnly('Only the host can remove listeners.');
      if (typeof frame.memberId !== 'string' || !frame.memberId || frame.memberId === by.memberId) throw no('invalid_member', 'Choose another listener to remove.');
      const gone = party.remove(frame.memberId, now);
      if (!gone) throw no('not_found', 'That listener is no longer in this party.');
      room.removed = [...room.removed, gone.device].slice(-MAX_REMOVED);
      return { detail: 'Removed a listener from the party', kicked: gone.memberId };
    }
    default:
      throw no('unknown_action', 'Unknown control action');
  }
}

/** So many at once, then so many a second. */
export class Budget {
  private left: number;
  private at: number;
  private burst: number;
  private perSecond: number;
  constructor(burst: number, perSecond: number, now: number) {
    [this.burst, this.perSecond, this.left, this.at] = [burst, perSecond, burst, now];
  }
  spend(now: number): boolean {
    this.left = Math.min(this.burst, this.left + (Math.max(0, now - this.at) / 1000) * this.perSecond);
    this.at = now;
    if (this.left < 1) return false;
    this.left--;
    return true;
  }
}

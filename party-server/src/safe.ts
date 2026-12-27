// Everything a client sends passes through here before it is kept or shown to anybody else.
import { createHash, randomBytes, timingSafeEqual } from 'node:crypto';

const ALPHABET = '0123456789ABCDEFGHJKMNPQRSTUVWXYZ';
const CODE_LENGTH = 6;
const LONGEST_MS = 7 * 24 * 60 * 60 * 1000;

export function newCode(): string {
  let code = '';
  // 231 is the largest multiple of 33 in a byte; higher values would favour some letters.
  while (code.length < CODE_LENGTH) for (const byte of randomBytes(12)) if (byte < 231 && code.length < CODE_LENGTH) code += ALPHABET[byte % 33];
  return code;
}

export const normaliseCode = (typed: string) =>
  typed.toUpperCase().replace(/[^\p{L}\p{Nd}]/gu, '').replace(/[IL]/g, '1').replace(/O/g, '0');

export const isCode = (code: string) => code.length === CODE_LENGTH && [...code].every((c) => ALPHABET.includes(c));

export const randomHex = (bytes: number) => randomBytes(bytes).toString('hex');
export const sha256 = (text: string) => createHash('sha256').update(text).digest('hex');
export const sameSecret = (a: string, b: string) => timingSafeEqual(Buffer.from(sha256(a)), Buffer.from(sha256(b)));

export type Json = Record<string, unknown>;
export const isObject = (value: unknown): value is Json => typeof value === 'object' && value !== null && !Array.isArray(value);

/** Text to show: no control characters, and none that turn the reading direction around. */
const text = (value: unknown, max: number) =>
  typeof value === 'string' ? value.replace(/[\p{Cc}\u202A-\u202E\u2066-\u2069]/gu, ' ').trim().slice(0, max).toWellFormed() : '';

export const millis = (value: unknown): number | undefined =>
  typeof value === 'number' && Number.isFinite(value) ? Math.min(Math.max(Math.trunc(value), 0), LONGEST_MS) : undefined;
export const whole = (value: unknown): number | undefined => (typeof value === 'number' && Number.isFinite(value) ? Math.trunc(value) : undefined);

/**
 * Pictures come only from the public services the apps use. A picture on somebody's own server would tell the
 * others its address, often with a sign-in in it, and a made-up one could collect everybody's network address.
 */
const PICTURE_HOSTS = [
  'ytimg.com', 'ggpht.com', 'googleusercontent.com', 'mzstatic.com', 'dzcdn.net', 'scdn.co', 'spotifycdn.com',
  'resources.tidal.com', 'static.qobuz.com', 'saavncdn.com', 'jamendo.com', 'coverartarchive.org', 'archive.org', 'lastfm.freetls.fastly.net',
];

export function picture(value: unknown): string | undefined {
  if (typeof value !== 'string' || value.length > 1000) return undefined;
  const url = URL.parse(value.trim());
  if (!url || !/^https?:$/.test(url.protocol) || url.username || url.password || url.port) return undefined;
  if (!PICTURE_HOSTS.some((host) => url.hostname === host || url.hostname.endsWith('.' + host))) return undefined;
  url.protocol = 'https:';
  // Only YouTube's picture links need what follows the question mark.
  if (!url.hostname.endsWith('.ytimg.com')) url.search = '';
  url.hash = '';
  return url.href;
}

/** A song that only its owner can reach: a file, or an address of a private server. Those IDs can hold paths and sign-ins. */
export const isPrivateSong = (id: string) =>
  /^(content|file|smb|webdavs?|jellyfin|local|https?|ftp|data|blob)[:_]/i.test(id) || /^([a-z]:)?[\\/]/i.test(id) || /:\/\/|%3a%2f%2f/i.test(id);

export interface Track {
  videoId: string;
  title: string;
  artist: string;
  thumbnailUrl?: string;
  durationMs?: number;
  fromAutoplay: boolean;
}

export function track(raw: unknown): Track | undefined {
  if (!isObject(raw) || typeof raw.videoId !== 'string') return undefined;
  const id = raw.videoId;
  if (!id || id.length > 128 || isPrivateSong(id)) return undefined;
  return {
    videoId: id,
    title: text(raw.title, 300),
    artist: text(raw.artist, 300),
    thumbnailUrl: picture(raw.thumbnailUrl),
    durationMs: millis(raw.durationMs) || undefined,
    fromAutoplay: raw.fromAutoplay === true,
  };
}

export interface Identity {
  userId: string;
  deviceId: string;
  displayName: string;
  avatarUrl?: string;
  maxMembers?: number;
  autoplayEnabled?: boolean;
}

/** Who wants to join, or what is wrong with the request. */
export function identity(raw: unknown): Identity | string {
  if (!isObject(raw)) return 'Request body must contain one JSON object.';
  const id = (name: string) => (typeof raw[name] === 'string' ? raw[name].trim() : '');
  for (const name of ['userId', 'deviceId']) if (!id(name) || id(name).length > 128) return `${name} must be between 1 and 128 characters`;
  const displayName = text(raw.displayName, 1000);
  if (!displayName || displayName.length > 80) return 'displayName must be between 1 and 80 characters';
  const avatar = typeof raw.avatarUrl === 'string' ? raw.avatarUrl.trim() : '';
  if (avatar.length > 1000) return 'avatarUrl must not exceed 1000 characters';
  if (avatar && !/^https?:\/\//.test(avatar)) return 'avatarUrl must be an http(s) URL';
  const maxMembers = raw.maxMembers ?? undefined;
  if (maxMembers !== undefined && !(Number.isInteger(maxMembers) && (maxMembers as number) >= 2 && (maxMembers as number) <= 10)) {
    return 'maxMembers must be between 2 and 10';
  }
  return {
    userId: id('userId'),
    deviceId: id('deviceId'),
    displayName,
    avatarUrl: picture(avatar),
    maxMembers: maxMembers as number | undefined,
    autoplayEnabled: typeof raw.autoplayEnabled === 'boolean' ? raw.autoplayEnabled : undefined,
  };
}

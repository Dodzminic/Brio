// Makes the AltStore source from a finished IPA. What AltStore compares with the app (identifier, versions, size, permissions) is
// read from the IPA itself, never typed, because AltStore refuses an app that differs from its source.
//   node source.mjs Brio-0.3.0-ios.ipa --url https://... --notes notes.txt --files https://... [--date 2026-12-28] [--old apps.json] --out apps.json
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { inflateRawSync } from 'node:zlib';

const HERE = fileURLToPath(new URL('.', import.meta.url));
const wrong = (why) => { throw new Error(why); };

/** The files in a zip by name; a file is unpacked when it is asked for. */
export function unzip(zip) {
  let end = zip.length - 22;
  while (end >= 0 && zip.readUInt32LE(end) !== 0x06054b50) end--;
  if (end < 0) wrong('not an IPA');
  const files = new Map();
  for (let at = zip.readUInt32LE(end + 16), left = zip.readUInt16LE(end + 10); left > 0; left--) {
    if (zip.readUInt32LE(at) !== 0x02014b50) wrong('a damaged IPA');
    const [method, packed, name, extra, note, start] = [zip.readUInt16LE(at + 10), zip.readUInt32LE(at + 20), zip.readUInt16LE(at + 28), zip.readUInt16LE(at + 30), zip.readUInt16LE(at + 32), zip.readUInt32LE(at + 42)];
    files.set(zip.toString('utf8', at + 46, at + 46 + name), () => {
      const from = start + 30 + zip.readUInt16LE(start + 26) + zip.readUInt16LE(start + 28);
      const data = zip.subarray(from, from + packed);
      return method ? inflateRawSync(data) : data;
    });
    at += 46 + name + extra + note;
  }
  return files;
}

/** Apple's binary property list, as far as an Info.plist uses it. */
export function plist(data) {
  if (data.toString('latin1', 0, 8) !== 'bplist00') wrong('Info.plist is not a binary one');
  const tail = data.length - 32;
  const [offsetSize, refSize, top, table] = [data[tail + 6], data[tail + 7], Number(data.readBigUInt64BE(tail + 16)), Number(data.readBigUInt64BE(tail + 24))];
  const read = (index) => {
    let at = data.readUIntBE(table + index * offsetSize, offsetSize);
    const kind = data[at] >> 4;
    let size = data[at++] & 15;
    if (kind === 0) return size === 9 ? true : size === 8 ? false : null;
    if (kind === 1) return size === 3 ? Number(data.readBigInt64BE(at)) : data.readUIntBE(at, 1 << size);
    if (kind === 2) return size === 3 ? data.readDoubleBE(at) : data.readFloatBE(at);
    if (size === 15) { const bytes = 1 << (data[at] & 15); size = data.readUIntBE(at + 1, bytes); at += 1 + bytes; }
    const refs = (from, count) => Array.from({ length: count }, (_, i) => data.readUIntBE(at + (from + i) * refSize, refSize));
    if (kind === 5) return data.toString('latin1', at, at + size);
    if (kind === 6) return Buffer.from(data.subarray(at, at + size * 2)).swap16().toString('utf16le');
    if (kind === 10) return refs(0, size).map(read);
    if (kind === 13) { const values = refs(size, size); return Object.fromEntries(refs(0, size).map((key, i) => [read(key), read(values[i])])); }
    return null;
  };
  return read(top);
}

export function about(ipa) {
  const files = unzip(ipa);
  const name = [...files.keys()].find((path) => /^Payload\/[^/]+\.app\/Info\.plist$/.test(path)) ?? wrong('no app in the IPA');
  if ([...files.keys()].some((path) => /\/(embedded\.mobileprovision|_CodeSignature\/.*)$/.test(path))) wrong("somebody's signature is in the IPA");
  const info = plist(files.get(name)());
  return {
    bundleIdentifier: info.CFBundleIdentifier, version: info.CFBundleShortVersionString, buildVersion: info.CFBundleVersion, minOSVersion: info.MinimumOSVersion, size: ipa.length,
    sha256: createHash('sha256').update(ipa).digest('hex'),
    // Unsigned, so there are no entitlements; and every sentence the phone shows when the app asks for something.
    appPermissions: { entitlements: [], privacy: Object.fromEntries(Object.entries(info).filter(([key]) => /^NS.*UsageDescription$/.test(key))) },
  };
}

/** Width and height of a JPEG or PNG. */
export function measure(data) {
  if (data.readUInt32BE(0) === 0x89504e47) return [data.readUInt32BE(16), data.readUInt32BE(20)];
  for (let at = 2; at < data.length; at += 2 + data.readUInt16BE(at + 2)) if (data[at + 1] >= 0xc0 && data[at + 1] <= 0xc3) return [data.readUInt16BE(at + 7), data.readUInt16BE(at + 5)];
  return wrong('a picture without a size');
}

export function source(base, app, { url, date, notes, files, pictures = {}, old }) {
  if (app.bundleIdentifier !== base.app.bundleIdentifier) wrong(`the IPA is ${app.bundleIdentifier}, the source ${base.app.bundleIdentifier}`);
  for (const address of [url, files]) if (!/^https:\/\/[^\s?#]+$/.test(address ?? '')) wrong(`not a plain https address: ${address}`);
  if (!notes?.trim()) wrong('the version has no notes');
  if (Number.isNaN(Date.parse(date))) wrong(`not a date: ${date}`);
  const kept = (old?.apps?.find((one) => one.bundleIdentifier === app.bundleIdentifier)?.versions ?? []).filter((one) => one.version !== app.version || one.buildVersion !== app.buildVersion);
  const newest = { version: app.version, buildVersion: app.buildVersion, date, localizedDescription: `${notes.trim()}\n\nSHA-256: ${app.sha256}`, downloadURL: url, size: app.size, minOSVersion: app.minOSVersion };
  return {
    ...base.source, iconURL: `${files}/icon.png`,
    apps: [{ ...base.app, iconURL: `${files}/icon.png`, screenshots: pictures, versions: [newest, ...kept], appPermissions: app.appPermissions }],
    news: [],
  };
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) {
  const [file, ...rest] = process.argv.slice(2);
  const said = Object.fromEntries(Array.from({ length: rest.length / 2 }, (_, i) => [rest[2 * i].replace(/^--/, ''), rest[2 * i + 1]]));
  const app = about(readFileSync(file));
  const shown = (kind) => {
    const folder = join(HERE, 'screenshots', kind);
    return (existsSync(folder) ? readdirSync(folder).sort() : []).map((name) => { const [width, height] = measure(readFileSync(join(folder, name))); return { imageURL: `${said.files}/screenshots/${kind}/${name}`, width, height }; });
  };
  const made = source(JSON.parse(readFileSync(join(HERE, 'brio.json'), 'utf8')), app, {
    url: said.url, date: said.date ?? new Date().toISOString(), notes: readFileSync(said.notes, 'utf8'), files: said.files,
    pictures: { iphone: shown('iphone'), ipad: shown('ipad') }, old: said.old && existsSync(said.old) ? JSON.parse(readFileSync(said.old, 'utf8')) : undefined,
  });
  writeFileSync(said.out, JSON.stringify(made, null, 2) + '\n');
  console.log(`${app.bundleIdentifier} ${app.version} (${app.buildVersion}), iOS ${app.minOSVersion}, ${app.size} bytes\nSHA-256 ${app.sha256}`);
}

// node --test distribution/altstore/source.test.mjs    (with IPA=path it also reads a real one)
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test } from 'node:test';
import { about, plist, source } from './source.mjs';

const base = JSON.parse(readFileSync(new URL('brio.json', import.meta.url), 'utf8'));
const app = { bundleIdentifier: base.app.bundleIdentifier, version: '0.3.0', buildVersion: '10', minOSVersion: '16.0', size: 9, sha256: 'ab', appPermissions: { entitlements: [], privacy: {} } };
const how = { url: 'https://example.com/a.ipa', files: 'https://example.com/f', date: '2026-12-28', notes: 'New.' };

test('a new version stands first, the same one is not listed twice', () => {
  const first = source(base, { ...app, version: '0.2.0' }, how);
  const second = source(base, app, { ...how, old: source(base, app, { ...how, old: first }) });
  assert.deepEqual(second.apps[0].versions.map((one) => one.version), ['0.3.0', '0.2.0']);
  assert.match(second.apps[0].versions[0].localizedDescription, /SHA-256: ab$/);
});

test('what would not install is refused', () => {
  assert.throws(() => source(base, { ...app, bundleIdentifier: 'other' }, how));
  for (const bad of [{ url: 'http://example.com/a.ipa' }, { url: undefined }, { notes: ' ' }, { date: 'soon' }]) assert.throws(() => source(base, app, { ...how, ...bad }));
  assert.throws(() => about(Buffer.from('not a zip, but long enough to look at')));
  assert.throws(() => plist(Buffer.from('<?xml version="1.0"?>')));
});

test('a real IPA', { skip: !process.env.IPA }, () => {
  const real = about(readFileSync(process.env.IPA));
  assert.equal(real.bundleIdentifier, base.app.bundleIdentifier);
  assert.match(real.version, /^\d+\.\d+\.\d+$/);
  assert.equal(real.minOSVersion, '16.0');
  assert.ok(real.appPermissions.privacy.NSLocalNetworkUsageDescription);
  assert.equal(real.sha256, readFileSync(`${process.env.IPA}.sha256`, 'utf8').slice(0, 64));
});

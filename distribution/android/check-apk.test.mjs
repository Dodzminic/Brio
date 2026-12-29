// node --test distribution/android/check-apk.test.mjs
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { faults } from './check-apk.mjs';

const own = 'a'.repeat(64);
const signed = (dn, sum = own) => `Verifies\nVerified using v2 scheme (APK Signature Scheme v2): true\nSigner #1 certificate DN: ${dn}\nSigner #1 certificate SHA-256 digest: ${sum}\n`;
const badge = "package: name='io.github.dodzminic.brio' versionCode='5' versionName='1.24.0'\n";

test('only the owner\'s key under Brio\'s name is good', () => {
  assert.deepEqual(faults(signed('CN=Brio'), badge, null), []);
  assert.deepEqual(faults(signed('CN=Brio'), badge, own), []);
  assert.match(faults(signed('CN=Brio', 'b'.repeat(64)), badge, own)[0], /another key/);
  assert.match(faults(signed('C=US, O=Android, CN=Android Debug'), badge, null)[0], /test key/);
  assert.match(faults('DOES NOT VERIFY\n', badge, null)[0], /not signed/);
  assert.match(faults(signed('CN=Brio'), badge.replace('.brio', '.brio.preview'), null)[0], /not io\.github/);
  assert.match(faults(signed('CN=Brio'), `${badge}application-debuggable\n`, null)[0], /test build/);
});

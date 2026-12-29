// Says whether an APK may be published: signed with the owner's own key, under Brio's name, and not a test build.
//   node distribution/android/check-apk.mjs Brio-1.24.0.apk
// The first good one prints the SHA-256 of the key. Put it into key-sha256.txt beside this file: from then on another key is refused.
import { execFileSync } from 'node:child_process';
import { existsSync, readdirSync, readFileSync } from 'node:fs';
import { homedir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath, pathToFileURL } from 'node:url';

const NAME = 'io.github.dodzminic.brio';

/** What is wrong, in words; empty when it may go out. [signature] is what apksigner says, [badge] what aapt2 says, [key] the known one. */
export function faults(signature, badge, key) {
  const wrong = [];
  const sums = [...new Set([...signature.matchAll(/certificate SHA-256 digest: ([0-9a-f]{64})/g)].map((found) => found[1]))];
  if (!/^Verifies$/m.test(signature) || sums.length === 0) return ['It is not signed. Is keystore.properties there, and the key it names?'];
  if (/certificate DN:.*Android Debug/.test(signature)) wrong.push('It is signed with the test key of Android, which everybody has.');
  if (sums.length > 1) wrong.push('It holds more than one key.');
  if (key && !sums.includes(key)) wrong.push(`It is signed with another key than before: ${sums}. Nobody could install it as an update.`);
  const name = badge.match(/^package: name='([^']+)'/m)?.[1];
  if (name !== NAME) wrong.push(`It is ${name}, not ${NAME}.`);
  if (/^application-debuggable/m.test(badge)) wrong.push('It is a test build.');
  return wrong;
}

if (import.meta.url === pathToFileURL(process.argv[1] ?? '').href) {
  const apk = process.argv[2] ?? '';
  if (!existsSync(apk)) { console.error('Which APK? node distribution/android/check-apk.mjs <file>'); process.exit(1); }
  const sdk = join(process.env.ANDROID_HOME ?? join(homedir(), 'Android', 'Sdk'), 'build-tools');
  const tools = join(sdk, readdirSync(sdk).sort((a, b) => a.localeCompare(b, 'en', { numeric: true })).at(-1));
  const said = (program, ...rest) => { try { return execFileSync(program, rest, { encoding: 'utf8', stdio: ['ignore', 'pipe', 'pipe'], maxBuffer: 1 << 26 }); } catch (e) { if (e.status == null) throw e; return `${e.stdout}`; } };
  const signature = said('java', '-jar', join(tools, 'lib', 'apksigner.jar'), 'verify', '--verbose', '--print-certs', apk);
  const badge = said(join(tools, 'aapt2'), 'dump', 'badging', apk);
  const known = fileURLToPath(new URL('key-sha256.txt', import.meta.url));
  const key = existsSync(known) ? readFileSync(known, 'utf8').trim().toLowerCase() : null;
  const wrong = faults(signature, badge, key);
  console.log(badge.match(/^package:.*/m)?.[0] ?? 'no package');
  for (const line of signature.match(/certificate (DN|SHA-256 digest): .*/g) ?? []) console.log(line);
  if (wrong.length) { console.error(`\nDo not publish it.\n- ${wrong.join('\n- ')}`); process.exit(1); }
  console.log(key ? '\nGood: the same key as always.' : '\nGood. No key is written down yet: put the SHA-256 above into distribution/android/key-sha256.txt.');
}

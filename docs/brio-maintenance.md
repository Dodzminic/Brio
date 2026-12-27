# Looking after Brio

For anyone who takes over, with or without an AI assistant. Everything here is plain Git, Gradle and free tools.
First-time setup of a PC is in [HANDOFF.md](HANDOFF.md); this page is the overview and the parts that were not written down in one place.

## 1. What is where

| Folder | What it is | Used by |
| --- | --- | --- |
| `shared` | Rules without a screen: lyrics services, queue, parties, equalizer and tone curves | Windows, Android |
| `sharedUi` | The big player screens | Windows, Android |
| `brioLooks/common` *(branches `brio-mobile` and `brio-ios`)* | Brio's machines, Atmosphere, Lyrical 2.0, tone knobs | Windows, Android, iPhone trial |
| `desktopApp` | Brio for Windows, its sound engine, `native/window` (small C++ bridge) | Windows |
| `app` | Brio for Android on `brio-mobile`. On the other branches it is still ReChord's app | Android |
| `brioIos`, `iosApp` *(branch `brio-ios` only)* | The iPhone trial: sound, library and lock screen in Kotlin, screens in SwiftUI | iPhone, iPad |
| `party-server` | Brio Party Server (Cloudflare Worker) | Parties |
| `tools` | Measuring kit (`perf`), picture sources for the Signature machines | Development |
| `tv`, `wearos`, `web`, `backend` | ReChord's. Not part of Brio, never ship them | |

**Rules the code relies on**

- Sound that is changed goes through `DesktopSoundShaper` (Windows) or `SessionDsp` (Android), and must be named in the Audio Pipeline window.
- Only one of off, tone control, tone pad or equalizer is ever active. `EqualizerMode` decides.
- The original music file is never written to, except by Metadata after a backup. Copying to a device goes through `SafeCopy`: part file, check, then rename.
- A new setting: read with a safe fallback, so an older Brio can still open the profile.
- Android: every text in all languages (`LocaleStringsTest`), no giant screen functions (`DexRegisterBudgetTest`).

## 2. Branches

| Branch | Holds |
| --- | --- |
| `main` | What the public has |
| `brio-atmosphere` | 1.23.0 to 1.23.2 |
| `brio-community` | On top of it: library table, Send to device, tone control, Quick controls (1.23.3) |
| `brio-mobile` | All of the above plus the Android app |
| `brio-ios` | On top of that: the iPhone and iPad trial, and the shared parts moved so that Apple devices can use them |

`brio-mobile` contains everything. When both platforms are approved, it is the one to bring into `main`; after that keep **one** main line, and short branches from it.
Never push to `origin` (ReChord's own repository). ReChord's news is read and judged first, see [the last audit](brio-upstream-v1.32.7-audit.md).

## 3. Building

| What | Command | Result |
| --- | --- | --- |
| Run Windows Brio from source | `./gradlew :desktopApp:run` | **Uses your real settings.** Close the installed Brio first |
| Windows installer | `./gradlew :desktopApp:packageExe` | `desktopApp/build/compose/binaries/main/exe/` |
| Android, quick test app | `./gradlew :app:assembleDevDebug` | Installs as "Brio Preview" |
| Android, optimised test app | `./gradlew :app:assembleDevBenchmark` | Own app beside it, right for judging speed. The files are in `app/build/outputs/apk/dev/benchmark/`; phones take the `arm64-v8a` one |
| Party server on this PC | in `party-server`: `npm install`, then `npm run local` | |

Needs JDK 21, Visual Studio Build Tools with C++ (Windows), Android SDK (Android), Node.js (party server). Never run Gradle's `clean`: the kept installers are inside `desktopApp/build`.

## 4. Version numbers

- Windows: `brioMajorMinor` and `desktopVersionCode` in `desktopApp/build.gradle.kts`, together `1.23.3`. **Windows only updates to a higher number.** So every installer that anyone installs gets a new one, private ones too.
- Android: `versionName` follows Windows. `versionCode` must go up by one for each APK that is handed out.
- Never hand out an APK built with `-Pandroid.injected.build.abi`. It is marked "test only" and phones refuse it. Without that option it is right.
- A public release needs a matching tag, `v1.23.3`. If private builds used up numbers, the public one simply is the next free number. Gaps are fine.
- Proposed: the last number for fixes and private builds, the middle one for new features, the first one only if old settings could no longer be read.

## 5. Tests

| Part | Command | Proves |
| --- | --- | --- |
| Shared and Windows | `./gradlew :shared:jvmTest :sharedUi:jvmTest :desktopApp:test` | Rules, sound engine numbers, settings, windows drawn in memory |
| Android | `./gradlew :app:testDevDebugUnitTest :brioLooks:testDebugUnitTest` *(on `brio-mobile`)* | The same for Android, languages, size limits |
| Party server | `npm test` | Rooms, limits, privacy, restarts |
| Both apps in one party | `npm run test:apps` | Real Windows and Android party code against the local server |

What no test here can prove: how it sounds, a real DAC, Bluetooth, a real tablet, Google's sign-in, a real USB drive being pulled out. The lists are in the reports.
Test copies must have their own profile and volume 0: `tools/perf/brio.sh start <jars> <folder>`.

## 6. Signing

| | Now | For the public |
| --- | --- | --- |
| Windows | Not signed. Windows shows "unknown publisher" | Works without. A certificate costs money |
| Android test app | The automatic test key of the PC that built it | Never hand it out as a release |
| Android release | Prepared, **no key exists** | The owner makes it once: [brio-android-signing.md](https://github.com/Dodzminic/Brio/blob/brio-mobile/docs/brio-android-signing.md). Losing that key means nobody can update any more. Keep two copies off this PC |

Never commit a key or a password. `keystore.properties`, `*.jks`, `local.properties` and `party-server/local.env` stay on the PC.

## 7. Install, update, go back

**Windows**

1. Before trying a private version, save the settings (Windows Brio has no backup button). In PowerShell:
   `reg export "HKCU\Software\JavaSoft\Prefs\com.music.rechord.desktop" "$HOME\Documents\brio-settings.reg"`
   Keep that file to yourself: it also holds your sign-ins, locked to your Windows account.
2. Close Brio, run the new setup. It replaces the old version and keeps settings, playlists, downloads and music.
3. Check the file first if it was copied around: `Get-FileHash <file>` must show the number in the `SHA256` text beside it.
4. **To go back:** uninstall Brio in Windows Settings, then run the older setup. Windows will not install a lower number over a higher one. Settings stay. New choices an old version does not know (for example the tone control) fall back to its own default.

**Android test app:** a new one installs over the old one only if it was made on the same PC. Otherwise uninstall first, which **deletes its data**: make a backup in the app before (Settings, Backup and Restore).

## 8. Automatic checks on GitHub (proposal, not switched on)

The workflows in `.github/workflows` are ReChord's. The Android release one runs only in ReChord's own repository. `desktop-release.yml` stops at the end because it looks for the old file name.

One small workflow would be enough, free for a public repository:

- On each push to a `brio-*` branch: one Windows machine runs the shared and Windows tests, one Ubuntu machine runs the Android tests and `npm test`.
- By hand only: build the installer and the APK, keep them as a private build result with a checksum. Publishing stays a human step.
- No secrets in the first version. The Android key only if the owner decides so.

## 9. If something breaks from outside

| Sign | Look at |
| --- | --- |
| Songs from YouTube stop everywhere | The streaming library version in `shared/build.gradle.kts`; ReChord usually updates it within days |
| Lyrics missing | One service changed. The others go on; the list is under "Lyrics sources" |
| Parties fail | Is the server reachable? The address is in Settings. Own server: `party-server/README.md` |
| Brio starts and closes | `%USERPROFILE%\.local\state\rechord\desktop.log` |

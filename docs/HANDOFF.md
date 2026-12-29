# Brio — handoff for the next machine or assistant

Paste this whole file to the assistant (Claude, GPT or anyone) at the start of a new chat.

## What Brio is

- Brio is the Windows port of **ReChord** (Android), made with the permission of its author,
  Marlon (@dabestakoh). It was called "ReChord PC" before. It is GPL-3.0, like ReChord and the
  app ReChord comes from.
- Code: Kotlin + Compose Multiplatform desktop, JDK 21. Desktop module is `:desktopApp`, package
  `com.music.bitchord.desktop`. Shared player UI is in `sharedUi/`. A small C++ bridge for the
  window and Windows audio (WASAPI shared mode only) is in `desktopApp/native/window/`.
- Repo: `https://github.com/Dodzminic/Brio` (git remote name `fork`). Marlon's repo
  `dabestakoh/ReChord` is remote `origin`: **read only, never push there**.

## Getting started on a new laptop

### Install these (Windows 10/11, 64-bit)

| What | Why | Where |
|---|---|---|
| **Git** | get the code, commit, push | https://git-scm.com/download/win (defaults are fine) |
| **JDK 21** (Eclipse Temurin 21 LTS, x64 `.msi`) | Kotlin/Gradle need Java 21 to build and run Brio | https://adoptium.net — tick **"Set JAVA_HOME variable"** during setup |
| **Visual Studio 2022 Build Tools** with the **"Desktop development with C++"** workload | compiles Brio's small C++ bridge (window + Windows audio); its bundled CMake and MSVC are what the build looks for | https://visualstudio.microsoft.com/downloads/ → "Build Tools for Visual Studio 2022" |
| *(optional)* **GitHub CLI** `gh` | sign in to GitHub once so pushes work | https://cli.github.com, then `gh auth login` |

Nothing else is needed: Gradle 8.11.1 downloads itself through `./gradlew`, and Kotlin, Compose,
FFmpeg and every library come through Gradle. Languages in the repo: **Kotlin** (the app), **C++**
(native bridge), Gradle Kotlin scripts. The Android, TV, Go backend and web folders are ReChord's
and are not part of Brio's build.

### Install commands (PowerShell, one at a time)

`winget` comes with Windows 10/11. Accept any prompts; the Build Tools one takes a while.

```powershell
winget install --id Git.Git -e --source winget
```
```powershell
winget install --id EclipseAdoptium.Temurin.21.JDK -e --source winget --override "ADDLOCAL=FeatureMain,FeatureEnvironment,FeatureJarFileRunWith,FeatureJavaHome /quiet"
```
```powershell
winget install --id Microsoft.VisualStudio.2022.BuildTools -e --source winget --override "--quiet --wait --add Microsoft.VisualStudio.Workload.VCTools --includeRecommended"
```
```powershell
winget install --id GitHub.cli -e --source winget
```

Then **close and reopen PowerShell** so the new tools are found, and check:

```powershell
git --version
```
```powershell
java -version
```
```powershell
gh auth login
```

`java -version` must say 21. `gh auth login` signs you in to GitHub so pushes work.

### First build

1. `git clone https://github.com/Dodzminic/Brio.git` and `cd Brio`
2. `git remote rename origin fork` (so names match this guide), then
   `git remote add origin https://github.com/dabestakoh/ReChord.git` (read only, never push).
3. Run from source: `./gradlew :desktopApp:run` (first run downloads a lot; the window is titled "Brio").
4. Tests: `./gradlew :desktopApp:test --console=plain -q`
5. Installer: `./gradlew :desktopApp:packageExe` (can take up to ~30 min), then `./gradlew --stop`.
   Output: `desktopApp/build/compose/binaries/main/exe/Brio-X.Y.Z.exe`. Copy it to
   `Brio-X.Y.Z-windows-x64-setup.exe` before uploading (the update checker looks for that ending).
6. Optional keys go in `local.properties` (never committed): `LASTFM_API_KEY`, `LASTFM_SECRET`
   (Last.fm sign-in), `LISTEN_TOGETHER_SERVER`. Releases so far were built without them.
7. Running a test copy uses the **same settings** as the installed Brio (same registry node).
   Close the installed Brio before testing, and undo any setting you changed for the test.

## Rules the owner set

- Plain English in chat. Test on screen before committing. Fix the root cause, not the symptom.
- No AI attribution in commits or PRs (no Co-Authored-By, no "Generated with").
- Never mention the upstream app's name ("BitChord") in branch names, commit messages or PR titles.
- Never create GitHub repos named ReChord or ReChord-PC. Never push to `origin`.
- Merge to main only when the owner says so, by fast-forward. The owner publishes GitHub releases
  themself; assistants only push main and the tag.
- Never read, store or log passwords; keep cookies and tokens out of logs; store sessions with
  Windows' own protection (DPAPI). Don't bypass Facebook/Google/Spotify security checks.
- Never show "bit-perfect" unless it really is (shared mode never is). Never touch the user's music files.
- Settings live in the registry: `HKCU\Software\JavaSoft\Prefs\com.music.rechord.desktop`
  (long values are split as `name.0`, `name.1`…). When testing changes a setting, put back only
  that one setting afterwards, never a whole backup. Never print secret values (cookies, addon keys).
- Add no new popups or screen wording unless asked.

## How a release works

1. Bump `desktopVersionCode` in `desktopApp/build.gradle.kts` (version is `1.22.<code>`;
   `brioMajorMinor = "1.22"`).
2. Commit "Brio 1.22.N", fast-forward main, tag `v1.22.N`, `git push fork main` and
   `git push fork v1.22.N`.
3. Build the installer (above). The owner creates the GitHub release from the tag, attaches
   `Brio-1.22.N-windows-x64-setup.exe`, ticks "latest". Older Brio builds then offer "Update now".
4. Known harmless failure: the "Desktop release" GitHub Action fails after publishing because it
   expects an installer named `ReChord-…`. Not fixed yet (small fix in
   `.github/workflows/desktop-release.yml`).

## Where things stand (16 Dec 2026)

- **Latest tag: v1.22.3**, pushed, installer built. Releases 1.22.2 and 1.22.3 may still need
  publishing on GitHub by the owner; 1.22.3 includes everything in 1.22.2.
- 1.22.1: Spotify sign-in fix, full screen (F11/Esc), audio pipeline "Bit-perfect" verdict with
  reasons, USB/Bluetooth DAC detection, window size and place remembered.
- 1.22.2: seek line grab area wider; Brio no longer saves default sources over the user's list;
  step-by-step log of quality upgrades.
- 1.22.3: in Poster and Pulse styles the curved seek line takes the drag from the press (a drag
  that started downward used to close the player); a lossless upgrade is only swapped in if it
  fills an 8-second buffer within 8 seconds, otherwise the playing copy stays and the player says
  the connection is too slow.

## Newest work: one Brio on iPhone and iPad (28 Dec 2026, not released)

- **Newest: `docs/brio-streaming-parity-report.md`** (streaming compared on all systems, the plan, and in "What was done" its result: server songs play while they arrive, final app ID, all tests on the PC. Nothing of it has run on an iPhone yet; the build `ios-trial-12` waits for the owner's Google number and yes).
- **Before it: `docs/brio-phase-3-report.md`** (0.3.0, Google accounts, AltStore, what blocks a release). 0.2.0 works on the owner's real iPhone: never overwrite `iosApp/build/keep-0.2.0`. The 0.3.0 in `trial-10` crashes when Poster is turned; the repair (`6217a276`) is built in `trial-11` and passed 11 of 12 on the iPhone 11 simulator, Poster turned nine times. Open: the iPad simulator, queue and pipeline on the simulator, and the owner's steps; all in section 8 of the report. Newest code, not built yet: 95fe783c.
- Branch `brio-ios` (folder `Brio-ios`), on top of `brio-mobile`. For how it is built read `docs/brio-one-brio-report.md`, then `docs/brio-iphone-install.md` for putting it on a phone. What each platform has: `docs/brio-mobile-parity.md`.
- Everything of Apple's is behind `-Pbrio.ios=true`. Without it Gradle builds Windows and Android as before and fetches nothing new. With it, only the iPhone's part.
- All screens are Kotlin (`brioIos`). `iosApp` is a thin Swift host: start, scene, status bar, rotation. Its Xcode project is made from `iosApp/project.yml`, never kept in Git.
- This PC compiles the iPhone's Kotlin (`./gradlew -Pbrio.ios=true :brioIos:compileKotlinIosArm64`), not the Swift, and cannot link. The rest needs the workflow `ios-trial.yml`, started by hand or by a tag `ios-trial-*`. Never choose a `-large` or `-xlarge` Mac: they cost money. "Not acquired by Runner" means that no Mac was free, not that the code is wrong.
- `brioLooks`: `common` for all, `touch` for Android and iPhone, `skia` for Windows and iPhone. Java-only calls do not belong in `common` or any `commonMain`; what differs is answered in `DesktopLooksOnPc.kt`, `OnAndroid.kt` and `OnIphone.kt`.
- Party tests with the real code of all four apps: `party-server/compat` (`-Prelease=brio-mobile` takes Brio for Android in place of ReChord).
- The old default party server was suspended by its owner. Brio's own is online as the private test copy `brio-party-staging` since 27 Dec 2026. **Reuse it, never create a second one.** Making its address public, or changing the default address, needs the owner's yes.

## Community requests, 1.23.3 (28 Dec 2026, not released)

- **Read `docs/brio-community-report.md` first**, then `docs/brio-maintenance.md` (building, versions, tests, signing, going back). Branch `brio-community`, on top of `brio-atmosphere`; `brio-mobile` contains it all plus Android.
  Local commits only: every push, merge, tag and release needs a new yes from the owner.
- The private installer is in `desktopApp/build/installer-1.23.3/`; the next build needs 1.23.4 (Android is already at 1.23.5, `versionCode` 4).
- Library table: `refined/LibraryTable.kt`, picking: `LibrarySelection.kt`. Send to device: `transfer/` on top of `downloads/SafeCopy.kt`; only the listener's own files, never over anything unasked, "the same" only after reading back.
- Tone control: numbers in `shared/.../playback/ToneControl.kt`, knobs in `DesktopTonePlate.kt` (`brioLooks/common` on `brio-mobile`, `DesktopToneControl.kt` elsewhere). One of off, tone, tone pad, equalizer plays, never two.
- Quick controls: `DesktopQuickControls.kt`. It shows existing settings; never give it its own.
- ReChord news up to v1.32.7: `docs/brio-upstream-v1.32.7-audit.md`. iPhone and iPad: `docs/brio-ios-feasibility.md`; the trial is described above.
- Open: real drives and players, listening, DAC, real Android device, players without a drive letter (MTP), the blank window below.

## Next version: 1.23.0 Atmosphere (27 Dec 2026, not released)

- Branch `brio-atmosphere`, on top of `v1.22.24`, local commits only. Read `docs/brio-atmosphere-report.md` first: what was built, measured and not tested;
  baseline and decisions are in `docs/brio-atmosphere-plan.md`, draft notes in `docs/releases/brio-v1.23.2.md`.
- Older private installers are in `desktopApp/build/installer-1.23.0/` to `-1.23.2/`. The owner's test list is section 8 of `docs/brio-desktop-refinement-report.md`, and `docs/brio-1.23.1-checklist.md` for the rest. Every push, merge, tag and release needs the owner's yes.
- Code: `desktopApp/.../desktop/atmosphere`. Anything that moves in a scene asks `AtmosphereScene.period`, so light, words and machine share one beat;
  a loop with its own clock makes the window draw twice.
- The Studio look `ATMOSPHERE` is shown as "Cover Color". Keep the saved name.
- **Lyrical 2.0** (27 Dec 2026, on the same branch, in the private 1.23.1): read `docs/brio-lyrical-2-report.md`. `LyricMotion.kt` answers where a word is at a time and
  nothing else, `LyricStage.kt` sets and draws, `WordInk.kt` holds one shaped word, `LyricFaces.kt` the fonts. Old scenes carry `wordsLook.style`; it is read, never written.
- **Desktop refinement** (27 Dec 2026, private 1.23.2): read `docs/brio-desktop-refinement-report.md`. A player's lyrics come from `LocalLyricPresentation` (what is shown) and its links from
  `LocalPlayerLinks` (what opens); both are null on Android, which then behaves as before. Settings: `lyrics_looks`, falling back to `lyrics_effect`. Esc goes through `DesktopKeys.back`.
  Open: a test copy moved outside every screen at start can stay blank (also in 1.23.1; cause unknown). Run test copies on the visible screen, and with `skip_silence` off.
- **Party server** (same branch, own commits): `docs/brio-party-server-report.md`; the tablet test is `docs/brio-tablet-party-guide.md`. A **test copy** is online since 27 Dec 2026 (`brio-party-staging`, the owner's free account): `docs/brio-party-server-online.md`. Never write its address into this public project; the owner has it. Brio's default address is unchanged, and changing it or a public copy needs the owner's yes. `npm run deploy` in `party-server` updates the test copy; live tests: `PARTY_SERVER=<address> npm run test:online`.
- **Mobile** (27 Dec 2026): Brio for Android is on branch `brio-mobile` (folder `Brio-mobile`), report `docs/brio-android-parity-report.md` there, and `docs/brio-mobile-parity.md` is the one list of every PC feature and its state on Android (keep it current, write no new one). Test build 1.23.5, `versionCode` 4; the next one handed out needs 5. Android offers the Signature machines only (`signatureOnly` in `BrioLooks.kt`; the owner's choice), Windows keeps every look. The Audio Pipeline's drawing is shared: `PipelineParts.kt` in `brioLooks/common`. Welcome and sign-in: `docs/brio-mobile-welcome-report.md`; design values for Android and a later iPhone app: `design/brio-tokens.json`. Android language folders for Hebrew and Indonesian must be `values-iw` and `values-in`. Not released. The owner ran 1.23.4 on a real tablet and it works well; 1.23.5 was seen on simulated devices only. `brioLooks/common` is one copy of the machines, Atmosphere and lyrics looks, built by both Windows and Android: change it once, test both. Open: DAC and Bluetooth on a real tablet, the owner's signing key (`docs/brio-android-signing.md`), asking ReChord's author, and 207 later ReChord changes. The TV and watch apps are still ReChord's: do not ship them.

## Local work not released yet (22 Dec 2026)

- **Read first: `docs/brio-release-readiness-report.md`** (26 Dec 2026). **1.22.24 is the public release**, approved by the owner; notes in
  `docs/releases/brio-v1.22.24.md`, status of every part in `docs/BRIO-ROADMAP.md`. The version code in `build.gradle.kts` is 24. Later work
  needs a higher number, and each push, merge, tag and release a new yes from the owner.
- Branch `brio-refined`, on top of 1.22.10: the Refined look (`docs/brio-refined-plan.md`) and the
  performance work (`docs/brio-performance-report.md`: results, limits, what is untested). These two are
  backed up on `fork/brio-refined` (`15a7e33b`).
- **BRIO Studio** on the same branch, also backed up there (`3806d2f1`), not released: five new looks and their gallery (`docs/brio-studio-plan.md`,
  `docs/brio-studio-report.md`: results, limits, what is untested, proposed changelog). New desktop UI must take its colours from
  `LocalBrioTokens` or `LocalDesktopInk`, never fixed white, or it vanishes in Porcelain.
- **BRIO Metadata Studio** (tags and artwork inside the files, repair for USB and car units) on the same branch, backed up to the fork, not
  released: `docs/brio-metadata-studio-report.md` has the cause, what was checked, and what is next.
- **BRIO Workspaces** (Brio, Studio, Metadata and Resolve, switched from the logo) on the same branch, backed up to the fork, not released:
  `docs/brio-workspaces-report.md` has the rules Resolve keeps, what was checked, and what is not. A new page belongs to a
  `BrioWorkspace`; switching must never touch the player, queue, downloads or repairs.
- **BRIO Reference** (audiophile features) on the same branch, backed up to the fork, not released: `docs/brio-reference-report.md` has the
  results, limits, what needs hardware and the proposed changelog. ASIO waits for the owner's decision. Every new sound stage
  goes through `DesktopSoundShaper` and must be named in `DesktopAudioPipeline.processing()`; anything that could get louder goes
  through `DesktopLouderGate`.
- **Uninstall and external equalizers**: `docs/brio-reliability-report.md`. The installer asks for administrator permission on purpose: without it, uninstalls and updates off C: fail with error 1926. Do not move `RemoveExistingProducts` or set `REINSTALLMODE`: both were tried and break per-user installs.
- **DSD and DoP** on the same branch, not released: `docs/brio-dsd-report.md`. `DesktopDsd.plan` decides how every DSD file is sent; a DoP stream
  (`DesktopPcmFormat.dop`) must never pass through anything that changes samples, the shared mixer or another device. DoP is unverified
  until a real DAC confirms it: do not remove that wording before then.
- **Brio Metadata and Resolve, expanded** (25 Dec 2026, not released): `docs/brio-metadata-resolve-report.md`. Tags are never written without a backup of the old ones, and
  Resolve never writes to a music file: it hands a proposal to Metadata.
- Measuring kit: `tools/perf`. After large updates refresh the startup list with `tools/perf/startup-classes.sh`.
- New endless animations must use `LocalMotionPace`; new covers must pass `px`.

## Open items

- **Addons now refuse Brio (17 Dec 2026).** The owner's three addons (Lossless Bridge, Muzo Data,
  jepa Addons) are online servers, not local. On 16 Dec late evening they began answering every
  search with 401/403; the bridge says `This addon only works in the official BitChord app`
  (its manifest declares `bitchordAuth: true`). They worked earlier that evening. Do **not** fake
  the official app's headers or proof: that is bypassing their security check, which the owner's
  rules forbid. Brio falls back to YouTube. Until then Brio logged this as "has no copy"; Brio now logs `<addon> search failed: HTTP 401` instead. Lossless needs an addon that
  accepts third-party apps (or the owner asking the addon makers).
- **Next song prepared earlier** (in main since 17 Dec, not yet in a release): an addon-served next song
  is now armed 90 s before its transition (was 15 s), and a better copy found for it is only swapped
  in if it fills its 8 s buffer in time. Arming at 89.8 s was seen working on screen; the swap-ahead
  itself is untested because every addon refused. Confirm once an addon works: the log should show
  `incoming '…' upgraded ahead to FLAC …`.
- **Lossless on slow connections** (1.22.3): the keep-up check for the playing song is in place but
  untested with a working addon. Log lines: `cue 1:` and `arrives slower than it plays`.
- **The emptied source list (16 Dec): outdated report.** The likely path, saving bare defaults after an empty read, was closed in `5fb6d43c` (1.22.2), and saves became
  cut-off-safe in `22b30e02` (1.22.7). The last gap was closed on 25 Dec: a list that
  cannot be read is set aside (`source_configs_unreadable`) before a save writes over it, and its add-ons return once it can be read again.
- **Covers saved more than once: fixed 25 Dec, never released.** A new scan ends the previous `DesktopCoverFinder.keepKnown` pass, and a cover that is neither JPG nor PNG is
  saved as a JPEG instead of being fetched again on every scan.
- **Owner's corrections, 25 Dec 2026:** deleting large Spotify imports and clicks passing through the floating player bar are fixed; no audio dropouts heard in the owner's own
  playback; more memory work waits for a later release.
- **Virtual DAC feature** (planned, not started): see `docs/brio-virtual-dac-plan.md`. Five
  original-design devices inspired by well-known DACs (no real brand names or logos), real knobs
  and switches driving Brio's EQ, and a Home row with "None" first, then the devices.
- Release notes of each version: `docs/releases/`.

## Continue from here (in this order)

1. **Owner:** publish release **v1.22.3** on GitHub (tag already pushed) with
   `Brio-1.22.3-windows-x64-setup.exe` and the notes in `docs/releases/` (add a `brio-v1.22.3.md`
   if missing). Skip publishing 1.22.2; 1.22.3 contains it.
2. **Addons:** ask the addon makers whether third-party apps are allowed again, or find an addon
   that accepts them. When one works, test the next-song preparing (see Open items) and the
   slow-connection check on the hotspot.
3. *(merged into step 2)*
4. **Fix the release workflow** `.github/workflows/desktop-release.yml` so it accepts installers
   named `Brio-…` (it strips a `ReChord-` prefix today, so the check fails harmlessly).
5. **Virtual DAC feature**: build it from `docs/brio-virtual-dac-plan.md`, starting with the Home
   row ("None", then the devices) and one device end to end.

## Useful places in the code

- Playback engine and quality upgrades: `DesktopAudioEngine.kt` (`swapStream`, `cueAtPlayhead`).
- Decode buffer: `DesktopDecodeAhead.kt`. Sources and racing: `DesktopSourceRegistry.kt`,
  `DesktopAddon.kt`, saved list in `DesktopPersistence.sourceConfigs()`.
- Player styles: `DesktopNowPlayingStyle.kt`; Poster/Pulse layout and curved seek line:
  `sharedUi/.../ui/player/AlternateNowPlaying.kt` (`seekArtwork`).
- Pipeline panel: `DesktopAudioPipeline.kt`, `DesktopAudioPipelineUi.kt`.
- Signature cassette, reels, record and the four machines: `DesktopSignature*.kt`, assets in `resources/signature`, Blender
- Signature Console and Analog equalizer: `DesktopConsole*.kt`, assets in `resources/signature/console` and `analogeq`, Blender source `tools/signature/console_layers.py`, report `docs/brio-console-report.md`
- Equalizer presets and profile templates: `DesktopEqualizerPresets.kt` (the numbers), `DesktopPresetMenus.kt` (Modern menus, deleting, settings), `DesktopConsoleMenu.kt` (the same on the console)
- Fader Motion: `DesktopFaderMotion.kt`; it moves only the drawn caps, never a setting
- Brio Connect: `connect/` (page, source states, metered connection, format check, Navidrome, Jamendo). Every source is a `MusicProvider` made in `DesktopSourceRegistry.provider`. Code from a server is never run: `MODULE` and `CUSTOM_MODULE` entries are only kept. Jamendo needs `-Dbrio.experimental=true`. Report: `docs/brio-connect-report.md`
- Performance and UI pass, 26 Dec: `docs/brio-performance-ui-report.md`. Anything that moves asks for frames through `MotionPace.kt` (`awaitBeat`, `pacedFrame`, `rememberPacedLoop(period, moving)`), and asks for none when nothing changes. The window frame is spread from the **bottom** edge in `window_jni.cpp`: any other way brings back Windows' own caption buttons behind Brio's.
- Dropdown menus: `refined/BrioMenu.kt` is the only one to use; `hardware = true` for the keys of a machine
  scripts in `tools/signature`; how it is made and checked is in `docs/brio-signature-report.md`. What makes turning parts
  visible: `sharedUi/.../ui/player/TurningMarks.kt`.
- Downloads: `downloads/` (folders, records, reuse, moving over) and `DesktopDownloadQueue.kt`; see
  `docs/brio-downloads-report.md`. A copy run for testing needs its own `download_folder` setting, or it
  writes into the real Music folder.
- Update checker: `DesktopUpdateChecker.kt` (reads GitHub releases of Dodzminic/Brio).
- Log file: `~/.local/state/rechord/desktop.log`.

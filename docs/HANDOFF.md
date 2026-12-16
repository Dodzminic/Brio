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

1. Install JDK 21, Git, and Visual Studio Build Tools (C++), which the native bridge needs.
2. `git clone https://github.com/Dodzminic/Brio.git` then
   `git remote add origin https://github.com/dabestakoh/ReChord.git` (read only).
3. Run from source: `./gradlew :desktopApp:run`
4. Tests: `./gradlew :desktopApp:test --console=plain -q`
5. Installer: `./gradlew :desktopApp:packageExe` (can take up to ~30 min), then `./gradlew --stop`.
   Output: `desktopApp/build/compose/binaries/main/exe/Brio-X.Y.Z.exe`. Copy it to
   `Brio-X.Y.Z-windows-x64-setup.exe` before uploading (the update checker looks for that ending).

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

## Open items

- **Lossless Bridge on slow connections**: the 1.22.3 check is not yet tested with a real
  Lossless Bridge addon (it was removed from the owner's settings by the bug fixed in 1.22.2 and
  must be added again in Settings → Add a source; it ran locally at 127.0.0.1). Next step: play a
  song that upgrades to FLAC and read `~/.local/state/rechord/desktop.log` for lines starting
  `cue 1:` / `cue 2:` and `arrives slower than it plays`.
- **What emptied the saved source list** is not proven (only that Brio then saved defaults over
  it; that path is now closed).
- **Virtual DAC feature** (planned, not started): see `docs/brio-virtual-dac-plan.md`. Five
  original-design devices inspired by well-known DACs (no real brand names or logos), real knobs
  and switches driving Brio's EQ, and a Home row with "None" first, then the devices.
- Release notes of each version: `docs/releases/`.

## Useful places in the code

- Playback engine and quality upgrades: `DesktopAudioEngine.kt` (`swapStream`, `cueAtPlayhead`).
- Decode buffer: `DesktopDecodeAhead.kt`. Sources and racing: `DesktopSourceRegistry.kt`,
  `DesktopAddon.kt`, saved list in `DesktopPersistence.sourceConfigs()`.
- Player styles: `DesktopNowPlayingStyle.kt`; Poster/Pulse layout and curved seek line:
  `sharedUi/.../ui/player/AlternateNowPlaying.kt` (`seekArtwork`).
- Pipeline panel: `DesktopAudioPipeline.kt`, `DesktopAudioPipelineUi.kt`.
- Update checker: `DesktopUpdateChecker.kt` (reads GitHub releases of Dodzminic/Brio).
- Log file: `~/.local/state/rechord/desktop.log`.

# Brio on iPhone and iPad: trial, handover

28 December 2026. Branch `brio-ios`, on top of `brio-mobile`. Own music only, no accounts, nothing signed, nothing released.

## 1. In short

- The iPhone app **builds on GitHub's free Mac and runs in the iPhone 11 simulator**: all four tests passed on 28 December 2026 (tag `ios-trial-2`, commit `239b35d3`).
- An **unsigned IPA exists and passed its check**. It has never been on a real iPhone.
- **The iPad simulator test has not run yet.** GitHub had no free Mac for it.
- Windows and Android still pass all their tests after the shared code moved.
- No statement about sound, battery, warmth or smoothness on a real iPhone is possible yet.

| Aim | State |
| --- | --- |
| 1. SwiftUI and Kotlin with Brio's design values | Done, built by Xcode |
| 2. Public Apple app as a reference | Read only, credited in `NOTICE`. No screen, icon or name taken |
| 3. Workflow on a free Mac | Written: `.github/workflows/ios-trial.yml`. Ran twice |
| 4. Unsigned ARM64 IPA and its checks | Done: 37 MB, checked by `iosApp/check-ipa.sh` |
| 5. Simulator | iPhone 11: four of four. iPad: still waiting for a Mac |
| 6. Signing and installing from Windows | [brio-iphone-install.md](brio-iphone-install.md). Not tried |
| 7. `brioLooks` really shared | Done: one library for Windows, Android and Apple |
| 8. Local music prototype | Runs in the simulator: see below |

## 2. What the app does

- **Library:** choose files, or put them in Brio's folder with the Files app. Name, artist, album and cover come from the file. A file that cannot be read is left out and counted.
- **Player:** play, pause, next, previous, seek, shuffle, repeat one or all, favorites, play next, add to queue, jump in the queue.
- **Background:** goes on when locked, with lock screen buttons and cover. Stops for a call and when headphones are pulled out.
- **Tone:** bass, mid, treble and six presets, with the same corner frequencies and limits as on Windows.
- **Cassette deck:** the same Signature machine as on Windows and Android, the same code and pictures. The phone lies down for it.
- **iPad:** music and player side by side.

**Not in it:** streaming, sign-in, lyrics, Atmosphere, other machines, gapless, parties, equalizer, languages other than English.

## 3. Where things are

| Place | What |
| --- | --- |
| `iosApp/Sources` | SwiftUI: library, player, tone, queue, cassette page. `Tokens.swift` reads `design/brio-tokens.json` |
| `iosApp/project.yml` | Makes the Xcode project (XcodeGen). Needs iOS 16 or later |
| `iosApp/UITests` | The four simulator tests. Their music is three tones the app makes itself, in test builds only |
| `brioIos` | Kotlin: `BrioApp` (all that Swift sees), `Deck` (sound engine), `LocalFiles`, `SoundSession`, `LockScreen` |
| `shared/.../PlayQueue.kt` | The queue's rules, tested on this PC |
| `brioLooks/src/iosMain` | What differs on Apple devices, `OnIphone.kt` |

Everything of Apple's is behind `-Pbrio.ios=true`. Without it, Windows and Android build as before and fetch nothing new.
With it, Gradle fetches the iPhone compiler once (about 640 MB in `~/.konan`).

## 4. What changed for Windows and Android

- About 15 shared screen files and three rule files moved to the common part, unchanged in what they do.
- `brioLooks/src/main` is now `brioLooks/src/androidMain`. Java-only lines in the machines were replaced by small helpers.
- One old fault repaired on the way: a screen reader read the seek bar's time as program text. It now says the real time.

## 5. Tests

| Part | Result |
| --- | --- |
| `shared` | 258 passed, 8 of them new (queue, small memory) |
| `sharedUi` | 151 passed |
| `desktopApp` (Windows) | 962 passed |
| `app` (Android) | 2,110 passed, 1 skipped: a live lyrics service test that was skipped before too |
| `brioLooks` | 4 passed |
| TV app, Android app | Both compile; the Android app has every file it had before |
| Android 16 simulated phone | Opens with its old data. Cassette and turntable open, play and move. No crash |
| iPhone and simulator Kotlin | Both compile |

In the first run one test failed because it looked in the folder that had moved, and the Android size limit test was skipped because the app was not built yet. Both were run again and pass.
**Not done:** Windows Brio was not opened on screen, only drawn by its tests.

**On the Mac:** the first run built both the app and the IPA; three of four iPhone tests passed, and the fourth pressed a button hidden under the page. The test was wrong, not the app. The second run passed. Its pictures show library, player, queue, tone and cassette deck in Brio's design, with both needles steady at 0 for the steady test tone.

IPA, SHA-256: `9ee4d3939cff95d118930f1ee7af568d4cb61a6308bae2b48bb832f2e279b527`

## 6. The Mac run

Started by hand only. **The "Run workflow" button appears only once the file is on `main`**, and `main` is not to be touched. So until then a tag that begins with `ios-trial-` starts it. That tag starts none of the other workflows.

1. **IPA:** builds without signing and checks: iPhone processor only, iOS 16, background sound, no signature or profile inside, licences and pictures there, only Apple's own libraries, no test tones or private key, SHA-256.
2. **Simulator:** iPhone 11 and iPad. Plays, pauses, goes on to the next song, plays in the background, sets tone, opens and closes the cassette deck, and keeps pictures.

- Runner `macos-26`: standard, free for public repositories. Never `-large` or `-xlarge`.
- No secrets, and the workflow may only read the code.
- **Anyone signed in to GitHub can download the results** for 14 days. They hold no personal data.
- Pushing the branch makes the source public too, which the GPL asks for when the app is handed out.

## 7. Known limits

- A short gap between songs.
- Apple's tone filters were not measured against ours.
- The machine's needles show the sound after Brio's volume. Its spectrum stands still.
- The deck's volume knob is Brio's own level, not the phone's.
- Tags in FLAC files may not all be read; then the file name is used.
- Every file is read again at each start. Fine for hundreds, slow for thousands.
- The deck's Output key opens Apple's list through a detour that was not tried on a device.
- **No bit-perfect claim.** iOS mixes and may convert the sound.

## 8. Needs a real iPhone

Everything in the table "Please try" of the install guide: lock screen, calls, headphones, warmth, smoothness, large text, VoiceOver, your own files. Also Bluetooth, AirPlay and a DAC.

## 9. Next

1. The iPad test, once GitHub has a Mac free.
2. The owner signs and installs, and tries the list.
3. Then decide: gapless and lyrics first, or stop here. The App Store and paid membership stay out.

**Going back:** the branch and folder stand alone. Windows (`brio-community`) and Android (`brio-mobile`) do not know about them.

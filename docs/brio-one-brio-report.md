# One Brio, everywhere: handover

28 December 2026. Branch `brio-ios`, on top of Android 1.23.5. **Nothing released, nothing merged, nothing signed, no server put online.**

## 1. In short

- **iPhone and iPad:** the trial app is now Brio: the pages, players, machines, Studio, Atmosphere and lyrics are the *same code* as on Android and Windows, not copies. Version 0.2.0.
- **Listen Together:** the old party server was **suspended by its owner** (HTTP 503, checked 28 December 2026). Brio's own server works, tested on this PC with Windows, Android and the iPhone's party code.
- **Windows and Android** pass all their tests on this code: 3,526, none failed.
- **The IPA is built** and passed its own check: version 0.2.0, unsigned, for iPhone and iPad.
- **Still open: the last simulator run.** The app was used in the iPhone 11 and iPad (A16) simulators on 28 December 2026 and passed 8 of 10 tests on each. The repairs made after that are in the IPA, but **no simulator has run them**: GitHub had no free Mac in five tries. Section 9 says how to go on.
- Nothing here says anything about sound, warmth, battery or smoothness on a real iPhone.

## 2. What the iPhone and iPad app has

| Area | What |
|---|---|
| Pages | Home, Library, Songs, Albums, Artists, Genres, Folders, Playlists, Favorites, History, Search, Settings. Tabs on a phone, a side bar on wide screens |
| Looks | All seven, light, dark, black, colours from the cover, own colours |
| Players | Classic, Modern, Poster, Vinyl; Signature Cassette, Reel-to-Reel, Turntable; the four whole machines. Signature only, as on Android 1.23.5 |
| Studio, Quick Controls | All six rooms, live previews, own scenes and lyric presets |
| Sound | Bass, mid, treble; parametric equalizer with presets and own tunings; crossfeed; protection against clipping; gapless; sleep timer |
| Pipeline | The six steps of Android 1.23.5, only with what iOS really reports. Never "bit-perfect" |
| Apple's side | Lock screen, Control Center, headset keys, calls, headphones pulled out, Apple's own output list |
| Music | Files and folders from the Files app, tags and covers, FLAC tags, `.lrc` files; your own Navidrome or Subsonic server over https |
| Party | Create, join by code or invite link, host's rights, remove somebody, come back after a restart |

The full comparison: [brio-mobile-parity.md](brio-mobile-parity.md).

## 3. What it does not have, and why

| Missing | Why |
|---|---|
| YouTube Music, Explore, Radio, Google sign-in | They rest on unofficial access with parts made for Android. Not carried to Apple devices |
| DSD files | iOS cannot open them |
| Translated lyrics, automatic lyric timing, moving covers, AutoPlay | Need services the iPhone app does not use. Romanized lyrics are made on the device |
| Adding own songs to a party from an iPhone | Only songs every app can find may enter a party; private files never do. The iPhone plays its own copy of the party's song, or says it has none |
| Hearing a server song while it is still arriving | Apple's engine reads files. The next song is fetched in advance |
| System volume | iOS lets no app set it. Brio's knob is its own level |
| Crossfade between songs, levelling, speed, tag editor, playlist import | Not built in this phase |
| Languages | The pages made for the iPhone are English only; the shared ones are translated |

Metadata Studio, Resolve, impulse responses, the big equalizer console and sending to devices stay on Windows, as you asked.

## 4. Listen Together

- **Protocol:** unchanged, so released ReChord phones can join.
- **Server:** `party-server/`, already in the project. Rooms, codes, invite page, host handover, limits, checked input, tidy-up of empty rooms. Songs from files or private servers are refused by the server itself.
- **New:** the iPhone's party code is part of the server's test.

| Test on this PC | Result |
|---|---|
| Server tests | 36 of 36 |
| Parties between ReChord 1.32.6 as released, Brio for Windows and the iPhone code | 7 of 7 |
| The same with Brio for Android 1.23.5 | 7 of 7 |

They cover joining, play, pause, jump, next, queue, host-only, removing somebody, the host leaving, a server restart, a room that is gone, and a song the iPhone does not have.
For the iPhone, Apple's network code and player were replaced by stand-ins; the rest is the app's own.

**Put it online:** needs your yes. Steps in [brio-party-server-online.md](brio-party-server-online.md), section 6. Free.

## 5. Tests

| Part | Result |
|---|---|
| `shared` | 274 passed |
| `sharedUi` | 156 passed |
| `brioLooks` | 8 passed |
| Windows | 964 passed |
| Android | 2,124, none failed; 1 skipped as always: a live lyrics service |
| TV app | Compiles |
| Android on the simulated phone | Opens with its old data; players, Quick Controls, Studio's rooms, Atmosphere, Modern and lyrics seen. No crash |
| Windows on screen | **Not opened.** Its pages were drawn by its tests only |
| iPhone 11 and iPad simulators, first run | 8 of 10 on each. **Pausing:** the app was right, the test too hasty; its recording shows the song standing still. **Changing the player during a song: open**; the test ran out of song or could not reach a key, so it proved nothing. Both tests are rewritten, and two are new |
| The same after the repairs, now 12 tests | **Not run.** No free Mac in five tries, 19:41 to 22:06 on 28 December 2026 |

One fault was found by the party test and repaired: the iPhone did not understand the link behind the invite page's button.

## 6. Files

| File | State |
|---|---|
| **IPA 0.2.0**, from commit `1da8426d` | `iosApp/build/trial-8/Brio-iphone-trial-unsigned.ipa`, SHA-256 `5e83b4c65e8151dee876b9b77e5cbef18c8600da0c1500180f19f8d3d6952cb1`. Not tried on a real device |
| The small trial app before it, kept | `iosApp/build/trial-2/Brio-iphone-trial-unsigned.ipa`, SHA-256 `9ee4d3939cff95d118930f1ee7af568d4cb61a6308bae2b48bb832f2e279b527` |
| Android 1.23.5 | `Brio-mobile/app/build/private-1.23.5/Brio-Preview-1.23.5-arm64-test.apk`, SHA-256 `93e73a7ffaaee394f1783976ae9b123f914db0be583f9c6f1f5e3e34d4dddec4` |

Branches: `brio-ios` (this), `brio-mobile` at `bf097872` (Android 1.23.5, untouched), `brio-community` (Windows 1.23.3, untouched).

Android stays at 1.23.5 and Windows at 1.23.3: neither client had to change for parties, so there is no new APK or installer.

## 7. Where things are in the code

| Place | What |
|---|---|
| `brioIos` | The iPhone app in Kotlin: pages, player, party, sound engine, lock screen |
| `brioLooks` | Players, machines, Studio, Atmosphere, lyrics. `common` for all, `touch` for Android and iPhone, `skia` for Windows and iPhone |
| `iosApp` | The thin Swift host, its simulator tests, the IPA check |
| `party-server` | The server and its tests |

Without `-Pbrio.ios=true`, Windows and Android build as before.

## 8. Please try on real devices

The list for the iPhone is in the [install guide](brio-iphone-install.md), section 6. The most telling ones: 10 minutes locked, a call, headphones out, a whole machine for 5 minutes, a party with the PC.

## 9. Going on with the Mac work

Only the simulator tests are left. Runs: <https://github.com/Dodzminic/Brio/actions/workflows/ios-trial.yml>. The one to repeat: [run 52286729396](https://github.com/Dodzminic/Brio/actions/runs/52286729396).

Both simulator jobs ended with "The job was not acquired by Runner": GitHub had no free Mac within 15 minutes. It says nothing about the code. Try some hours later:

1. Open the run and press **Re-run jobs > Re-run failed jobs**. This works for 30 days. Or in a terminal: `gh run rerun 52286729396 --failed -R Dodzminic/Brio`. The finished IPA is not built again.
2. For newer code: push `brio-ios`, then a new tag, `ios-trial-10` for everything or `ios-trial-10-ipa` for the IPA alone. The IPA recipe now uses another type of Mac (`macos-15-intel`), because the old one can freeze. That recipe has **not run yet**: it never got a Mac.
3. Green: look at the pictures in `pictures-iPhone-11` and `pictures-iPad-A16`, first Modern with a cover, lyrics, queue and pipeline. They are kept for 14 days.
4. Red: the log's last lines name the test, and the pictures hold its screen recording.

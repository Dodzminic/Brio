# Brio on Android, phase 2: the real app

27 December 2026. Branch `brio-mobile`. The plan is in [brio-android-phase-2-plan.md](brio-android-phase-2-plan.md). Nothing is published, nothing is merged, and the party server was not touched.

## 1. The answer in short

- **Brio is now a real Android app**, not a trial: its own name, icon and app id, with Lyrical, Atmosphere, the machines and Brio's players in the real player with real songs.
- **It is not ready for release.** All of this was seen on simulated devices only. Section 7 lists what needs a real tablet or phone.
- **The two failing Android tests are fixed**, and so are the crash risks that were found.

## 2. What was built

| Part | What it does now |
|---|---|
| Identity | "Brio" (test copies: "Brio Preview"), Brio's cube as icon, id `io.github.dodzminic.brio`. It installs beside ReChord. Credits to ReChord stay in the app and in `NOTICE`. |
| Updates | Looks only at Brio's own releases, for a file whose name starts with `Brio-` and ends in `.apk`. No such file exists yet, so nothing is offered. ReChord's updates are gone. |
| Signing | Prepared, with no key. Steps in [brio-android-signing.md](brio-android-signing.md). Only the owner makes and keeps the key. |
| Lyrical, Atmosphere, machines | One shared folder, `brioLooks/common`, is built by both Windows and Android. There is no second copy to keep in step. |
| Where to find it | In the player: ⋮, "Now Playing layout", "Brio looks". Also Settings, Appearance, "Brio looks". |
| Tablets | Pages, settings and the first-start pages no longer stretch over the whole width. A tablet's own speaker is no longer called a phone speaker. |
| Audio report | Shows what Android reports and never says bit-perfect for the normal path. It also stays correct when the next song starts without a gap. |
| Interruptions | Pulling out a headphone cable now pauses the music, as Bluetooth already did. |
| Streaming | Wi-Fi is kept awake while music streams with the screen off. |
| Sound output page | Opens even if the Bluetooth permission was refused, because the audio report is behind it. Before, the button did nothing after two refusals. |
| Welcome and sign-in | New, in Brio's own design: [brio-mobile-welcome-report.md](brio-mobile-welcome-report.md) |
| Resting | Decoration comes to rest after eight seconds, and the card on Home stands still. With battery saver on, movement is drawn half as often. |

## 3. The two failing tests

1. **Lyric search.** The test expected the old way of searching. It now checks what the app does on purpose since 14 December, as the Windows test does.
2. **One very large part of the player.** It was over the project's own size limit. It was split, not the limit raised.

## 4. Crash and data risks fixed

| Risk | Fix |
|---|---|
| An error inside a listening party could close the app | Caught; the party ends or reconnects instead |
| A dropped Discord connection could close the app | Caught |
| Poster lyrics on a page with no room could close the app | Sizes are checked first |
| **One damaged saved playlist hid all the others, and the next save then erased them** | The good ones load. The unreadable text is kept in a safe place before anything new is saved |
| **Writing song details could leave the song file empty if it was interrupted** | The original steps aside or is put back. A complete copy is always kept |

The first three guards follow later ReChord work. The last two were written for Brio.

## 5. Listening parties

Brio's Android party code and Brio for Windows were run together on a server on this PC, never the online one:

| Case | Result |
|---|---|
| Android hosts, Android joins | Works |
| Android hosts, Windows joins | Works |
| Windows hosts, Android joins | Works |
| The server restarts in the middle | Both come back by themselves to the same song |

The test copy ("Brio Preview") accepts both ways in [brio-tablet-party-guide.md](brio-tablet-party-guide.md). The final app will accept only encrypted servers (`https`), so the "own PC" way (`http`) will not work with it. That is how the app already was; newer ReChord versions allow `http` for addresses in your own home. The default address is unchanged.

## 6. What was measured and checked

Everything here is from **simulated** devices on this PC, with the optimised build. The numbers show which screens are heavy and that nothing runs away. They do not predict a real tablet.

"Processor" is the share of one core. Every value is one measurement of 8 seconds.

**Simulated tablet, music playing:**

| Screen | Pictures per second | Processor | Memory |
|---|---|---|---|
| Original machine | about 60 | 57 % | 173 MB |
| Signature machine | about 60 | 39 % | 239 MB |
| Atmosphere with lyrics | about 60 | 60 % | 218 MB |
| Standard player | 42 | 27 % | 222 MB |
| Lyrical, Fade / Echo | about 60 | 31 % / 34 % | 263 / 244 MB |
| Library, nothing moving | 0 | 0 to 3 % | not noted |
| In the background | 0 | 3 to 7 % | 220 to 245 MB |

**Simulated phone, same song, battery saver off and on:**

| Screen | Off | On |
|---|---|---|
| Original cassette machine | 56 per second, 99 % | 32 per second, 54 % |
| Atmosphere with lyrics | 53 per second, 73 % | 31 per second, 64 % |

**Home standing still** drew 60 pictures a second at 32 % on the tablet. With the resting card it drew 18 at 15 % on the phone; the new card does not move at all. The devices differ, so read this as a direction, not as an exact gain.

**Seen on screen:**

| Device | Seen |
|---|---|
| Tablet, Android 16, lying and upright | Welcome, local music, Brio looks, cassette, reel-to-reel and turntable, their machines, Atmosphere, Lyrical, audio report, end of Settings |
| Phone, Android 16, both ways round | The same main path; the machine lies down by itself |
| Phone, Android 11 | Welcome, Google's page, turning, Home |
| Very small phone (320 points wide) and half a screen | Everything can be reached. The cassette sits slightly under the buttons, and the "Local Music" tab label loses its edges |

**Tests:** 3,438 run on 27 December 2026 (Android 2,110, Brio's looks 4, shared 400, Windows 924). None failed, one was skipped. Two more tests about saved playlists ran on the simulated phone itself and passed.

## 7. What only a real device can show

Please do not read a tick in this report as a tick here. None of these were tested.

| To check | Why it stays open |
|---|---|
| Real speed, heat and battery | A simulated device uses this PC's graphics card and processor |
| Whether the sound is clean, for hours, with the screen off | No sound can be judged on a simulated device |
| Pulling out a headphone cable | Tested in code only |
| Bluetooth headphones: buttons, lost connection, a call | Needs the headphones |
| USB sound devices | Needs the device. ReChord has many later repairs here that Brio does not have yet |
| A real phone call and an alarm during music | Only a simulated call was tried: it paused and went on by itself |
| Streaming on Wi-Fi with the screen off for a long time | A simulated device has no real Wi-Fi radio |
| How the maker's Android treats apps in the background | Samsung, Xiaomi and others each have their own rules |
| Fonts, brightness and touch on the real screen | Can only be judged by hand and eye |
| A listening party between the tablet and the PC | The guide is ready: [brio-tablet-party-guide.md](brio-tablet-party-guide.md) |

## 8. Known limits

- **With crossfade on,** the audio report says "Checking" after a song change until the next full start.
- **Sliders and your own scenes** in Atmosphere are on Windows only.
- **The TV and watch apps** still carry ReChord's name and id. They must not be given out as they are.
- **Switching between dark and light** (by hand, at sunset, or by battery saver) closes the open player. The music plays on.
- **Google Drive backup** needs Brio's own registration with Google before it can work.
- **Usage counting:** the code for ReChord's anonymous count is still there, but Brio's copy has no address for it, so nothing is sent.
- **ReChord has moved on.** Brio's Android code comes from ReChord 1.21.2. ReChord is at 1.32.6, 207 changes later, among them many repairs for USB sound devices. Taking them over is a job of its own.
- **ReChord's author** should be asked before any public Android Brio.

## 9. What also changed on Windows

- The shared logo still showed ReChord's mark in one place. It is Brio's cube now.
- The guards for poster lyrics and Discord, and small layout repairs in the machines and players, are in shared code.

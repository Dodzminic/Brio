# Brio desktop: release readiness, 26 December 2026

**In short: the private release candidate 1.22.24 is built and checked. No known crash or blocking bug is left in it.** The owner did
the final test (part 12) and approved the public release on 26 Dec 2026. The older 1.22.23 does **not** have the fixes below, one of which stops a crash.

## 1. Version and commit

| | |
|---|---|
| Public version | 1.22.10 |
| Installed by the owner | 1.22.23, private, built from `eee98144` |
| Candidate | **1.22.24**, private; branch `brio-refined`, code at `eb642fdf` plus the version number; on this PC only |
| Version in `build.gradle.kts` | 24 |
| Installer | `desktopApp/build/installer-1.22.24/Brio-1.22.24-windows-x64-setup.exe`, 339,883,008 bytes, unsigned |
| SHA-256 | `6e7725784433dc0b827d885c7fa24ad969b0346f54d1e3d16a4573e8abbb5c00` |

Most of part 2 was checked in the built app of 1.22.23, the rest in the candidate, started from its program files before its installer was built. The installer check is in part 9.

## 2. Completed verification

All in separate test copies with their own settings, muted, on this one PC. The owner's Brio, music and settings were not used.

| Area | Result |
|---|---|
| First start, restart, search, play, pause, seek, next, previous, shuffle, repeat, like, history, queue | Work |
| Playlists: make, add, rename, delete, kept after a restart; 3,000 songs deleted smoothly | Work |
| Lyrics and translation (a Spanish song, live) | Work |
| Mini player, Hide volume bar, playing through all five workspaces | Work; switching never restarted a song |
| Update from public 1.22.10 settings | Every setting kept |
| 44.1 to 192 kHz in Shared mode; 44.1 and 48 kHz in Exclusive | Work. The test device cannot do 88.2 and 96 in Exclusive; Brio said so and used Shared |
| WAV, FLAC, DSD64 to DSD256 as PCM, Pure Mode | Play; no wrong Hi-Res or bit-perfect claim seen |
| Metadata: edit and undo (file identical again), organize and undo, duplicates; Resolve: a real link, a real lookup | Work, on temporary files |
| All seven player styles, all four machines in Hardware Mode | Work |
| Modern, Analog and Console: presets, copy, delete, A and B, bypass, templates, own window, full screen, all motions | Work |
| Downloads: a real song; stopped by force and finished on the next try with nothing left over | Work |
| Seven looks, Efficiency, reduced motion, 100 to 200 %, small to large windows | Draw well |

Brio Connect:

| | Result |
|---|---|
| **Mock servers on this PC** | A good, a refusing and a busy add-on and a wrong Navidrome password each show the right words. A false "24-bit/192 kHz" claim was shown as Lossless only. No request went to the refusing or busy one while resting. No password in the log |
| **Live services** | YouTube Music, lyrics, translation, MusicBrainz and Apple's catalogue answered. No real add-on upgrade and no real Navidrome server |
| Old module entries | Kept, explained, never run |
| Jamendo | Hidden, as agreed |

## 3. Confirmed bugs, all fixed

| Weight | Bug | In 1.22.23? |
|---|---|---|
| **Critical** | Brio closed when a song at a higher sample rate began while the Console or Analog face was open with Fader Motion on Reactive, Wave or Pulse | Yes |
| **Major** | A song picked just as another ended could be skipped (14 of 14 tries in a stress test, now 0 of 14) | Yes |
| Minor | Song menus in the queue opened in the wrong place | Yes |
| Minor | Scroll bars lay on the rows on the equalizer, output, analysis, device and account pages | Yes |
| Minor | WAV songs showed "PCM_S16LE" or "RAW"; "1 copies"; an old undo message on Organize; a clipped tab name in a narrow window | Yes |

Commits: `5f3bc0d2`, `dc59540e`, `0b13d0da`, `eb642fdf`.

## 4. Automated tests

Complete suite after the last code change, every group really run again, nothing taken from an earlier run:
**1,277 tests, 0 failed, 0 skipped** (881 desktop, 246 shared, 150 shared UI). Three are new and guard the crash, the skipped song and the menu.

## 5. Manual results

Everything in part 2 was done by an assistant driving test copies, and judged from pictures and logs.
**Nobody has listened to this candidate.** The owner's own checks so far: 1.22.23 installs.

## 6. Performance

Candidate against public 1.22.10, four starts each in turn, middle values:

| | 1.22.10 | Candidate |
|---|---|---|
| Start to window | 2.82 s | 2.34 s |
| Doing nothing: CPU of one core / graphics | 41 % / 44 % | 3 % / 0 % |
| Playing: CPU of one core / graphics | 68 % / 49 % | 19 % / 12 % |
| Memory, doing nothing / playing | 659 / 726 MB | 644 / 718 MB |

- **Memory is about the same.** The difference is smaller than between two starts.
- 24 minutes of playing with 50 workspace changes: no dropouts; memory 752 to 801 MB, level for the last ten minutes; threads fell from 169 to 111.
- Dropouts were logged only in a torture test with songs shorter than a second, changed several times a second.
- Machine changes, the Console and 5,000 songs were measured earlier the same day: `brio-performance-ui-report.md`.
- Not measured: a start after a reboot, hours of playing, other PCs.

## 7. Known limitations

- Brio is not signed, so Windows shows an unknown publisher and asks for permission.
- If an update fails halfway, Brio must be installed again. Settings are kept.
- A list of unfinished downloads is forgotten when Brio closes; asking for it again goes on from there.
- Module sources no longer work, on purpose.
- Some new wording is in English only.
- After deleting a preset, its name stays on the button while its sound is still in use. "Saved in 1 file" stays after an undo made from History. The right-click menu of text boxes is white.
- Lyrics come from other services and can belong to another version: "Despacito" got the words of its English remix.
- After a release is published, the "Desktop release" check on GitHub fails because it expects another file name. Harmless.

## 8. Not verified

| Needs | What |
|---|---|
| Ears | Popping, gapless joins, crossfade, preset changes, headroom, ReplayGain, crossfeed |
| A USB DAC | Bit-perfect output, Exclusive above 48 kHz, DSD. **DoP stays off by default and unverified** |
| Real devices | Unplugging a device while playing, Bluetooth, media keys, the tray menu, a USB stick, a network folder, a car unit |
| Real accounts | YouTube Music and Spotify sign-in, a Navidrome server, an add-on that accepts Brio, a metered connection |
| Other PCs | 4 or 8 GB, Windows 10, other graphics |
| Other programs | Equalizer APO and Peace |

## 9. Release blockers

- **In the code: none known.**
- **Before publishing:** the owner's final test, and the owner's yes for merging and tagging.

**The installer 1.22.24 (26 Dec 2026).** Both real packages, 1.22.23 and 1.22.24, were given another name, IDs and folder, so they could not touch the owner's Brio, and then really installed.

| Check | Result |
|---|---|
| Version, and the same product line as 1.22.23, so it updates it | Yes |
| Files inside | 328, as in 1.22.23; the same list of Windows libraries and artwork |
| Installed files against the build | Identical, except the packager's own marker file |
| Update from 1.22.23 to 1.22.24 | 8 seconds; found the old folder itself; one entry left; no old files left |
| Kept | All 209 stored settings values; playlists, 200 likes, a download, a preset, a listening profile, player looks, 3 add-ons |
| After the update | Opens in 3 seconds; the same pages; the downloaded song plays |
| Uninstall | Program files gone; settings, downloads and history untouched |
| The owner's own Brio, before and after | Unchanged: files, entry, shortcut, settings |

Not tested this time: the setup windows and the Windows permission question (the test ran silently), updating while Brio is open, and drives other than C:. These were
tested earlier (`brio-reliability-report.md`), and the installer script has not changed since. The upgrade from public 1.22.10 was tested with its settings, not by running the installer.

**"Unknown Album" (noted in the website project): fixed** in `4669cbf8`. Files that name the album artist before the album lost their album. A test covers that order, and older scans are read again once.

| Weight | Open now |
|---|---|
| Critical | none known |
| Major | none known |
| Minor | the last points of part 7 |
| Deferred improvement | more memory work, audio fingerprints, ASIO and native DSD, translations of new wording |
| Needs hardware or a person | part 8 |

## 10. Recommended version

**1.22.24.** It must be higher than 1.22.23, or the owner's own Brio would not be updated by it.

## 11. Draft release notes

[releases/brio-v1.22.24.md](releases/brio-v1.22.24.md), everything since 1.22.10.

## 12. Owner's final checklist

After installing 1.22.24 over the present Brio:

1. Open Brio. Are your playlists, likes, sources and settings all there?
2. Play a normal song, a Lossless one and one of your own files. Any popping, silence or stutter?
3. Skip through ten songs quickly, and pick one just as another ends. Does the right one play?
4. Play two songs of one album back to back. Is there a gap?
5. Turn WASAPI Exclusive on and off while playing. Does the sound come back each time?
6. Open the Signature Console, set MOTION to Reactive, and play songs of different quality. It must not close.
7. Change three presets while playing. Any click or jump in volume?
8. Click through all five workspaces while music plays.
9. Look at the cassette, reels, turntable and boombox. Do you like them?
10. Minimize Brio, use the mini player, the tray icon and your keyboard's media keys.
11. Download a song and a small playlist, and look in the folders.
12. Unplug your headphones while playing.
13. Close Brio, restart the PC, and open it again.

If you have a USB DAC: Pure Mode with a Hi-Res song. Leave DoP off unless the DAC's manual names it.

## 13. Roadmap A

**Development finished; release not done.** Left: build 1.22.24, the owner's test, then merge, tag and publish, each on the owner's word.

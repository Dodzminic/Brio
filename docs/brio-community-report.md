# Brio 1.23.3, community requests: handover

28 December 2026. Private work, nothing published, merged or deployed. Backed up to the fork on 28 December with the owner's approval.
Installed Brio, its settings, music and playlists were not touched: every test copy had its own profile and volume 0.

## 1. In short

- **Everything the community asked for works on Windows**, and tone control and in-player settings work on Android too.
- **All automatic tests pass:** 3,478 on the final Android branch, which contains all Windows code too. 0 failed, 1 skipped.
- **Not ready for the public yet.** Real USB drives and music players, listening by ear, a real Android device and Google sign-in on Android still need you. The list is in section 9.

## 2. The requests

| Request | State | Where |
| --- | --- | --- |
| Library as a table: 18 columns, sorting, moving, resizing, hiding | **Done** (Refined and Studio looks) | Local Music, Songs, **Table** |
| Pick many songs, with count, time and size | **Done** on Windows. Android already had it: hold a song | Local Music, Songs |
| Copy music to a device | **Done** for everything with a drive letter or folder | Right-click, **Send to device** |
| Players without a drive letter (MTP) | **Not built.** Needs Windows' separate device interface and real players to test | |
| Change everything from inside the player | **Done** | Windows: More, **Quick controls**. Android: hold the player, or its menu, **Now Playing layout** |
| Bass, mid, treble | **Done** on both | Windows: Equalizer, **Simple**. Android: the same |
| News from ReChord | **Audited**, three small fixes taken | [audit](brio-upstream-v1.32.7-audit.md) |
| iPhone and iPad | **Studied**, nothing built | [study](brio-ios-feasibility.md) |

| | |
| --- | --- |
| ![Library table](screenshots/1.23.3/library-table.jpg) | ![Quick controls](screenshots/1.23.3/quick-controls-player.jpg) |
| ![Tone control](screenshots/1.23.3/tone-control.jpg) | ![Copy finished](screenshots/1.23.3/send-to-device-done.jpg) |
| ![Android sound page](screenshots/1.23.3/android-sound.jpg) | ![Android selection](screenshots/1.23.3/android-selection.jpg) |

The Windows pictures are drawn by the tests with made-up songs.

## 3. Choices I made for you

1. **Only your own files are sent to a device.** Songs Brio downloaded from a streaming service are left out and the window says so. The Downloads page has no Send button.
2. **Tone control plays instead of the equalizer**, never on top of it. Turning it on remembers which equalizer you had.
3. **The table is in Refined and Studio only.** The Original look is unchanged.
4. **Quick controls uses the settings that exist.** There is no second copy of any setting.
5. **Android got no separate Quick controls window.** Its picker already did most of it; it gained a **Sound** page.
6. **The number is 1.23.3**, because you have 1.23.2 and Windows only updates upwards.

## 4. Sound

| | |
| --- | --- |
| Knobs | -6 to +6 dB in steps of 0.5 |
| Bass, mid, treble | Shelf at 110 Hz, wide bell at 1 kHz, shelf at 7 kHz |
| Measured, bass +6 | 20 Hz +5.9, 60 Hz +5.1, 110 Hz +3.0, 1 kHz 0.0 dB |
| Measured, mid +6 | 250 Hz +1.2, 500 Hz +3.5, 1 kHz +6.0, 10 kHz +0.2 dB |
| Measured, treble +6 | 1 kHz 0.0, 7 kHz +3.0, 10 kHz +4.6, 16 kHz +5.8 dB |
| Against distortion | The song is turned down first by as much as the highest boost |
| At neutral | The stage is off and the samples are the same, bit by bit |
| Pure Mode | Bypasses it, as it does the equalizer |
| Added delay | None |

- **An older fault was found and fixed:** the equalizer's filters did not start from zero, which could make a very small tick when switched on.
- The Audio Pipeline names the tone values, and no longer calls the sound bit-exact while they are active. On Android it used to name the wrong preset; that is fixed.
- **ASIO is not in Brio.** So there was nothing to protect or test there.
- **Nobody has listened yet**, and no DAC was connected.

## 5. Sending music

- Each song is written to a temporary file, read back, compared with the original by checksum, and only then given its name. "Same as its original" is shown only when that happened.
- Songs that are there already: skip (preset), keep both, or replace. Replace is never the preset.
- Tested automatically: names Windows refuses, drives with a 4 GB limit, a full drive, a drive that vanishes, cancelling, copying into its own folder, a read-only card, changed songs. FLAC, WAV, MP3, AAC and DSD test files stay the same byte for byte.
- On screen, into a normal folder: 4 songs copied, checksums the same, originals unchanged; a second time it said "4 songs already there".
- **Limits:** no `.lrc` or `.cue` files are taken along. If Brio is closed in the middle of a copy, the unfinished part file is removed the next time you copy into that folder. No real USB stick, card or music player was used.

## 6. Stability and speed

Conditions: this PC, test copies from the build folder (not the installed app, so only the comparison counts), muted, 21 test songs, one copy at a time, same steps. The PC may have been locked during part of it.

| | 1.23.2 | 1.23.3 |
| --- | --- | --- |
| Playing, Home | 708 MB | 651 MB |
| After 21 changes of player | 784 MB | 784 MB |
| After 42 changes | 794 MB | 790 MB |
| Player closed again | 791 MB | 783 MB |
| Java memory in use after 42 changes | 60 MB | 61 MB |
| Sound dropouts, errors | 0, 0 | 0, 0 |

- **No growth, no difference.** Your 517 and 325 MB from Task Manager are another kind of number and cannot be compared with these.
- Table with 50,000 songs: sorting 61 ms; while scrolling, half of the frames took under 10 ms and 95 of 100 under 14 ms.
- Changing through ten players and machines while a song played: it never restarted, and the sound output was not opened again.
- **Blank window:** could not be made to happen in 4 tries with this build. The cause is still unknown, so it is **still open**.
- Not measured this time: processor and graphics load, battery, a whole night of playing.

## 7. Parties

Nothing in the party code or server changed. On this PC only: server tests 36 of 36; Windows and Android together 4 of 4 (each hosting for the other, and coming back after a server restart). The online test copy and the default address were not touched. An unmodified ReChord on a real phone, and sync by ear, are still open.

## 8. Tests

| Part | Windows branch | Android branch |
| --- | --- | --- |
| Android app | | 2,111 (1 skipped) |
| Shared looks | | 4 |
| Shared code | 246 | 250 |
| Shared screens | 150 | 151 |
| Windows app | 961, then 1 new one | 962 |
| **Failed** | **0** | **0** |
| **Total** | **1,358** | **3,478** |

- The skipped one asks the Genius website for real lyrics. It needs the internet and was already skipped before this work.
- No test was removed or made easier.
- The last Windows test (4 GB limit and free space of a drive) was written after the full Windows run and passed on its own; the full Android-branch run contains it.
- Party server: 36 of 36, and 4 of 4 between the real apps' party code.
- The TV app was only compiled, not opened.

The Android test file itself, installed over 1.23.2 on a simulated phone: updated, kept its data, found the songs, played, knobs worked, no crash. My first APK was refused by Android because of a wrong build option. It was replaced, and the guide now warns about it.


Update and going back, with throwaway profiles: 1.23.2, then 1.23.3, then 1.23.2 again, then 1.23.3. No errors, and no saved setting changed. The older version leaves the tone control's setting alone, so it is there again after updating. This was done with the program files, **not** by running the installer, because that would touch your installed Brio.

Checked on simulated Android phones: normal, 320 dp narrow, large text, sideways, light theme, tablet size, saved after restart, no crash in the log.

## 9. What only you can test

**Windows**
- [ ] Copy an album to your real USB stick, card or player, and play it there
- [ ] Pull the stick out during a copy. Brio should say so, and your music on the PC stays as it is
- [ ] Turn the three knobs slowly with good headphones: no clicks, no sudden loudness
- [ ] The same in Exclusive mode with your DAC
- [ ] Folders on several drives, one unplugged, one in OneDrive
- [ ] A second screen: move Brio there, unplug it

**Android**
- [ ] Install the test app, sign in with Google
- [ ] Play with the screen off for an evening; a call; headphones out; Bluetooth
- [ ] The knobs by ear
- [ ] A party with Windows, by ear

## 10. Safety and privacy

- No new network address, no new account, no new paid part, no new library.
- Sending refuses to write outside the chosen folder and never deletes or changes an original.
- Android: the sign-in data of the built-in web page is now kept out of the phone's automatic backup.
- Checked before saving: no names, personal paths, keys or the test server's address in the new files.

## 11. Files

| File | Size | SHA-256 |
| --- | --- | --- |
| Windows installer: `Brio/desktopApp/build/installer-1.23.3/Brio-1.23.3-windows-x64-setup.exe` | 342 MB | `874bd344b6be43a3e3679f0db80bfc73dcaee8c6a9a29c8e9e6d14fa3479cd8e` |
| Android test app: `Brio-mobile/app/build/private-1.23.3/Brio-Preview-1.23.3-arm64-test.apk` | 110 MB | `ce57f71ed37ff215f4341fee14804c00ec96b6c9baa80f22139c4229e7799045` |

- All 11 older installers are still there.
- The installer has no paid signature, as before, so Windows may warn.
- The Android file is for 64-bit ARM phones and tablets. It is signed with this PC's free **test** key, installs as "Brio Preview" beside other apps, and is not for the public.
- Both are in build folders: running Gradle `clean` would delete them. Copy them somewhere safe if you want to keep them for long.


Install, update and going back: [brio-maintenance.md, section 7](brio-maintenance.md). Draft release notes: [brio-v1.23.3.md](releases/brio-v1.23.3.md).

## 12. Branches

| Folder | Branch | Last commit |
| --- | --- | --- |
| `Brio` | `brio-community` | code `a8212f65
`, then this report |
| `Brio-mobile` | `brio-mobile` | code `1dcce4e2
`, then this report |

On your fork, `brio-mobile` is still at `22b7ad32` and `brio-atmosphere` as before. All newer commits are **only on this PC** until you say push.

## 13. What next

1. Your tests above, Windows first.
2. The four questions in the [audit](brio-upstream-v1.32.7-audit.md#questions-for-the-owner).
3. Small Android fixes from ReChord, one at a time (first group in the audit).
4. ReChord's USB and DAC group, together, with a real DAC. It contains protection against sudden loud output.
5. Players without a drive letter, if people ask for them again.
6. The small free iPhone trial, if you want it.

**To go on with development:** read [HANDOFF.md](HANDOFF.md), then this page, then [brio-maintenance.md](brio-maintenance.md). New Android words in 19 languages were translated by me and not read by native speakers.

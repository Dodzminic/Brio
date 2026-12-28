# Brio on Android: the desktop experience, 1.23.5 test build

28 December 2026, branch `brio-mobile`. Every PC feature and its state: [brio-mobile-parity.md](brio-mobile-parity.md). Not released.

## New in 1.23.5

The owner tried 1.23.4 on a real Honor Pad 10 Pro: it works well. Then four refinements were asked for:

- **Modern** has the PC's layout: the cover runs edge to edge and melts into the album's colour, with title, lyrics, controls and quality beside it (lying) or below it (upright).
- **Signature machines only.** The other looks stay on Windows. No page asks "Original or Signature" any more; older choices, also from a backup, become Signature and keep their finish.
- **Audio Pipeline** is drawn with the PC's own parts. The readings are the ones Android already had. What Android does not tell still says "Not reported".
- Studio, Quick Controls and Atmosphere show only what fits the chosen machine.

**Checked:** 258 focused tests, no failures; Windows' own pipeline drawing test, 3 of 3; iPhone and TV compile. Seen on the simulated tablet and phone, upright and lying: Modern, pipeline (also with text at 150%), all four machines, finishes after a restart, an update from 1.23.4 with old choices, and a real backup file full of old choices.

**Not checked:** this version on a real device, the pipeline with a USB DAC or Bluetooth, Modern with a moving cover, and very narrow phones (320 to 360 dp). The full test run in section 3 is 1.23.4's.

**Pictures:** [tablet](screenshots/1.23.5-android/tablet-modern-pipeline.jpg), [tablet upright](screenshots/1.23.5-android/tablet-upright-modern.jpg), [phone](screenshots/1.23.5-android/phone-pipeline-machines.jpg).

## 1. The answer in short

- The app now wears Brio's own look on every page, in seven looks, and has **Brio Studio** with live previews, **Quick Controls** over every player, and the machines (1.23.4 had all eight looks, 1.23.5 the four Signature ones).
- The machines turn evenly on every screen speed, as on the PC.
- The PC's **parametric equalizer and crossfeed** are in, with an honest fidelity score.
- **Home, Library and Local Music are laid out as on the PC**: heading at the left, fact cards, compact places, songs at once. The Original look keeps the old pages.
- Tablets have Brio's side strip, a sortable song table and side panels.
- The lock screen has sharper covers, Like and Repeat.
- Explore, Radio and Search have Brio's colours and type, but still the phone app's layout.
- **Still only on the PC:** Metadata Studio, Resolve, impulse response, listening profiles, the equalizer's fader console, sending to devices.
- **Everything was seen on simulated devices only.** Section 6 is what your tablet has to show.

## 2. Movement: what was wrong

The parts were drawn on the beat of a timer, set to one screen speed. Phones and tablets change their screen speed by themselves (60, 90, 120, 144 Hz), so the timer fell in and out of step, and an even turn was seen to stumble. Now Brio counts the screen's own pictures: every one at 60 and 90 Hz, every second one at 120 and 144. How far a reel or record has turned always came from the time and the song's place, as on the PC, so directions and speeds are the PC's own.

## 3. Tests (1.23.4)

| Part | Tests | Result |
|---|---|---|
| Android app | 2,124 | all passed, 1 skipped |
| Windows app | 964 | 960 passed in the full run, the other 4 when run again alone, see below |
| Shared logic | 259 | all passed |
| Shared screens | 153 | all passed |
| Brio's looks on Android | 7 | all passed |

The four failed while the PC was busy with other programs. Three of them measure time: a sound calculation, scrolling through 50,000 songs, and an answer within 20 seconds. The fourth changes between two sample rates while playing. Their four groups were then run one after the other on a quiet PC: all 47 tests passed. No test was changed. The limit for very large screens (DEX registers) was run on its own and passed, and the TV app still compiles.


## 4. Speed

Measured on 28 December 2026 with the optimised build on the simulated tablet (2560 x 1600, Android 16, lying down), 8 seconds each, on a PC with other programs open. **A simulated tablet draws much slower than a real one. These numbers show the direction only.** 100% is one processor core.

| Situation | Pictures per second | Processor | Memory |
|---|---|---|---|
| Local Music open, nothing moving | 0 (nothing to draw) | 0% | 210 MB |
| Signature cassette playing | 61 | 83% | 257 MB |
| Cassette with lyrics beside it | 62 | 82% | 259 MB |
| Music playing, Brio in the background | 0 | 2% | 266 MB |

Did the new pages slow scrolling down? Old and new version, same movements, two rounds each:

| Scrolling | 1.23.3 | 1.23.4 |
|---|---|---|
| Local Music | 33 to 36 per second, 22 to 24%, 179 to 190 MB | 33 to 34 per second, 22 to 23%, 175 to 178 MB |
| Home | 39 to 40 per second, 27 to 28%, 195 to 198 MB | 36 to 39 per second, 29 to 31%, 203 to 204 MB |

So practically the same; both were measured with the music stopped. **With music playing, Local Music now costs more:** on the simulated phone 50 to 67% while scrolling and 24% standing still. The reason is the small dancing bars on the playing song, which every song list has (the Songs page: 16%). They are in view there because the newest songs now stand on that page. With the music stopped, the new page and the Original look cost the same (28 to 29% and 31%). Battery saver halves the drawing.

A moving machine is the most work Brio does; warmth and battery can only be judged on your tablet.
 Atmosphere was measured for [the earlier report](brio-android-phase-2-report.md), part 6, and not again.


## 5. Known limits

- **Freeze on the simulated phone.** Quick Controls could hold the app up when it opened. The cause was fixed. One freeze came once more afterwards, straight after a fresh installation on a very busy PC. None since. Please watch for it.
- After a restart a machine shows 0:00 until Play is pressed; the song then goes on from its saved place.
- The Signature boombox shows an empty stage for 1 to 3 seconds on the first start.
- The first-use tip covers part of the machine until "Got it".
- Studio's own words are English in every language. The rest of the app is translated.
- Songs from your own music server have no covers, as on the PC. Only a made-up server was tried. The public build will need `https`.
- **Before anything public:** Apple's font and symbols are still used in the Original look and in some posters; ReChord's author should be asked; a real signing key is needed.
- The limits of [the earlier report](brio-android-phase-2-report.md), part 8, still hold, except "Sliders and your own scenes": those are in the app now.

## 6. Checklist for the real tablet and phone

**First**
- [ ] It installs, opens, and finds your music
- [ ] An older test copy is updated and keeps its settings

**Look** (upright and lying)
- [ ] Home, Library, Local Music, Search, Settings: no empty halves, nothing cut off
- [ ] Settings, Brio Studio: all rooms, seven looks, light and dark
- [ ] Turning the tablet, and split screen: music goes on, same page

**Players and machines**
- [ ] Change through all seven styles during a song: no jump, no restart
- [ ] Reels, record and tape turn smoothly and the right way; pause stops them
- [ ] Turning a reel by hand, eject and door, buttons, volume knob
- [ ] Needles and speaker cones follow what you hear
- [ ] **Quick Controls: open and close ten times in every player. Any freeze?**
- [ ] Atmosphere in full screen for ten minutes: smooth? warm?

**Sound**
- [ ] Equalizer and crossfeed on and off: no click, no jump in loudness
- [ ] An hour with the screen off: no gaps
- [ ] USB DAC: what the Audio Pipeline says against the light on the DAC

**Lock screen and notification**
- [ ] Cover sharp, right title, the bar moves with the song
- [ ] Previous, play, next, Like, Repeat
- [ ] Next song while locked: cover and title follow
- [ ] Bluetooth headphones: play, next, taking them off
- [ ] Swiping Brio away stops the music unless you switch off Settings, Miscellaneous, "Stop music on close from recents". Try both. After a long pause, is the panel still there?
- [ ] Honor: allow Brio to run in the background (battery settings), if music stops by itself

**Yours alone**
- [ ] Google sign-in
- [ ] Your real Navidrome server, if you have one
- [ ] A listening party with the PC: [guide](brio-tablet-party-guide.md)

**What Android and the makers decide on the lock screen.** Android 13 and newer give an app room for two keys beside previous, play and next; the lying-down panel may hide them. Android 12 and older show up to five keys. The colours, the output button and the shape of the panel belong to Android or to the maker. Samsung, Xiaomi and Honor each draw it in their own way; Honor's was not seen.

## 7. Installing, updating, going back

1. Copy the APK to the tablet and open it. Allow installing from that app when Android asks.
2. It is called "Brio Preview" and stands beside other apps. An older test copy is updated in place and keeps its settings.
3. It is signed with this PC's free test key. It is not for passing on.
4. Going back: remove Brio Preview, then install the older file. Removing it deletes its settings and its downloads, so make a backup in Settings first. Your music files stay.

**The file:** `app/build/private-1.23.5/Brio-Preview-1.23.5-arm64-test.apk`, 109,726,329 bytes (105 MB), version 1.23.5, `versionCode` 4.
SHA-256: `93e73a7ffaaee394f1783976ae9b123f914db0be583f9c6f1f5e3e34d4dddec4`

Its program code is the same as in the copy that was tested on the simulated phone. The tablet file itself never ran: the simulator needs the PC version of it. The 1.23.3 and 1.23.4 files stay in `app/build/private-1.23.3/` and `private-1.23.4/`.

**Pictures, before and after:** [tablet](screenshots/1.23.4-android/tablet-before-after.jpg), [tablet upright](screenshots/1.23.4-android/tablet-upright-before-after.jpg), [phone](screenshots/1.23.4-android/phone-before-after.jpg), [phone lying](screenshots/1.23.4-android/phone-lying.jpg), [player and Studio](screenshots/1.23.4-android/tablet-player-studio.jpg).


# Brio on Android: the desktop experience, 1.23.4 test build

28 December 2026, branch `brio-mobile`. Every PC feature and its state: [brio-mobile-parity.md](brio-mobile-parity.md). Not released, not pushed.

## 1. The answer in short

- The app now wears Brio's own look on every page, in seven looks, and has **Brio Studio** with live previews, **Quick Controls** over every player, and all eight machines.
- The machines turn evenly on every screen speed, as on the PC.
- The PC's **parametric equalizer and crossfeed** are in, with an honest fidelity score.
- Tablets have Brio's side strip, a sortable song table and side panels.
- The lock screen has sharper covers, Like and Repeat.
- **Still only on the PC:** Metadata Studio, Resolve, impulse response, listening profiles, the equalizer's fader console, sending to devices.
- **Everything was seen on simulated devices only.** Section 6 is what your tablet has to show.

## 2. Movement: what was wrong

The parts were drawn on the beat of a timer, set to one screen speed. Phones and tablets change their screen speed by themselves (60, 90, 120, 144 Hz), so the timer fell in and out of step, and an even turn was seen to stumble. Now Brio counts the screen's own pictures: every one at 60 and 90 Hz, every second one at 120 and 144. How far a reel or record has turned always came from the time and the song's place, as on the PC, so directions and speeds are the PC's own.

## 3. Tests

| Part | Tests | Result |
|---|---|---|
| Android app | 2,124 | all passed, 1 skipped |
| Windows app | 964 | 963 passed at once, 1 on the second try, see below |
| Shared logic | 259 | all passed |
| Shared screens | 152 | all passed |
| Brio's looks on Android | 7 | all passed |

The one that failed first is a speed test: 50,000 songs must scroll within a time limit. It ran while every other test used the PC too. Alone it passed. The test was not changed. The limit for very large screens (DEX registers) was run on its own and passed, and the TV app still compiles.

## 4. Speed

@@SPEED@@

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
- [ ] Swipe Brio away while music plays: does it go on? After a long pause, is the panel still there?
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

@@FILE@@

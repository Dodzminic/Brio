# Brio on Android: first trial

> The trial app described here has since been replaced by the real app: see [brio-android-phase-2-report.md](brio-android-phase-2-report.md). Its folder `mobileLab` is no longer part of the project.

27 December 2026. Steps 0 and 1 of the [audit](brio-mobile-audit.md). Branch `brio-mobile`, in its own folder. Nothing is published, and the Windows version is untouched.

## 1. The answer in short

- **Brio's looks work on Android.** Lyrical words, Atmosphere light and the cassette all draw, from Brio's own Windows code.
- **On the simulated phone and tablet they stay at about 60 pictures a second.** Those use this PC's graphics card, so this does **not** prove speed on a real device.
- **Still open: speed, heat and battery on your real tablet.** Only that finishes step 1.

## 2. Step 0: the Android app as it is

| Check | Result |
|---|---|
| Google's free tools | Installed, only added to the folder that was there |
| Build with Brio's shared changes | Works |
| Start on a simulated Android 16 phone | Works, first pages and home page seen, no crash |
| Start on a simulated tablet | Works, first page only |
| Android's own check of the whole app | Passed |
| The app's own tests | 2,097 run, **2 failed**, 1 skipped |

No account was used and no song was played.

**The two failed tests**

1. *Lyric search.* The test wants "Bohemian Rhapsody (Remastered 2011)" searched with the bracket. Since 14 December Brio removes it on purpose, and the Windows test checks that. The Android test is out of date. Not changed here.
2. *One very large part of the player.* It is over the project's own size limit: 268 of 240 allowed. Today's changes did not cause it: the file as it was before today gives the same 268. Which older change did is not traced. Such parts can crash in Android test builds. Android's own check did not complain, and the player page was not opened. It should be split before step 3.

**Found on the way:** the app offers ReChord's own update ("ReChord 1.32.7 is available"). An Android Brio must not do that. It belongs to "own identity" in step 3.

## 3. Step 1: the test app

"Brio Lab" is a small separate app. It has six made-up songs with made-up words, **no sound**, no internet and no permissions. A clock takes the place of the sound engine.

About 3,500 lines are taken from Windows unchanged when it is built. About 1,000 lines are new: drawing words the Android way, the light, the screens and the measuring.

| | Android 13 and newer | Android 11 |
|---|---|---|
| All 14 word effects | All ran without a crash; some checked on pictures | Shatter and Smoke tried |
| Lyrical fonts, glow, splinters | Yes | Yes |
| Japanese, Korean, Russian, French, Vietnamese, Arabic | Yes | Partly tried, looked right |
| Atmosphere light | The same light as on Windows | A simpler, still light |
| Clear cassette with turning reels | Yes | Yes |

![Phone](screenshots/mobile-lab/phone.jpg)
![Scenes](screenshots/mobile-lab/scenes.jpg)
![Android 11](screenshots/mobile-lab/android-11.jpg)

## 4. Layouts

The window decides, not the device.

| Window | Layout |
|---|---|
| Phone, upright | Three places at the bottom, small player above them |
| Phone, sideways | Narrow strip at the side. In the player: picture left, buttons right |
| Tablet, upright | Narrow strip. In the player: machine on top, lyrics or queue below |
| Tablet, sideways | Strip with names, songs, lyrics beside them, full player bar |

Also tried: half a tablet, an opened folding phone, and a small 320-wide phone both ways. Everything fitted. Buttons are at least 48 units wide, as Google advises.

![Phone, sideways](screenshots/mobile-lab/phone-sideways.jpg)
![Tablet, sideways](screenshots/mobile-lab/tablet.jpg)
![Tablet, upright](screenshots/mobile-lab/tablet-upright.jpg)

## 5. Measurements

Simulated devices on this PC, five seconds each. Useful to compare pages with each other, **not** to judge a phone. Memory is for a test app without sound or library.

| Page | Phone: pictures/s | Phone: processor | Tablet: pictures/s | Tablet: processor |
|---|---|---|---|---|
| Lyrics | 60 | 30 % of one core | 60 | 29 % |
| Cassette | 60 | 46 % | 60 | 52 % |
| Light only | 60 | 26 % | 60 | 37 % |
| Light and cassette | 60 | 37 % | 60 | 53 % |
| Light and words | 60 | 33 % | 60 | 41 % |
| Neon Groove | not measured | | 57 | 36 % |

- Memory: 86 to 144 MB.
- Most word effects cost 25 to 43 % of one core. **Echo costs 65 %** and should get lighter for phones.
- Light and words at 30 pictures a second: 21 % instead of 33 %.
- "Reduce motion" saves almost nothing on the pages tried. Worth improving.
- Behind another app or with the screen off, the test app does almost nothing.

## 6. What needs your tablet

1. Speed on its own graphics chip.
2. Heat and battery over 30 minutes.
3. How it feels to touch, and how the words read from a distance.
4. Sound of any kind, Bluetooth and USB DAC. Not part of this trial.

The file is `mobileLab/build/outputs/apk/release/mobileLab-release.apk` in the `Brio-mobile` folder. In the test app, a line of numbers can be switched on for measuring; I will do that over USB when the tablet is here.

## 7. Limits

- The Signature cassette (the photo-like one) is not in it. Its pictures are too large for phones as they are.
- No level meters and no light that follows music, because there is no sound to measure.
- The Android light was not compared side by side with Windows.
- Screen readers, large text and dark-room comfort were not tested.
- The Windows files are copied in at build time. That ends with step 2, when both share one part.

## 8. Next

Tablet test first, then your yes or no to step 2 (the shared part). Step 2 touches Windows code, so all Windows tests run again then.

# Brio on phones and tablets: audit and design plan

27 December 2026. **For your review. No app code was changed and nothing was started.**

How sure each fact is: **[code]** read in this project · **[official]** Google's, Apple's or GitHub's own pages · **[reported]** other sources · **[my judgement]**.

## 1. The answer in short

| | Can it be done? | How much of Brio | My advice |
|---|---|---|---|
| **Android phones** | Yes. A full Android app is already in this project | Nearly everything | **Do this first** |
| **Android tablets** | Yes, same app. The large layout has to be designed | Nearly everything; best place for Hardware Mode | **Together with phones** |
| **iPhone, iPad** | Technically yes, but almost all the inside parts must be made new | Own music, looks, lyrics. **Not** the streaming part in the App Store | **Later, as its own decision** |

Three things decide the plan:

1. **Android is mostly joining two finished things:** the phone app's sound engine and Brio's looks.
2. **iPhone is blocked by rules more than by technique.** Apple's rules need the music service's permission, our licence and the App Store do not fit together well, and a paid Apple membership is needed. That breaks your "no expenses" rule.
3. **The drawing is the biggest technical risk.** Atmosphere, Lyrical 2.0 and the Signature machines use a drawing library that Android does not have in that form. This must be tried on your real tablet before anything big is built.

## 2. What exists today [code]

| Part | Lines | Runs on |
|---|---|---|
| Android app (`app`) | 175,800 | Android 8 and newer. Also Android TV and watch apps beside it |
| Shared screens (`sharedUi`) | 44,100 | Windows and Android. **Not iPhone** |
| Shared logic (`shared`) | 28,700 | Windows and Android. Only 5,400 of these could run on iPhone as they are |
| Brio for Windows (`desktopApp`) | 86,600 | Windows |
| Web player (`web`) | 26,300 | Computer browsers, with an extension |
| Party server | small | Works for all, already online as a test copy |

**The Android app is still plain ReChord.** Brio changed one line in it. Brio's own work is in the Windows part.

**What ties Brio's Windows code to Windows**

| Group | Lines | For Android |
|---|---|---|
| No Windows ties found | 52,500 (61 %) | Can move, piece by piece. It still leans on Windows-side helpers, so this is not copy and paste |
| Draws with the desktop drawing library | 6,000 | Needs a second version of the drawing |
| Mixed with windows, menus, dialogs and settings storage | 18,600 | The rules inside can be reused, the screens are made new |
| Windows sound engine and file reading | 5,400 | Not needed: Android has its own |
| Only for a PC (tray, taskbar, window frame, Mac, Linux) | 4,100 | Stays behind |

**Not known yet:** whether the Android app still builds after Brio's changes to the shared screens (57 files). The automatic check only runs in the original ReChord project, and this PC has no Android tools. I compared the platform-specific parts and found none missing, but only a real build proves it.

## 3. Three ways to build Android

| Way | Good | Bad |
|---|---|---|
| **A. Start from the Android app here, bring Brio's looks and tools into shared code** | Keeps the tested phone engine: background play, USB DACs, car, watch. Improvements help both apps | Moving code must not disturb Windows |
| B. Start from the Windows code and add an Android sound engine | One look from day one | Throws away 175,800 working lines. All the hard phone problems come back |
| C. Write a new app with other tools | Clean start, iPhone included | Everything is rebuilt and tested again. Two different Brios for ever |

**Recommended: A.**

```
              Brio for Windows          Brio for Android          (later) Brio for iPhone
              windows, tray,            background play,          Apple's player,
              Windows sound             Android sound, USB        files, lock screen
                     \                        |                        /
                      \                       |                       /
                       +------- brio-core (new, shared) -------------+
                       |  lyric timing · scenes · presets · EQ maths  |
                       |  machines · workspaces · tag rules · parties |
                       +---------------------------------------------+
                                              |
                        shared + sharedUi (exist, from ReChord)
```

**Rules for the new shared part**
- It may not contain anything of Windows, Android or a sound engine. Each app hands those in: time, position, files, settings, drawing.
- **Position has one owner:** the app's own sound engine. Lyrics, reels and needles only follow it, as now.
- Written from the start so that iPhone stays possible, but no iPhone work is done for it.

## 4. Each feature

**Same** = works as on Windows · **Adapt** = same feature, new layout or drawing · **Limited** = technically less · **No** = makes no sense or is not possible.

### Looks and lyrics

| Feature | Android phone | Android tablet | iPhone, iPad | Why |
|---|---|---|---|---|
| Classic, Modern, Vinyl, Poster | Same | Adapt | Adapt | Already in the shared screens |
| **Lyrical 2.0: timing, 8 presentations, 21 effects** | Same | Same | Same | The timing is plain calculation and knows no Windows |
| Lyrical 2.0: letters, glow, lights | Adapt | Adapt | Same drawing library | New drawing for Android. Some lights need Android 13; older ones get a simpler light |
| Lyric fonts, your own fonts | Same | Same | Same | All twelve are free to pass on (1.8 MB) |
| **Atmosphere: scenes, presets, saving** | Same | Same | Same | 3,900 lines, of which 2,000 are drawing |
| Atmosphere: light and movement | Adapt | Adapt | Same drawing library | Costs 30 to 62 % of one PC core. **Must be measured on a phone** |
| **Hardware Mode: cassette, reels, turntable, console** | Adapt, one machine at a time | Adapt, full machine | Adapt | Most of it is normal drawing that Android has |
| Signature machines | Adapt | Same pictures | Adapt | 28 MB of pictures. Phones get smaller ones; the Blender originals are not touched |
| Fader motion, needles, meters | Same | Same | Same | Need real sound levels. If a phone cannot give them, the needles rest. Nothing is made up |
| Brio Studio: wallpaper, gallery | Adapt | Adapt | Adapt | Wallpaper inside the app, not of the phone |

### Sound

| Feature | Android | iPhone, iPad | Why |
|---|---|---|---|
| Lossless, FLAC, high resolution | Same | Limited | The iPhone's own output is what decides |
| Bit-perfect to a USB DAC | **Has its own direct USB way.** Newer phones also offer an official one, if the maker built it in | Limited | On iPhone an app can only *ask* for a sample rate. Reports differ on what is really sent |
| WASAPI, ASIO, Exclusive mode | No | No | Windows only. The USB way takes its place on Android |
| DSD files | Plays, converted to normal sound (is in the phone app) | Limited | Not proven on iPhone |
| DoP | Not in the phone app. Could be added over the direct USB way | Not known | If added: **off and marked unverified** until tested with a real DAC, as on Windows |
| 10-band equalizer | Same (is in the phone app) | Same | |
| Parametric EQ, crossfeed, convolution, listening profiles, factory presets | Adapt | Adapt | 1,600 lines of sound calculation have to be put into the phone's engine and measured there |
| Loudness levelling, crossfade, AutoMix, gapless | Same (is in the phone app) | New work | |
| Quality upgrade while playing | Same (has its own) | New work | |
| Bluetooth | Same | Limited | The codec is the phone's choice. Never called bit-perfect |

### Music and tools

| Feature | Android | iPhone, iPad | Why |
|---|---|---|---|
| Online catalog and downloads | Same | **Not in the App Store** | See part 6 |
| Music on the device | Same | Limited | iPhone apps see only their own folder and files you choose |
| Brio Connect, Navidrome | Same | Same | Your own server is the cleanest source for iPhone |
| Jamendo | Off | Off | Waits for the licence answer, as on Windows |
| Listen Together | Same | New, same rules | ReChord's own code passed on the online test server |
| Metadata Studio | Adapt; phone: one song or album, tablet: whole library | Limited | Android asks for permission before a file may be changed. Backup before every change stays |
| Brio Resolve | Adapt | Limited | |
| Smart Downloads | Same rules, phone storage | No | |
| Shortcuts, tray, taskbar, floating window | No | No | Instead: notification, lock screen, widget, car and watch, most of which the phone app has |

## 5. How it should look

One Brio, but not a small copy of the Windows window. Same black and white icons without boxes, same five workspaces, same names.

**Phone, upright**
```
+----------------------+     +----------------------+
| [B] Brio v     (o)   |     |  v               ... |
|                      |     |                      |
|  Good evening        |     |    +------------+    |
|  [ ][ ][ ]           |     |    |  cassette  |    |
|  Recently played     |     |    |  or cover  |    |
|  [ ][ ][ ]           |     |    +------------+    |
|                      |     |  Title               |
| +------------------+ |     |  Artist      24/96   |
| | > Song      ||   | |     |  ----o------------   |
| +------------------+ |     |     |<   ||   >|     |
| Home Search Library  |     |  Lyrics Queue Atmos. |
+----------------------+     +----------------------+
  the logo opens workspaces     pull down to close
```

**Tablet, sideways**
```
+--------+---------------------------------+----------------+
| [B] v  |  Library                        |   Lyrics       |
| Home   |  [ ][ ][ ][ ][ ]                |   word by word |
| Search |  [ ][ ][ ][ ][ ]                |   or Queue     |
| Library|                                 |                |
| ...    +---------------------------------+----------------+
|        |  cover  Title        |<  ||  >|      24/96  EQ   |
+--------+--------------------------------------------------+
```

| Form | Layout |
|---|---|
| Small phone, upright | One column, three places at the bottom, small player above them |
| Phone, sideways | Machine or cover left, controls and lyrics right. Atmosphere fills the screen |
| Folding phone | Closed as a phone, open as a tablet, the song goes on |
| Tablet, upright | Narrow side strip, one wide column, player below |
| Tablet, sideways | Side strip, content, lyrics or queue beside it. Hardware Mode shows the whole machine |
| iPad | As the tablet, also in a half or free window |

- **Touch:** buttons at least 48 dp. Mouse hover becomes a long press. Turning a reel or knob is done with a finger and gives a light tap feeling.
- **Large Android screens may no longer be locked to one direction.** Apps for Android 17 cannot switch that off **[official]**. So every page has to work both ways.
- **Atmosphere:** the screen may stay on while it is open, with a dimmer picture after a while against burn-in.
- **Battery:** no drawing when the screen is off. Battery saver switches to Brio's Efficiency look.
- **Reading help:** big letters, screen reader names and "less movement" work from the start.

## 6. Rules and costs

### Android

| Way out to people | Cost | Notes |
|---|---|---|
| **File from GitHub** | Free | As now. **From 2027 Android asks for a verified developer worldwide [official].** An unverified app can then still be installed, but the user must switch it on once and wait a day |
| Free hobby account at Google | Free, no ID | For up to 50 devices (one Google page says 20). Good for testing with friends **[official]** |
| Full Google account | 25 USD once, ID check | For everybody without the extra steps **[official]** |
| Google Play | The same account | New personal accounts need 12 testers for 14 days **[official]**. Its rules forbid using a service against that service's terms **[official]**, so I expect the online catalog to be refused **[my judgement]** |

**Recommended:** private files for your own tablet first, then GitHub. No account and no cost is needed until 2027. The account is your decision then.

### iPhone and iPad

| Point | What it means |
|---|---|
| Apple's rule on third-party services | Showing or playing content of a service needs that service's permission, with proof on request. Downloading from it needs explicit permission **[official]** |
| Licence | Our code is GPL. VLC was once taken out of the App Store over that. A safe way needs a yes from everyone who wrote the parts we use **[reported, my judgement; not legal advice]** |
| Paid membership | Needed for the App Store and test groups (99 USD a year as far as I know; Apple's page I read did not show the price) |
| Free Apple account | The app stops after 7 days and has to be installed again. At most 3 apps on a device **[official]** |
| Without the App Store | Apple's page names the EU only, and with strict conditions **[official]** |
| Building it | Needs a Mac. GitHub lends one for free to public projects **[official]**, enough to build and test, but not for comfortable work on the look |

**Web app instead?** The project's web player could be put on the iPhone's home screen for free. But it relies on a browser extension that iPhone does not offer in this form, and developers report that sound stops or the lock screen buttons fail when the screen is locked **[reported]**. For a music player that is not good enough, so I don't recommend it as "Brio for iPhone".

### Name and friendliness

The README says Brio is "the PC version of ReChord, made with its author's permission". The licence allows an Android Brio, but **I would ask ReChord's author first.** It would stand beside their own Android app.

Brio needs its own app identity, so it can be installed next to ReChord and neither touches the other's data. Credits stay as they are.

**Fonts and icons to replace:** the phone app carries Apple's SF Pro font and a set of Apple's symbols **[code]**. As far as I know Apple allows them only for its own systems.
Brio for Android uses Inter and its own icons instead, as on Windows.

## 7. Keeping Windows safe

- Own branch, `brio-mobile`. Windows releases keep coming from the present one.
- Code moves in small steps. After each step the Windows app must build and **all of its tests (1,310 now) must pass**, and the moved screen is compared by picture.
- A step that changes how Windows looks, sounds or performs is taken back, not explained away.
- Saved Windows settings, presets, playlists and downloads keep their format.
- Own version numbers for mobile. The party server's address does not change.

## 8. Risks

| Risk | How bad | What I would do |
|---|---|---|
| The new drawing is too slow or too hot on phones | High | Try it first (step 1). If it fails: fewer lights, 30 pictures a second, or a still scene |
| The Android app no longer builds | Medium | Found out on the first day |
| Two sound engines behave differently | Medium | The same test sounds go through both, results compared by numbers |
| The largest files (`DesktopApp`, 9,900 lines; the phone's `MainActivity`, 8,200) | Medium | Not taken apart. New parts are put beside them |
| App size (phone app has 37 MB of its own data, Signature 28 MB more) | Low | Smaller pictures |
| The online catalog changes or closes | Always there | Own music and Navidrome must work without it |
| Real devices: I can only test what you have | High | Your Honor tablet, plus a simulated phone on this PC. Everything else is called untested |

## 9. Steps

Each step ends with something you can look at, and with your yes or no.

| Step | What | You get | Size |
|---|---|---|---|
| **0. Foundation** | Install Google's free Android tools, build the present app, start it on a simulated phone | Proof that the base works. No Brio yet | Small |
| **1. The hard test** | One Lyrical scene, one Atmosphere light and one cassette on Android, in a small test app. Speed, heat and battery measured on your tablet | **A clear answer whether Brio's looks work on mobile** | Medium |
| **2. Shared part** | `brio-core` with lyric timing, scenes, presets and machine movement. Windows uses it too | Windows exactly as before | Medium |
| **3. Brio for Android, first version** | Own identity, Brio's look, home, library, player, phone and tablet layout | A private file for your tablet | Large |
| **4. The Brio looks** | Lyrical 2.0, Atmosphere, Hardware Mode, Signature | Feels like Brio | Large |
| **5. Sound** | Parametric EQ, crossfeed, convolution, profiles, Reference | Measured against Windows | Medium |
| **6. Tools** | Metadata, Resolve, Connect, Smart Downloads | All five workspaces | Medium |
| **7. Test and release choice** | Long tests, party with real devices | Your decision to release or not | Medium |
| **8. iPhone decision** | A small trial with your own music only, built on GitHub's free Mac | Whether iPhone is worth it | Separate |

If step 1 fails, we stop there with little lost. That is why it comes before the large steps.

## 10. Your decisions

| Question | My advice |
|---|---|
| 1. Android first, iPhone later as its own decision? | Yes |
| 2. Way A, starting from the Android app that is here? | Yes |
| 3. May I download Google's free Android tools (several GB)? | Needed for step 0 |
| 4. Oldest Android? The app allows Android 8. Full lights need Android 13 | Keep Android 8, with simpler lights below 13 |
| 5. Will you ask ReChord's author about an Android Brio? | Before anything is public. Not needed for private tests |
| 6. Google account in 2027? | Decide later |

## 11. What was not checked

- Nothing was built or run on Android or iPhone for this audit. "Same" and "Adapt" come from reading the code.
- No speed, heat, battery or size was measured on a phone.
- Apple's rules on two points were read as a summary of their page, not word by word. The licence part is not legal advice.
- Google's pages disagree on the hobby account (50 or 20 devices) and give no exact date in 2027.
- What iPhones really send to a USB DAC.
- Whether the catalog library used here has an iPhone version. I found none in this project.

## Sources

**Google:** [developer verification](https://developer.android.com/developer-verification/guides), [questions and answers](https://developer.android.com/developer-verification/guides/faq), [announcement](https://android-developers.googleblog.com/2026/06/android-developer-verification.html), [large screens, Android 16](https://developer.android.com/about/versions/16/behavior-changes-16) and [17](https://developer.android.com/about/versions/17/behavior-changes-17), [bit-perfect USB](https://source.android.com/docs/core/audio/preferred-mixer-attr), [shaders](https://developer.android.com/develop/ui/views/graphics/agsl/using-agsl), [12 testers](https://support.google.com/googleplay/android-developer/answer/14151465), [service rules](https://support.google.com/googleplay/android-developer/answer/16559646)
**Apple:** [review rules](https://developer.apple.com/app-store/review/guidelines/), [account types](https://developer.apple.com/support/compare-memberships/), [outside the App Store](https://developer.apple.com/support/web-distribution-eu/), [sample rate](https://developer.apple.com/documentation/avfaudio/avaudiosession/setpreferredsamplerate(_:))
**Others:** [GitHub's free Macs](https://docs.github.com/en/actions/reference/runners/github-hosted-runners), [Compose for iPhone](https://blog.jetbrains.com/kotlin/2026/12/compose-multiplatform-1-13-0/), [VLC and the App Store](https://www.engadget.com/2011-01-09-the-gpl-the-app-store-and-you.html), [web app sound on iPhone](https://developer.apple.com/forums/thread/762582)

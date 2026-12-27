# Brio's own welcome and sign-in on phones and tablets

27 December 2026. Branch `brio-mobile`, local commits only. Nothing is published.

## 1. The answer in short

- The welcome, account, setup, sign-in, error, loading and completion screens are new. None of ReChord's colours, layouts or moving gradients are left in them.
- **Signing in works as before.** What Brio reads from Google's page, when it reads it and how it checks it was not touched.
- **I could not test a real sign-in,** because that needs a person's own password. Section 6 has the five-minute check for the owner.
- Seen on a simulated phone and tablet, not on real ones.

## 2. The idea: dropping the needle

Brio's own black Signature turntable stands in a dark room under one warm lamp. It is the same artwork as the hardware player. Only the words change from step to step, and **the arm comes closer to the record each time**. On the last screen the needle is on the record. So the arm shows how far you are, and no row of dots is needed.

| | |
|---|---|
| Colours | Near-black room, linen-coloured words, brass only for the lamp and the keyboard ring |
| Letters | Inter, the typeface of Brio for Windows; its licence is now packed with the Android app too |
| Grain | One small still picture, repeated. It never flickers and does not lie over Google's button |
| Google's button | White, grey edge, the four-coloured G, dark grey Roboto, as Google asks. Brio's style stays out of it |

## 3. The screens

| Screen | What it does |
|---|---|
| Welcome | "Beyond listening." and "Your music. Your atmosphere." |
| Connect | Google's button, or skip. Left out if someone is signed in already |
| Name | For Listen Together. Filled in from the account. **It can now be skipped;** before, it was required |
| Ready | Says who is signed in, or that music on the device works without an account |
| Opening the page | Shown until Google's page is there. Before, the screen stayed white |
| Checking | While Brio checks the account |
| Page did not load | New. Try again, or cancel. Before, Android's own error page was shown |
| No profile yet, account not connected | One clear sentence each, and a way back to the page |
| Card on Home | The purple and red card is now a corner of the same room. It stands still, so it costs no power |

The same sign-in screens are used later for adding an account or changing the profile.

### Pictures

Every screen, with a made-up name:

![Phone, upright](screenshots/mobile-welcome/phone-upright.jpg)
![Phone, lying](screenshots/mobile-welcome/phone-lying.jpg)
![Tablet, upright](screenshots/mobile-welcome/tablet-upright.jpg)
![Tablet, lying](screenshots/mobile-welcome/tablet-lying.jpg)
![Hebrew, Indonesian and the card on Home](screenshots/mobile-welcome/languages-and-window.jpg)

## 4. Layouts

| Device | Arrangement |
|---|---|
| Phone, upright | The deck runs off the left edge, words and buttons below |
| Phone, lying | Deck left at full height, words right, with less air so everything fits |
| Tablet, lying | Split screen: nearly the whole deck left, words level with its middle on the right |
| Tablet, upright | The deck above; below it words on the left and buttons on the right |
| Small or nearly square window | One column, smaller letters |

With large letters or an open keyboard the words scroll, and they cover the deck instead of being cut.

## 5. What was checked

| Check | Result |
|---|---|
| Fresh start, all steps, skipping everything | Works, ends on Home |
| Start again afterwards | Goes straight to Home |
| Someone signed in already | Connect is left out and the name is filled in (tried with a made-up account) |
| No network | "The page didn't load". Try again works as soon as the network is back |
| Turning the device in the middle | Stays on the same step |
| Keyboard only | Tab and Enter reach everything, with a visible ring |
| Typing with the on-screen keyboard | Field and buttons stay visible, also on Google's page |
| Letters at double size | Everything can be read and reached |
| Very small phone (320 points), nearly square window | Fits or scrolls |
| Android's "remove animations" | Nothing moves: 0 pictures drawn in 6 seconds |
| Battery saver | The same: 0 pictures |
| German, Hebrew (right to left), Indonesian | Fit |
| Real Google page | Opens, takes the keyboard, can be left again |
| Android 11 | The whole welcome, Google's page, turning, keyboard: works |
| New copy over an older one | Settings and the music list were still there. Nobody was signed in, so a kept sign-in is still to be checked |
| Speed of the optimised app, simulated phone | Starts in about 1.4 seconds (two starts); 3.1 seconds right after the simulated phone itself had booted. Welcome with the record turning: about 60 pictures a second, 32 % of one processor core, 175 MB |

"Reduce animation" in Brio's settings uses the same switch as the two rows above. Android has no "Efficiency mode"; battery saver plays that part.

### Found and repaired on the way

- **Tab wandered through the hidden app** behind the welcome. The old welcome had this too.
- **The keyboard took its space twice**, which left an empty strip.
- **Hebrew and Indonesian were never shown on Android**, in the whole app. The words were there, in folders Android does not look in. The folders were renamed, and the tests now expect the right ones. On Android 13 and older, the pages shared with Windows may still show English in these two languages; that was not checked.
- **The record appeared a moment before its deck.** Now the deck comes into the light as one piece.
- **In Hebrew the card on Home had its record behind the words.** It is mirrored now.

### Tests

| Part | Tests | Failed |
|---|---|---|
| Android app | 2,110 (1 skipped) | 0 |
| Brio's looks | 4 | 0 |
| Shared with Windows | 400 | 0 |
| Windows | 924 | 0 |

The Android parts ran once more after the last small changes. The TV app still builds, and Android's own check of the optimised app found no broken code.

## 6. What is left for a real device and a real account

1. Sign in with a real account: the page should change to "Checking your account", then the name step with your name in it.
2. An account with more than one channel: choose the channel by the picture at the top right, then "Use this profile".
3. Sign out, sign in again, and add a second account from the settings.
4. Start Brio over an older test copy: accounts, settings and playlists should still be there.
5. Look at the grain, the dark colours and the speed on the real screen.
6. TalkBack (the screen reader): titles and buttons are labelled, but nobody has listened to it.

## 7. For the later iPhone and iPad app

`design/brio-tokens.json` holds every colour, size, letter size and time by name. A Swift app can read that file. The Android copy is `BrioTokens.kt`, and a test fails if the two ever differ.

## 8. For the next developer

| Where | What |
|---|---|
| `brioLooks/src/androidMain/.../looks/BrioRoom.kt`, `WelcomeLayout.kt` | Turntable, lamp, grain, and where things stand. Android only, so Windows is not touched |
| `app/.../ui/onboarding/WelcomeStage.kt` | The room every screen stands in |
| `app/.../ui/onboarding/OnboardingScreen.kt` | The four steps |
| `app/.../ui/onboarding/BrioSignIn.kt` | Google's page and the states around it |
| `app/src/debug/.../WelcomePreviewActivity.kt` | Shows any single screen without an account, in test copies only, and only for a connected computer |

The one shared file that changed is `Common.kt`: an app may put its own card in place of the sign-in banner. Windows does not, and looks as before.

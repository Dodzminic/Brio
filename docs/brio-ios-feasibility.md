# Brio on iPhone and iPad: can it be done, and how

Read-only study, 2026-12-28. Nothing was built, copied, signed or run on an Apple device, and no account was made.
How sure each fact is: **[code]** read in the source · **[official]** Apple's, GitHub's or JetBrains' own pages · **[reported]** other sources · **[my judgement]**.
It continues [the mobile audit](brio-mobile-audit.md), which put iPhone after Android as its own decision.

## The short answer

**Yes, without owning a Mac, and more of Brio can be reused than the mobile audit thought.** The best way is a real iPhone app of our own, with Brio's own drawn players inside it.
A first trial with **your own music only** costs nothing and answers the big questions.

Three things stay true whatever we do:

1. **Installing is the hard part, not building.** Without Apple's paid membership an app stops after 7 days and has to be signed again **[official]**.
2. **The App Store is not a realistic goal** with the streaming part inside (Apple wants the music service's permission), and the GPL licence and the store fit badly together.
3. **An iPhone app can only *ask* for a sample rate** and then read what it got **[official]**. Brio must not promise bit-perfect there.

## 1. How the three apps are built

| | Brio today | The public Apple app (`bagumamartin/BitChord`, version 1.3.0) | Brio for iPhone (proposal) |
| --- | --- | --- | --- |
| Screens | Kotlin with Compose, drawn by us | SwiftUI: 389 files under `AppleApp/Sources` **[code]** | SwiftUI for lists, settings, tabs. **Brio's own Compose drawings** for players, Atmosphere and lyrics |
| Shared logic | `shared`: 5,500 lines free of Java, 23,000 lines tied to Java **[code]** | Same family of code, already moved off Java: 176 common files, 15 Apple-only **[code]** | Our `shared`, moved off Java piece by piece, with theirs as a worked example |
| Sound engine | Own engine on Windows; Media3 plus own USB path on Android | Own engine in Rust: gapless, equalizer, DSD, output through CoreAudio **[code]** | Trial: Apple's own player. Later: decide on the Rust engine |
| Streaming | Library that needs Java | The same library in a version for Apple devices, kept in their source **[code]** | Not in the trial |
| Parties | Brio Party Server or ReChord's | Own client for the same kind of server **[code]** | Same rules, our server, tested first |
| ReChord itself | Branches read by name: none is for Apple devices | | |

## 2. What can be reused

| Part | Size | Reuse on iPhone | Note |
| --- | --- | --- | --- |
| Brio's looks: machines, Atmosphere, Lyrical 2.0 stage, tone knobs (`brioLooks/common`) | 48 files, 9,700 lines | **High** | Only about a dozen lines use Java (dates, number formats, one random generator). 40 of 48 files have none. It has to live in a library that knows Android *and* Apple; today it is built twice, for Windows and Android |
| Tone control and equalizer curves, queue rules, party messages (`shared`, common part) | 23 files, 5,500 lines | **High** | No Java at all |
| Rest of `shared` (lyrics services, accounts, streaming) | 106 files, 23,300 lines | **Medium** | 56 files name no Java; the others need another network and storage layer |
| The big player screen (`sharedUi`) | 100 files, 44,500 lines | **Low at first** | It is made for a phone with Android's habits. Do not start here |
| Design tokens (colours, type, spacing) | small | **High** | Export once as a list both SwiftUI and Compose read |
| Android and Windows apps themselves | | **None** | Windows, USB, background work are system-specific |

These numbers come from searching for Java names in the code. **Nothing was compiled for Apple**, so expect some surprises.

From the Apple app, under its licence and with credit:

| Part | Worth taking? | Why |
| --- | --- | --- |
| Build scripts and GitHub workflow | **Yes, as an example** | They make an unsigned app file on GitHub's Macs without a person's Apple account |
| Audio session handling | **Yes, as knowledge** | It writes down real faults, such as "shows as playing, no sound" when the engine starts before the session is ready |
| Rust sound engine | **Decide later** | Big and capable, but a third engine to look after next to Windows and Android |
| Party client | Compare only | Brio's rules (private links, limits) must hold first |
| Screens, icons, animations, name | **No** | Brio has its own design. "Dolby" marks and its app name are not ours to use |

## 3. Licences and dependencies

| Item | Licence | What it means for us |
| --- | --- | --- |
| Brio, ReChord, the Apple app | GPL-3.0 | Compatible with each other. Source of what we hand out must be public; keep copyright and credit lines |
| Automix analysis (from Orchard) | AGPL-3.0 or later | Already in Brio's `NOTICE`. Stays under its own terms |
| `libsoxr` in the Rust engine | LGPL-2.1, built in | Whoever hands out the app must also make it possible to relink that part. Avoid it, or follow the rule |
| Compose, Kotlin, Ktor | Apache-2.0 | Fine |
| Streaming library | GPL-3.0 | Licence is fine. Permission from the music service is a separate matter |
| Fonts | | Brio's Android app carries Apple's SF Pro font. On Apple devices use the system font; for Android the open point in the mobile audit remains |

This is not legal advice.

## 4. What would work on iPhone and iPad

| Feature | Chance | What decides it |
| --- | --- | --- |
| Playing in the background, lock screen buttons | **Good** | A normal, allowed app mode; the Apple app does it **[code]** |
| Own music: files you pick, Navidrome, Jellyfin | **Good** | The cleanest source. An app sees only its own folder and files you choose |
| FLAC, ALAC, AAC, MP3, WAV | **Good** | |
| DSD | Fair | Only turned into normal sound, as on Android. No DoP promise |
| Gapless, equalizer, tone knobs | **Good** | Same curves as today; must be measured again |
| Players, Atmosphere, Lyrical 2.0 | **Good, must be measured** | Compose for iPhone is stable since May 2025 **[official]**. Warmth and battery on a real phone are unknown |
| iPad split view, keyboard, pointer | Good | Needs its own layouts, not a stretched phone |
| USB DAC | Limited | The app asks for a rate; the system decides. Developers have reported 48 kHz limits in the past **[reported]** |
| Bit-perfect, exclusive use | **No claim** | Cannot be verified from inside the app |
| Bluetooth lossless | No claim | The system does not tell the app |
| Listen Together | **Good** | Messages are common code. Sync by ear needs real devices |
| Send to device | Mostly no | An app may save to a folder you pick, not manage another player |
| Google sign-in, streaming | Possible technically | Not in the trial: permission question, and it blocks any store |
| Widgets, watch, car | Later | Some need paid membership |

## 5. Building and installing without a Mac

**Building: solved, and free for a public repository.**
GitHub's standard Macs are free and unlimited for public repositories **[official]**, and one with Xcode 27 is generally available under the name `xcode-27` **[official]**. The larger ones cost money: never choose a name ending in `-xlarge`.
The Apple app does exactly this. One of its release runs took 53 minutes for iPhone and two Mac versions together **[code, run list]**.

Proposed workflow, started by hand only:

1. Ubuntu machine: check version and run the shared tests.
2. `xcode-27` machine: build the shared framework, then the app **without signing**.
3. Keep the app file (`.ipa`) and its checksum as a private build result, 14 days. No release.

**Installing: three ways.**

| Way | Cost | Limits |
| --- | --- | --- |
| Free Apple account, signed on your Windows PC with a sideloading tool such as SideStore or AltStore | Free | 7 days, then renew; 3 apps per device; up to 10 app names a week **[official]**. You type your Apple account into another maker's tool: use a spare account |
| Apple Developer Program | Yearly fee | 1 year per signing, test groups. **Not allowed under your "no expenses" rule** |
| App Store | Same fee | Not realistic, see above |

Signing always has to be done by you. I must not make accounts, certificates or type passwords.

**iPhone Simulator** also runs on GitHub's Macs, so layouts and most tests can be checked there with pictures. It says nothing about sound, warmth, USB or battery.

## 6. What needs real devices

- One iPhone and one iPad on iOS 18 or later (the Apple app's lowest; ours can be decided after the trial).
- Phone call, alarm, Siri and headphones pulled out during a song.
- A night of background play; battery and warmth with Atmosphere and the machines on.
- Bluetooth, AirPlay, one USB DAC that shows the rate on its own display.
- VoiceOver, largest text, reduced motion.
- A party between iPhone, Android and Windows, by ear.

## 7. Road map

| Step | What you get | Size | Needs you |
| --- | --- | --- | --- |
| 0. Yes or no to the trial | | | Decision |
| 1. Empty Brio app built on GitHub | An app file with one Brio screen | Small | Allow the workflow; install it once |
| 2. `brioLooks` as one library for Windows, Android and Apple | The same players everywhere, one source. Good for Android too | Medium | |
| 3. Own music trial | Pick files, queue, play in the background, one Brio player, tone knobs | Medium | iPhone tests |
| 4. **Stop and look** | Is sound, warmth and the 7-day rule acceptable? | | Decision |
| 5. Navidrome or Jellyfin, library, lyrics, Atmosphere | A useful daily app | Large | |
| 6. iPad layouts, parties | | Large | iPad, parties by ear |
| 7. Engine decision | Apple's player or the Rust engine | Large | |

Streaming accounts are left out on purpose and would be a separate decision.

## 8. Limits and honest effort

- "Large" means larger than the whole Android phase so far, because there is no ReChord iPhone app underneath as there was on Android.
- It is a third platform to repair whenever a music service, Apple or Kotlin changes something. That is the real price.
- The Apple app builds with a newer Kotlin than ours. Their code cannot simply be dropped in.
- The 7-day rule makes it an app for yourself and patient fans, not for everyone.
- Not checked: whether Brio's drawings run smoothly on an iPhone, whether every font is allowed there, and Apple's rules word by word.

**My advice:** finish Android with real devices first. Then do steps 1 to 4 as one small, free trial. Step 2 is worth doing in any case.

## Sources

[Apple: account types](https://developer.apple.com/support/compare-memberships/) · [Apple: audio session preferences](https://developer.apple.com/library/ios/qa/qa1631/_index.html) · [Apple: setPreferredSampleRate, audio hardware](https://developer.apple.com/documentation/avfaudio/audio-hardware.md) ·
[GitHub: free runners](https://docs.github.com/en/actions/reference/runners/github-hosted-runners) · [GitHub: prices of larger runners](https://docs.github.com/en/billing/reference/actions-runner-pricing) · [GitHub: Xcode 27 machine](https://github.blog/changelog/2026-10-16-xcode-27-runner-image-generally-available/) ·
[JetBrains: Compose for iOS stable](https://blog.jetbrains.com/kotlin/2025/05/compose-multiplatform-1-8-0-released-compose-multiplatform-for-ios-is-stable-and-production-ready/) · [Reported 48 kHz limit, 2018](https://lists.apple.com/archives/coreaudio-api/2018/Apr/msg00030.html) ·
[The public Apple app](https://github.com/bagumamartin/BitChord), its `THIRD_PARTY_NOTICES.md`, `APPLE_RELEASES.md` and workflows, read on 2026-12-28.

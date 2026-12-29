# One Brio: final parity and release readiness

29 December 2026. Branch `brio-ios`. **Nothing is published, merged or put online.** This follows [the phase 2 handover](brio-one-brio-report.md).

## 1. In short

- **Your iPhone test is recorded** as your own report: 0.2.0 on an iPhone 11 Pro Max, iOS 27.2.1, installed with Sideloadly. It opens, plays own files, shows covers and the Lossless mark, opens Studio, changes players; the Signature machines are smooth. Nothing was measured. That IPA and its source (tag `brio-ios-0.2.0-iphone-ok`, commit `1da8426d`) are kept unchanged.
- **iPhone and iPad 0.3.0** now have Android's floating bar with four tabs, Local Music, fact cards, the profile picture and the account card, and playlist files.
- **Google accounts are built the official way.** Your Google app number is set and Google accepts it; the next build holds it, and a real sign-in is still to be tried. YouTube on the iPhone can do much less than on Android; section 3 says what.
- **AltStore source and release steps are prepared** and switched off.
- **Parties: your Cloudflare test server from 27 December is reused.** It is online and private, and its code and settings are the project's own. Nothing new was deployed.
- **The simulator found a crash:** Poster could close the app when the iPhone was turned. The repaired 0.3.0 (11) turned Poster nine times on the iPhone 11 simulator on 29 December without a crash. That is one run on a simulator, not yet a real iPhone. The iPad simulator still had no free Mac.
- **Not ready for the public yet.** Section 6 lists what blocks it.

## 2. Feature parity

| | Windows 1.23.3 | Android 1.23.5 | iPhone and iPad 0.3.0 |
| --- | --- | --- | --- |
| Home, Library, Local Music, Search | Yes | Yes | Yes |
| Floating bar and mini player | Own layout | Yes | Yes, nearly solid instead of blurred |
| Playlists, favorites, history | Yes | Yes | Yes |
| Playlist files in and out | Yes | Yes | Yes, M3U |
| Classic, Modern, Poster, Vinyl | Yes | Yes | Yes, same code |
| Signature Cassette, Reel-to-Reel, Turntable, Boombox and finishes | Yes, plus older looks | Yes, Signature only | Yes, same code, Signature only |
| Studio, Quick Controls, Atmosphere, Lyrical 2.0 | Yes | Yes | Yes, same code |
| Audio Pipeline | Yes | Yes | Yes, only what iOS reports |
| Parametric equalizer, crossfeed, protection from clipping | Yes | Yes | Yes |
| Gapless, sleep timer | Yes | Yes | Yes |
| Crossfade between songs, levelling, speed | Yes | Yes | **No** |
| DSD | Yes | Yes, converted | **No**, iOS cannot open it |
| Google account, several profiles, switching | Yes | Yes | Built, number set, **a real sign-in is not tried yet** |
| YouTube music, sound in the background | Yes, private interface | Yes, private interface | **No**. YouTube's own player, in sight only |
| Explore, Radio, mixes | Yes | Yes | **No** official access; popular music instead |
| Own Navidrome or Subsonic server | Yes | Yes | Yes |
| WebDAV, SMB, add-ons | Yes | Yes | **No** |
| Listen Together | Yes | Yes | Yes, with songs that are on the iPhone |
| Metadata Studio, workspaces, sending to devices | Yes | PC only | PC only |
| Languages | Many | Many | The iPhone's own pages are English only |

Row by row, with files and tests: [brio-mobile-parity.md](brio-mobile-parity.md).

## 3. Google and YouTube

The way is the one you asked for: profile picture, Add account, Google sign-in, choose the profile, "Use this profile", back in Brio.
What to set up, what works and what YouTube forbids is in [brio-google-signin.md](brio-google-signin.md).

I did **not** copy Android's method. It signs in on a page inside the app and uses YouTube Music's private interface, which Google's rules do not allow.

## 4. Tests

| Part | Result |
| --- | --- |
| Shared code | 284 passed, 10 of them new (accounts, YouTube, playlist files) |
| Shared pages and `brioLooks` | 156 and 8 passed |
| Windows | 964 passed |
| Android | 2,124, none failed; 1 skipped as always, a live lyrics service |
| Party server | 36 of 36 on this PC |
| Parties between the apps, server on this PC | 7 of 7 with ReChord, Windows and iPhone code, 7 of 7 with Android: from phase 2. No party code changed since, so not repeated |
| Parties between the apps, on your online test server | 12 of 12: ReChord 1.32.6 or Brio for Android 1.23.5, with Windows and iPhone code. The server's own live test: 3 of 3 |
| AltStore source | 3 of 3, one with your real IPA |
| First 0.3.0 IPA (run 52325667711) | Built, unsigned, passed its own check. **Do not install it: it has the crash** |
| iPhone 11 simulator, first 0.3.0 (10) | 8 of 12, see below |
| iPhone 11 simulator, repaired 0.3.0 (11) | **11 of 12**, 29 December. Poster sideways, settings and changing the player now pass. The one failure is a test fault, see below |
| iPad simulator | **Not run** with 0.3.0: no free Mac |
| The repaired version, 0.3.0 (11) | IPA built on 29 December, unsigned, passed its own check. Code compiles for iPhone, Windows, Android and TV; 156 shared and 44 Windows player tests pass. Not run on an iPad simulator or a real device |

**The failure left on 0.3.0 (11): lyrics, queue and pipeline**

Beside the lyrics the keys hide after 5 seconds. The test looked just before that, still saw them and so did not tap to bring them back; a moment later they were gone. The recorded taps show that the tap was never made. The app kept running. Queue and pipeline were not reached, so **they are still untested on the simulator**. Repaired on 29 December in `wake` in `iosApp/UITests/BrioUITests.swift`: it now waits until the keys are gone, then taps. **Not run yet**, that needs a Mac.

**Seen in the pictures, repaired on 29 December:** the slider "Volume in Brio" in Settings was pale blue and hard to see in a light look. It stood outside the part that hands out Brio's colours; `BrioLevel` in `BrioParametric.kt` now does. It compiles, and will be seen in the next build. **0.3.0 (11) still has the pale slider.**

**The four failures on the iPhone 11 simulator, 0.3.0 (10)**

| Test | Cause | State |
| --- | --- | --- |
| Poster, turned sideways | The app stopped. Most likely: Poster measured its lyrics in the background while the page was laid out, and the text cache in Compose for Apple devices has no lock. The crash report does not hold the message, so this is not proven | Repaired for the iPhone only. The test now turns it nine times, and the next run tries to record the message |
| Settings in the account card | The empty surface of the card counted as a button and lay over the keys for VoiceOver | Repaired in all cards |
| Lyrics, queue and pipeline | Test fault: beside the lyrics the keys go after 5 seconds, as on Android | Test repaired |
| Changing the player during a song | The same test fault. On 0.3.0 (11) it passed: the song went on from 0:06 to 0:50 | Test repaired |

The Poster code is the same in 0.2.0, so **your 0.2.0 very likely has this rare crash too**. Until the new version: do not turn the phone while Poster is open.

**Sound:** the iPhone's player, engine and lock-screen code is unchanged since the version on your phone, so nothing you approved can have changed there. I found no sound fault to repair.

**Never tested by anybody:** a real Google sign-in and YouTube video in Brio, Bluetooth, USB DAC, calls, long background play, battery, memory over hours, a real iPad, a party with a real iPhone, a real Navidrome server.

## 5. Files

| IPA | State |
| --- | --- |
| **0.2.0, use this one** | `iosApp/build/keep-0.2.0/Brio-iphone-trial-unsigned.ipa`, SHA-256 `5e83b4c65e8151dee876b9b77e5cbef18c8600da0c1500180f19f8d3d6952cb1` |
| 0.3.0 (10), do not install | `iosApp/build/trial-10/Brio-iphone-trial-unsigned.ipa`, SHA-256 `dc4e19ed5d50b5976e7e73df75261cc7025548805e261b98ef1c588ee18c1049` |
| 0.3.0 (11) with the repair, 11 of 12 on the iPhone 11 simulator | `iosApp/build/trial-11/Brio-iphone-trial-unsigned.ipa`, SHA-256 `844bb0656a1a4f91ba009316395d417072defa17183f5ab97504f55af7bac3b5`, commit `6217a276` |

Windows 1.23.3 and Android 1.23.5 are unchanged: no new files.

| Prepared, not public | Where |
| --- | --- |
| AltStore source and its generator | `distribution/altstore`, `.github/workflows/altstore-source.yml` |
| Release steps for all three | [brio-release-process.md](brio-release-process.md) |
| Party server | [brio-party-server-online.md](brio-party-server-online.md), section 6 |

**Hosting for parties:** stay with the free test server you already have ([how it is run](brio-party-server-online.md)). No second one is needed. It costs nothing and cannot run up a bill: when the free day is used up, parties pause. Health check at `/healthz`; an empty room ends after about 2 minutes; a lost device has 2 minutes to come back; limits per network; errors in plain words.

## 6. What blocks a public release

| Blocks | Which | Who |
| --- | --- | --- |
| No signing key for Android. All the rest of the signing was tried on 29 December with Android's test key and works; `distribution/android/check-apk.mjs` refuses every file that must not go out | Android | You, [brio-android-signing.md](brio-android-signing.md) |
| ReChord's author has not been asked about a public Android Brio. The licence allows it; asking is your own rule | Android | You |
| Android and Windows use YouTube's private interface. Google may block it or ask for its removal. A risk that ReChord has too, and no licence solves it | Android, Windows | Your decision |
| Google's verification, a privacy page ([draft](brio-privacy-draft.md)) and YouTube's logo | iPhone, only for Google accounts. Without them Brio can be released with that part "not set up" | You, then me |
| The next build has to pass on both simulators: queue, pipeline and everything on the iPad are open | iPhone | Your word, GitHub's Macs, then me |
| Then it has to be used on a real iPhone and iPad | iPhone | You |
| Decide the final app name in the system: `io.github.dodzminic.brio.trial` for good, or without `.trial` and starting anew | iPhone | You |
| Parties: the server that apps use by default was switched off by its owner. Yours is not online for the public | All, only for Listen Together | Your yes |

**Checked and fine:** GPL licence, notices and font licence are inside the apps; the source is public; no key, password or private address is in the project; the IPA holds nobody's signature; Google's sign-in stands only in the keychain and is never logged.

**Can wait:** crossfade, levelling and speed on the iPhone, translated pages, WebDAV and SMB, hearing a server song before it has arrived, a Windows start with an empty window that was seen before and is still open.

## 7. Your test list

For 0.3.0 (11), which has passed Poster sideways on the iPhone 11 simulator. Install it **over** 0.2.0, with Sideloadly as before. Do not delete the old one first: your music is inside it.

- [ ] Your songs, playlists and settings are still there
- [ ] The floating bar and mini player: nothing hidden behind them, all four tabs work, also with the phone on its side
- [ ] Local Music: Recently Added, Most Played, Hi-Res, Years
- [ ] Scrolling a long list is as smooth as before
- [ ] Change the player five times during a song: it never stops
- [ ] Open Poster and turn the phone ten times: Brio stays open
- [ ] Lock the phone for 10 minutes: it goes on, the lock screen's keys work
- [ ] Bluetooth off, or headphones out: it pauses
- [ ] A FLAC file: the pipeline names the right rate and bits
- [ ] Equalizer on, then close Brio and open it again: still set, same song waiting
- [ ] Save a playlist as a file and import it again
- [ ] The account card: Add account says honestly that it is not set up, or works after your Google step
- [ ] On an iPad: the side bar, upright and lying
- [ ] A party between the iPhone and the PC on the test server

The longer list is in [the install guide](brio-iphone-install.md), section 6.

## 8. Handover: where it stands and how to go on

State of 29 December 2026. **No Mac build is running and none may be started without the owner's word.** Nothing is merged or published.

**Commits, all on branch `brio-ios` of the fork**

| What | Commit |
| --- | --- |
| Code of the 0.3.0 (11) file, with the Poster repair | `6217a276`, tag `ios-trial-11` |
| Code of the 0.3.0 file that crashes | `16488717`, tag `ios-trial-10` |
| Newest code: the slider and the simulator test | `95fe783c`, no IPA of it yet |
| Newest of all | What `git log -1 fork/brio-ios` shows |

**Files to keep:** section 5. Never overwrite `iosApp/build/keep-0.2.0`, `trial-10` or `trial-11`; they are on the owner's PC only, not in Git.

**Tests still to do**

1. Done on 29 December: the repaired 0.3.0 (11) is built and its checksum matches.
2. Done on 29 December: 0.3.0 (11) on the iPhone 11 simulator, 11 of 12. Lyrics with queue and pipeline is still to do, after the test fault is repaired (section 4).
3. All 12 tests on the iPad simulator: never run with 0.3.0.
4. Look at the pictures that are missing: queue, pipeline, and everything on the iPad. The others from the iPhone 11 are in `iosApp/build/trial-11-iphone` and were looked at. Add iPad pictures to the AltStore source.
5. Done on 29 December on `95fe783c`: 3,536 tests on the PC, 0 failed; the iPhone's Kotlin and the TV app compile. Run it once more on the final release code.
6. The owner's list in section 7, on a real iPhone and iPad.

**What blocks a release:** section 6.

**The owner's steps, in this order**

1. Try 0.3.0 (11) on the iPhone, list in section 7.
2. Decide the app's final name in the system, with or without `.trial`. Google's app number is made for that name, so this comes first.
3. Done on 29 December: Google's app number. If the name in step 2 changes, change the bundle ID of the client at Google too.
4. Make the Android key: [brio-android-signing.md](brio-android-signing.md). The password stays with the owner.
5. Say yes or no to making the party server's address public: [brio-party-server-online.md](brio-party-server-online.md), section 6.
6. Ask ReChord's author about a public Android Brio.
7. Say when a Mac build may start. One new tag then covers the slider, the test and Google's number together.

**Checked on 29 December**

| What | Result |
| --- | --- |
| Party server online | Answers, refuses unencrypted use, still the version of 27 December; the project's code and settings have not changed since. Nothing deployed |
| AltStore | Generator 3 of 3 with the real 0.3.0 (11) file. Sample for review: `iosApp/build/altstore-sample/apps.json`. The switch `ALTSTORE_PUBLISH` is not set, the branch does not exist |
| Google | The owner's number is set on GitHub. Google accepts it with Brio's return address and permission. The next build holds it; a real sign-in is still to be tried |

**Commands to go on.** Run them in the `Brio-ios` folder, one after the other.

Run only the iPad simulator; the finished IPA is not built again:

```powershell
gh run rerun --job 162055484463 -R Dodzminic/Brio
```

This runs the tests as they were in `6217a276`, so lyrics with queue and pipeline can fail there for the same reason. A repaired test needs a new tag, and that builds the IPA again too.

GitHub allows this for 30 days after the first try (28 December). Later, start a new run of the same code instead, with these two:

```powershell
git tag ios-trial-12 6217a276
```

```powershell
git push fork ios-trial-12
```

See how it went:

```powershell
gh run view 52339596172 -R Dodzminic/Brio
```

"The job was not acquired by Runner" means that GitHub had no free Mac within 15 minutes: try some hours later. Tries so far: 23:25 (no), 23:42 (built, without the iPad), 00:43, 00:59 and 01:25 (no), 02:20 (the IPA only, no simulator), 05:22 (no), 05:38 (iPhone 11 yes, iPad no). The owner allowed two tries on 29 December; both are used.

When it is done, fetch the pictures into new folders. GitHub keeps them for 14 days:

```powershell
gh run download 52339596172 -R Dodzminic/Brio -n pictures-iPad-A16 -D iosApp/build/trial-11-ipad
```

The checksum of the IPA, to compare with section 5:

```powershell
Get-FileHash iosApp/build/trial-11/*.ipa
```

Poster sideways has passed on the iPhone 11 simulator. Keep the 0.2.0 file, to go back if the real iPhone shows a fault.

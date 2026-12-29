# One Brio: streaming on Windows, Android, iPhone and iPad

29 December 2026. Research and plan, and since the owner's yes on the same day also the result, in "What was done". **No server or release was changed, and no Mac build was started.** Sections 1 to 12 stand as they were written before.

How sure each fact is: **[code]** read in the source, **[seen]** run and looked at, **[official]** the provider's own page, **[inferred]** follows from the code but was not reproduced.

| Class | Meaning |
| --- | --- |
| **Verified** | Run, with the result seen or measured. "Sim" means on a simulated device only |
| **Untested** | Built, but never tried with the real thing |
| **Planned** | Not built; can be done |
| **Unsupported** | Not allowed or not possible |

## What was done

Steps 1 and 3 to 7 of the plan in section 7 are built. Step 2 was ready before. **Nothing of it has run on an iPhone or a simulator yet:** this PC can compile the iPhone's Kotlin, but not link it, and not compile the Swift.

| Built | How | State |
| --- | --- | --- |
| A server song is heard while it arrives, from about one second of sound on | `ArrivingFile.kt` counts what is here, `Arriving.kt` holds the connection and Apple's reader, each on its own thread | Counting **tested on the PC** with cut-off, slow, wrong and part-less answers. Reader **compiles, never run** |
| Files with their index at the end, and jumping to a place not here yet | Asks the server for that part first, then for the rest | Tested on the PC; reader never run |
| The song runs dry on a slow connection | It stands still, shows "Loading" and goes on by itself, then with three seconds ahead | Compiles, never run |
| Lost connection | Three more tries after 1, 3 and 8 seconds from the same byte. After them it stops where it is, and Play tries again from there | Tested on the PC, apart from the player's part |
| Refused sign-in, "ask later" | Never tried again by itself | Tested on the PC |
| Another file under the same name in the middle of a song | Noticed by its length; the two are never mixed | Tested on the PC |
| Next song | Fetched whole while this one plays, and follows without a gap when rate and channels are the same. If it is not here in time, it starts as above | Compiles, never run |
| Background | Asks iOS for time while music is awaited and none is heard; iOS gives about half a minute | Compiles; **only a real, locked iPhone proves it** |
| Opus, Ogg, APE, WavPack, DSD, WMA and a few more | Asked for as MP3 with 320 kbps. Says "Converted by your server" and "Lossy", costs points in the pipeline, has no Lossless mark, also not in lists | Mark and address tested on the PC; **no real server tried** |
| Kept server songs | At most 30 and 1 GB, but always the newest three | Tested on the PC |
| App ID `io.github.dodzminic.brio` | App, tests, AltStore file, documents; the IPA check refuses any other | AltStore test passed; the check itself runs with the build |

**The way back is inside:** more than two channels, a server that does not say how long the file is, converted songs, and whatever Apple's reader refuses are heard once they are here whole, as before. Own files take the same way through the engine as before.

**New simulator test:** `testServerSongPlaysWhileItComes` with a server that exists only inside the test (`TestServer.swift`). It sends slowly and drops the connection once. The song must be heard before all of it is here, go on after the loss, and lead into the next one with the app in the background. With it there are 13 tests.

**Tests on the PC, 29 December:** 3,547 run, 0 failed (shared 295, shared screens 156, Windows 964, Android 2,124, players 8), 11 of them new. The TV app compiles, and so does the iPhone part for iPhone and simulator. After these tests four small repairs went into the iPhone part alone; it was compiled again.

**Known limits:** a song that stopped after a lost connection and is played on may count twice in "Most played". A file that the server changes without changing its length is not noticed.

**The one build waits for:** the owner's second Google number (section 8) and the owner's word. Then the tag `ios-trial-12` makes the IPA and runs both simulators.

## In short

1. **The iPhone's biggest gap is not Google.** It is that a song from your own music server has to arrive completely before it is heard. Windows and Android start at once. This can be repaired without touching the players or the look.
2. **Google sign-in will not bring music streaming to the iPhone.** The official way gives playlists, liked videos, search and YouTube's own visible player. It gives no background sound, no equalizer and no lossless.
3. **Both reference projects get YouTube music through its private interface.** That explains why they seem to do more. YouTube's rules forbid it, so it is not proposed here.
4. **The full experience is possible with two sources:** files on the device, and the listener's own OpenSubsonic server such as Navidrome.
5. **Drop `.trial` now or never.** The next build is the cheapest moment, because only your iPhone has the old one.

## 1. How streaming works in the three apps

| | Windows 1.23.3 | Android 1.23.5 | iPhone and iPad 0.3.0 |
| --- | --- | --- | --- |
| Sound engine | Brio's own, FFmpeg decoding, Windows output | Media3, plus ReChord's direct USB path | Brio's own on Apple's `AVAudioEngine` |
| Online song | Read in pieces, decoded some seconds ahead on its own thread | Read in pieces through a cache on disk | **Downloaded whole, then played** |
| Kept on disk | Motion covers only, not the sound | Sound, 512 MB unless changed | The last 30 server songs, counted by number, not size |
| Next song | Prepared early | Its beginning is fetched early | Fetched whole as soon as this one starts |
| Connection breaks | A piece is asked for again | Error recovery of its own | **No second try: playing stops with a message** |
| YouTube | Private interface, web sign-in | Private interface, web sign-in | Official interface, YouTube's visible player |
| Own server | OpenSubsonic | OpenSubsonic, WebDAV, SMB | OpenSubsonic |
| Add-ons | Yes | Yes | No |
| Source rules in code | `MusicProvider` | `MusicSource` | One server, no common rule yet |
| What a song really is | Measured by the decoder. A source that sends lossy as lossless is no longer believed | From the decoder | From the opened file |

All **[code]**. Main places: `DesktopRangeStream`, `DesktopDecodeAhead`, `FormatCheck`; `AudioCache`, `ChunkedDataSource`, `SourceResolver`; `Deck.kt`, `Player.kt`, `PrivateServer.kt`.

**Four faults this comparison found on the iPhone**

| Fault | Effect | Sure? |
| --- | --- | --- |
| A server song waits for its last byte | A long silence with large Hi-Res files or a slow connection | **[code]**, marked there as a known shortcut |
| While such a song loads, the engine rests. Nothing asks iOS for time in the background | With the phone locked, iOS may put Brio to sleep, and the music does not go on. Mostly when you skip, or when the next song is not here yet | **[inferred]** |
| One failed request ends playing | A short loss of signal stops the music | **[code]** |
| Opus, Ogg, APE, WavPack and DSD on the server are listed, but Apple's reader cannot open them | The song is offered and then refused | **[code]** for our list of types; **[inferred]** for each format |

## 2. The two reference projects

Both are GPL-3.0, like Brio. Reading them is fine. Copying needs credit and the same licence, and nothing was copied for this report.

| | `bagumamartin/BitChord` (1.3.0) | `Spvteam/bitchord-ipados` (1.8-beta1) |
| --- | --- | --- |
| Alive | Yes, last change 28 December | Quiet since 24 October |
| Built with | Apple's own screens, shared Kotlin, sound engine in Rust | Shared Kotlin and Compose, as Brio |
| Lowest iOS | 18 (Brio: 16) | 16 |
| Online sound | Pieces of 1 MB, played while they arrive | Plain Apple player on a web address |
| Formats | FLAC, ALAC, MP3, AAC, Opus, Vorbis, WAV, AIFF, DSD turned into normal sound | Whatever Apple's player opens |
| Gapless, crossfade, equalizer | In the engine | Written, but **not connected** |
| Sources | YouTube private, add-ons, modules with foreign code, WebDAV, SMB | YouTube private, Spotify sign-in |
| Google sign-in | Web page, cookies | Web page, cookies |
| Quality mark | Opens the stream and measures it before believing the source | Not found |
| Parties | Own client, the listener brings a server | Not looked at |

**The second project is not what its papers say.** It calls itself 100% done with 279 or 284 passed tests. In the code, its engine with two decks never receives a song, its crossfade jumps straight to the end, and a plain Apple player makes the sound. The one audio test I looked into tests a stand-in written in Python (`MockAVAudioEngine`), not the app. It is no model for us. **[code]**

**The first project is serious work, but not proof of a calm iPhone app.** Its open reports of 27 and 28 December, from users and not checked by me: songs do not play, also in an older version that had worked; music stops 2 to 5 minutes after the screen goes off; no keys on the lock screen; warm phone and empty battery.

**Ideas worth taking, written anew in our own way**

| Idea | For Brio |
| --- | --- |
| Play a file while it is still arriving | Yes, the main step of the plan |
| Measure a stream before calling it lossless | Windows does so already. The iPhone reads it from the file |
| Session first, engine second | Already learned from it and credited |
| Read the signature's end date and warn before the 7 days are over | Good for January |
| Show the lyrics by what is heard, not by what is prepared | Brio already asks the engine's clock |

**Not to take:** the private YouTube interface and everything that gets around its protection; foreign program code from modules; cookies as a sign-in; its Rust engine, which would be a third engine to look after and holds a part under LGPL with duties of its own; names, icons, screens and Dolby marks.

## 3. What YouTube and Google allow

| Question | Answer |
| --- | --- |
| Sound while the video is not on screen | Forbidden |
| Sound without the picture | Forbidden |
| Storing or offline | Forbidden without YouTube's written yes |
| Interfaces that are not documented | Forbidden without a clear yes |
| Keeping account data | 30 days at most, apart from the sign-in itself. Brio already does so |
| Searches | 100 a day for **all users of Brio together**. Everything else: 10,000 units a day |
| Sign-in while the project is in "Testing" | At most 100 named test users; the sign-in ends after 7 days |

All **[official]**: [rules for developers](https://developers.google.com/youtube/terms/developer-policies), [limits](https://developers.google.com/youtube/v3/determine_quota_cost), [test users](https://support.google.com/cloud/answer/15549945).

**How far it can grow.** 100 searches a day are used up by about 20 people with 5 searches each. For a public beta YouTube has to stay an extra, never the main way to find music. More needs a request to Google and a check of the app.

**Windows and Android are the open risk.** They use the private interface with web cookies, as ReChord does. Nothing in this plan changes that. It can stop working on any day, and a public release under your name carries that risk. This stays your decision.

### Google sign-in, point by point

| Point | State |
| --- | --- |
| App number | Set, accepted by Google. In no finished IPA yet |
| Way back into the app | Accepted; wrong ones are refused |
| Keychain | This device only, not in backups, never logged. **Untested** on a device |
| Renewal | One minute before the end, or when refused. Covered by tests on the PC |
| Several accounts, switching, signing out | Built, **untested** with a real account |
| Sideloadly, AltStore | Brio never sends its app ID to Google, so a changed one should not matter. **Untested** |
| App Check at Google | Must stay **off**. A sideloaded app could not pass it |
| Public use | Needs a home page and privacy page on a web address you own and have confirmed, and a video. I found no Google page that says a `github.io` address is enough. Whether `youtube.readonly` counts as "sensitive" is shown in your own Google console; I could not confirm it from the public pages |
| Unused number | Google deletes a number that nobody uses for six months, after a mail |

**A signed-in Google account therefore means "my YouTube lists are here". It does not mean "music streaming works".**

## 4. Feature parity

| Feature | Windows | Android | iPhone and iPad |
| --- | --- | --- | --- |
| Own files: FLAC, ALAC, WAV, AIFF, MP3, AAC | Verified | Verified (Sim) | Verified: playing by you on 0.2.0; not every format was tried |
| Opus and Ogg files | Built in, own files not tried in this review | Built in, own files not tried in this review | Planned, January |
| DSD | Verified, converted. DoP untested | Untested on a DAC | Planned, January or later |
| Own server: search, albums, playlists | Untested with a real one | Untested with a real one | Untested with a real one |
| Server song starts at once | Untested with a real one | Untested with a real one | Built, **untested** |
| Going on after a short loss of signal | Untested with a real one | Untested with a real one | Built, **untested** on a device |
| Background and lock screen | Not needed | Verified (Sim) | Verified (Sim) for own files; long use open |
| Gapless | Verified | Verified (Sim) | Untested by ear, same rate and channels only |
| Crossfade, levelling, speed | Verified | Verified (Sim) | Planned, January |
| Tone, parametric equalizer, crossfeed | Verified | Verified (Sim) | Verified (Sim) |
| ReplayGain | Part of levelling | Part of levelling | **Not there yet**: the iPhone neither reads nor uses the tags. Planned, January |
| Quality mark and Audio Pipeline | Verified | Verified (Sim) | Mark verified by you; pipeline page open |
| Digital and Signature players, Studio | Verified | Verified (Sim) | Verified: you, and 11 of 12 simulator tests |
| Atmosphere, Lyrical 2.0 | Verified | Verified (Sim) | Verified (Sim) |
| Playlists, favourites, history | Verified | Verified (Sim) | Verified (Sim) |
| Listen Together | Verified, code against code | Verified, code against code | Verified, code against code. No real phone yet |
| Google account, several profiles | Verified | Untested on a real device | Untested |
| YouTube playlists and liked | Verified | Untested on a real device | Untested, official way |
| YouTube as music: background, sound only, equalizer | Works, private interface | Works, private interface | **Unsupported** |
| Personal mixes, radio, YouTube Music's Home | Works, private interface | Works, private interface | **Unsupported** |
| WebDAV, SMB | Not offered | Built in ReChord | Planned, January or later |
| Add-ons | Yes | Yes | Your decision, not in this beta |
| Jamendo | Off, licence open | Off | Off |
| Proven bit-perfect | Only in WASAPI Exclusive, by its own check | Only when Android proves it | **Unsupported**: iOS does not let an app prove it |

"Works" is not the class "verified": it means that the app does it today, by a way YouTube does not allow. Row by row detail on looks and pages stays in [the parity list](brio-mobile-parity.md).

## 5. What can be done, and what needs more

**Reliable and legitimate, with what we have**

- Everything with own files, in the background, with every player, equalizer and pipeline.
- The same with the listener's own server, up to the quality of the file. Lossless and Hi-Res when the file is.
- Official YouTube: lists, a few searches, visible video.
- Parties, where each phone plays its own copy.

**Needs a provider, a permission or more work**

| Wanted | Needs |
| --- | --- |
| A large online catalogue as real music, in the background | A contract with a music service. No free and lawful one was found in this review |
| Free music by independent artists | Jamendo's answer to the licence question |
| Google accounts for everybody | Google's check, a web address of yours, a privacy page |
| More than 100 searches a day | Google's yes |
| Add-ons on the iPhone | Your decision: the app cannot know whether an add-on may give out its music |
| Opus and DSD on the iPhone | Decoders of our own, with licence notes and heat measured |
| Car screen | Apple's permission and the paid programme |

## 6. What we can reuse

| Part | Where it is | For |
| --- | --- | --- |
| Server language, already common to all | `SubsonicServer.kt` | Unchanged. Only a second address for converted songs is added |
| Queue, tone, filters, limiter, crossfeed | shared code | Unchanged |
| "Decode ahead on a thread of its own" | Idea of `DesktopDecodeAhead` | The same on the iPhone |
| Reading in pieces | Idea of `DesktopRangeStream` | The same, new common code with tests on the PC |
| Apple's reader that takes bytes from us | `AudioFileOpenWithCallbacks`; our Kotlin tools know it | Reads FLAC, ALAC, AAC, MP3 and WAV while they arrive. **Not tried yet** |
| Pipeline, quality marks | shared | One new line: "Converted by your server" |

## 7. Recommended way

Keep one look, one queue, one set of sound filters, and let each system keep its own engine. Do not bring in a new engine and do not rewrite the sources of Windows or Android.

```
own file ──────────────┐
own server, in pieces ─┴→ reader → Brio's filters → Apple's engine → output
YouTube (official) ──────→ YouTube's visible player, apart from all this
```

### The one build candidate, after your yes

| # | Change | Size | Checked by |
| --- | --- | --- | --- |
| 1 | App ID without `.trial` (section 8) | Small | The IPA check, then your iPhone |
| 2 | Google number, slider colour, simulator test: done already, only to be built | None | Simulator, your sign-in |
| 3 | **Server songs play while they arrive.** New common class `ArrivingFile` (which bytes are here, which are needed); a small reader in the iPhone part; `Deck` takes its pieces from either. Reading gets its own thread, so that pause never waits for the network. If a file cannot be read this way, Brio waits for all of it, as today | Large | Tests on the PC with cut-off, slow and wrong answers; simulator |
| 4 | Up to three tries after a lost connection, going on from the same place. Never after a refused sign-in | Small | Tests on the PC |
| 5 | Time in the background is asked for while the next song is on its way | Small | Simulator partly, **your locked iPhone** |
| 6 | A format Apple cannot open is asked for converted, only if the server offers it. Shown as "Converted by your server" and **never** as lossless | Medium | Tests on the PC, a real server |
| 7 | The kept server songs get a limit in size, not only in number | Small | Tests on the PC |

Files: `shared/.../sources/SubsonicServer.kt`, new `shared/.../playback/ArrivingFile.kt`, `brioIos/.../Deck.kt`, `Player.kt`, `Library.kt`, `PrivateServer.kt`, `Pipeline.kt`, `iosApp/project.yml`, `distribution/altstore/brio.json`. **Nothing in Windows or Android changes**, and own files keep today's path through the engine.

If step 3 turns out worse than today in the tests, it is left out and the rest is built. The old way stays inside as the way back.

**Order:** steps 1 and 3 to 7 on this PC, all tests, one review, then **one** new tag that makes the IPA and runs both simulators. Before the tag I ask you again.

## 8. The permanent app ID

From `io.github.dodzminic.brio.trial` to **`io.github.dodzminic.brio`**, the same as on Android.

**To the iPhone this is another app.** Nothing moves by itself:

| What | What happens |
| --- | --- |
| Installed 0.2.0 or 0.3.0 | Stays, beside the new one, with the same name and icon. Two of the three places a free Apple account has are then used |
| Music | Stays in the old app. Copy it in the Files app, from the old Brio folder to the new one |
| Playlists | Save each as a file in the old app, import in the new one after the music is there |
| Settings, Studio, own scenes, favourites, history | **Not carried over.** Set again. Own equalizer tunings can be exported |
| Private server, Google | Sign in again. The old keychain entries are not visible to the new app |
| Google | Make a **second** iOS client with the new ID, and keep the old one until sign-in works. I could not confirm that Google lets the ID of a finished client be changed. Then the new number goes into the variable on GitHub |
| AltStore source | Never published, so nobody is affected. One line changes |
| Windows, Android | Nothing |

**A finding about AltStore and Sideloadly.** With a free Apple account AltStore signs Brio under a longer ID: ours plus the code of your Apple account **[code of AltStore]**. Sideloadly's page does not say clearly what it does. So Brio from Sideloadly and Brio from AltStore can be **two different apps** on the same phone, each with its own music. The rule for you and every tester: choose one tool and one Apple account, and stay with both.

**Steps, none done yet**

1. You agree.
2. You make the second client at Google: type iOS, ID `io.github.dodzminic.brio`. You send me the number; it is not a secret.
3. I change `iosApp/project.yml` (app and tests), `distribution/altstore/brio.json`, the documents and the GitHub variable, and let the IPA check refuse any other ID.
4. The one build.
5. You install it **beside** the old one, copy music and playlists, try the sign-in.
6. Only when all is there you delete the old app. **Deleting it deletes the music inside it.**

**Way back:** the old app and both IPA files stay as they are. After the first public release the ID never changes again.

## 9. What still blocks a release

| Blocks | Platform | Who |
| --- | --- | --- |
| Signing key. Steps and backup: [brio-android-signing.md](brio-android-signing.md). The test of the whole signing way passed with a throwaway key | Android | You |
| App ID `io.github.dodzminic.brio` is checked and final. A test APK can never be updated to a signed release: it has to be removed first | Android | Known, for the guide |
| ReChord's author has not been asked | Android | You |
| YouTube's private interface | Windows, Android | Your decision |
| One build with everything, 12 of 12 on both simulators; the iPad was never run with 0.3.0 | iPhone, iPad | Your word, then me |
| A real iPhone, a real iPad, a real Navidrome server | iPhone, iPad | You |
| Google's check, only for accounts for everybody | iPhone | You |
| [Privacy text](brio-privacy-draft.md) needs a contact address and a place | iPhone | You |
| The party server's address is not public. The existing one is ready and will be reused, nothing new is needed | All, for parties | Your yes |

**Prepared and switched off:** AltStore source and its generator, the [release steps](brio-release-process.md) for all three systems, the APK check, and a draft of the [guide for beta testers](brio-beta-guide.md).
**Release automation as it is:** Windows and Android are built on your PC, since your key never leaves it. The iPhone file is built on GitHub. AltStore's list is made from the published release. You press "publish".
**Licences:** GPL-3.0 text, notices and source are in place. Apple's store does not fit well with GPL and is not a goal.

## 10. Effort and tests

| Work | Difficulty | Main risk |
| --- | --- | --- |
| Songs that play while they arrive | High | The sound thread must never wait. MP4 files with their index at the end |
| Converted formats | Medium | Servers differ |
| Tries, background time, size limit, app ID | Low | Only a real phone proves background time |
| Google's check | Outside our hands | Can take long |

Writing the code is the short part. The test runs and GitHub's wait for a free Mac decide the time, and that wait cannot be predicted: several of our tries found none.

**Tests before the build:** all tests on the PC (3,536 passed on 29 December on this code, not repeated since nothing changed) and new ones for steps 3, 4, 6 and 7; the iPhone's Kotlin compiles; Windows, Android and TV as before.
**Tests after it, on real devices:**

- [ ] Large Hi-Res song from a real server: how long until the first sound?
- [ ] Lock the phone, let ten server songs play, skip some from the lock screen
- [ ] Switch from Wi-Fi to mobile data during a song
- [ ] A file of every type; the mark and the pipeline tell the truth
- [ ] An album without gaps, by ear
- [ ] One hour with a Signature player: warmth and battery
- [ ] Google: sign in, close, open, second account, sign out
- [ ] An update over the new version keeps music, settings and sign-in

## 11. The first public beta for iPhone and iPad

**In:** own files, the own server with this repair, all players, Studio, Atmosphere, Lyrical 2.0, equalizer, pipeline, playlists, background and lock screen, parties by own server address.

**In, marked as a test:** Google accounts, for up to 100 people you name yourself, with the 7-day limit said openly. Without Google's check it is better to leave this part "not set up" in the public file.

**The description must say:** Brio plays music you own or host. YouTube is an extra with YouTube's own player. No promise of streaming a catalogue, of bit-perfect sound, or of the same sources as on Android.

## 12. After the beta, in January

1. Crossfade, levelling with ReplayGain, speed.
2. Opus and Ogg on the device itself, then DSD turned into normal sound.
3. WebDAV, then SMB. A common rule for sources on the iPhone comes with the second source, not before.
4. A reminder before the 7 days are over.
5. Song table on the iPad, translated lyrics, translated pages.
6. Taking settings along in one file, for all three systems.
7. Widgets and car screen, if Apple's rules allow them without a paid account.

## Not checked

Neither reference app was installed or built; I read their code and papers. The new way of reading has not been tried. Whether iOS really puts Brio to sleep between two server songs was not reproduced. Sideloadly's handling of the ID is not documented clearly. This is no legal advice.

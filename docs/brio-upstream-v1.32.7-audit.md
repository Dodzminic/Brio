# ReChord changes since Brio's base: what to take and what to leave

Read-only audit, 2026-12-28. ReChord's `main` is at `185375a6` (v1.32.7). Brio branched from `dc53b481` (v1.21.2).
Between them are 226 changes, not counting merges. (The count of 207 was made at v1.32.6.) Nothing was merged or
rebased. The older audit, up to v1.30.0, is [brio-upstream-v1.30-audit.md](brio-upstream-v1.30-audit.md).

How it was done: every change was placed in one group by its title and the files it touches. The messages or code of
about 45 changes were read, and 22 shared-code patches were tried against the Android branch with
`git apply --check`. The other changes were judged by title and files only.

## Result

| Group | Changes |
|---|---|
| Security and data safety | 3 |
| Crashes and stability | 19 |
| Audio and USB playback | 37 |
| Interruptions, queue and background play | 7 |
| Android compatibility | 6 |
| Sign-in, network and services | 25 |
| Speed, memory and battery | 11 |
| Useful features | 31 |
| Conflicts with Brio's own design | 19 |
| Not allowed under Brio's rules | 6 |
| Not relevant to Brio | 31 |

| Decision | Changes |
|---|---|
| **Taken** | 3 |
| Already in Brio | 8 |
| Adapt later | 28 |
| Later | 99 |
| Owner decides | 2 |
| Skip | 55 |

**Taken now** (small, separate from everything else, and checked by the tests):

| Commit | What it fixes | Where |
|---|---|---|
| `6ab84f75` | Dragging a song up the queue no longer stops halfway | shared screens |
| `eef85018` | Discord status reconnects when its socket is cancelled, instead of staying silent | shared code; only that part of the change |
| `4e7273e3` | Sign-in cookies of the built-in web page stay out of Android's automatic backup | Android; only that part of the change |

The Android app has no other open item in the security group. Two data-safety fixes (`63a7500a`, `528fe271`) were
already covered by Brio's own work.

## Recommended order for later

1. **Small Android fixes, one at a time:** `d8a65994` (a USB-C charger is taken for headphones), `b988d1ed` (queue from
   a playlist search), `f4443265` (saved queue at start), `cb3ddce1` (large downloads). Low risk; each needs a look on a
   real phone.
2. **Playback with the screen off:** `f8d3c131`, `b17531ac`, `fa6999dc`. Medium risk: they touch the playback service, which has a line limit.
3. **Lyrics matching:** `288c393d`. 16 of its 17 parts fit. It can change which lyrics a song gets, so it needs its own comparison run.
4. **USB and DAC group:** 33 changes from `ed4ff70b` to `e731806e`. Take them **together or not at all**; they build on
   each other and include native code. `16435b64` and `5d36a794` in this group prevent sudden loud output, which makes
   the group the most valuable one. It needs a real DAC and somebody listening at low volume first.
5. **Library and tag rework:** `ade9b688` → `f415c849` → `c1034153`, then `5027ee60` → `b8110ded` → `2c17e381`. High risk: new storage for the library.
6. **Playlists and likes:** `16caad41` → `20947a7a` → `652b215a` → `635c2c87` → `a746600b`. High risk: touches saved playlists.

## Questions for the owner

- **`ffeda6b9`**: "Add to queue" would place a song before the rest of the album instead of after it. Which one should Brio do?
- **`2f2dcf1f`, `d277ab12`**: ReChord now calls output bit-perfect in some cases with software volume. The advice is
  not to take this: changed samples are not bit-perfect.
- **`032aa7f2`**: allows plain `http` to a server at home on Android. Useful for a party server on one's own PC, but it
  loosens a protection.
- **`3cae66da`**: Discord through its official sign-in. It needs a Discord application in Brio's own name.

## Not taken on principle

- Sign-in to paid music services without the service's permission (the Qobuz group).
- ReChord's players, icons, names, statistics server and report server. Brio has its own look and collects nothing.

## Licence

Both projects are GPL-3.0. Taken code keeps that licence, and the credits in `README.md` and `NOTICE` stay. Each port is
listed in the sync log of [UPSTREAM-SYNC-POLICY.md](UPSTREAM-SYNC-POLICY.md).

## Every change

Titles are ReChord's own. "Modules" are the folders with changed code.

### Security and data safety

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `63a7500a` | fix(tags): keep the original track intact when a tag write fails (#46) | app | Already in Brio | Same risk already closed in Brio (dd7515f9) |
| `528fe271` | fix(playlists): stop a failed load from wiping saved playlists (#47) | app | Already in Brio | Same risk already closed in Brio (dd7515f9) |
| `4e7273e3` | fix: resolve video lyrics crash, FLAC resync, Discord 2FA, Android Auto art, sleep stut | app, shared, tv | **Taken** | Only the backup part: sign-in cookies stay out of Android's backup |

### Crashes and stability

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `6c0d7e3d` | fix(lyrics,local): strip v1/v2 prefixes, unify loading dots, keep Album Artist track order | sharedUi, shared, app | Already in Brio | Voice prefixes already taken in 1.22.x |
| `72ebc501` | fix(local): persist MP4 track numbers in place, invalidate album cache on tag edits, and p | app | Adapt later | Only matters with Android tag editing |
| `24d54bbf` | fix(local): key Tag Editor metadata load by videoId and fail closed on malformed MP4 write | app | Adapt later | Refuses a damaged MP4 write; wanted with tag editing |
| `5027ee60` | feat(tags): build universal streaming audio tag engine and fix Scoped Storage writes | app | Adapt later | New tag engine; large |
| `b8110ded` | fix(tags): harden storage rollback, fail-closed bounds, and CUE/player sync | app | Adapt later | Rollback for tag writes; needs 5027ee60 |
| `3380d33e` | fix(local): resolve streaming sidx, play-history clear race, and cross-store URI sync | app | Later | Needs ade9b688 |
| `635c2c87` | fix(likes,local): gate Now Playing likes, harden playlist removal, and sync artwork edits | tv, sharedUi, app | Later | Needs 652b215a |
| `f19e46d9` | fix(audio): polish AIFC FVER sniff, 8-bit sowt PCM, and shelf sort key trim | app | Adapt later | Same |
| `70275943` | fix(player,gateway,usb): fix lyrics loading crash, idle WebSocket drop crash, and USB feed | shared, sharedUi, app | Already in Brio | Crash guards taken in 57772351 |
| `6afe5725` | fix(settings): key searchable rows and isolate appearance search helpers | app | Adapt later | Repeated keys in settings search; look for the same in Brio |
| `eef85018` | fix(stability,release): harden startup, updater, gateway, and prepare v1.30.1 notes | shared, app | **Taken** | Discord reconnects after a cancelled socket |
| `6ab84f75` | Fix upward track reordering in playlists and queues (#90) | app, sharedUi | **Taken** | Dragging a song up in the queue no longer stops halfway |
| `a746600b` | fix: harden playlist lifecycle, snapshot cache, and exact track playback | app, shared | Later | Playlist life cycle; large |
| `2c17e381` | fix(local): prevent missing metadata during library scans | app | Adapt later | Missing details during a scan; needs 5027ee60 |
| `8f03f174` | fix: harden pre-release crash, OOM, and exception safety | sharedUi, shared, app | Later | Bounds for secure DNS and sharing; most parts do not exist in Brio |
| `cb25e2dc` | fix(artist,menu): harden discography hydration, header art settle, and viewmodel budget | shared, app | Later | Needs d81e68d7 |
| `b9ccc46c` | Fix: Indonesian and Hebrew UI stayed in English on Android (#138) | none | Already in Brio | Hebrew and Indonesian; fixed in Brio (7355bf47) |
| `b1f77921` | fix(lyrics): never crash on an unusable poster text size | sharedUi | Already in Brio | Taken in 57772351 |
| `d11a734b` | fix: stabilize default skin controls, liked-song downloads, and CBR seeking | app, sharedUi | Adapt later | Default layout is not wanted; seeking in DSD files is |

### Audio and USB playback

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `ffbea874` | Fix ReplayGain pipeline and separate local files from online quality upgrades | app, sharedUi, shared | Later | ReplayGain on Android; check with tagged files |
| `ed4ff70b` | feat(audio): integrate usbdac direct USB engine, native DSD/DoP, and LG/DAP Direct PCM (v1 | app, build.gradle.kts, NOTICE, tv | Later | Direct USB engine; large, native code, needs a real DAC |
| `1fd7a8a6` | fix(usb): restore Direct USB anti-stutter guards and Android focus handoff | app | Later | Part of the USB group |
| `7bea441c` | feat(audio): surface bit-perfect block reasons, live fidelity card, and zero-bleed disconn | app | Later | Part of the USB group |
| `ea7ac575` | feat(usb): sync hardware volume/mute, add UAC3 BADD fallback, and capture USB feedback tra | NOTICE, app | Later | Part of the USB group |
| `5ad8007b` | fix(audio): prevent Direct PCM deep-buffer downgrade and enforce integer PCM on LG Quad DA | app | Later | Part of the USB group |
| `72ad99df` | feat(audio): harden universal DAC/DAP routing, jack detection, DSD/DoP, and diagnostics | app | Later | Part of the USB group |
| `25745eb5` | fix(audio): isolate exclusive DAC driver from Android Auto, Cast, and Wear OS | app | Later | Part of the USB group |
| `ea2f1a9e` | fix(audio): stop Bluetooth proxy leak, display MQA passthrough, and verify matched direct  | sharedUi, app, shared | Later | Part of the USB group |
| `8bfd41fb` | fix(audio): stabilize raw DSD fallback, USB option rebuilds, and startup diagnostics | app | Later | Part of the USB group |
| `cb6a887c` | fix(usb): stop Direct PCM disk poisoning, make MediaVolumeGuard controllable, and observe  | app | Later | Part of the USB group |
| `603ba074` | fix(playback): preserve AudioOutputStatus decoder and exactness across gapless and reused- | app | Already in Brio | Same fault fixed in Brio (58821882) |
| `e1bdfa45` | fix(audio): keep Direct USB awake on screen-off, stop resume underruns, and fix Direct PCM | app | Later | Part of the USB group |
| `283890bb` | fix(audio): prevent misplaced bit-perfect waiting banners across active, idle, and non-DAC | app | Later | Part of the USB group |
| `187b33bf` | fix(player): honor player theme in landscape and harden Bluetooth volume sync | app, sharedUi | Adapt later | Bluetooth volume; needs real headphones |
| `78b38b79` | fix(usb): auto-retry transient transfer opens, stop disconnect retry storms, and cache And | app | Later | Part of the USB group |
| `b17531ac` | fix(audio): align speaker spatialization attributes and clean up 3003 recovery logs | app | Adapt later | Recovery after an output error |
| `03955ffb` | fix(usb): stabilize Direct USB DAC playback and rate switching | app | Later | Part of the USB group |
| `7526ad57` | feat(usb): persist positive PCM DAC capabilities and winning wire depth | app | Later | Part of the USB group |
| `2f2dcf1f` | fix(audio): remove volume-based fidelity deductions and pipeline verdicts | app | Owner decides | Changes how volume counts in the fidelity report; Brio must stay honest |
| `3377d0d0` | fix(usb): open Direct USB to 0 dB on close and stop overriding Android 14+ USB volume | app | Later | Part of the USB group |
| `acc6a72e` | fix(usb,playback): preserve background guards across transitions and add 05ac:110b quirks | app | Later | Part of the USB group |
| `d45fbd94` | fix(usb): make Extended compatibility brand-agnostic with per-DAC auto-persistence | app | Later | Part of the USB group |
| `16435b64` | fix(usb): stop 0 dB close spikes on hardware-volume DACs and escalate mid-stream feedback  | app | Later | Part of the USB group; prevents a loud jump |
| `87ccbd62` | fix(usb): restore DAC original hardware volume on active-playback Direct USB close | app | Later | Part of the USB group |
| `eebd8f8e` | fix(usb): keep Direct USB playing through DAC faults | app | Later | Part of the USB group |
| `fbe5e16a` | fix(upgrade): switch to a lossless copy on Direct USB | app | Later | Part of the USB group |
| `f8f8e7cf` | fix(usb): keep the Android 14+ driver bit-perfect after a release | app | Later | Part of the USB group |
| `bc52c061` | fix(usb): keep playing when a DAC drops off and returns | app | Later | Part of the USB group |
| `2786f623` | fix(usb): never leave a DAC near-silent | app | Later | Part of the USB group |
| `bb622fa4` | feat(usb): software volume for DACs that ignore USB volume | app | Later | Part of the USB group |
| `daf2a0cd` | fix(usb): give a DAC its own level back when its volume control is lost | app | Later | Part of the USB group |
| `0c82eef6` | chore(diagnostics): describe a USB DAC that cannot be claimed | app | Later | Part of the USB group |
| `5d36a794` | fix(usb): software volume never starts louder than the DAC was | app | Later | Part of the USB group; prevents a loud jump |
| `5f28bea1` | feat(audio): say why DSD plays as PCM and when Direct USB could not open | app | Later | Part of the USB group |
| `d277ab12` | fix(usb): keep Bit-Perfect shown at any software volume | app | Owner decides | Calls software volume bit-perfect; Brio must not |
| `e731806e` | fix(audio): retry exact output on the internal DAC after a format change (#158) | app | Later | Part of the USB group |

### Interruptions, queue and background play

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `e1037874` | refactor(queue): unify 4-tier playback queue, live playlist sync, and Now Playing UX | sharedUi, tv, shared, web, app | Later | New queue model; changes what Next plays |
| `ec81bf66` | fix(queue): tighten Repeat-All reorder/jump and Cast/Watch station pivot | web, tv, shared, app | Later | Needs e1037874 |
| `ffeda6b9` | fix(queue): restore top-of-queue FIFO insertion for Add to Queue | web, shared, app, tv, sharedUi | Adapt later | Changes where "Add to queue" lands; the owner should choose |
| `fa6999dc` | fix(audio,jellyfin,build): harden screen-off playback (#114), OOM/crash guards, and releas | shared, tv, app | Adapt later | Playback with the screen off; Brio already keeps Wi-Fi awake |
| `b988d1ed` | fix(queue): preserve full playlist queue when playing in-playlist search results | app | Adapt later | Playing a search result keeps the whole playlist as queue |
| `f8d3c131` | fix(playback): recover from output errors with the screen off | app | Adapt later | Recovers from an output error with the screen off; first choice after the USB group |
| `f4443265` | fix(ui,playback): prevent blank Now Playing menu (#155) and preserve cold-start queue | app | Adapt later | Saved queue lost when the player is rebuilt at start |

### Android compatibility

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `c1034153` | refactor(local): unify SAF storage, TV USB indexing, and WebDAV tag caching (Phase C) | app, tv | Later | Library rework, phase C |
| `44a997d1` | fix(build,updater): harden APK packaging, signing schemes, and install intent | tv, wearos, app | Later | APK packing and signing; useful when Brio signs its own |
| `c00dd0bc` | fix(audio): isolate API 31+ PerformanceHintManager delegate for API 26-30 ART safety | app | Adapt later | Android 8 to 11 safety; belongs with the USB group |
| `f59a9e60` | fix(stability): isolate API 31 USB hint session, tighten Qobuz secret check, and fix Canva | app, sharedUi | Later | Part of the USB group |
| `d8a65994` | fix(audio): prevent USB-C chargers from being detected as wired headphones | app | Adapt later | A USB-C charger is taken for headphones; small, wants a real device |
| `ae17a387` | fix(audio): bind hardware volume keys to media stream and modal sheets (#136) | app | Adapt later | Volume keys over a sheet |

### Sign-in, network and services

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `276d6acb` | fix(scrobbling): auto-enable ListenBrainz on token save, preserve paused outbox, and enfor | app | Later | Android scrobbling; check together with Last.fm |
| `576334fd` | fix(playback): restore YouTube Music Premium 256-300kbps Opus via Faraday cipher config an | shared, app | Already in Brio | Already in Brio |
| `16caad41` | fix(playlists): reconcile online likes and unify playlist sorting | shared, app | Later | Needs the playlist rework below |
| `20947a7a` | refactor(playlists): align pending mutation lookup, TTL pruning, and StateFlow updates wit | app, shared | Later | Needs 16caad41 |
| `652b215a` | refactor(playlists,likes): unify online like/playlist coordinators and serialize caches | shared, app, tv | Later | Like and playlist rework |
| `b4dc246c` | fix(auth): guard in-flight channel load and reset history/loading state on sign-out | app | Adapt later | Loading state after sign-out; small, needs the split view model |
| `e7e5edb6` | fix(viewmodel): track channel-load job generation and guard post-resume typeahead | app | Adapt later | Same |
| `288c393d` | fix(playback,lyrics): hide JioSaavn, guard download identity, and harden lyrics matching a | shared, app | Later | Better lyrics matching; 16 of 17 parts fit, wants its own test round |
| `94c002c2` | fix(addons,playlists): bypass lossless-device gate, harden Dolby Atmos requests, and sync  | app, shared | Later | Add-ons and playlist edits |
| `3b748214` | fix(playlists,automix): harden post-merge sync, retry cooldown, and sync policy | app | Later | Needs 652b215a |
| `a2fbce14` | feat(network,settings): add built-in Secure DNS (DoH) option (#88) | app, shared | Later | Secure DNS; a new setting and a privacy decision |
| `6cd0afd5` | fix(discord): harden gateway, artwork fallbacks, unified identity, and READY profile sync | app, tv, web, shared | Later | Discord |
| `0c1e0829` | fix(discord): restore native Android gateway identity and add redacted diagnostics | app, shared | Later | Discord identity; Brio must use its own |
| `3cae66da` | feat(discord): migrate to Social SDK OAuth2 PKCE and add compact output device line | app, shared | Later | Discord through its official SDK; needs Brio's own Discord app |
| `5828b847` | fix(jellyfin,lyrics): map track numbers, expand source search, and ellipsize offset chips | app, sharedUi | Later | Jellyfin |
| `cd91c3a9` | fix(jellyfin,player): harden prefetch, scheme origin binding, and Default layout transitio | shared, sharedUi, app | Later | Jellyfin |
| `80bffd91` | fix(spotify,downloads,usb): prevent playlist gray-out, clarify download/DoP errors, and pr | app, shared | Later | Clearer download messages; Spotify part must change its Windows caller too |
| `032aa7f2` | fix(jellyfin,network): allow private/Tailscale HTTP in prod and migrate legacy token origi | shared, app | Adapt later | Allows http at home; also the choice for a party server on one's own PC |
| `e59538d4` | fix(release): harden Qobuz login, Bluetooth proxy, cleartext, and Sources alignment | app | Later | Mostly Qobuz |
| `a402a2ad` | fix(addons): add share blobs, harden 429 backoff, stop prefetch bursts, and guard manifest | app | Later | Add-on limits; the back-off part is wanted |
| `fa7321d1` | fix(spotify): fall back to YouTube videos for unmatched playlist tracks | app, web, shared | Later | Spotify matching |
| `84386b44` | fix(sources): recover SMB closed handles and harden WebDAV and Jellyfin scans | app | Later | SMB, WebDAV |
| `8401f40b` | feat(playlists): expand link import with private Spotify, Qobuz, Deezer, faster matching,  | app, shared | Later | Links from more services |
| `36566400` | fix(downloads): enable YouTube Premium 256 kbps, keep High lossy, and clarify format badge | app, shared | Later | Premium downloads; needs a paid account to test |
| `190d1b88` | fix(downloads): pin authenticated WEB_REMIX for Premium M4A downloads | shared | Later | Same |

### Speed, memory and battery

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `6d6b3efd` | fix(ui): eliminate Default skin queue close bounce and restore dark-mode SongRow titles | sharedUi, app | Adapt later | Applies to shared code; Brio's row titles already differ |
| `33bed20a` | fix(artwork,tags): eliminate app-wide folder/artwork flicker and add pre-edit access promp | tv, app, sharedUi | Later | Cover flicker; needs the artwork rework |
| `f415c849` | refactor(local): unify view prefs, add bounded LRU caches, and split UI/data monoliths (Ph | app | Later | Library rework, phase B |
| `5d68c308` | fix(player): eliminate stutter when opening Now Playing layouts (#84) | sharedUi, app | Adapt later | Smoother opening of the player; conflicts with Brio's players |
| `2b390960` | perf(storage): shrink installed app footprint via on-demand Automix models and lossless as | app, shared | Later | Smaller app: models fetched when needed |
| `cc634c56` | fix(playback): offload cold-start queue restore, remove WeakHashMap churn, and unify Direc | app | Adapt later | Faster start with a long queue |
| `b12607d7` | fix(menu): reduce song menu opening jank (#121) (#128) | app | Adapt later | Song menu opens faster |
| `0ee01ff3` | Fix(palyer-layout): lag in selecor player skin (#154) | sharedUi | Adapt later | Lag in ReChord's layout picker |
| `7773ed18` | chore(diagnostics): log high memory use and long waits for data | app, shared | Later | Memory notes in the log |
| `cb3ddce1` | fix(download,audio): batch large download enqueues (#159) and stop persisting internal DAC | app | Adapt later | Large playlist downloads in one go |
| `443043bc` | feat(diagnostics): log the whole story of playback | app | Later | Playback story in the log |

### Useful features

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `04b93253` | refactor(local): unify audio metadata, sorting, and cache contracts and harden coding stan | app | Later | Base for later local-library work |
| `ade9b688` | refactor(local): unify streaming codecs, library sync coordinator, and async disk I/O (Pha | app | Later | Library rework, phase A |
| `6cc5bcc4` | feat(artwork): unify multi-disc folder fallback, remote embedded art, and codec extractors | shared, app, tv, sharedUi | Later | Multi-disc folder covers |
| `0365739d` | fix(library): repair sorting across pages and add AIFF/MKA/ALAC Hi-Res detection | app, sharedUi | Adapt later | AIFF, MKA and ALAC detection on Android; Windows has its own |
| `dfbed347` | feat(local): align track, multi-disc, folder, multi-artist, and sort-tag parity (#68) | shared, app | Later | Multi-artist and sort tags |
| `abd6d3f8` | feat(player): support video across all skins, fix landscape controls, and add aspect ratio | sharedUi, app | Later | Video in every layout |
| `85596213` | feat(playlists): show existing playlist status and confirm duplicate adds (#44) (#83) | shared, app, sharedUi | Later | Says when a song is already in a playlist |
| `26ab7fc3` | fix: add bulk playlist actions to Downloads | app | Later | Playlist actions in Downloads |
| `c2f3dfb1` | feat(playlist): add custom cover upload with square cropper | shared, app | Later | Own playlist covers |
| `e7096168` | feat(local): split multi-value genre tags automatically | app | Later | Several genres in one tag |
| `acf90e07` | feat(lyrics): add optional global lyrics offset alongside per-song offset | app, sharedUi | Later | One lyrics offset for all songs |
| `9a4f920c` | feat(jellyfin): add personal library integration with direct playback | shared, sharedUi, app | Later | Jellyfin; Windows has Brio Connect |
| `62e48013` | feat(settings): pin live audio fidelity card, group playback, and add dedicated USB & DAC  | app | Later | Part of the USB group |
| `d81e68d7` | feat(artist,album): inline All songs switcher, full discography hydration, and album Other | app, shared | Later | All songs and other versions |
| `ebfef1bf` | fix(playback,sources): allow manual quality upgrade on video uploads (#134) | app | Later | Upgrade by hand for video uploads |
| `21e5eed7` | feat(local,library): enable favoriting artists in Local Music (#135) | sharedUi, app | Later | Favourite artists in Local Music |
| `2d3a31bf` | feat(playback,queue): add option to stop playback after a selected track (#137) | shared, app, sharedUi | Later | Stop after a chosen song |
| `e80e9493` | feat(automix): upgrade transition engine, poster transitions, live markers, and settings s | shared, sharedUi, app | Later | Automix; large |
| `4be7997f` | feat(equalizer): support parametric EQ (.txt / .json) profile import | app, shared | Later | Import of EQ profiles; Windows has it already |
| `09d8bc72` | feat(playback): add speed, pitch, A=432 Hz tuning, and player menu shortcuts | app, shared | Later | Speed and pitch |
| `4f4de9b9` | feat(lyrics): save .lrc/.txt sidecars and embed lyrics into local audio files | app | Later | Lyrics saved beside the file |
| `b16d2528` | feat(automix): improve trigger reliability, direct-stream handoff, and inline mixing visua | sharedUi, app | Later | Automix |
| `46735ecc` | feat(lyrics): show original, romanization, and translation together | tv, sharedUi, app | Later | Original, romanised and translated lines together |
| `6dd396e4` | fix(ui): keep list scroll positions when returning from a playlist (#144) | sharedUi, app | Later | Scroll position kept |
| `8f1b564a` | feat(library,sorting): sort songs and groups by full release date (#92) (#143) | app, shared | Later | Sorting by full release date |
| `007dad1e` | feat(local): add bulk album tag editor, OGG/Opus/M4B/ALAC cover embedding, and Song Info a | app | Later | Album tag editor |
| `b63f9217` | feat: queue play next, lyric strip splitting, heart icons, reorder top, bg vocals | shared, sharedUi, app | Later | Queue and lyrics extras |
| `63dcc20a` | feat(local): add duplicate song checker during local scans | app | Later | Duplicate finder in scans; Windows has one |
| `ae232dcf` | feat: streamline Now Playing overflow menu and add Don't recommend artist | shared, app | Later | Shorter menu in the player |
| `757391c1` | feat: move Remove from cache from Now Playing menu into Song Info | app | Later | Same |
| `1785af00` | fix(queue): allow multi-select remove on flat context queues | app | Later | Queue selection |

### Conflicts with Brio's own design

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `4b13a58a` | fix(ui): honor full-bleed covers, fix Poster hide-status-bar, and wire dead settings | sharedUi, app | Skip | Default and Poster layouts; Brio has its own players |
| `038bae48` | Polish Default Now Playing layouts, intro dots, and Audio Output tap | app, sharedUi | Skip | ReChord's Default layout |
| `0da7d788` | Extend Portrait framed cover art and tighten credits spacing above lyrics | sharedUi | Skip | ReChord's Default layout |
| `ee581669` | Enable Portrait DAP framed cover lift and add DAP layout tests | sharedUi | Skip | ReChord's Default layout |
| `81d54b69` | fix(ui,sync,audio): artist Show All search, unified top bar, online likes sync, and local  | shared, sharedUi, app | Later | Mixed change; only the search in "Show all" is wanted |
| `1331e471` | feat(player): add the Tape deck now-playing layout (#49) | app, shared, sharedUi | Skip | Tape deck; Brio has its own machines |
| `b329d8ec` | feat(tv,player): add TV Vinyl, Poster & Tape deck skins, lyrics polish, EQ shortcut, and s | sharedUi, app, tv | Skip | TV skins |
| `b82ac0c3` | fix(player): preserve video across skin switches, fix Default hold, hide redundant Video m | sharedUi, app | Skip | ReChord's Default layout |
| `09cc88c1` | fix(player): match Default layout preview artwork sizing and zero insets in portrait and l | sharedUi | Skip | Default layout preview |
| `81afbe7d` | feat(player): add the Speaker now-playing layout | sharedUi, app, tv, shared | Skip | Speaker layout; Brio has its own boombox |
| `21dbe399` | feat(player): give the Speaker cone a livelier, softer motion | sharedUi | Skip | Speaker layout |
| `dbe8c9f5` | fix(player): keep the Speaker seek arc clear of the pull handle | sharedUi | Skip | Speaker layout |
| `c9d8f149` | fix(player): move the Speaker cone with the sound being heard | sharedUi, app | Skip | Speaker layout |
| `898be6f3` | fix(player): keep a second speaker out of the landscape song change | sharedUi | Skip | Speaker layout |
| `93ffed8e` | perf(player): draw the Speaker layout's still parts once | sharedUi | Skip | Speaker layout |
| `f2e77d8d` | fix(player): reclaim artwork area and lower cover fade in Default layout | sharedUi | Skip | Default layout |
| `88e2e0d4` | fix(player,local): prevent Best Part/stats overlap and align genre sorting | sharedUi, app | Skip | Default layout |
| `99c0e8a4` | feat(ui,local): drag-only volume, native Default cover ratio, hero/mesh parity, and zero l | app, sharedUi | Skip | Default layout |
| `c7d113c1` | feat(playback): add mutually exclusive A4=432 Hz and C5=528 Hz concert tuning selector | shared, app | Skip | 432 and 528 Hz tuning; changes the music without saying what it is good for |

### Not allowed under Brio's rules

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `a835bd95` | feat(sources): add direct Qobuz login and max-quality Hi-Res streaming | app | Skip | Paid service sign-in; outside Brio's rules without the service's permission |
| `fb12a715` | fix(qobuz): add password toggle, accurate login errors, and desktop web login | app | Skip | Qobuz |
| `447b8c53` | fix(qobuz): sanitize auth tokens, preserve app_id, and harden session verification | app | Skip | Qobuz |
| `022646ee` | perf(qobuz): fast-exit upgrades, fix Hi-Res ranking, add explicit/ISRC parity, auto-heal t | app | Skip | Qobuz |
| `9597f2f7` | test(qobuz): make waitForAll fast-exit test deterministic | none | Skip | Qobuz |
| `bf459c90` | fix(qobuz): remove deprecated email/password API login and harden auth cancellation | app | Skip | Qobuz |

### Not relevant to Brio

| Commit | Change | Modules | Decision | Why |
|---|---|---|---|---|
| `e6c43867` | chore(release): prepare ReChord v1.21.3 hotfix update (versionCode 79) | build.gradle.kts | Skip | Release notes, docs or housekeeping |
| `f78ddcc1` | refactor(app): modularize MainActivity shell and remove legacy DEX exceptions | app | Skip | Split of ReChord's main screen; Brio's differs |
| `be8cb490` | refactor(app): extract shell bundles to keep MainActivity under 240 DEX registers | app | Skip | Same |
| `28aa796c` | refactor(settings): modularize SettingsSheet into focused section and primitive files | app | Skip | Split of ReChord's settings screen |
| `8d62f716` | refactor(detail): modularize DetailScreen into headers, rows, and list content files | app | Skip | Split of ReChord's detail screen |
| `9447adcd` | refactor(viewmodel): extract internal feature delegates from MainViewModel | app | Skip | Split of ReChord's view model |
| `b52cd9d6` | test(architecture): add modularization line-budget guardrails and fix sheet motion state | app | Skip | Tests for the splits |
| `da67562d` | [ImgBot] Optimize images (#67) | app, web, ReChordIcon.svg | Skip | Picture sizes; Brio has its own icons |
| `67c9414f` | chore(branding): replace alternate icons, TV banners, web icons, and naming (#71) | app, web, sharedUi, shared, wearos | Skip | ReChord's branding |
| `b76819f8` | feat(tv): enable TV CI checks, universal preview APK, and ReChord audio parity (#73) | tv | Skip | TV |
| `cd16f884` | release: prepare v1.30.0 with universal Android TV APK | tv, app, build.gradle.kts | Skip | Release notes, docs or housekeeping |
| `ed603e2f` | release: prepare v1.30.1 | build.gradle.kts | Skip | Release notes, docs or housekeeping |
| `a37b2e01` | perf(stats): reduce Redis command usage, add telemetry backoff, and pin sin1 region | app, rechord-api | Skip | ReChord's statistics server |
| `fa70d8c6` | feat(tv): add the Speaker layout to Now Playing | tv, sharedUi | Skip | TV |
| `1dd40ea0` | Watch app: three-page redesign, bezel controls and a single now-playing entry (#93) | wearos, sharedUi, app | Skip | Watch |
| `6923a460` | Raise upcoming queue window limit to 50 | app, shared | Skip | Queue length in the player |
| `4a61c34b` | Update persistence projection test for 50-song queue window | none | Skip | Test for it |
| `9cf0f9c6` | fix(release): ship the watch app inside release APKs | none | Skip | Watch app inside the APK |
| `e175ca5f` | fix(tv,lyrics): apply effective lyrics offset when seeking from TV synced lyrics | sharedUi | Skip | TV |
| `6d4a4a7a` | fix(test): resolve BluetoothLossGuard constructor overload and DacErrorCode test reference | app | Skip | Test |
| `d3dc26b5` | build(ci): enable Gradle parallel/caching, parallel JUnit forks, and split check jobs | gradle.properties, tv, app | Skip | Build server |
| `c245f69a` | ci: use Maven Central mirror and stop duplicate PR push checks | none | Skip | Build server |
| `3097665e` | chore(release): bump version to 1.32.3 (86) and add release notes | build.gradle.kts | Skip | Release notes, docs or housekeeping |
| `63617ddb` | fix(i18n): use Bit-Perfect wording for shared audio block banners across all 20 locales | app | Skip | Wording Brio does not use |
| `b7e030d8` | docs: add Qobuz and TIDAL trademark non-affiliation notice [skip ci] | NOTICE | Skip | Release notes, docs or housekeeping |
| `12c8e4c1` | chore(release): bump version to 1.32.4 (87) | build.gradle.kts | Skip | Release notes, docs or housekeeping |
| `930b0da9` | fix(ui): align PEQ menu label and deduplicate Audio Pipeline fidelity effects | app | Skip | Label |
| `06e49202` | chore(release): prepare v1.32.6 | build.gradle.kts | Skip | Release notes, docs or housekeeping |
| `17fd40d3` | style(local): match duplicate songs modal to existing ReChord modals | app | Skip | Its look |
| `be572a16` | feat(diagnostics): add structured report submission, share sheet, and Cloudflare Discord r | app, shared, tv, rechord-diagnostics-worker | Skip | ReChord's own report server |
| `a9ca72b0` | fix(diagnostics): validate attachment integrity on device and worker | app, rechord-diagnostics-worker | Skip | Same |

# Hardware Mode plan

Living plan for Brio Hardware Mode, so any session can resume. Source: the owner's Hardware Mode
master prompt and its four reference images (reel-to-reel, cassette, boombox, turntable), 2026-12-20.
Every phase ends with build, tests, a live dev copy for the owner, and explicit approval.

## Status

| Phase | What | State |
|---|---|---|
| 0 | Architectural audit (this file) | Approved 2026-12-20 |
| 1 | Shared foundation + Standard / Hardware switch | Approved 2026-12-20 |
| 2 | Cassette hardware | Approved 2026-12-20 |
| 3 | Reel-to-reel hardware | Approved 2026-12-20 |
| 4 | Turntable hardware | Approved 2026-12-20 |
| 5 | Mechanical sound effects (off by default) | Built 2026-12-20, owner to check |
| 6 | Animation polish, presets, playback coordination | Built 2026-12-20, owner to check |
| 7 | First-time tutorials | Built 2026-12-20, owner to check |
| 8 | Settings and skin integration | Built 2026-12-20, owner to check |
| 9 | Performance and regression testing | Built 2026-12-20, owner to check |
| 10 | Boombox (separate milestone, needs its own go-ahead) | Approved 2026-12-20 |

## Approved decisions

- 2026-12-20: Phase 0 approved. Next/Previous: music starts straight away and the machine animates over it (option A); no audio delay. A held start may be offered later under the Authentic preset (Phase 6).
- 2026-12-20: The plan lives in docs/HARDWARE_MODE_PLAN.md.
- 2026-12-20 (Phase 1 review): Lyrics show on the machine's display, not a side panel; the Queue still slides out. In Hardware Mode the cassette has no cover picture (the display shows it sharp); reels and turntable keep theirs. The display's page change gets a premium transition.

## Phase 0 audit: what exists

Paths are under `desktopApp/src/main/kotlin/com/music/bitchord/desktop/` unless they start with
`sharedUi/`.

1. **Player styles.** `DesktopNowPlayingStyle.kt`: `enum DesktopPlayerStyle` (Classic, Vinyl, Poster,
   Modern, Turntable, Pulse, Cassette, Reel-to-Reel), saved as `now_playing_style`. Each style becomes a
   `PlayerLookOverride` (`sharedUi/.../player/NowPlayingLayoutPicker.kt:294`) handed to the shared
   `NowPlayingScreen` through `LocalPlayerLookOverride`. Cassette and Reel only replace the artwork slot
   (`artworkContent`); the shared screen still draws the title, slider and buttons around them.
2. **Where the player is mounted.** `DesktopApp.kt` ~3660–3760: `DesktopPlayerSheet { NowPlayingScreen(…) }`
   with every callback already wired: `togglePlayPauseFromUser`, `playNext`, `playPrevious`, `seekPlayer`,
   shuffle, repeat, like, queue edits, `playerMenuOpen` (the ⋯ menu), `onOpenLayoutPicker`.
   `DesktopApp.kt` is 9,081 lines, so Hardware Mode must enter it as one small branch, not inline code.
3. **Renderers.**
   - Cassette: `DesktopCassetteArtwork.kt` (600×354 space, exchange via `DesktopCassetteExchange`, 1.5 s,
     phases transfer/release/empty/insert/engage), skins in `DesktopCassetteSkins.kt`,
     deck frame `DesktopCassetteDeck.kt`.
   - Reel: `DesktopReelToReelArtwork.kt` + `DesktopReelGeometry`, `DesktopReelExchange` (1.6 s), tape
     radii from `openReelTape`, metal reels `DesktopMetalReelMaterials.kt`, machine frame `DesktopReelMasterDeck.kt`.
   - Turntable: shared `sharedUi/.../player/VinylRecord.kt` (`VinylDisc`, `VinylTonearm` with lift and
     seek arc). It is shared with Android, so desktop hardware gets its own renderer that reuses
     `VinylDisc` drawing rather than changing the shared file.
4. **Animation infrastructure.** Compose `Animatable` / `withFrameNanos` loops, gated by
   `rememberIsForeground()` (hidden window = no frames), `LocalReduceMotion`, and
   `DesktopAppearanceSettings.performanceMode`. Exchange clocks live inside each artwork composable;
   the chassis cannot see them yet.
5. **Rendering.** Compose Desktop 1.10.3 on Skia: `Canvas` drawing, `graphicsLayer` transforms, clipping,
   no 3D. Doors and lids are done as 2D projections (`scaleY`/`scaleX` + skew about a hinge line),
   which reads as a hinge from a near-front view.
6. **Playback state.** `DesktopPlaybackEngine` in `DesktopAudioEngine.kt` (`state`: playing, loading,
   buffering, durationMs, position via `playerPosition`). Next/previous swap the track immediately;
   today's exchange animation runs beside the audio and never delays it.
7. **Quality switching.** Engine-side seamless upgrades (Opus → lossless) and the slow-connection card;
   Hardware Mode only reads `DesktopAudioPipeline` (`DesktopAudioPipeline.kt`) for the display.
8. **Output and exclusive mode.** `DesktopAudioDevices` (`selected`, `exclusive` StateFlow),
   `DesktopAudioSink` (WASAPI via its own line). The output picker and pipeline dialog are reachable
   through `DesktopPlayerHost` (`rememberAudioOutputs`, `pipelineDialog`). Volume is
   `DesktopPlayerHost.volume` (0..1); there is no separate mute, so mute = remember level, set 0.
9. **Performance settings.** `DesktopAppearanceSettings` (`performanceMode`, reduce animation, blur,
   grain); the six skins already honour it.
10. **Skins and preferences.** `DesktopAnalogSkins.kt` (`cassette_skin`, `reel_skin`) through
    `DesktopPersistence` (registry node `com.music.rechord.desktop`). Settings UI: `DesktopApp.kt`
    `SettingsGroup("Appearance")` ~6895; player picker in `DesktopNowPlayingStyle.kt`.
11. **Tests and build.** 83 desktop test files (463 tests), including `DesktopCassetteExchangeTest`,
    `DesktopReelTransportTest`, `DesktopAnalogSkinsTest`; `:sharedUi:jvmTest` 145. Run via gradle-ci-scout;
    stop the dev copy first. Live checks: `:desktopApp:run`.
12. **Interface sounds.** None exist today.

## Proposed architecture

- **One switch, outside the shared screen.** `DesktopHardwareMode.kt`: `enum DisplayMode { STANDARD, HARDWARE }`,
  saved as `display_mode`. In `DesktopApp.kt` the overlay calls `DesktopHardwarePlayer(args)` instead of
  `NowPlayingScreen` when the mode is Hardware and the style has hardware (Cassette, Reel-to-Reel,
  Turntable; Vinyl maps to Turntable). Same playback engine, queue and callbacks, so switching never
  touches audio.
- **Args bundle.** `HardwarePlayerArgs` (song, playing, loading, position, duration, quality line,
  liked, shuffle, repeat, and the existing callbacks), built once beside the `NowPlayingScreen` call.
- **Shared parts** (`DesktopHardwareParts.kt`): chassis (brushed graphite, screws, feet), `HardwareButton`
  (press travel, focus ring, tooltip, accessible name), `RotaryKnob` (drag, wheel, arrow keys, detents),
  `HardwareSwitch`, `HingedCover` (hinge projection), `InfoDisplay` (cover, title, artist, quality,
  progress + keyboard-operable seek bar), and the existing `VuMeterDial`.
- **Mechanical clock** (`DesktopMechanicalTransition.kt`): one state holder per player with the
  transition progress and phase (stop → open → out → in → close → engage), hoisted so the door, lid and
  reels read the same clock. The existing `DesktopCassetteExchange` / `DesktopReelExchange` phase maths
  is reused; only the duration becomes a parameter (Instant / Quick ~0.8 s / Authentic ~2 s).
- **Device renderers:** `DesktopHardwareCassette.kt` (reuses `DesktopCassetteArtwork` inside a door),
  `DesktopHardwareReel.kt` (reuses reel geometry + tape, adds rollers, head, threading),
  `DesktopHardwareTurntable.kt` (plinth, platter, `VinylDisc`, own tonearm with fixed pivot, cue, lid).
- **Utility panel.** Favourites, Lyrics, Queue, Output, More as hardware keys. Lyrics and Queue slide out
  beside the machine using the existing `LyricsSidePanel` / `QueueSidePanel`; More opens the existing ⋯
  menu; Output opens the existing output picker. A Standard key returns to the normal player.
- **Sounds** (`DesktopMechanicalSounds.kt`): short clicks synthesised in code (no downloaded assets),
  played on their own small Java Sound line, never through the music path. Off by default, 25% when
  turned on, and automatically silent while exclusive output is on.
- **Tutorials** (`DesktopHardwareTutorial.kt`): anchored highlights, per-device completion keys.
- **Performance.** Static chassis drawn once and cached (`drawWithCache`), animated parts in their own
  layers, frame loops stop when hidden or idle, Performance Mode drops reflections, shadows and textures
  and runs meters at 20 Hz.

## Risks

- `DesktopApp.kt` size: add one branch and one args builder only.
- Exchange clocks are private today: hoisting them must not change Standard Mode's animations.
- 2 s transitions vs. audio: audio must never be blocked; see decision 1.
- Turntable shared code is used by Android: no edits to `VinylRecord.kt`.
- Sounds in exclusive mode: the device is locked, so effects are suppressed, never rerouted.
- Not testable here: other GPUs, 4K displays beyond this PC's scaling settings, other audio interfaces.

## Remaining work

Everything from Phase 1 on.

## Phase 1 notes (built 2026-12-20)

- `DesktopHardwareMode.kt`: `DisplayMode` (saved as `display_mode`, unknown → Standard), `HardwareDevice`,
  `DesktopPlayerStyle.hardwareDevice` (Vinyl and Turntable both → Turntable).
- Player Style picker: a **Display** row (Standard / Hardware) for styles with a machine; Apply saves it.
- `DesktopMechanicalTransition.kt`: the shared track-change clock (stages Disengage → Open → Remove →
  Insert → Close → Engage on the 2 s timeline), direction from the queue, a stage event stream for
  Phase 5 sounds; picture only, never waits on audio.
- `DesktopHardwareParts.kt`: chassis (cached), push key (travel, focus ring, tooltip, name), rotary knob
  (drag, wheel, arrows/Page/Home/End, slider semantics), lever switch (2–3 positions), hinged acrylic
  cover (perspective about its hinge).
- `DesktopHardwarePlayer.kt`: the machine screen: bay with today's cassette/reel drawing (housing off via
  `framed = false`) or a Phase 1 picture-disc record, track display (cover, title, artist, real format,
  time, keyboard-seekable bar, Loading when buffering), volume knob + Mute, Shuffle and Repeat switches,
  real VU meters, transport keys, door/cover key, Favorite / Lyrics / Queue / Output / More / Standard keys.
  Lyrics and Queue slide out beside the machine.
- `DesktopApp.kt`: the lyrics/queue column became one shared `playerSidePanel`; the player sheet shows
  `DesktopHardwarePlayer` instead of `NowPlayingScreen` in Hardware Mode. Same callbacks, same engine.
- Tests: `DesktopHardwareModeTest` (5).
- Known limits: the door/cover only opens and closes (Phase 2/4 add loading and playback rules); the
  track change still uses each drawing's own 1.5–1.6 s exchange; the record is a placeholder until
  Phase 4; no sounds until Phase 5.

## Phase 2 notes (built 2026-12-20)

- Display page change: the outgoing page lifts, softens and fades; the incoming one rises in and
  sharpens, with a warm lamp sweep down the glass (no sweep or blur in Performance Mode / reduced motion).
- Cassette deck layout after the mockup (`cassetteLayout` in `DesktopHardwarePlayer.kt`): compartment
  with a bottom-hinged acrylic door and chrome hinges, lamp along the top of the well, display, function
  keys, Eject + transport, two VU meters, large volume knob, Mute and Standard keys, Shuffle/Repeat switches.
- Exchange on the 2 s timeline: `DesktopCassetteExchange.hardwareEasing` remaps the existing exchange
  (reels slow 0–200 ms, door opens 200–500, old cassette out 500–850, new in 850–1200, door shuts
  1200–1600, transport engages 1600–2000). The deck shares the cassette's clock (`exchangeClock`), and
  `doorOpenness` keeps the door shut whenever a cassette is seated. Interrupted exchanges keep the
  existing retargeting (runs straight on, newest track wins). Next and Previous keep their opposite
  directions.
- Eject: pauses if playing, opens the door and pops the cassette up; track and queue untouched. Eject
  again closes it; Play (key, media key or anywhere) closes it and plays; any track change closes it.
  A click on the closed door opens it.
- Tests: door shut at rest / open mid-swap / shut before engage; the 2 s timeline lands on each stage.
- Checked on screen 2026-12-20: layout, Eject (door folds down, cassette lifts, paused), Play closes
  the door, Next shows open → old out → empty bay → new in → door shut → playing. 470 tests pass.
- Layout review fixes: the door is no longer clickable (it blocked drag-to-seek on the cassette; Eject
  opens it); the Queue slides over the machine instead of shrinking it; "changing" via derivedStateOf;
  door state resets per device; easing keyframes hoisted.
- Known limits for Phase 9: labels and key captions get very small in a small window (no minimum font
  yet); the door's openness still recomposes the machine each frame while it moves; outgoing and
  incoming cassettes are not clipped to the bay while they travel.

## Phase 3 notes (built 2026-12-20)

- Reel deck layout after the approved mockup (`reelLayout`): reels and a lit chrome head cover
  straight on the panel (no well, no mounting plate), Shuffle/Repeat beside the left roller, Mute and
  Standard beside the right one, display / VU meters / transport / five function keys on the right,
  volume knob far right. The mockup's Tape, Speed, EQ and Bias controls are left out on purpose (they
  would suggest changing the music).
- Metal reels: in Hardware Mode the Clear skin shows as Reference's aluminium reels; Reference,
  Heritage and Master Deck keep their own.
- Exchange on the 2 s timeline (`DesktopReelExchange.hardwareEasing`, shared `KeyframeEasing`): reels
  stop 0–300 ms, transport releases and tape retracts 300–500, old reels lift off 500–850, empty
  spindles 850–1000, new reels mount 1000–1350, tape threads and transport engages 1350–2000.
- Hub locks (`drawHubLock`, `lockTurn`): turn free before the old reels lift, shut once the new ones seat.
- Checked on screen: playing (tape moves left → right), Next: wind-off → lift → empty spindles with
  locks → mount → thread → playing.
- Known limits: the old reels travel past the machine's top edge as they lift (not clipped); no
  protective cover (optional in the spec, left out).

## Phase 4 notes (built 2026-12-20)

- Turntable after the approved mockup (`turntableLayout`): plinth and platter under a rear-hinged
  smoked acrylic dust cover on the left, tonearm with a round bearing plinth and rest post, vertical
  cue lever with ▲/▼ marks, raised control plate on the right (BRIO, display, VU meters, transport,
  function keys, volume knob; Shuffle, Repeat, Cover, Mute, Standard along the bottom). The mockup's
  33/45/78 selector is left out on purpose (it would suggest changing the music's speed).
- `HardwareTurntable` (new, public, in `sharedUi` so it can reuse the internal record and tonearm):
  machined platter with ribbed mat and spindle, the saved vinyl appearance, the shared tonearm
  (tracks progress, drag to seek with a time preview, lifts on pause, lifts to rest while no record is
  seated), and the 2 s record change on the shared `MechanicalTransition` clock: arm up and to rest,
  platter coasts, old record lifts (25–35 %) and slides out (35–55 %), new one slides in (50–72 %) and
  settles (72–80 %), platter spins up and the arm lowers (80 %+). Previous slides the other way.
- Cue lever: up lifts and pauses, down plays on; a pause from the Play key leaves the lever down, so the
  music stays stopped until a play action.
- Dust cover: Cover key; state saved (`turntable_cover`, closed by default). A closed cover lifts for a
  record change and comes back down (`MechanicalTiming.coverOpenness`); an open one stays open.
- Acrylic (shared with the cassette door) is now a clear smoke with a bevel and a diagonal glare.
- The mechanism is no longer clipped on any machine; records, reels and cassettes fade as they leave.
- Checked on screen: playing, cover open, cue up (paused), record change with the cover closed.
- Known limits: the shared tonearm keeps its own drawing (straight arm, not the mockup's S-arm) so
  the phone's turntable is unchanged; the outgoing record passes over the rear hinges as it leaves.

## Phases 5–9 notes (built 2026-12-20, while the owner was away)

The owner delegated approval of phases 4–9 for this run; the Boombox (phase 10) waits for their
explicit go.

- **5 Sounds** (`DesktopHardwareSounds.kt`): key click, latch (cover/door) and a transport hum on
  a song change. Synthesized in code, no downloaded assets. Off by default, peak 25 % of full scale,
  each on its own short Java Sound clip opened off the UI thread. Silent with WASAPI Exclusive on, so
  no competing output is opened. The music stream is never touched.
- **6 Presets** (`HardwareSpeed`): Instant (no mechanism), Quick 0.9 s, Authentic 2 s. All three
  machines take the length from the preset; the music never waits for any of them.
- **7 Guides**: three tips per machine, shown once and saved per machine after Got it
  (`hardware_tutorial_<MACHINE>`).
- **8 Settings**: Player style → Display Hardware now offers Song change, Cover glass (Clear / Smoked
  / Frosted; hidden for the reel, which has no cover) and Mechanical sounds. Saved as
  `hardware_speed`, `hardware_glass`, `hardware_sounds`.
- **9 Performance**: the door and dust cover read their opening while drawing, so a moving cover
  redraws only itself; machine labels never shrink below 8 sp in a small window.
- Checked on screen: the guide and Got it, Next with the cover open and closed, Quick + Frosted,
  the options saved and restored, then put back to Authentic + Smoked.
- Not checked: the sounds by ear (no audio capture here); WASAPI Exclusive silence (by code only);
  150 % display scaling.

## Phase 10 notes: Boombox (started on the owner's "start the Boombox", 2026-12-20)

- Chosen in Player style → Cassette → Display Hardware → Cassette machine: Deck / Boombox
  (`hardware_boombox`). `DesktopHardwareMode.machineFor(style, boombox)` picks the machine.
- Layout after the mockup (`boomboxLayout`, 1600 × 600 with the body starting at 78 under the handle):
  chrome carrying handle with a ridged grip, a speaker at each end behind a hex grille, BRIO in
  italics, meters either side of the display, the six function keys in two columns, the cassette
  window with its door, the transport keys in their well, Eject, the volume knob, a headphone
  socket (decorative) and Mute. Shuffle and Repeat sit under the left speaker.
- It plays the cassette deck's mechanism (`HardwareDevice.playsCassette`): Eject pauses and opens
  the door, Play closes it, songs change with the same cassette load.
- The source switch is real: Reel and Disc switch the player style to the reel deck or turntable.
- Left out on purpose: the mockup's level bars on the display (Brio has no real level reading for
  them) and the second small knob (it has no honest job).
- Checked on screen: layout against the mockup, the guide, Eject and Play, Next, the source switch.
- Not checked: 150 % scaling; the speakers' grille in Performance mode (drawn without dots).

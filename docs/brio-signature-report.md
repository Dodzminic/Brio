# Brio Signature: photorealistic cassettes, reels, records and four machines

25 Dec 2026, branch `brio-refined`. Local commits only, not published. The owner approved the cassette on 25 Dec 2026. The finishes, the deck, the Reel-to-Reel, the Turntable and the Boombox followed and wait for the owner's look. The last three, and what changed for all of them, are at the end.

Signature is a fifth cassette skin (Player style > Cassette > Skin). The other four and the default are unchanged.

## How it works

Three ways were weighed:

| Way | Verdict |
|---|---|
| Live 3D in the app | Rejected. Needs a second graphics engine, a strong GPU for glass and brushed metal, and still looks worse than a render |
| Pre-rendered video or frame sequences | Rejected. Cannot follow a seek, a hand on a reel, any song length or the user's cover |
| **Rendered layers, put together live** | Chosen. The light, glass and metal are Blender's; every moving part is placed by the app from the real playhead |

The still parts are pictures. The flanges, drive teeth, tape packs, tape runs, printed cover, title and progress pointer are separate, and are drawn each frame from the same clock the other cassette skins use (`DesktopCassetteArtwork`). The audio engine was not touched.

- **Light stays still while metal turns.** A flange repeats every third of a turn, so it was rendered at 8 angles over 120 degrees; the app turns the nearest one a few degrees and fades into the next. The teeth have 16 angles over 60 degrees.
- **Winding.** Above playing speed the flange fades into a picture blurred round its hub.
- **Tape.** Each pack is one lit picture cut to the radius the tape has at this moment, so the packs, the tape runs and the reel speeds always agree.
- **Cover.** Printed once per song onto the card, multiplied by the light Blender recorded there. No cover gives a plain dark card.
- **Hand.** Drag a reel to wind the song. One turn is 12 seconds. The seek is sent through the player's own scrub calls, and is cancelled if the gesture is.
- **Song change.** In the normal player the old cassette lifts away and the next follows it in. In Hardware Mode it uses the deck's door like the other skins.
- **Fallback.** If the pictures cannot be read, the Transparent cassette is shown.

## Memory

Pictures are loaded when Signature is first shown, prepared at one of six sizes for the size on screen, shared by the player and the style preview, and freed 8 seconds after the last one leaves.

Two faults were found by measuring and fixed: full-size pictures overran the Balanced profile's 64 MB texture cache (37 frames a second instead of 58), and Compose's leftover elements kept the pictures alive after leaving. Drawing code reads them from a state that is emptied on leaving; keep it that way.

## Asset pipeline (for the next machines)

Blender is needed only to make the assets. All commands run from the repository root.

1. `tools/signature/kit.py` and `cassette-original-copy.blend` are copies from Brio-Web. The originals there are never opened for writing.
2. **Render the layers:** `blender -b --factory-startup --python tools/signature/cassette_layers.py -- <out> <draft|final> [layer ...]`. `SIGNATURE_FINISH` is `platinum`, `graphite`, `champagne`, `black` or `frosted`. Final is 288 pixels per centimetre.
3. **Pack them:** `blender -b --factory-startup --python tools/signature/pack_layers.py -- <masters> desktopApp/src/main/resources/signature/<finish>`. Halves them to 144 pixels per centimetre, cuts the reels out and writes WebP.
4. The masters (131 MB) stay in `tools/signature/masters/`, which git ignores. Everything needed to make them again is committed.

Rules that make a new model work:

- One camera for every layer, looking straight on, moved up and left with a shifted lens. Planes parallel to the front stay undistorted, so a circle stays a circle and depth is only a scale. `DesktopSignatureGeometry.kt` holds the same numbers as `cassette_layers.py`; change both together.
- Render what turns alone, with everything in front of it as a holdout, and at as many angles as its symmetry needs.
- Render paper white where the app prints something, and record its light and a mask.
- Compare the app's picture with the `full` layer, which is the whole model rendered in one go.

## The cassette: checked

**Automated:** 9 Signature tests (tape geometry, light steps, reel dragging, blur, winding to a seek, song change, picture sizes, loading and freeing). Full suite: 1,202 of 1,203 pass. The failure is `DesktopSoundShaperTest`, "the heaviest shape": it measures raw speed, touches nothing changed here, and gave 0.61 to 1.07 of real time (limit 0.60) with other programs open.

**On screen, isolated copies with made-up songs:** playing, dragging a reel, Next, rapid skipping both ways, no cover, small window, full screen, 100, 125, 150 and 200% scaling, Porcelain, Efficiency, reduced motion, Hardware Mode with its door, the style picker, WASAPI Shared and Exclusive (stream opened and a reel seek worked; volume was at zero).

**Measured**, 1500 x 950 window at 125%, on mains, other programs open:

| | Signature | Transparent |
|---|---|---|
| Frames a second | 58.0 | 58.5 |
| Processor, % of one core | 54 | 56 |
| Graphics chip | 40% | 41% |
| Private memory | 783 MB | 748 MB |
| Graphics memory | 169 MB | 163 MB |

Efficiency profile: 9% of one core. Later runs with the PC busier were slower for every skin (Signature 48, Transparent 39, Deck 32 to 49), so read these as "about the same", not as exact figures. All 72 pictures were gone after leaving Signature, three times out of three. The assets add 2.0 MB to the installer (expected; no installer was built).

**Not checked:** long sessions, a real playback error, other PCs and graphics chips, 4K screens, by ear.

## The deck

Choosing Signature and Hardware Mode shows the website's cassette deck, laid out again so that every part on it does something in Brio. Today's drawn deck stays for the other four skins, and takes over if a picture cannot be read.

- **Body** is one picture. Keys at rest are part of it; a pressed key fades to its own part of a second picture in which every key is pushed in, and its lettering moves with it.
- **Door:** 8 pictures from shut to open. Neighbouring steps dissolve into each other. The glass is a tint, so Cover glass (Clear, Smoked, Frosted) still works.
- **Volume knob:** 4 pictures of the grip over one knurl. The light stays still, and the index line is drawn at the real volume.
- **VU meters:** the faces are rendered; the needles come from `rememberVuNeedles`, as on the drawn deck, so they show the sound after the volume control and rest when there is none. The printed scale follows `VuBallistics.travel`.
- **Numbers:** `SignatureDeck` in `DesktopSignatureMachines.kt` holds the same ones as `deck_layers.py`. Change both together.
- **Song change:** the cassette leaves and enters at the top, behind the glass.

Brio's sounds, door behaviour, lyrics, queue, output and shortcuts are the ones the drawn deck uses. The audio engine was not touched.

Render and pack: `deck_layers.py -- <masters> <draft|final> [layer ...]`, then `pack_layers.py -- <masters> <resources>/signature/deck`.

## The finishes

Player style > Cassette > Signature > Finish: Platinum (default), Graphite, Champagne, Brushed Black, Frosted Clear. Saved as `signature_finish`. They change the cassette, not the deck. Champagne has dark lettering, because white could not be read on it.

Frosted needed its front rendered twice. Blender cuts rough glass out as if it were solid, so `front` is rendered with `film_transparent_roughness` at 1, and the solid version (`haze`) is mixed in at 32% for the milkiness.

## Found and fixed on the way

- Dragging the volume knob quickly lost most of the movement, on every hardware deck: each move started from the value last drawn. The same drag now gives 35% instead of 2%.
- The deck's first-time guide said to drag along the tape. On Signature you turn a reel, so it says that.

## Deck and finishes: checked

**Automated:** 17 Signature tests (7 of them for the deck and finishes: layout, needles on the printed marks, knob, door, every picture present at the size the code expects, loading and freeing). Full suite: 1,210 of 1,210 pass.

**On screen, isolated copies with made-up songs, 1500 x 950 unless stated:** the transport, eject, shuffle, repeat, favorite, lyrics, queue, output, more and mute keys; a key held down; the door; Next, Previous and quick skipping; no cover; dragging the knob and turning it with the wheel; dragging a reel; minimise and restore; 760 x 560, 1000 x 640 and full screen; 100, 125 and 200% scaling; Clear, Smoked and Frosted glass; Efficiency; reduced motion; the guide; choosing and applying a finish; all five finishes in the normal player and in the deck; the boombox and today's deck, unchanged; the fallback, by removing one picture. The live deck was compared with the same model rendered in one go.

**Needles against a known signal:** a 1 kHz tone at 0 and -10 VU, with the test copy muted in Windows, put the left needle on 0 and the right on 10.

**Measured**, 1500 x 950 at 125%, on mains, one copy at a time, two rounds in opposite order:

| | Signature deck | Today's deck |
|---|---|---|
| Frames a second | 59.5, 59.3 | 59.3, 59.0 |
| Processor, % of one core | 37, 36 | 56, 44 |
| Graphics chip | 39%, 40% | 42%, 41% |
| Private memory | 817, 790 MB | 870, 934 MB |
| Graphics memory | 177, 176 MB | 292, 291 MB |

Efficiency profile: 10% of one core, 2% of the graphics chip. Minimised, the main window draws nothing. All 86 pictures were gone after leaving the player, twice out of two.

**Size:** the deck is 1.8 MB, and the finishes 1.5 to 2.0 MB each; all Signature pictures together 10.7 MB (expected installer growth; no installer was built).

**Not checked:** by ear (the test copies were silent), mechanical sounds with this deck, WASAPI Exclusive with this deck, long sessions, 150% scaling with this deck, other PCs, graphics chips and 4K screens.

## Reel-to-Reel, Turntable and Boombox

Every machine is chosen on its own in Player style (Signature or Original), with its own finish: Graphite, Platinum, Champagne or Brushed Black. The reels and the record can also be used without the machine, and with the old one. If a picture is missing, the old machine is shown.

- **Reel-to-Reel:** the reels turn at the speed the tape radius gives; drag one to wind.
- **Turntable:** the tonearm stays on its pivot and is the seek control; dust cover, cue lever, record change.
- **Boombox:** the cones move with the bass in the real sound, left and right apart. Silence and a 1 kHz tone leave them still. Three grilles.
- **Shared code:** `DesktopSignatureMachines.kt` (numbers and layout) and `machine_kit.py` with `pack_machine.py` (rendering and packing).

## Movement you can see

The owner reported that only the record's label seemed to turn and that the tape looked still. Everything did move, but a plain record and wound tape are perfect rings, so nothing on them showed it. Now, on every machine and skin, old and new:

- **Records:** an uneven sheen turns with the wax (`TurningMarks.kt`), also in the Vinyl style and the mini player.
- **Platter:** strobe dots round the rim turn with the record. Hardware records turn at 50 degrees a second instead of 28. This is only the picture; the sound's speed is never touched.
- **Tape:** the packs carry the same kind of sheen, light and dark stretches run along the tape, and the guide rollers of the reel decks turn.

All of it is drawn from the movement that was already there, so it stops on pause and follows a seek. In Efficiency, or with animations off, reels and cassettes rest as before; records keep turning.

## The three machines and the movement: checked

**Automated:** 1,224 of 1,224 pass (828 desktop, 246 shared, 150 shared interface), after the movement change.

**On screen, isolated copies with made-up songs:** each machine playing, song change, seeking by hand, finishes (all but the Black turntable), Signature parts on old machines and the other way round, 100 to 200% scaling, Efficiency, changing styles while a song plays, settings kept after a restart, WASAPI Exclusive at volume zero. The movement was compared in pictures about half a second apart on both turntables, both reel decks, the boombox, the deck, all five cassette skins and the mini player's record. A paused turntable was compared point by point: nothing moves.

**Needles and cones against a known signal:** left, right, both and silence follow exactly.

**Measured** after the movement change, 1500 x 950 at 125%, on mains, one copy at a time:

| | Frames a second | Processor, % of one core | Graphics chip | Private memory | Graphics memory |
|---|---|---|---|---|---|
| Reel-to-Reel, Signature / Original | 59.6 / 58.8 | 42 / 49 | 42 / 45% | 809 / 763 MB | 167 / 169 MB |
| Turntable, Signature / Original | 59.1 / 59.1 | 37 / 49 | 41 / 47% | 829 / 784 MB | 169 / 171 MB |
| Boombox, Signature / Original | 59.8 / 58.9 | 38 / 60 | 39 / 40% | 820 / 803 MB | 176 / 163 MB |

About the same as before the movement change. The first version cost the two original machines 10 to 17% more of a core,
because the moving parts shared a layer with the still machine, which was then drawn again every frame. Keep moving
drawings in a `graphicsLayer` of their own.

**Size:** all Signature pictures together are 26.7 MB.

**Not checked:** by ear, mechanical sounds, long sessions, other PCs, graphics chips and 4K screens and the Black turntable on screen.

Helper scripts and the made-up test songs are copied to `tools/signature/masters/session-tools` (git-ignored). The
scripts name the old temporary folder in `S=`; if that folder is gone, point `S` at the copy.

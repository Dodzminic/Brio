# Brio Signature: the photorealistic cassette and deck

25 Dec 2026, branch `brio-refined`. Local commits only; not in any installer. The owner approved the cassette on 25 Dec 2026; the deck and four more finishes followed, and wait for the owner's look.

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
- **Numbers:** `DesktopSignatureDeckGeometry.kt` holds the same ones as `deck_layers.py`. Change both together.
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

Reel-to-Reel, Turntable and Boombox still wait for the owner's approval.

Helper scripts and the made-up test songs are copied to `tools/signature/masters/session-tools` (git-ignored). The
scripts name the old temporary folder in `S=`; if that folder is gone, point `S` at the copy.

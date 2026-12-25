# Brio Signature: the photorealistic cassette

25 Dec 2026, branch `brio-refined`. Local commits only. A prototype waiting for the owner's approval; not in any installer.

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

## Checked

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

## In progress: deck and finishes (paused 2026-12-25)

The owner approved the cassette on 2026-12-25, which allows the Signature deck and the other four finishes.
No app code has been written for either yet.

Done:
- `tools/signature/deck_layers.py`: the website's deck laid out again with only parts that do something in Brio.
  Draft renders of every layer (full, body, pressed keys, 4 knob steps, 8 door steps) came out clean.
  They are in `tools/signature/masters/deck-draft` (git-ignored, on this PC only).
- The meter scale is redrawn to match `VuBallistics.travel`, so the needles can follow Brio's measured levels.

Left, in order:
1. Final renders of graphite, champagne, black and frosted, on mains power, then pack each. None is finished:
   graphite stopped after 3 pictures (`full`, `base_0`, `base_1`), so render it again from the start.
   `SIGNATURE_FINISH=<finish> blender -b --factory-startup --python tools/signature/cassette_layers.py -- <masters dir> final`
2. A finish setting: `SignatureAssets.decode` has `platinum` fixed in its path, and its cached pictures need the
   finish in their key. Show a Finish row in the Player style dialog only for Signature. Add tests.
3. Final deck render (`deck_layers.py -- <dir> final`), and a packing step for its layers.
4. `DesktopSignatureDeckGeometry.kt` (not written; the script's header already names it) with the script's numbers,
   and the deck as another look of `Machine` in `DesktopHardwarePlayer.kt`, keeping its behaviour, sounds, door,
   lyrics and tutorial. Needles from `rememberVuNeedles`. Today's deck stays for other skins and as the fallback.
5. On-screen checks, comparison with the website's deck, speed and memory, the full test suite, notes and commit.

Reel-to-Reel, Turntable and Boombox still wait for the owner's approval.

Helper scripts and the made-up test songs are copied to `tools/signature/masters/session-tools` (git-ignored). The
scripts name the old temporary folder in `S=`; if that folder is gone, point `S` at the copy.

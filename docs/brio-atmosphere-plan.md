# Brio 1.23.0 Atmosphere: baseline and plan

27 Dec 2026. Branch `brio-atmosphere`, local only, from `a5efe7c5` (tag `v1.22.24`). Results: [brio-atmosphere-report.md](brio-atmosphere-report.md).
The released 1.22.24 stays the stable fallback: its tag, branch and installer in `desktopApp/build/installer-1.22.24/` are untouched.

## Reused, not built again

| Need | What was already there |
|---|---|
| Sound for the light | `DesktopVuMeter`, `DesktopBassMeter` and the console's spectrum: copies taken beside the playing sound. No second audio path |
| Music machines | `DesktopHardwarePlayer` with the four Signature machines, given a pose and no room of its own |
| Lyrics, timing, translation, romanizing | The providers and position clock of the lyrics view |
| Own window and full screen | The way the Signature Console window works |
| Colors | The cover colors Brio already takes for its looks |
| Pace, Efficiency, reduced motion | `LocalMotionPace`, `LocalReduceMotion`, the performance profiles |
| Settings | `DesktopPersistence`; new names only, so an older Brio ignores them |

## Phases, one local commit each

1. Community fixes (`53d61a32`)
2. Atmosphere: lights, middle, camera, window, full screen, pictures (`d9c176e4`)
3. Lyrics that move (`3baceb00`)
4. Presets (`084a7a00`)
5. Performance (`b9d643bb`)
6. Checks and documents
7. Private release candidate, after the owner's yes

## Decisions

- Atmosphere is a page of **Brio Studio**, not a sixth workspace.
- The Studio look that was called Atmosphere is now shown as **Cover Color**. Its saved name is the same, so nobody's choice is lost.
- At most three lights together. Each is one shader, and three keep an ordinary laptop graphics chip free.
- No strobe: brightness follows the music through a rise and fall time, and beats are left out in gentle motion.
- Word timing is never invented. Without word times the whole line lights up.

## Risks and limits

- All light is drawn by Skia through Compose. A real 3D engine would be a new architecture, so depth is a camera pose on flat pictures.
- Brio's windows cannot hold two pictures of the machine at once cheaply, so a scene is in one place: in Brio, in its window or full screen.
- Listen Together needs a running party server. The one Brio uses answers 503, and its page says that whoever runs it suspended it.
  Brio cannot fix that from its side, and no other server was invented or paid for. A listener can enter the address of another one.
- The request mentioned pictures, community reports and a recording. They did not arrive, only the text did.

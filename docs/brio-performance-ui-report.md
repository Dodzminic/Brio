# Brio: performance and UI consistency, 26 December 2026

Before is `6b93019b` (Brio Connect). Local commits only: nothing pushed, released or built as an installer.
Measured on one PC (Ryzen 5 7640HS, Radeon 760M, 165 Hz, 125 %, mains power) with separate test copies: own settings,
volume 0, silent or synthetic songs. The owner's own Brio, settings and music were never used.
CPU is percent of **one** of twelve logical cores; memory is Windows' private bytes in MB.

## Baseline

| Situation | CPU | GPU | Memory | Java heap | Windows heap |
|---|---|---|---|---|---|
| Home, nothing playing | 4 | 0 | 594 | 57 | 145 |
| Playing, Library | 21, settles at 13 | 10 | 738 | 71 | 174 |
| Player, Classic | 24 | 13 | 746 | 68 | 178 |
| Signature cassette / turntable / reels, just opened | 67 / 85 / 70 | 43 | 786 / 825 / 803 | 65-83 | 218-248 |
| The same, once Java has warmed up | 20-30 | | | | |
| Player closed again, 9 s later | 18 | 10 | 731 | 59 | 216 |
| 5,000 local songs, list open | 4 | 0 | 682 | 67 | 165 |

Machines draw 58-60 frames a second. With 5,000 songs the drawing thread was never kept waiting more than 1 ms at rest.
Six rounds through all workspaces and the console: memory 817, 842, 845, 847, threads 126 to 114, so nothing piles up.
In 20 s of plain playing Brio's own code was seen twice at work; there is little left to save there.

"Cold" start here means a new process with the files already read by Windows. A start after a reboot was not measured.

## What was found, and done

| Found | Cause | Now |
|---|---|---|
| The Signature Console drew 84 frames a second, not 60 | Its meters wrote their readings on their own clock, in several steps, between the frames of everything else | One write, on the shared beat |
| Audio Pipeline drew 55 frames a second while paused, and with nothing playing | Its lights travelled whether or not there was sound | They rest where they are, and go on when the music does |
| Start loads classes ahead from a list made on 22 December | 490 newer classes were missing, 55 no longer exist | List made again |

## Before and after

| | Before | After |
|---|---|---|
| Console, playing: frames a second | 84 | 60 |
| Console, playing: CPU / GPU | 75 / 33 | 49 / 26 |
| Audio Pipeline, paused or empty: frames a second | 54-55 | 0 |
| Start to window, six starts each in turn, median | 2.51 s | 2.41 s (faster in 5 of 6 pairs) |
| Home, nothing playing, memory, three starts each in turn | 656, 725, 659 | 649, 661, 650 |
| Playing on Library: CPU / memory | 21 / 738 | 20 / 736 |
| Classic player: CPU / memory | 24 / 746 | 22 / 765 |
| Cassette, turntable, reels, just opened: memory | 786, 825, 803 | 802, 812, 783 |
| Player closed again, 10 s later | 731 | 756 |
| 5,000 songs, list open: CPU / memory | 4 / 682 | 3 / 682 |
| From play to playing, first song of a start, two starts | 2.6, 2.2 s | 2.9, 2.2 s |
| From play to playing, later songs | 1.3-1.5 s | 1.4-1.5 s |
| 48 machine changes with songs, memory without graphics: start, end, player closed | 598, 767, 728 | 595, 779, 728 |

The play times include about a second of the test tool's own waiting, so only the comparison counts.

The start gain is small. **Memory did not go down**: it is the same within what differs between two starts. The 594 MB in the
baseline was one start in which Home had loaded fewer pictures. About 130 MB of graphics memory comes and goes by itself.
Reading 5,000 songs for the first time costs both builds one burst of work, in all 65 to 113 s of CPU time spread over all cores.

## Looked at and left alone

- Covers, machine pictures and equalizer pictures: limited, sized, and let go 8 s after use.
- Hidden pages, folder watching, wallpaper and Windows checks: at rest when hidden, or one tiny question every 5 s.
- The parametric equalizer makes a little short-lived garbage per block. Harmless, and it is the audio path.
- Audio buffers, decoder and output: not changed.
- Most memory is outside Java: the graphics driver, Windows' heap, Java's own code. No low-risk saving was found.

## UI consistency

Looked at: all five workspaces, Settings and Brio Connect, dialogs, menus, empty states; Refined and Porcelain; 125 % and 200 %;
wide, small and compact windows; Balanced, Efficiency and no animation.

Fixed:
- **Windows' own window buttons showed faintly beside Brio's** in every window with Mica. The frame material is now spread from the bottom edge.
- Settings descriptions had two text sizes. Now one.
- The Settings scrollbar lay on the cards' edge. Now it stands beside them.
- In a small window with blur off or Efficiency, the bottom bar was see-through over the covers. Now it is solid.
- "BRIO Studio" is written "Brio Studio", like the other workspaces.

Left for the owner to decide:
- Metadata and Resolve write menu names Like This, Reference writes them Like this.
- Studio's page keeps room for the player bar when nothing plays, so pages do not jump when a song starts. It looks a little empty.
- In a window about 900 px wide, "Device information" is cut in the bottom bar, and in a low one Studio shows only the top of its preview.

## Checked

Complete test suite after the last change: **1,274 tests, 0 failed** (878 desktop, 150 shared UI, 246 shared; the last group was not run
again because nothing in it changed since it last passed). One test is new: the meters keep to the shared beat. The other fixes were checked on screen.

24 minutes of play on the new build, changing machine and song every 40 s: **no dropouts**. Java's heap stayed at 62-97 MB and
threads fell from 169 to 159. Memory without graphics went 598, 685, 734, 746, 750, 755, 781, 790, 793 MB: fast at first, then slowly.
In the side by side run old and new flattened out at the same level, so this change adds no growth, and no leak was found.
Hours of play were not measured. The long run was made just before the last change (the solid bar in small windows).

## Not checked

Sound by ear and at a real volume (the copies are muted), WASAPI Exclusive, real downloads and signed-in accounts in this round,
other PCs, 4 or 8 GB of memory, a start after a reboot, and a built installer. The Mica fix was seen on this Windows 11 PC only.

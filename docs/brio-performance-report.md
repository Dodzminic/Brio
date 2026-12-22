# BRIO Performance: before and after

22 December 2026. Branch `brio-refined`, `52fa74e2` (before) against `ea89d17d` (after). Local commits only:
nothing pushed, tagged, versioned or released.

Everything in the tables was **measured** on one PC: Ryzen 5 7640HS (6 cores), Radeon 760M + RTX 4050 Laptop, 15 GB RAM,
Windows 11, 1920x1080 at 165 Hz, 125 % scaling. Test copies had their own empty settings, volume 0 and silent files.
Other hardware was not tested.

## The same four-minute session, old build and new build

Memory is Windows' private bytes in MB. CPU is percent of **one** core. The before column is the evening run
(`s_base2`), the after column the final build. Memory of one build differs by up to about 150 MB between runs; the
"other run" column is an earlier run, of the same code apart from the mini player fix and frame alignment.

| Scenario | Memory before | Memory after | Difference | % | Other run | CPU before | CPU after | GPU before | GPU after |
|---|---|---|---|---|---|---|---|---|---|
| Home, signed out, nothing playing | 681 | 598 | -83 | -12 % | 648 | 43.4 | 7.6 | 55.4 | 0 |
| After ten pages, idle | 880 | 797 | -83 | -9 % | 701 | 4.5 | 3.4 | 0 | 0 |
| Playing, Library | 954 | 847 | -107 | -11 % | 781 | 36.8 | 22.5 | 29.9 | 11.4 |
| Playing, minimized (mini player) | 1015 | 813 | -202 | -20 % | 810 | 31.0 | 13.7 | 8.5 | 1.7 |
| Full player, Classic | 978 | 837 | -141 | -14 % | 781 | 46.4 | 23.8 | 25.6 | 9.1 |
| Full player, Reel-to-Reel | 1107 | 976 | -131 | -12 % | 926 | 98.8 | 67.9 | 40.2 | 37.5 |
| After 20 skips | 1245 | 1054 | -191 | -15 % | 900 | 42.3 | 17.9 | 29.8 | 10.4 |
| Paused, settled | 1166 | 1012 | -154 | -13 % | 881 | 4.9 | 4.6 | 0 | 0 |

Playback: local files played through every step. The log has no dropout or underrun line, but playback was silent and
nobody listened, so this is not proof of clean sound.

Start to window, five paired starts: median **4.15 s before, 3.35 s after**.

**The memory targets in the spec (150-250 idle, 300-450 playing) are not reached.** Windows' working set does fall to
204-304 MB after ten idle minutes, but that is Windows paging it out; private memory stays near 550 MB.

## Long runs (new build)

| Test | Result |
|---|---|
| 65 min of playback, full player | Private 769 at the start, 798-927, 854 at the end. Java live 48-91 MB. Threads 168 to 152. No growth beyond the caches |
| 30 min idle on Home | Private 563 to 552. CPU 0-3 %, GPU 0 |
| 200+ skips | Player open: 245 MB of Windows heap at both 50 and 100 skips. Player closed: flat |
| Pages, skins, opening the player, repeated | Flat |
| Minimize and restore, repeated | **Leak found, also in the old build, fixed.** Before 191 to 211 MB of heap in 18 cycles; after 184 to 176 in 36 |
| 5,000 local tracks | All read about 10 s after launch, drawing thread never blocked over 43 ms meanwhile. The first long scroll hitches once for about half a second, as in the old build |

The hour and idle runs used builds from shortly before the last fixes, with other test copies running at times.

## Causes and what was done

1. The quality wave, reels, needles, records, lyrics and backgrounds redrew the whole window at the screen's full rate, each on
   its own timer. They now share one beat: about 55 fps for machines and half that for decoration at 165 Hz (`MotionPace.kt`).
2. The signed-out banner on Home animated for ever. It rests after 8 seconds and wakes under the pointer.
3. The main screen was rebuilt about four times a second for the playhead. Only the seek line and clock follow it now, and not while hidden.
4. Covers were decoded at full size for every thumbnail and kept twice. They are now decoded to the size shown, shared, and
   given fixed limits. Old videos without a large cover now show the one they have instead of a blank.
5. Java reserved far more than it used. It starts small and hands unused memory back. **The 512 MB limit is unchanged.**
6. Listening statistics were written to the registry on the drawing thread every 5 seconds. They are written in the background.
7. Each minimize built a new mini player window that Windows never fully freed. One window is kept and hidden.
8. Classes are loaded on two spare cores during startup (PCs with 4 or more logical processors).
9. A new search was ignored while another was loading. The newest now wins. Lyrics are remembered for 60 songs, not without limit.

**Performance profiles** (Settings > Appearance > Performance): Efficiency, Balanced, Maximum Visual Quality. Old Performance Mode on
becomes Efficiency, off becomes Balanced; every other appearance choice is kept. Efficiency ran the reel at 28 fps with 3 % GPU.
The graphics-memory part of a profile applies from the next start.

## Tried and rejected

- Brio's own Java class archive: window 1.3 s sooner, but about 170 MB more memory and extra work at every exit.
- Another garbage collector, forced cleaning, trimming the working set, a smaller maximum: pauses or cosmetic numbers.
- Software or OpenGL drawing: no worthwhile memory gain; OpenGL took 9.3 s to start.
- Changing effects by guessing from frame times: the look would change by itself.
- Audio decoder, buffers and output: read, found released correctly, **not changed**.

## Not tested

- WASAPI Exclusive, output device switching, equalizer, ReplayGain, crossfade, a real quality upgrade, listening by ear.
- A signed-in account, downloads, unplugging a drive, slow network. One online song was resolved and played.
- Other PCs, 4 or 8 GB of RAM, other screen scales, and a built installer.
- Playlists of 10,000 songs were not measured in this job.

## Recommendations

Listen with the real output for an evening before a release, and try the installer build once. Most of the remaining memory is the
Windows heap, the graphics driver and Java's own classes; the hidden web page for YouTube was not measured separately. For BRIO Studio, reuse the profiles, `LocalMotionPace`,
sized covers and `DesktopByteBudgetLru`.

## Repeating it

```
./gradlew :desktopApp:jar
bash tools/perf/brio.sh jars <dir>        # also needs classpath.txt: the build's runtime libraries, separated by ;
bash tools/perf/session.sh <dir> <new profile dir> <music folder> <folder with one long track>
```

For the old build set `BRIO_JVM` to the old Java options. Numbers land in `numbers.csv` of the profile folder.
Files changed: `git diff --stat 52fa74e2..HEAD`. Tests at the end: 590 desktop, 150 shared UI, 246 shared, no failures.

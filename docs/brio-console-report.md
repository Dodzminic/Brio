# Brio Reference: Signature Console

26 Dec 2026, branch `brio-refined`. Local commits only, not published. Waits for the owner's look and listening.

Brio Reference > Equalizer has three looks, chosen above the page: **Modern** (the equalizer as it was), **Analog** (a ten-band hi-fi fader equalizer) and **Signature Console**. They are three faces of one set of settings (`DesktopEqualizerSettings`) and one audio engine. Changing the look changes no setting, starts no second effect and does not touch playback.

## What it does

- **Graphic EQ:** ten bands, 31 Hz to 16 kHz, ±12 dB. Drag, mouse wheel, arrow keys (Shift for 0.1 dB, Page Up/Down for 3 dB), 0 or a double click for flat. Faders travel to a value set elsewhere (a preset, A/B, a profile) and stand still otherwise, unless Fader Motion is chosen.
- **Parametric EQ:** the existing one, with knobs for frequency, gain and Q and keys for shape, on/off, add and remove. Graphic and Parametric never play together, and each keeps its own setting.
- **Automatic headroom:** turns the music down by the most the whole curve lifts it, not by the highest band. The amount is shown.
- **Other keys:** bypass, Pure Mode, A/B, copy, presets, save, listening profiles (with their headphones or device), import, export, reset, peak hold, finish, key sounds (off by default).
- **Views:** equalizer, large analyzer, signal monitor.
- **Places:** in the page, in its own window (remembers where it stood; opens elsewhere if that screen is gone), or filling the screen the pointer is on. Escape or F11 leaves full screen.
- **Finishes:** Graphite, Platinum, Champagne, Black. Frosted Clear stays with the cassette: this machine is metal.

## Calculated, measured, reported

| Shown | Where it comes from |
|---|---|
| Curve | **Calculated** from the filters that play, at the rate that plays |
| Spectrum, peaks, RMS, VU needles | **Measured** from the samples on their way out |
| Before | Just before the equalizer stage, after leveling and widening |
| After | After every effect, before Brio's own volume (the sink applies that later) |
| Source, device, format | **Reported** by the file and by Windows. Not proof of what the DAC does |
| Bit-perfect | The same verdict as the Audio Pipeline page |

Brio's peak limiter is part of the effects and the signal monitor says so. With DoP the displays say there is nothing to measure, because DSD bits are not levels. The taps only copy samples and are off while no console is on screen.

## How it is made

`tools/signature/console_layers.py` renders both machines in Blender as still layers: body, pressed keys, a knob at four angles, one fader cap. The app draws the lettering, needles, lamps, displays and moving parts with the loader, cache and clean-up of the Signature machines. No live 3D, no video. All pictures of both machines in four finishes are about 2 MB.

| File | Holds |
|---|---|
| `DesktopConsole.kt` | Look, place, view, A/B |
| `DesktopConsoleSignal.kt` | Taps, spectrum, peaks |
| `DesktopConsoleMachines.kt` | Where everything sits on the two faces |
| `DesktopConsoleUi.kt`, `DesktopConsoleMenu.kt`, `DesktopConsoleDisplays.kt` | Keys, knobs, faders; menus; displays |
| `DesktopConsoleWindow.kt` | The page, the window, full screen |
| `SignatureConsoleTest.kt`, `GraphicEqTest.kt` | Tests |

## Presets and profiles

A **preset** is only the equalizer. A **profile** is the equalizer, effects, volume leveling and output together.

- **Factory presets** (`FactoryPreset` in `DesktopEqualizerPresets.kt`): 15 settings of the ten bands, at most 4.5 dB on a band, always with automatic headroom. They are taste, not a correction for any headphone. They are in the code, so they cannot be overwritten or deleted; saving under a factory name adds "(mine)".
- **My Presets**: everything saved or duplicated before and after this, including those of the Manual tab (on the console only those with filters).
- **Templates** (`ProfileTemplate`): Everyday Listening, IEM Listening, Headphones, Desktop Speakers, Critical Listening, Late Night. Starting one makes an ordinary profile and puts it on, after the usual question if that may be louder. It keeps the output device, Exclusive mode, buffer and balance as they are. They replace the five older examples; profiles already made from those stay.
- **Deleting**: in the preset and profile menus and on Reference > Sound (also Settings > Listening profiles). It always asks first.

Two changes to the sound path, for every equalizer mode:

- The preamp now moves a little every sample. It used to step every 64 frames, which the preset test heard as small ticks. A band switched on or off grows from or fades to 0 dB at the same pace, so a change cannot go over full scale on its way.
- Automatic headroom also covers 192 kHz. It was worked out at 48 kHz and was up to 0.3 dB short for songs of a higher rate.

`FactoryPresetTest.kt` checks each preset at full scale, headroom at four rates, all 210 changes from one preset to another in a loud tone, storage, and names.

## Fader Motion

Optional, off (Authentic) until chosen: the **MOTION** key at the top right of both machines, lit while a motion is chosen. Intensity, speed and smoothness are kept with it, apart from presets and profiles.

- **Reactive**: each fader follows the measured level around its own frequency, against that band's last few seconds.
- **Wave**: one slow wave across the ten.
- **Pulse**: all ten rise on a beat found in the measured low half. A steady sound has no beat, so nothing moves.

`FaderMotor` (`DesktopFaderMotion.kt`) is given measurements and time and returns distances; it knows no setting. The distance is added only where the cap is drawn, so the gain, the readouts, the curve, presets and the sound cannot follow it. The display says VISUAL ONLY while it moves.

It rests on pause, after half a second under -60 dBFS, while the window is hidden or minimized, with animations off and in Efficiency. A hand on a fader, or any change of the equalizer, brings all ten to their real places; motion returns two seconds later. DSD sent as DoP cannot be measured, so nothing moves then.

`FaderMotionTest.kt` plays the same noise with every mode and compares each sample, and checks the right band, the beats, the motor's limits and the way home.

## Menus

Every dropdown of the three faces is one menu, `BrioMenu`. The machines' keys give it a hardware look: dark panel, amber lamps, grooves.

- Opens in 180 ms out of its button, closes in 130 ms; lists inside slide and cross-fade in 180 ms; the highlight glides in 140 ms. The arrow turns over, and a machine's key stays pressed in while its menu is up. With animations off or in Efficiency all of it is instant.
- At most 420 dp high, 62% of the window, and what the larger side of the button leaves. Longer lists scroll, open at the chosen row, and stay on one side of the button.
- Arrows, Home, End, Enter, Escape and typing a name work; left and right turn a slider that is landed on.
- The filter type is now chosen from a menu, on the console's TYPE key and in Modern's rows. It used to step to the next type.

The MOTION key was rendered alone (layers `patch` and `pressed_5` / `pressed_1`); `pack_machine.py` lays the patch into the body picture, so the masters are untouched and no large picture was added.

## Measured

One running copy, one song, window 1500 x 882, 7 to 8 seconds each, on the owner's laptop. CPU is of one core.

| Look | CPU | GPU | Frames a second | Longest gap |
|---|---|---|---|---|
| Modern | 14% | 7% | draws only on change | - |
| Analog | 44% | 23% | 57 | 43 ms |
| Signature Console | 50% | 33% | 83 | 22 ms |
| Console, main window minimized | 10% | 3% | nearly none | - |
| Modern again afterwards | 9% | 6% | draws only on change | - |
| Console, Efficiency profile and no animations | 28% | 11% | 37 | 52 ms |

Private memory in a second run: Modern 701 MB, Console 737 MB, back on Modern 723 MB, after a second visit 727 MB. The console's pictures and analysers were all gone after leaving. The Efficiency row is from another copy while two more were running.

## Tests

The full suite passed once after everything was in: 1,241 of 1,241 (desktop 845, shared 246, shared UI 150). Lettering was corrected after that; the console, equalizer and profile tests were run again.

The tests check, among others: the gain of every band at 44.1, 48, 96 and 192 kHz, the drawn curve against what the filters do to a real tone, combined headroom, a tone at its right frequency and level in the spectrum for every size and rate, silence, mono, stale signal, a change of rate, full scale, peak hold, and that a tap changes no sample.

Pictures and a short preset recall: `tools/signature/masters/console-pictures/` (not in git: they name the owner's speakers).

Seen on screen in private test copies: both faces, all three console views, separate window, small window, full screen, closing, preset recall, A/B, wheel and arrow keys, Pure Mode with Windows Exclusive, 100/125/200% scaling and the laptop's own scaling, Efficiency with animations off.

## Not checked

- **By ear.** Every on-screen run was silent (volume 0).
- A second monitor, a USB DAC, DoP, a 24-hour run.
- Import and export through the real file window from the console; it is the same code as the Modern page.
- The concept picture for the console never arrived, so the look was not compared with it.
- Brio Refined has only a dark appearance, so there is no light page to check it on.

# Brio plan: Virtual DACs

Five desktop DACs, each shown as a realistic 3D device with working knobs, switches and lights. Turn one on and its controls shape what you hear. Off by default.

## The honest rule

Good DACs measure almost flat, so a DAC's "sound" can't be copied by EQ, and Brio must never claim it can. What we copy is each device's **real controls**: things the real products actually do in DSP (bass boost, tone knobs, crossfeed, filter choices, gain). Every switch on screen does exactly what the switch on the real device does, measured where possible. Nothing is labelled "sounds like a Chord".

When a virtual DAC is on, the audio pipeline lists it under Bit-perfect, and the fidelity score counts its changes, like the equalizer.

## Decision needed first: brand names and looks

Real brand names, logos and the exact look of a product are trademarks and trade dress. Using them without permission can bring legal claims, and it can look like the brands endorse Brio.

| Option | What it means |
| --- | --- |
| **A. Ask the brands** (recommended for real names) | Email each brand for permission to show its product and name. Some like the free attention. Only brands that say yes are shipped with their real look. |
| **B. Original designs** (recommended to ship first) | Five original devices, each built around the controls of one class of real DAC, with Brio's own names (for example "Brio Studio", "Brio Pocket"). Same knobs and behaviour, no copied logos or shapes. |

The plan works for both: the device files are separate, so a licensed real look can replace an original design later.

## The five (suggested; to confirm against each manual)

Picked for being highly rated **and** having real controls worth turning. Each feature below must be checked against the product's manual before building.

| Device | Real controls to recreate | What Brio does with each |
| --- | --- | --- |
| **RME ADI-2 DAC FS** (studio reference) | 5-band parametric EQ, bass and treble, loudness, crossfeed, digital filter choice | Parametric filters, shelves, loudness curve tied to volume, crossfeed, filter roll-off |
| **Chord Mojo 2** (portable flagship) | Tone controls (UHD DSP), crossfeed, coloured lights for volume and settings | Four tone shelves/bells, crossfeed, lights that change colour like the real ones |
| **iFi Zen DAC** (desktop favourite) | XBass switch, PowerMatch gain switch, big volume knob | Bass shelf on/off, gain step, analog-style volume |
| **FiiO K-series** (e.g. K9 / K11) | Digital filter modes, gain switch, volume knob with light ring | Filter roll-off choices, gain step, RGB ring that follows the music |
| **Topping DX5 / D90 class** (measurement king) | Filter modes, PEQ on newer models, display | Filter roll-off, parametric EQ, a live display showing format and volume |

Swaps if a manual shows fewer real controls than expected: Schiit (Modius/Magni), Questyle, or iBasso.

## On the Home screen

A **Virtual DAC** row on Home, like the other rows. The first card is **None** (plain audio, selected by default), followed by the five devices. Picking a card turns that device on at once; picking None turns it off. The full device view with its knobs opens from the selected card.

## What it looks like

- **A Virtual DAC shelf** in the player's audio menu: five devices you scroll between, and an **On** switch.
- **The device, large and realistic:** brushed metal, glass, soft reflections. Knobs turn when dragged or scrolled, switches flick with a click sound, lights glow and react to the music.
- **Settings stay on the device:** every knob and switch position is remembered for that device.
- **A/B button:** compares the device against the original audio at matched loudness, because louder always sounds "better".
- **Live curve:** a small graph under the device shows what the current settings do to the sound.

## How to build the 3D (recommendation)

| Approach | Looks | Cost |
| --- | --- | --- |
| **Pre-rendered 3D** (recommended) | Photo-real. Each device is modelled and lit in Blender, then rendered into layers: the body, plus each knob at many angles, each switch up and down, each light on and off. Brio stacks the layers and swaps them as you turn things. | Light: a few MB of images per device, no new engine, smooth on any PC. The device can't be spun freely, but can tilt a little with the mouse using a parallax effect. |
| **Real-time 3D engine** | Spinnable in full 3D | A new graphics library in Brio, more GPU and memory (which we just worked to reduce), much more work. |

Pre-rendered gives the "real device" feel at a fraction of the cost. A free-spin view can come later if people want it.

The 3D models themselves need a 3D artist or careful Blender work: about 1 to 3 days per device for a convincing model.

## Build order

Each step on its own branch, tested on screen, as before.

1. **Sound engine.** Add a new filter stage (filters at any frequency, width and gain, plus shelves), crossfeed, loudness that follows the volume, filter roll-off choices and gain steps. Add automatic headroom so nothing clips, and tests that measure each control's real effect.
2. **Device definitions.** A simple file per device lists its controls, their ranges, and the sound each one makes. Adding a device later means adding a file, not code.
3. **First device end to end.** One device, fully working: layers, knobs, switches, lights, remembered settings, A/B, and the pipeline entry. This proves the whole chain.
4. **The other four devices.**
5. **Polish.** Click sounds, light animation following the music, reduced-motion support, keyboard control of every knob, and screen-reader names for every control.

## Rough size

- Sound engine and device system: about 1 to 2 weeks of work.
- First device end to end: about 1 week, plus its 3D model.
- Each further device: 2 to 4 days, plus its 3D model.

## Open questions for you

1. Option A (ask brands) or B (original designs first)?
2. Are these the right five, or are there brands you or your users prefer?
3. Who makes the 3D models: you, an artist, or should I build simpler models myself in Blender?

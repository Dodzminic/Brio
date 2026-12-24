# ASIO and native DSD: what it would take

First written 19 Dec 2026, revised 24 Dec 2026 after DoP was built. **Nothing here is built.** Brio has no ASIO
output and no native DSD, and nothing on screen says otherwise.

## What Brio has

- WASAPI Shared and WASAPI Exclusive, in `desktopApp/native/window/window_jni.cpp`.
- DSD to PCM for every DSD file, and DSD over PCM (DoP) through WASAPI Exclusive for a DAC the owner set up for it
  (`docs/brio-dsd-report.md`). DoP has not been checked with a real DAC.

DoP is not "native DSD": the DSD bits are the same, but they travel inside PCM frames.

## What ASIO would add

- DSD to DACs whose Windows driver takes it only through ASIO, and rates DoP cannot reach (DSD512 and up on most DACs).
- Interfaces that offer all channels or their lowest delay only through ASIO.
- For ordinary PCM: nothing over WASAPI Exclusive.

## Requirements

1. **SDK and licence.** Steinberg's ASIO SDK is needed for its headers. Steinberg offers it under its own licence and,
   more recently, under GPL-3.0. The exact terms, and the rules for using the ASIO name, must be read at the time and
   accepted by the owner before any code is written. The SDK must not be copied into the repo before that.
2. **A driver from the DAC's maker.** General wrappers such as ASIO4ALL sit on top of Windows' own path and give no native DSD.

## Changes to the code

| Part | Change |
|---|---|
| Native bridge | A second output beside WASAPI: list drivers from the registry, load one (COM, one at a time), and fill its buffers from the driver's own callback. Today Brio pushes audio; ASIO pulls it, so a ring buffer goes between them |
| Threads | The callback must never wait for a lock, the disk or Java. Many drivers must be loaded and closed on one thread that owns a window |
| Formats | PCM as the driver asks for it (often 32-bit whole numbers). For DSD: switch the driver to its DSD format, ask if it takes the rate, then send one-bit samples in the bit order it names |
| Decoder | Already there: `DesktopDopFrames` reads raw DSD in both bit orders. It would hand over plain bytes instead of framed ones |
| `DesktopAudioSink` | Choose between two outputs, report which one is open, and fall back to WASAPI with a reason |
| Engine | The same rules as DoP: no volume, equalizer, leveling, crossfade, speed or resampling. Plain DSD bytes need a buffer of their own beside today's float one |
| Settings | A driver list apart from the Windows devices, its buffer size and its own control panel, kept for each driver |
| Safety | A driver that crashes takes Brio with it. A separate helper process would protect against that, at the cost of more work |

## Hardware testing it needs

At least two DACs from different makers, each with its own ASIO driver, for: PCM at every rate; DSD64 to the DAC's
limit; changing between PCM and DSD; play, pause, seek and skip without pops; pulling the cable; sleep and wake;
another app taking the driver. The DAC's own display must read DSD at the right rate before Brio may say so.

## Recommendation

Not now. First check DoP on a real DAC: it needs no SDK and covers most DACs up to DSD128 or DSD256. Start ASIO only
if a DAC the owner really uses refuses DoP.

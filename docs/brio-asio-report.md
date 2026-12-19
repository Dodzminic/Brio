# ASIO output: feasibility report

Item 19 of the stability brief, 19 Dec 2026. Read-only assessment: nothing here is built.

## What Brio has today
- WASAPI Shared and WASAPI Exclusive, through the native bridge (`desktopApp/native/window/window_jni.cpp`).
  Exclusive already gives an untouched path to the DAC at the file's own rate, which is what most
  people want ASIO for.
- DSD files (`.dsf`, `.dff`) are now found by the library scan and decoded to PCM by FFmpeg. The
  Audio pipeline panel already says so ("DSD converted to PCM"), so this is never shown as native
  DSD or bit-perfect DSD.

## What ASIO would add
- Native DSD to DACs whose drivers take it only through ASIO (many USB DACs on Windows).
- A few interfaces that expose all their channels or lowest latency only through ASIO.
- For ordinary 44.1–192 kHz PCM it gives nothing over WASAPI Exclusive.

## What it would take
1. The Steinberg ASIO SDK. It is offered under a GPL-3.0 option as well as Steinberg's own licence.
   Brio's licence has to be checked against that before any code is written. The owner decides this.
2. A new native output beside WASAPI: driver list and selection, buffer-switch callback, sample
   formats (Int32 LSB is the common one), and rate changes per track. About the size of today's
   WASAPI Exclusive code.
3. Driver behaviour differs per vendor (buffer sizes, reopen on rate change, control panels), so it
   needs testing on the owner's DACs, not only in tests.
4. Native DSD on top of that: DSD sample formats or DoP framing, and no volume, EQ or ReplayGain
   while DSD plays (all of those need PCM).

## Recommendation
Not now. WASAPI Exclusive already covers bit-perfect PCM. If native DSD becomes a goal, try
**DoP over WASAPI Exclusive** first: it needs no SDK, it fits the existing bridge, and many DACs
accept it. Then look at ASIO only for DACs that refuse DoP. Either one needs real-hardware checks
before any "native DSD" claim.

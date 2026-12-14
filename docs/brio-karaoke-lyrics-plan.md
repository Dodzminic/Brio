# Karaoke mode and lyric mismatch: plan

What exists today:
- Brio has no vocal removal. "Vocal cut" shows up only as a label in the Fidelity Score code.
- Lyrics come from a race between many providers. The Lyrics provider picker and the per-song
  Lyrics offset already exist in the player menu.
- The phone has `LyricsAutoSyncEngine`, which listens to the vocal band and works out a timing
  offset on its own. The PC doesn't have it yet.

## Part A: Karaoke ("less voice / less beat", and the other way round)

**A1. Quick karaoke: mid/side, about 1 release.**
- **How it works.** Most mixes put the lead vocal in the centre. Split the stereo signal into mid (L+R)
  and side (L−R). Lower the mid only in the vocal band (about 150 Hz–7 kHz) with a crossover, and leave
  the bass and kick alone so the beat keeps its weight.
- **Controls.** Two sliders in a new **Karaoke** popup, opened from the player ⋯ menu and the Audio output sheet:
  - **Voice**, 0–100%. Turning the vocal band of mid down.
  - **Music**, 0–100%. Turning the side and the lows down, which leaves mostly voice.
  - Presets: *Sing along* (voice 15%), *Original*, *Vocals only* (music 10%).
- **Where it runs.** In the existing DSP chain next to the equalizer, so it costs almost no CPU.
  It counts in the Fidelity Score as "Vocal cut".
- **Limits, stated honestly in the popup:**
  - Doesn't work on mono tracks or with vocals panned off-centre.
  - Reverb on the voice stays.
  - Some centred instruments (snare, bass synth) dip a little.

**A2. Real stem separation: AI, about 2 releases, opt-in download.**
- **Model.** Run a source-separation model through ONNX Runtime on the CPU, or DirectML on GPU when available.
  Use a 2- or 4-stem model such as HT-Demucs or MDX: vocals / drums / bass / other.
- **Flow.**
  1. While a song plays, the next one is separated in the background. The first song keeps quick (A1) mode until its stems are ready.
  2. Stems are cached on disk per song, about 4× the track size, with a cache limit in Settings.
  3. The sliders become **Voice / Drums / Bass / Other**, each 0–100%.
- **Cost.** A ~80–300 MB model, downloaded only when someone turns on "Studio-quality karaoke".
  About 0.3–1× real time on a modern CPU, faster on GPU.
- **Before building:**
  - Check the model's license allows redistribution in a free app.
  - Measure CPU time on a low-end laptop.
  - Gate the feature behind a hardware check.

**A3. Karaoke lyrics view.**
- With karaoke on, the lyrics switch to the large word-by-word style.
- When a provider has word timing, the sung word fills in pink.
- A **Key** control (±6 semitones) lets people sing in their range. It needs pitch shifting in the DSP chain; Phase 2.

## Part B: Lyrics that don't match the song

**Likely causes** (from how the lookup works):
1. **A different version was matched.** Live, remix, "slowed", "sped up", radio edit and music-video
   uploads differ from the album recording. Some providers (Genius, unsynced) ignore duration altogether.
2. **Intros on music videos.** The video has a 10–40 s intro the album version doesn't, so every line is early.
3. **Slowed / sped-up / nightcore uploads.** The words are right, but every timestamp is off by a constant *ratio*, not a constant offset.
4. **Noisy titles.** "(Official Video)", "[Lyrics]", "ft." and channel names as the artist.
   `forLyricsSearch()` cleans some of this, but only some providers use the cleaned title.

**Fixes, in order:**
- **B1. Duration gate for every synced provider.**
  - Reject a result whose last line ends past the song's end.
  - Reject a result whose stated duration differs by more than ±4 s, unless nothing else is found; then show it marked "May not match".
  - Small, high value.
- **B2. Clean titles for every provider.** Use the cleaned title and lead artist for all providers, and fall back to the raw title only if the cleaned one finds nothing.
- **B3. Ratio scaling for slowed / sped-up.**
  - When the title says slowed / sped up / nightcore / reverb, look up the original song.
  - Stretch every timestamp by `songDuration / lyricsDuration`.
  - Test with "Daxel slowed" from the local library.
- **B4. Auto-sync on PC.** Port the phone's `LyricsAutoSyncEngine`. It listens to the vocal band for about 6 s,
  cross-correlates with the lyric timings, and saves a per-song offset. This fixes video intros automatically.
  Add a **Sync lyrics** button in the player ⋯ menu next to Lyrics offset.
- **B5. Better manual fallbacks.**
  - In the Lyrics provider drawer, show each result's duration next to the song's, so the matching one is obvious.
  - A **Wrong lyrics** action that hides that provider's result for this song (remembered).
- **B6. Remember fixes.** Keep the chosen provider, offset and scale ratio per song, so a fix sticks after restart.

## Suggested order

1. **1.23:** B1, B2, B5. These fix most mismatches cheaply.
2. **1.23 or 1.24:** A1 (quick karaoke) and B3.
3. **1.24:** B4 (auto-sync on PC) and A3 (karaoke lyrics view).
4. **1.25:** A2 (AI stems), once the license and performance checks pass.

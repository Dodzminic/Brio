# Brio Lyrical 2.0: report

27 December 2026. Branch `brio-atmosphere`, local commits only. Nothing was pushed, released or built into an installer.

## 1. What is new

**Where to find it:** Brio Studio → Atmosphere → Customize → **Lyrics**.

| Asked for | What was built |
|---|---|
| Separate settings | Layout, typography, arriving, being sung, leaving, lights, colors, middle and camera are each chosen on their own |
| Eight presentations | Word by Word, Kinetic, Karaoke, Flow, Cinematic, Gothic, Minimal, Adaptive |
| 21 effects | All that were listed. A menu only offers an effect where it does something: 20 for arriving, 15 while a word is sung, 19 for leaving |
| Fonts | Twelve in nine kinds, plus your own TTF and OTF files |
| Presets | The eight old ones stay, eight new ones are added. All sixteen are protected; change, copy and save your own as before |
| Live preview | A small stage at the top with three lines written for Brio. It shows every change at once, with or without a song |
| Resets | One each for typography, motion and appearance. A group goes back to what the chosen preset says |

**Word by Word is real:** each word arrives when it is sung, stands, and leaves with its few. One to six words stand together.

**Adaptive** looks at how fast a line is sung, how long its words are held, and the measured energy of the sound. It does not read the meaning
of the words and does not claim to know verses or choruses.

## 2. Being correct

- The words follow Brio's own playback clock. Where a word is at a moment is worked out from that moment alone, so pause, seek, skipping
  and slow frames cannot leave it in a wrong place.
- **No made-up timing.** A song that only knows its lines moves line by line, in every presentation.
- Capitals and lowercase only change the look. The lyrics are never changed.
- A line with a letter that a font does not have goes to Inter as a whole, then to a Windows font for that script. Seen on screen with
  Japanese, Russian, Vietnamese, Korean, Arabic and French.
- Translations and romanized words always stand in plain letters.
- Scenes saved with the first Atmosphere build are read and turned into the new settings.

**Faults found and fixed on the way**

| Fault | Where it came from |
|---|---|
| Jumping to another place while paused left the old words standing until play was pressed. This was so for all synced lyrics in Brio | Older than this work: the position was told before the jump was |
| Letters did not appear one by one, and letter spacing did nothing | New code, caught in the test pictures |
| Old and new words stood on top of each other for a moment | New code |
| One word of a Vietnamese line wore another font than the rest | New code |

## 3. Fonts and licences

All come from the official Google Fonts collection. Each licence file was read and lies beside its font in
`desktopApp/src/main/resources/lyricfonts/`; they are also listed in `NOTICE`. Together 1.7 MB. Nothing was bought.

| Kind | Fonts | Licence |
|---|---|---|
| Modern sans | Inter (already in Brio) | SIL Open Font License |
| Elegant serif | Playfair Display | SIL Open Font License |
| Gothic and blackletter | Manufacturing Consent, Grenze Gotisch, Pirata One | SIL Open Font License |
| Heavy metal | Metal Mania | SIL Open Font License |
| Condensed | Anton | SIL Open Font License |
| Handwritten | Caveat | SIL Open Font License |
| Vintage | Limelight, Righteous | SIL Open Font License |
| Digital and monospace | Share Tech Mono | SIL Open Font License |
| Punk and grunge | Permanent Marker | Apache License 2.0 |

The pictures of Cloister Black, Gothik Steel and BlackFlag did not arrive with the request. The choice follows their names: Manufacturing
Consent for Cloister Black, Grenze Gotisch for Gothik Steel, Metal Mania and Permanent Marker for BlackFlag.

An added font is copied to Brio's own folder. The file it came from is only read. Removing it removes only the copy.

## 4. Performance

Measured one after the other on the same PC: muted, on mains, window 1500 x 860, the same song and tools. CPU is a share of **one** core.
Other programs were open the whole time, so differences of a few percent mean nothing.

| | 1.22.24 | 1.23.0 private | Now |
|---|---|---|---|
| Idle, Home | 4.6 %, 616 MB | 5.6 %, 614 MB | 3.9 %, 613 MB |
| Playing, Home | 21.7 % CPU, 7.8 % GPU | 17.9 %, 7.7 % | 21.7 %, 7.6 % |
| Atmosphere, After Hours | - | 42 % CPU, 38 % GPU, 60 frames/s | 46 %, 38 %, 59 |
| Atmosphere, Pure Black | - | 42 %, 40 %, 59 | 48 %, 40 %, 59 |

The two old presets cost 4 to 6 points more CPU than in 1.23.0. That is close to the noise, but both went the same way, so some of it may be real.

| New presets | CPU | GPU | Frames/s | Memory |
|---|---|---|---|---|
| Gothic Cathedral | 34 % once settled | 45 % | 60 | 764 MB |
| Blackened Steel | 34 % | 40 % | 60 | 813 MB |
| Inferno | 30 % | 44 % | 59 | 829 MB |
| Emo Nights | 49 % | 46 % | 60 | 844 MB |
| Neon Groove (with the moving boombox) | 62 to 70 % | 39 % | 58 | 829 to 887 MB |
| Afterglow | 38 % | 38 % | 59 | 844 MB |

- **A new preset costs more in its first seconds** while Java prepares it: Gothic Cathedral took 120 %, then 55 %, then 34 % of a core. Two single
  frames of about 50 ms were seen then, one in Blackened Steel and one in Neon Groove.
- **Paused:** after a few seconds nothing is drawn, 3 to 5 % of a core. **Minimized and playing:** 9 % CPU, 1 % GPU, the same as before.
- Memory was 830 to 890 MB after going through many presets with different fonts. An hours-long run was not made.
- Anarchy and Symphony were looked at but not measured.

**Efficiency mode** (measured for 1.23.1):

| | CPU | GPU | Frames/s |
|---|---|---|---|
| Gothic Cathedral | 19 % (34 % in Balanced) | 18 % (45 %) | 32 (60) |
| Neon Groove | 40 % (62 to 70 %) | 22 % (39 %) | 32 (58) |

Memory stayed at 801 to 830 MB. In its own window, with Brio minimized, Afterglow took 39 % CPU, 16 % GPU and 55 frames/s.

- One word is shaped once and then only moved, colored and cut, so a frame measures no text.
- Soft and broken copies of a word are pictures, made shortly before they are needed and given back afterwards.
- Everything shares Atmosphere's one beat. Minimized or hidden, nothing is drawn. Efficiency mode and reduced motion are followed.
- The sound path was not touched. The beat comes from the meters that were already there.

## 5. Tests

The complete suite ran once after everything was joined: **1,309 tests, 0 failed** (246 shared, 150 shared screens, 913 desktop). After it, only the
limit on how far a word may grow was changed; the twelve lyric tests ran again after that and pass.

They check, among others: every effect in every role, all presentations and presets, the same picture after a seek and a pause, the old
saved scenes, each font and its licence, adding a font and refusing a broken one, missing letters, right-to-left text and very small pages.
The fix for jumping while paused was checked on screen only; it has no test of its own.

Checked on screen in a separate, muted copy with its own settings and three songs made for the test (own tones, drawn covers, own words):
the four pages of the lyrics settings, all eight presentations, all eight new presets, choosing, resetting and removing an own font, a damaged font
file, the effect menu, pause (not one pixel moves), jumping while playing and while paused, the spacebar, skipping quickly between songs, copying a built-in
preset, words beside and below the turntable and the boombox, minimizing, a small window and full screen.

### Added for 1.23.1

The complete suite ran on the final code: **1,310 tests, 0 failed** (246 shared, 150 shared screens, 914 desktop). On screen, in the same kind of muted copy:

- **Efficiency mode, animations off, and Atmosphere in its own window:** all eight new presets are right and on time. With animations off nothing moves and nothing blurs; only the color follows the song.
- **The real Windows font window:** opens in front of the right window, shows only fonts, cancelling changes nothing, a broken file is refused with "Brio could not read that font", and a font with spaces and accents in its name is added, chosen and drawn. The original files did not change.
- **Found and fixed:** in Atmosphere's own window, and in the Signature Console's, Space pressed the button that was clicked last instead of pausing. Checked again in the packaged app; it has a test.

## 6. Not tested, and known limits

- An OTF font: there was none on this PC to try. TTF fonts work.
- A real song with real voices: only made-up songs were used. How well the words sit on a voice is for your ears and eyes.
- A second screen, Windows 10, and PCs with little memory.
- Old and new words may cross for a moment with the slow effects (Drift, Smoke, Echo, Shatter). That is how a slow fade looks.
- Atmosphere's settings are in English only for now.

## 7. For you to look at

1. Play a song with word-by-word lyrics. Go through the eight new presets.
2. Open **Lyrics → Motion** and try some effects. Is anything too much, or too little?
3. **Lyrics → Typography → Add a font**: add one of your own.
4. Pause, jump to another place, press play.
5. Play a song in another alphabet, and one with a translation.

Pictures: [docs/screenshots/lyrical](screenshots/lyrical) and [docs/screenshots/1.23.1](screenshots/1.23.1).

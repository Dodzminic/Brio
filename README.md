<div align="center">
  <img src="docs/brio-icon.png" alt="Brio" width="120" />
  <h1>Brio</h1>
  <p><b>A free music player for Windows: the PC version of <a href="https://github.com/dabestakoh/ReChord">ReChord</a>.</b></p>
  <p>
    <a href="https://github.com/Dodzminic/ReChord-PC/releases"><img src="https://img.shields.io/github/v/release/Dodzminic/ReChord-PC?include_prereleases&style=flat-square&color=8B5CF6&label=Brio" alt="Latest Brio release" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-GPL--3.0-F43F5E?style=flat-square" alt="License GPL-3.0" /></a>
    <img src="https://img.shields.io/badge/Windows-10%20%2F%2011%20(64--bit)-1F2937?style=flat-square" alt="Windows 10 / 11" />
  </p>
  <p>
    <a href="#brio-for-windows">Download</a> · <a href="https://github.com/Dodzminic/ReChord-PC/issues">Report a bug</a> · <a href="#credits">Credits</a> · <a href="#license">License</a> · <a href="#support">Support</a>
  </p>
</div>

> [!NOTE]
> **Brio is the PC version of [ReChord](https://github.com/dabestakoh/ReChord)**: a fork of ReChord, which is itself a fork of [BitChord](https://github.com/kushagrasinghx/BitChord). It is made with the permission of ReChord's author [@dabestakoh](https://github.com/dabestakoh) and maintained independently by [@Dodzminic](https://github.com/Dodzminic). Brio is not an official ReChord release: **please report Brio bugs [here](https://github.com/Dodzminic/ReChord-PC/issues), not to ReChord.**

> [!IMPORTANT]
> **ReChord is built on [BitChord](https://github.com/kushagrasinghx/BitChord).** ReChord is a free, open-source fork of **BitChord** by [**Kushagra Singh (`@kushagrasinghx`)**](https://github.com/kushagrasinghx) and [contributors](MAINTAINERS.md). BitChord is the foundation of everything in ReChord and Brio; all core architecture and original credit belong to the upstream creator and contributors. ReChord is maintained in 2026 by [@dabestakoh](https://github.com/dabestakoh) with audiophile audio, local Hi-Res tools, Now Playing skins, and DAP/car layouts. The screenshots and Android sections below describe ReChord, the app Brio is built from.

## Screenshots

<table width="100%">
  <tr><th align="center" width="33%">Default</th><th align="center" width="33%">Vinyl</th><th align="center" width="33%">Poster</th></tr>
  <tr>
    <td align="center"><img src="docs/screenshots/now-playing-default.jpg" alt="Now Playing Default skin" width="220" /></td>
    <td align="center"><img src="docs/screenshots/now-playing-vinyl.jpg" alt="Now Playing Vinyl skin" width="220" /></td>
    <td align="center"><img src="docs/screenshots/now-playing-poster.jpg" alt="Now Playing Poster skin" width="220" /></td>
  </tr>
</table>

<sub>Vinyl (black) and Poster skin concepts inspired by <a href="https://github.com/realidkroo/Mochy-Music">Mochy Music</a> by <a href="https://github.com/realidkroo">@realidkroo</a>.</sub>

<details>
<summary>More screenshots — Landscape, Home, Vinyl Studio &amp; Audio Pipeline</summary>

<table width="100%">
  <tr><th align="center" width="33%">Landscape Default</th><th align="center" width="33%">Landscape Vinyl</th><th align="center" width="33%">Landscape Poster</th></tr>
  <tr>
    <td align="center"><img src="docs/screenshots/landscape-default.jpg" alt="Now Playing Default Landscape" width="260" /></td>
    <td align="center"><img src="docs/screenshots/landscape-vinyl.jpg" alt="Now Playing Vinyl Landscape" width="260" /></td>
    <td align="center"><img src="docs/screenshots/landscape-poster.jpg" alt="Now Playing Poster Landscape" width="260" /></td>
  </tr>
  <tr><th align="center">Home</th><th align="center">Queue (Familiar / Discovery)</th><th align="center">Vinyl Studio</th></tr>
  <tr>
    <td align="center"><img src="docs/screenshots/home.jpg" alt="ReChord Home screen" width="220" /></td>
    <td align="center"><img src="docs/screenshots/queue-autoplay.jpg" alt="Queue with Familiar and Discovery Autoplay" width="220" /></td>
    <td align="center"><img src="docs/screenshots/vinyl-studio.jpg" alt="Vinyl Studio 16 finishes" width="220" /></td>
  </tr>
  <tr><th align="center">Fidelity Score</th><th align="center">USB DAC Pipeline</th><th align="center">Local Music</th></tr>
  <tr>
    <td align="center"><img src="docs/screenshots/audio-pipeline-fidelity.jpg" alt="Audio Pipeline Fidelity Score" width="220" /></td>
    <td align="center"><img src="docs/screenshots/audio-pipeline-dac.jpg" alt="Audio Pipeline USB DAC Output" width="220" /></td>
    <td align="center"><img src="docs/screenshots/local-music.jpg" alt="Local Music Hi-Res library" width="220" /></td>
  </tr>
</table>

<sub>Audio Fidelity UI &amp; score inspired by <a href="https://github.com/OreoMuncher45/Auris">Auris</a> by <a href="https://github.com/OreoMuncher45">@OreoMuncher45</a>.</sub>

</details>

## Highlights

Built on upstream **[BitChord](docs/UPSTREAM-SYNC-POLICY.md)** (YouTube Music, synced lyrics, AutoMix, Listen Together, open add-ons), ReChord adds:

- **Bit-Perfect & USB DAC Audio** — Direct USB (`libusb`) up to 32-bit/384 kHz, DAP hi-res PCM, gapless rate switching, 12-band EQ, ReplayGain, and live Fidelity Score.
- **Now Playing Skins** — **Default**, **Vinyl** (16 finishes + tonearm), and **Poster** (word-by-word lyrics + rim visualizer), plus audio-first music videos.
- **Local Hi-Res & Downloads** — Multi-folder indexing (internal/SD/USB), `.cue` splitting, `.m3u8`/`.pls` playlists, tag editing, and custom download templates.
- **Lyrics & Discovery** — Auto-romanization, unlocked lyrics share cards & videos, per-song offset & Auto-Sync, and Familiar / Discovery Autoplay.
- **Smooth Everywhere** — Adaptive phone, tablet, DAP, and car layouts with fast cold startup and shared shimmer skeletons.
- **Free & Open** — No ads, no paywalls, and local cross-fork backups.

## Download

Get signed APKs from [Releases](https://github.com/dabestakoh/ReChord/releases) or testing builds from [Develop Preview](https://github.com/dabestakoh/ReChord/actions/workflows/preview-apk.yml).

| Build | Package | Notes |
| --- | --- | --- |
| **Release** (`prodRelease`) | `com.music.rechord` | Signed production builds for daily listening |
| **Preview** (`devRelease`) | `com.rechord.preview` | Testing builds; installs side-by-side with Release |

Every APK is built from this repository, where complete **Corresponding Source** is freely available under **GNU GPL-3.0**.

<a id="brio-for-windows"></a>
### Brio for Windows

Download the latest `Brio-x.y.z.exe` from **[Releases](https://github.com/Dodzminic/ReChord-PC/releases)** and run it. Windows 10 or 11, 64-bit.

- **"Windows protected your PC"?** The installer isn't code-signed yet. Click **More info → Run anyway**.
- **Coming from ReChord for PC?** Just install Brio over it, no need to uninstall first. Your settings, sign-in, library and downloads carry over.
- **Updates:** Brio tells you when a new version is out and can install it in one click.
- **What's in it:** ReChord's player, skins (Default, Vinyl, Poster), lyrics, Automix, EQ, ReplayGain/Normalize, bit-perfect WASAPI output with the Fidelity Score and audio pipeline, media keys, and a mini player (Glass, Card, Vinyl) when you close or minimize the window.
- **Not on PC yet:** SMB/WebDAV network music, the tag editor, some lyrics styles and a few phone-only settings.

## Build from Source

Requires Android Studio, Android SDK, NDK 27, and JDK 17 ([CONTRIBUTING.md](CONTRIBUTING.md) · [RECHORD-STANDARDS.md](docs/RECHORD-STANDARDS.md)).

```bash
./gradlew :app:assembleDevDebug      # Preview debug build
./gradlew :app:assembleProdRelease   # Signed release build (needs keystore.properties)
```

## Credits

- **[ReChord](https://github.com/dabestakoh/ReChord)** by **[@dabestakoh](https://github.com/dabestakoh)** *(GPL-3.0)* — **Brio is the PC version of ReChord**, made with its author's permission.
- **[BitChord](https://github.com/kushagrasinghx/BitChord)** by **[Kushagra Singh (`@kushagrasinghx`)](https://github.com/kushagrasinghx)** and [contributors](MAINTAINERS.md) *(GPL-3.0)* — **Code foundation of ReChord** (core architecture, playback, lyrics, AutoMix, Listen Together, and upstream releases).
- **[Mochy Music](https://github.com/realidkroo/Mochy-Music)** by **[@realidkroo](https://github.com/realidkroo)** *(GPL-3.0)* — **Original design inspiration** for the **Vinyl (black)** and **Poster** skin concepts. ReChord keeps full credit intact and stays free with no paywalls.
- **[Auris](https://github.com/OreoMuncher45/Auris)** by **[@OreoMuncher45](https://github.com/OreoMuncher45)** *(GPL-3.0)* — **Behavioral inspiration & adapted components** for the **Audio Fidelity UI & score**, **skeleton loading**, and **startup optimization**.
- **Third-Party Components** — Full third-party copyrights and licenses live in **[NOTICE](NOTICE)**.

## License

Licensed as a whole under **GNU General Public License v3.0 (GPL-3.0)** — see [LICENSE](LICENSE) and [NOTICE](NOTICE).

- **Derivative Work:** Modified from [BitChord](https://github.com/kushagrasinghx/BitChord) (© BitChord / Kushagra Singh & contributors); ReChord changes © 2026 [@dabestakoh](https://github.com/dabestakoh) & contributors.
- **Brio:** the Windows version, modified from ReChord; Brio changes © 2026 [@Dodzminic](https://github.com/Dodzminic).
- **Copyleft:** Free to use, study, share, and modify under GPL-3.0 while preserving credits, marking changes, and sharing Corresponding Source under GPL-3.0.
- **No Warranty:** Provided **"as is"**, without warranty of any kind.
- **Independence:** Not affiliated with YouTube, Google, Spotify, Apple, Qobuz, or any music service. Hosts no copyrighted media; users are responsible for local laws and service terms.

## Support

Brio is free and open-source. It is maintained independently, so if it's useful to you, you can buy its maintainer a coffee:

<a href="https://buymeacoffee.com/arcangelesk"><img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-Support%20Brio-FFDD00?style=for-the-badge&logo=buymeacoffee&logoColor=000000" alt="Buy Me a Coffee for Brio" /></a>

Brio exists thanks to ReChord and BitChord, so please also consider supporting them: [ReChord](https://buymeacoffee.com/dabestakoh) · [BitChord](https://github.com/kushagrasinghx/BitChord#support).

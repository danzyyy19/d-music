<div align="center">
  <img src="docs/icon.svg" alt="D'Music app icon" width="96">
  <h1>D'Music</h1>
  <p><strong>YouTube Music in a fast, native Android app.</strong></p>
  <p>Built in pure Kotlin with Jetpack Compose and Media3 ExoPlayer. No WebView player, lightweight memory footprint, 30 visual themes, center-locked multi-language Karaoke Wave lyrics, Official Music Video mode, Studio Hi-Fi DSP, and 100% offline playback.</p>

  <p>
    <a href="https://github.com/danzyyy19/d-music/releases"><img src="https://img.shields.io/github/v/release/danzyyy19/d-music?include_prereleases&style=flat-square&color=ff2e4d" alt="Latest release"></a>
    <a href="https://github.com/danzyyy19/d-music/releases"><img src="https://img.shields.io/github/downloads/danzyyy19/d-music/total?style=flat-square&color=ff2e4d" alt="Downloads"></a>
    <img src="https://img.shields.io/badge/platform-Android%208.0%2B-333333?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
    <a href="LICENSE"><img src="https://img.shields.io/github/license/danzyyy19/d-music?style=flat-square&color=333333" alt="License: GPL-3.0"></a>
    <a href="https://saweria.co/danzyyy19"><img src="https://img.shields.io/badge/Saweria-Support%20danzyyy-ff9f1c?style=flat-square&logo=buymeacoffee&logoColor=white" alt="Support on Saweria"></a>
  </p>

  <p>
    <a href="https://github.com/danzyyy19/d-music/releases">Download APK</a> ·
    <a href="#features">Features</a> ·
    <a href="#screenshots">Screenshots</a> ·
    <a href="#installation">Installation</a> ·
    <a href="#usage">Usage</a> ·
    <a href="#building-from-source">Build from source</a> ·
    <a href="CHANGELOG.md">Changelog</a> ·
    <a href="PRIVACY.md">Privacy</a> ·
    <a href="https://saweria.co/danzyyy19">Saweria</a>
  </p>
</div>

<br/>

<table align="center">
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.png" alt="D'Music Home screen with dynamic Match-Song theme, custom banner, and floating mini player" width="240" /><br/>
      <sub><b>Beranda & Match-Song Theme</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/now_playing.png" alt="D'Music Now Playing screen with Opus quality badge, Video toggle, Neon Glow seekbar, and EQ controls" width="240" /><br/>
      <sub><b>Now Playing & Audio DSP</b></sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/lyrics.png" alt="D'Music centered Karaoke Wave lyrics with per-character Japanese sweep, synced Romanji wave, and Indonesian translation" width="240" /><br/>
      <sub><b>Karaoke Wave + Romanji + Terjemahan</b></sub>
    </td>
  </tr>
</table>

---

## Why D'Music

Most unofficial YouTube Music clients on mobile wrap the web player inside a heavy browser shell or lack synchronized karaoke lyrics, visual themes, and true offline karaoke support. **D'Music** draws every screen natively with **Jetpack Compose** and streams directly through **Jetpack Media3 (ExoPlayer)** — inspired by [Aeri (`ytm-rs`)](https://github.com/grapedjuice/ytm-rs) and crafted specifically for Android.

| Capability | D'Music (Android) | Mobile Browser YTM |
| --- | :---: | :---: |
| 100% Native UI & Media3 ExoPlayer engine | **Yes** | No |
| Background, lockscreen & full media notification (`Prev / Play / Next`) | **Yes** | Limited |
| 30 Visual Themes + System / Dark / Light / Match Song | **Yes** | No |
| Center-locked Karaoke Wave lyrics (per-char & per-word) + Romanji | **Yes** | No |
| 38-language lyric translation + Offline synced lyrics & translation | **Yes** | No |
| Strict Official Music Video (`OMV`) switching with `segmentMap` sync | **Yes** | Partial |
| Complete Offline Manager (`.m4a` / `.opus` + cover + offline karaoke) | **Yes** | Paid only |
| Built-in 10-Band Biquad Equalizer + Studio Hi-Fi Soft-Limiter DSP | **Yes** | No |
| In-app GitHub Auto-Updater with full Release Notes | **Yes** | – |

---

## Table of contents

- [Why D'Music](#why-dmusic)
- [Features](#features)
- [Screenshots](#screenshots)
- [Installation](#installation)
- [Usage](#usage)
- [Tech Stack & Architecture](#tech-stack--architecture)
- [Building from source](#building-from-source)
- [Notes & FAQ](#notes--faq)
- [Support Developer](#support-developer)
- [Contributing](#contributing)
- [License](#license)
- [Acknowledgements](#acknowledgements)
- [Star History](#star-history)

---

## Features

### Listening & Playback
- **Personalized music feed:** Home shelves, Quick picks, Listen again, personalized mixes, mood filters, Explore charts, new releases, and instant search across songs, albums, artists, and playlists.
- **Google Account & Local Stats:** Sign in with Google (session safely persisted in Android Keystore across APK updates) to access your Liked Songs, playlists, and saved albums — plus persistent local SQLite listening statistics (play count, total time listened, top tracks).
- **Full playback controls:** Queue management (play next, add to queue, remove, clear), autoplay radio, shuffle, repeat (`Off` / `All` / `One`), playback speed (`0.5x–2.0x`), A-B repeat loop, and **Custom Sleep Timer** (pick exact Hours + Minutes or a specific Stop-at Clock Time).
- **Smart Android media integration:** Full lockscreen & notification bar controls (`Previous`, `Play/Pause`, `Next`) via Media3 `ForwardingPlayer`, plus configurable **Stop music when app is swiped closed** (enabled by default).
- **Strict Official Music Video mode:** Switch between Audio and Video inside Now Playing (`TextureView` powered by `VISIONOS` HLS & H.264 + AAC). Uses strict `MUSIC_VIDEO_TYPE_OMV` matching (artist, normalized title, variant rejection, duration check, and signed-in `counterpartRenderer` `segmentMap` intro offset) so it plays only the genuine Official Music Video instead of fan uploads, covers, or short trailers.
- **SponsorBlock:** Automatically skips non-music intros, skits, and sponsor segments.

### Sound Quality & Built-in Audio DSP
- **Best available YouTube stream:** Streams **Opus 48 kHz** (`itag 251`, up to ~160 kbps VBR) for free accounts and **256 kbps** (`itag 774` / `141`) automatically for signed-in YouTube Premium accounts.
- **10-Band Peaking Biquad Equalizer:** Custom native `AudioProcessor` with 10 curated presets (`Flat`, `Studio Hi-Fi`, `Hi-Res Clarity`, `Bass Boost`, `Vocal`, `Pop`, `Rock`, `Jazz`, `Acoustic`, `Night`) plus full per-band manual tuning (`32 Hz` to `16 kHz`).
- **Studio Hi-Fi Enhancer (for non-Premium & Premium):** Subtle acoustic presence, low-end warmth, air-band brilliance, and a `tanh` soft-clipping limiter to keep audio punchy and distortion-free at high clarity.
- **Smooth transitions:** Crossfade (`0–12s`), `-14 LUFS` volume normalization, and Skip Silence.

### Karaoke Lyrics & Multi-Language
- **Multi-provider synced lyrics:** Fetches word/syllable-synced lyrics from **Better Lyrics** (Apple TTML), **Unison**, **LRCLib**, and **YouTube Music** with automatic fallback and manual provider switcher.
- **Script-aware Karaoke Wave:** Smooth per-character sweep for **Japanese & Chinese (CJK)** and accurate per-word sweep for **Korean, Russian (Cyrillic), Indonesian, English**, and more.
- **Center-locked ultra-smooth scrolling:** Active sung lines glide smoothly and stay centered vertically between top and bottom (never marching to the bottom and snapping back), while respecting manual user drag gestures.
- **Synchronized Romanization & 38-Language Translation:** Live Karaoke Wave highlight on Romanji/Pinyin/KR plus a searchable **38-language** translation picker (Bahasa Indonesia, English, 日本語, 한국어, العربية, Русский, Français, Español, and 30+ more).
- **Full-Screen Immersive Karaoke:** Distraction-free full-screen lyrics mode with a translucent `⋮` corner menu — plus a slim interactive progress bar beneath the album header in standard Lyrics/Up Next views.

### 30 Themes & Deep Customization
- **Visual Theme Gallery (30 themes):** Browse all 30 built-in presets with real preview cards, search, and category filters (`Semua`, `Animasi`, `Vinyl`, `Minimal`, `Cover`) — including `D'Music`, `Apple Music`, `Apple Music Refine`, `Material 3`, `Spicy`, `Spinning Record`, `reCover`, `Expressive`, and more.
- **4 Appearance Modes:** **Follow System**, **Dark**, **Light**, and **Match Song** (dynamic ambient palette extracted live from the current album cover).
- **Typography & Look:** 10 selectable fonts configurable **separately for App/System UI and Lyrics**, lyric weight & alignment, **3 original D'Music emblem styles** (`D'Music Wave`, `D'Music Vinyl`, `D'Music Minimal`), custom Home Banner (Dynamic Album, curated gradients, or Gallery photo), **4 Wave Seekbar styles**, and **5 Live Music Visualizer styles**.

### Complete Offline Music Manager
- **True offline audio + karaoke lyrics:** Download any song, album, or playlist in original `.m4a` (AAC) or `.opus` alongside local album artwork and complete `.lyrics.json` / `.lrc` files containing word timings, **Romanji**, and your **selected Translation language**.
- **Dedicated Offline Manager:** Located in **Koleksi** — toggle **Mode Offline**, play/shuffle offline library, search and sort downloaded songs, view storage usage, delete single or all tracks, and batch-sync missing offline lyrics + translations with one tap (**Sync Lirik Offline**).

### Together, Connections & Automatic Updates
- **Listen Together (Jam):** Real-time synchronized listening rooms wire-compatible with Aeri desktop.
- **Scrobbling:** Built-in **ListenBrainz** and **Last.fm** scrobbling.
- **Multi-language UI:** Bahasa Indonesia, English, 日本語, 한국어, and Español.
- **Automatic GitHub Updates:** Automatically checks [GitHub Releases](https://github.com/danzyyy19/d-music/releases), displays the complete changelog/bug-fix summary, lets you open the GitHub Releases page directly, and downloads + launches the APK installer right inside the app.

---

## Screenshots

<table align="center">
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.png" alt="Home screen" width="230" /><br/>
      <b>Beranda</b><br/>
      <sub>Dynamic banner, mixes & floating mini player</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/now_playing.png" alt="Now Playing" width="230" /><br/>
      <b>Now Playing</b><br/>
      <sub>Opus stream, Video switch, EQ & Wave Seekbar</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/lyrics.png" alt="Karaoke Wave Lyrics" width="230" /><br/>
      <b>Karaoke Wave Lyrics</b><br/>
      <sub>Centered scroll, CJK sweep, Romanji & 38-lang translation</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/full_karaoke.png" alt="Full-Screen Karaoke Mode" width="230" /><br/>
      <b>Full-Screen Karaoke</b><br/>
      <sub>Clean distraction-free view with translucent ⋮ menu</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/themes.png" alt="30-Theme Visual Gallery" width="230" /><br/>
      <b>Galeri 30 Tema</b><br/>
      <sub>Real previews, filters & Sistem/Gelap/Terang/Lagu</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/library.png" alt="Offline Manager and Listening Statistics" width="230" /><br/>
      <b>Mode Offline & Statistik</b><br/>
      <sub>Offline audio + karaoke lyrics sync & local stats</sub>
    </td>
  </tr>
</table>

---

## Installation

<details open>
<summary><b>Android APK (Recommended — Android 8.0 / API 26+)</b></summary>

1. Open the [**GitHub Releases**](https://github.com/danzyyy19/d-music/releases) page and download the latest **`DMusic-v*.apk`** (starting with `v0.1-beta`).
2. Tap the downloaded APK on your Android device.
3. If prompted, enable **Install unknown apps** for your browser or file manager, then tap **Install**.
4. Open **D'Music** — optional Google Sign-In is available under **Setelan › Akun**.

</details>

<details>
<summary><b>Automatic In-App Updates</b></summary>

- Whenever a new release is published on `danzyyy19/d-music`, D'Music checks automatically and displays a release dialog with the full changelog of new features and bug fixes.
- Tap **Unduh & Pasang** to download and install the update directly, or tap **Buka GitHub** to inspect all releases on GitHub.
- You can also trigger a manual check anytime from **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**.

</details>

---

## Usage

| To… | Do this |
| --- | --- |
| **Sign in with Google** | **Setelan › Akun › Masuk** to unlock Liked Songs, playlists, saved albums, and YouTube Premium 256 kbps streams. |
| **Switch themes & appearance** | Tap the palette icon in the header or **Setelan › Tema › Lihat semua** to browse all 30 presets and pick `Sistem`, `Gelap`, `Terang`, or `Lagu` (Match Song). |
| **Customize fonts, logo & banner** | **Setelan › Tampilan & personalisasi** for separate System & Lyric fonts, Logo style, custom Gallery Banner, Wave Seekbar, and Music Visualizer. |
| **Full-Screen Karaoke** | Open **Lyrics** in Now Playing and tap **Full Karaoke**. Tap the subtle `⋮` icon in the top-right to access styles, Romanji, translation, or exit. |
| **Change translation language** | Tap the language badge (e.g., `ID ▾`) in the Lyrics toolbar to search and choose from 38 languages. |
| **Switch to Official Music Video** | Tap the **Video** pill in Now Playing. D'Music strictly verifies and plays the official MV (`MUSIC_VIDEO_TYPE_OMV`) when available. |
| **Download for offline karaoke** | Tap the download icon on any track or album. Manage tracks, batch-sync offline lyrics + Romanji + translation, and enable **Mode Offline** inside **Koleksi**. |
| **Enhance sound without Premium** | Turn on **Setelan › Audio & equalizer › Studio Hi-Fi Enhancer** and pick a preset or tune the **10-Band Equalizer**. |
| **Custom Sleep Timer** | Tap **Timer** in Now Playing to pick presets, enter custom Hours + Minutes, or schedule an exact clock stop time. |
| **View Changelog & Updates** | **Setelan › Tentang & pembaruan › Catatan rilis & pembaruan (GitHub)** or **Periksa pembaruan sekarang**. |

---

## Tech Stack & Architecture

| Layer | Technology |
| --- | --- |
| **Language & UI** | Kotlin 2.x, Jetpack Compose (Material 3), Coroutines & Flow |
| **Audio & Video Engine** | Jetpack Media3 (`ExoPlayer`, `MediaSessionService`, `ForwardingPlayer`, `TextureView`) |
| **Audio DSP** | Custom 10-Band Peaking Biquad `AudioProcessor` + Studio Hi-Fi `tanh` Soft-Limiter |
| **YouTube Music API** | Native InnerTube client (`WEB_REMIX` + `ANDROID_VR` / `VISIONOS` streams, `PO-token` & `visitorData` handling) |
| **Lyrics Pipeline** | Better Lyrics TTML proxy, Unison, LRCLib, YouTube Music + offline JSON/LRC serializer |
| **Persistence & Security** | Local SQLite database + Android Keystore AES-GCM `SessionVault` |
| **Image & Networking** | OkHttp 4, Kotlinx Serialization, Coil 2, Palette API |

---

## Building from source

Requirements: **JDK 17** and **Android SDK (`compileSdk 35`)**.

```sh
git clone https://github.com/danzyyy19/d-music.git
cd d-music
```

<details open>
<summary><b>Windows (PowerShell)</b></summary>

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

</details>

<details>
<summary><b>Linux / macOS</b></summary>

```sh
./gradlew testDebugUnitTest assembleDebug
```

</details>

The compiled APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
Tagged releases (`v*`) automatically build and publish release APKs with full release notes via [`.github/workflows/release.yml`](.github/workflows/release.yml).

---

## Notes & FAQ

- **Why is audio capped around ~160 kbps without YouTube Premium?**
  YouTube's servers restrict 256 kbps Opus/AAC streams strictly to authenticated YouTube Premium accounts. On free accounts, D'Music automatically selects the highest-bitrate **Opus 48 kHz** stream (~130–160 kbps VBR) and provides the built-in **Studio Hi-Fi Enhancer** + **10-Band Biquad EQ** to maximize clarity without distortion.
- **Why do some songs say Official Music Video is unavailable?**
  D'Music intentionally validates `MUSIC_VIDEO_TYPE_OMV`, artist identity, title variants, and duration so it will not substitute an unofficial fan upload, cover, or 1-minute short promo trailer when switching from an official song to Video mode.
- **Does Google Sign-In stay logged in after updating the APK?**
  Yes. Credentials are stored persistently in app-private encrypted storage (`SessionVault`) and survive in-place APK upgrades.
- **Privacy & Telemetry:** D'Music collects zero analytics or telemetry — see [PRIVACY.md](PRIVACY.md) for every service it connects to.
- **Legal & Trademark Disclaimer:** D'Music is an independent, non-commercial, open-source project licensed under GPL-3.0. It is **not affiliated with, endorsed by, or sponsored by Google LLC, YouTube, Apple Inc., or Spotify AB**. All trademarks, music recordings, and artwork belong to their respective owners. See [NOTICE.md](NOTICE.md) for complete third-party open-source attributions.

---

## Support Developer

Jika kamu suka dengan **D'Music** dan ingin mendukung pengembangan fitur baru serta pemeliharaan aplikasi ini (donasi sukarela — aplikasi ini 100% gratis, bebas iklan, dan open-source):

<p align="left">
  <a href="https://saweria.co/danzyyy19">
    <img src="https://img.shields.io/badge/Traktir%20via%20Saweria-saweria.co%2Fdanzyyy19-ff9f1c?style=for-the-badge&logo=buymeacoffee&logoColor=white" alt="Dukung danzyyy di Saweria">
  </a>
</p>

👉 **https://saweria.co/danzyyy19**

---

## Contributing

Found a bug, visual glitch, or feature idea?
- Open an issue on [**GitHub Issues**](https://github.com/danzyyy19/d-music/issues).
- Pull requests are always welcome! Please run `./gradlew testDebugUnitTest` before submitting.

---

## License

**Copyright © 2026 [danzyyy](https://github.com/danzyyy19). All rights reserved.**

D'Music is free and open-source software licensed under the [**GNU General Public License v3.0 (GPL-3.0)**](LICENSE).

---

## Acknowledgements

- Inspired by [**Aeri (`ytm-rs`)**](https://github.com/grapedjuice/ytm-rs) and its clean native YouTube Music design philosophy.
- Synchronized lyrics powered by [**Better Lyrics**](https://github.com/better-lyrics), **Unison**, and [**LRCLib**](https://lrclib.net/).
- Theme presets adapted from the Better Lyrics community theme collection with credit to each creator.
- Built with **Jetpack Compose**, **Jetpack Media3 (ExoPlayer)**, **OkHttp**, **Coil**, and SIL OFL fonts (**Inter**, **DM Sans**, **Figtree**, **Google Sans Flex**, **Instrument Sans**).

---

## Star History

<a href="https://www.star-history.com/?repos=danzyyy19%2Fd-music&type=date&legend=bottom-right">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=danzyyy19/d-music&type=date&theme=dark&legend=bottom-right" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=danzyyy19/d-music&type=date&legend=bottom-right" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=danzyyy19/d-music&type=date&legend=bottom-right" />
 </picture>
</a>

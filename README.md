<div align="center">
  <h1>D'Music</h1>
  <p><strong>YouTube Music in a fast, native Android app.</strong></p>
  <p>Built in pure Kotlin with Jetpack Compose and Media3 ExoPlayer. No WebView player, lightweight memory footprint, 30 themes, multi-language Karaoke Wave lyrics, and full offline listening.</p>

  <p>
    <a href="https://github.com/danzyyy19/d-music/releases"><img src="https://img.shields.io/github/v/release/danzyyy19/d-music?include_prereleases&style=flat-square&color=ff3048" alt="Latest release"></a>
    <a href="https://github.com/danzyyy19/d-music/releases"><img src="https://img.shields.io/github/downloads/danzyyy19/d-music/total?style=flat-square&color=ff3048" alt="Downloads"></a>
    <img src="https://img.shields.io/badge/platform-Android%208.0%2B-333?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
    <a href="LICENSE"><img src="https://img.shields.io/github/license/danzyyy19/d-music?style=flat-square&color=333" alt="License: GPL-3.0"></a>
  </p>

  <p>
    <a href="https://github.com/danzyyy19/d-music/releases">Download APK</a> ·
    <a href="#features">Features</a> ·
    <a href="#installation">Installation</a> ·
    <a href="#usage">Usage</a> ·
    <a href="#building-from-source">Build from source</a> ·
    <a href="CHANGELOG.md">Changelog</a>
  </p>
</div>

## Why D'Music

D'Music is a native Android YouTube Music client inspired by [Aeri (`ytm-rs`)](https://github.com/grapedjuice/ytm-rs), written from the ground up in Kotlin, Jetpack Compose, and Jetpack Media3 without a browser-based player wrapper.

| | D'Music (Android) | Mobile Browser YTM |
| --- | --- | --- |
| Native Media3 ExoPlayer engine | **Yes** | No |
| Background & lockscreen playback | **Yes (Prev / Play / Next)** | Limited |
| 30 themes + Dynamic Match Song | **Yes** | No |
| Word/syllable Karaoke Wave + Romanji | **Yes** | No |
| Full Offline audio + offline karaoke lyrics | **Yes (.m4a / .opus + JSON/LRC)** | No |
| 10-Band EQ + Studio Hi-Fi Enhancer | **Yes (Built-in DSP)** | No |
| In-app GitHub Auto-Updater | **Yes** | – |

## Table of contents

- [Why D'Music](#why-dmusic)
- [Features](#features)
- [Installation](#installation)
- [Usage](#usage)
- [Building from source](#building-from-source)
- [Notes](#notes)
- [Contributing](#contributing)
- [License](#license)
- [Acknowledgements](#acknowledgements)

## Features

**Listening**
- **Personalized music feed:** Home shelves, Quick picks, mood filters, Explore charts, new albums, and instant search across songs, albums, artists, and playlists.
- **Your library & local stats:** Google sign-in for Liked Songs, playlists, saved albums, and persistent local SQLite listening statistics.
- **Playback:** Queue management (play next, add to queue, remove, clear), autoplay radio, shuffle, repeat (Off / All / One), playback speed (`0.5x–2.0x`), A-B repeat loop, custom Sleep Timer (custom Hours + Minutes or Stop at Clock Time), and configurable stop-on-app-close behavior.
- **Sound quality & Studio DSP:** Plays Opus 48 kHz (`itag 251`, up to ~160 kbps VBR) for free accounts and 256 kbps (`itag 774 / 141`) for signed-in YouTube Premium accounts. Includes a custom **10-Band Peaking Biquad Equalizer** with 10 presets (`Studio Hi-Fi`, `Hi-Res Clarity`, `Bass Boost`, `Vocal`, etc.), **Studio Hi-Fi Enhancer** with soft-clipping limiter, `-14 LUFS` volume normalization, Crossfade (`0–12s`), and Skip Silence.
- **Music Video mode:** Switch between Audio and Music Video inside Now Playing with automatic Official MV counterpart lookup and `TextureView`-backed playback.
- **SponsorBlock:** Automatically skips non-music intros, skits, and sponsor segments.
- **Complete Offline Manager:** Save any song, album, or playlist as original `.m4a` (AAC) or `.opus` along with local cover art and full offline karaoke lyrics (word timing, Romanization, and your chosen Translation language). Includes search, sorting, storage summary, batch lyrics sync, and Offline Mode toggle.

**Lyrics & Aesthetics**
- **Multi-provider Karaoke Wave lyrics:** Fetches synced lyrics from Better Lyrics (Apple-style syllable TTML), Unison, LRCLib, and YouTube Music with automatic fallback and script-aware per-character/per-word sweep across Japanese, Chinese, Korean, Russian, Indonesian, and English.
- **Smooth lyric scrolling:** Custom ease-out optical-third glide transitions without abrupt jumps, plus a slim interactive progress bar beneath the album header.
- **Full-Screen Immersive Karaoke:** Clean distraction-free lyrics screen with a subtle translucent `⋮` control menu.
- **Romanization & 38-language Translation:** Synced Karaoke Wave on Romanji/Pinyin/Korean plus a searchable 38-language translation picker.
- **30 Built-in Themes:** Visual Theme Gallery with real previews, search, category filters, and 4 appearance modes (**Follow System**, **Dark**, **Light**, and **Match Song**).
- **Deep Customization:** 10 selectable fonts (separately for App/System UI and Lyrics), lyric weight & alignment, custom Home Banner (Dynamic Album, curated gradients, or Gallery photo), Logo style (`D'Music Wave` or `YT Music Ring`), 4 Wave Seekbar styles, and 5 Live Music Visualizer styles.

**Together, Connections & Updates**
- **Listen Together (Jam):** Real-time synchronized listening rooms wire-compatible with Aeri desktop.
- **Scrobbling:** Built-in ListenBrainz and Last.fm scrobbling.
- **Multi-language UI:** Bahasa Indonesia, English, 日本語, 한국어, and Español.
- **Automatic GitHub Updates:** Checks [GitHub Releases](https://github.com/danzyyy19/d-music/releases) automatically, shows release notes/changelog summaries, and downloads + launches the APK installer directly inside the app.

## Installation

1. Open the [Releases page](https://github.com/danzyyy19/d-music/releases) and download the latest `DMusic-v*.apk` (starting with `v0.1-beta`).
2. Install the APK on your Android device (Android 8.0 / API 26 or newer).
3. Once installed, D'Music automatically notifies you whenever a newer release is published on GitHub with full release notes and one-tap download & install (**Setelan › Tentang & pembaruan**).

## Usage

| To… | Do this |
| --- | --- |
| **Sign in** | **Setelan › Akun › Masuk** to sign in with Google and access Liked Songs, playlists, and YouTube Premium 256 kbps audio. |
| **Switch themes** | Tap the palette icon or **Setelan › Tema › Lihat semua** to browse all 30 visual presets and choose System / Dark / Light / Match Song. |
| **Customize fonts & look** | **Setelan › Tampilan & personalisasi** for System Font, Logo, Banner (Gallery photo supported), Wave Seekbar, and Visualizer. |
| **Full-Screen Karaoke** | Open **Lyrics** in Now Playing and tap **Full Karaoke**. Tap the subtle `⋮` button in the top-right to access controls. |
| **Translate lyrics** | Tap the language code pill (e.g., `ID ▾`) in the Lyrics toolbar to choose from 38 languages. |
| **Listen offline** | Tap the download icon on any track or album. Manage offline songs, sync offline lyrics + translations, and toggle **Mode Offline** in **Koleksi**. |
| **Enhance audio (no Premium)** | Enable **Setelan › Audio & equalizer › Studio Hi-Fi Enhancer** or customize the **10-Band Equalizer**. |
| **Check for updates** | **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**. |

## Building from source

Requirements: **JDK 17** and **Android SDK (compileSdk 35)**.

```sh
git clone https://github.com/danzyyy19/d-music.git
cd d-music
```

Build and run unit tests:

```sh
# Linux / macOS
./gradlew testDebugUnitTest assembleDebug

# Windows PowerShell
.\gradlew.bat testDebugUnitTest assembleDebug
```

The built APK will be at `app/build/outputs/apk/debug/app-debug.apk`.

## Notes

- Audio playback and UI are 100% native (Jetpack Compose + Media3 ExoPlayer). Only Google Sign-In uses a temporary Android WebView to capture authentication cookies securely inside Android Keystore.
- Without YouTube Premium, YouTube serves Opus up to ~160 kbps VBR (48 kHz); 256 kbps streams require a signed-in YouTube Premium account. D'Music's **Studio Hi-Fi Enhancer** and 10-band biquad EQ with soft-limiting further improve clarity on all accounts.
- D'Music is an independent unofficial client. Changes on YouTube Music or third-party lyrics providers may affect playback or lyrics availability.

## Contributing

Bug reports, feature requests, and pull requests are welcome at [GitHub Issues](https://github.com/danzyyy19/d-music/issues).

## License

D'Music is licensed under [GPL-3.0](LICENSE).

## Acknowledgements

- Inspired by [Aeri (`ytm-rs`)](https://github.com/grapedjuice/ytm-rs) and its clean native YouTube Music architecture.
- Synced lyrics powered by Better Lyrics, Unison, and LRCLib.
- Theme presets adapted from the Better Lyrics community theme collection with credit to each creator.
- Built with Jetpack Compose, Jetpack Media3 (ExoPlayer), OkHttp, Coil, and SIL OFL fonts (Inter, DM Sans, Figtree, Google Sans Flex, Instrument Sans).

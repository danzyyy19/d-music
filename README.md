<div align="center">
  <img src="docs/icon.svg" alt="D'Music app icon" width="88">
  <h1>D'Music</h1>
  <p>Native YouTube Music client for Android written in Kotlin, Jetpack Compose, and Media3 ExoPlayer.</p>

  <p>
    <a href="https://github.com/danzyyy19/d-music/releases"><img src="https://img.shields.io/github/v/release/danzyyy19/d-music?include_prereleases&style=flat-square&color=eb334f" alt="Latest release"></a>
    <a href="https://github.com/danzyyy19/d-music/releases"><img src="https://img.shields.io/github/downloads/danzyyy19/d-music/total?style=flat-square&color=eb334f" alt="Downloads"></a>
    <img src="https://img.shields.io/badge/Android-8.0%2B-333333?style=flat-square&logo=android&logoColor=white" alt="Android 8.0+">
    <a href="LICENSE"><img src="https://img.shields.io/github/license/danzyyy19/d-music?style=flat-square&color=333333" alt="GPL-3.0"></a>
    <a href="https://saweria.co/danzyyy19"><img src="https://img.shields.io/badge/Saweria-Support-ff9f1c?style=flat-square&logo=buymeacoffee&logoColor=white" alt="Saweria"></a>
  </p>

  <p>
    <a href="https://github.com/danzyyy19/d-music/releases">Download APK</a> ·
    <a href="#screenshots">Screenshots</a> ·
    <a href="#what-it-does">Features</a> ·
    <a href="#installation">Install</a> ·
    <a href="#building-from-source">Build</a> ·
    <a href="CHANGELOG.md">Changelog</a> ·
    <a href="PRIVACY.md">Privacy</a>
  </p>
</div>

<br/>

<table align="center">
  <tr>
    <td align="center" width="33%">
      <img src="docs/screenshots/home.png" alt="D'Music home screen" width="240" /><br/>
      <sub>Home and dynamic album banner</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/now_playing.png" alt="D'Music Now Playing screen" width="240" /><br/>
      <sub>Now Playing with live visualizer</sub>
    </td>
    <td align="center" width="33%">
      <img src="docs/screenshots/lyrics.png" alt="D'Music synced karaoke lyrics" width="240" /><br/>
      <sub>Word-synced karaoke lyrics</sub>
    </td>
  </tr>
</table>

D'Music talks directly to YouTube Music's InnerTube API and plays audio and video through Android's Media3 ExoPlayer, without embedding a browser player. The interface draws inspiration from [ytm-rs](https://github.com/grapedjuice/ytm-rs) while adapting navigation, gestures, offline storage, and media controls for phones.

## Screenshots

<table align="center">
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/search.png" alt="Search screen" width="200" /><br/>
      <sub>Search with studio ranking</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/equalizer.png" alt="10-Band Equalizer" width="200" /><br/>
      <sub>10-Band Biquad EQ</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/discord_rpc.png" alt="Discord Rich Presence settings" width="200" /><br/>
      <sub>Discord Rich Presence</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/themes.png" alt="Theme gallery" width="200" /><br/>
      <sub>30 built-in themes</sub>
    </td>
  </tr>
  <tr>
    <td align="center" width="25%">
      <img src="docs/screenshots/home.png" alt="Home feed" width="200" /><br/>
      <sub>Home & swipe mini-player</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/now_playing.png" alt="Now Playing" width="200" /><br/>
      <sub>Player, Video & Song Info</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/lyrics.png" alt="Synced lyrics" width="200" /><br/>
      <sub>Multi-provider lyrics</sub>
    </td>
    <td align="center" width="25%">
      <img src="docs/screenshots/library.png" alt="Offline library and stats" width="200" /><br/>
      <sub>Offline mode & play stats</sub>
    </td>
  </tr>
</table>

## What it does

### Playback and queue
- Adaptive Wi-Fi vs Cellular (4G/5G) audio quality selectors (`256k+`, `160k`, `128k`, `64k Data Saver`) with automatic bitrate scaling on metered mobile networks and Premium 256 kbps Opus/AAC support when signed in.
- Smart audio focus & playback arbitration: smoothly ducks or pauses on phone calls, WhatsApp videos, and media playback, then auto-resumes when the interruption ends.
- Swipe left on the bottom mini-player to skip to the next song, or swipe right to go back.
- Smart autoplay builds the queue from radio recommendations and your local listening history instead of stepping linearly through search results.
- Full queue editing (reorder, play next, remove, filter, **Save Queue as Local Playlist**), shuffle, repeat (Off, All, One), speed control (0.5x to 2.0x), A-B loop, and a sleep timer that accepts either a duration or a target clock time.
- Official Music Video toggle inside Now Playing with a live resolution picker (Auto, 1080p, 720p, 480p, 360p, 240p) and `segmentMap` timestamp alignment.
- Song Info dialog showing bitrate, codec, loudness, video ID, and direct links to open any featured artist or album page.
- Optional SponsorBlock skipping for non-music intros and segments, plus configurable behavior when swiping the app out of Recents.

### Audio DSP and 10-band equalizer
- Custom Media3 `AudioProcessor` with 10 peaking biquad filters (`31 Hz` to `16 kHz`) that update in real time as you drag any slider.
- 10 presets (Flat, Studio Hi-Fi, Hi-Res Clarity, Bass Boost, Vocal, Pop, Rock, Jazz, Acoustic, Night) plus custom per-band saving.
- Mono audio downmix, L/R channel balance slider, optional Studio Hi-Fi enhancer with soft-clipping headroom protection, `-14 LUFS` loudness normalization, skip silence, and true dual-player crossfade (0 to 12 seconds).

### Lyrics and translations
- Fetches synced and word-level lyrics from Better Lyrics (Apple TTML), Unison, LRCLib, and YouTube Music with automatic fallback and manual source switching.
- Center-locked scrolling with per-character sweep for CJK scripts and per-word sweep for Latin, Hangul, and Cyrillic.
- Optional romanization and line-by-line translation across 38 languages, plus a full-screen karaoke view.

### Discord Rich Presence and social
- Native Android Discord Gateway v10 client that updates your Discord profile with `"Listening to D'Music"`, album artwork, track progress, and optional links. Includes a built-in login flow and manual token input under Settings -> Koneksi & sosial -> Discord Rich Presence.
- Listen Together (Jam) rooms with host playback sync and guest auto-switching.
- Built-in ListenBrainz and Last.fm scrobbling, microphone song recognition, and Spotify playlist import.

### Offline library, local playlists, and statistics
- Interactive download queue with **Wi-Fi Only Downloads** (auto-pauses on metered 4G/5G and auto-resumes on Wi-Fi) plus per-track Pause, Resume from `.part` byte offset, Force-Cellular, Retry, and Cancel controls.
- Full offline **Local Playlists** (no Google account required): create, edit, reorder tracks, save any active playback queue as a playlist, and export/import `.m3u8` (universal) or `.json` files. Local playlists also appear in Android Auto and JSON backups.
- Downloads audio as `.m4a` or `.opus` alongside album covers and offline synced lyrics (including romanization and your chosen translation language), with custom SAF download folders, batch offline lyric sync, and offline-only mode.
- Local SQLite play counter, total listening time, recently played list, and full JSON v2 settings/playlist/history backup under `Download/DMusic/`.

### Themes, Dynamic Island, and customization
- **Punch-hole Dynamic Island Studio:** wraps physical front camera punch-holes (Samsung Galaxy A56, Pixel, Xiaomi, etc.) with 1-tap hardware `DisplayCutout` auto-calibration, 4 camera placement modes (`Center`, `Left`, `Right`, `Below`), gap/height/Y-offset sliders, spring expand/collapse physics, and 4 surface styles (`OLED`, `Glass`, `Artwork`, `Frosted Light`).
- 30 built-in themes plus community theme import, four appearance modes (System, Dark, Light, Match Song), and 10 selectable fonts configurable separately for the UI and lyrics.
- Custom Home banner (current album art, gradients, or a photo from your gallery), 4 seekbar styles, 5 visualizers, home-screen widgets, and a notification customizer (extra buttons, cover style, and subtitle format).

## Installation

1. Download the latest `DMusic-v*.apk` from [GitHub Releases](https://github.com/danzyyy19/d-music/releases).
2. Open the APK on Android 8.0 (API 26) or newer and allow installation from unknown sources if prompted.
3. Optional: sign in with Google under **Setelan -> Akun** to sync Liked Songs, playlists, and YouTube Premium streams.

Existing installations can update in place directly from the app via **Setelan -> Tentang & pembaruan -> Periksa pembaruan sekarang**. Releases use a consistent signing key so updating keeps your Google session and local library intact.

## Tech stack

| Area | Stack |
| --- | --- |
| Language and UI | Kotlin 2.x, Jetpack Compose (Material 3), Coroutines, Flow |
| Media engine | Jetpack Media3 (ExoPlayer, HLS, MediaSessionService, TextureView) |
| Audio processing | Custom 10-band peaking biquad `AudioProcessor` + soft limiter |
| Networking | OkHttp 4 split into 3 isolated pools (interactive, image, background) + DNS-over-HTTPS fallback |
| Images | Coil 3 (`SingletonImageLoader` with disk/memory caching and next-track preloading) |
| Storage | SQLite (stats and downloads), DataStore Preferences, Android Keystore AES-GCM `SessionVault` |

## Building from source

You need JDK 17 and Android SDK (`compileSdk 35`).

```sh
git clone https://github.com/danzyyy19/d-music.git
cd d-music
```

Windows (PowerShell):

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

Linux or macOS:

```sh
./gradlew testDebugUnitTest assembleDebug
```

The built APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Pushing a tag matching `v*` triggers [`.github/workflows/release.yml`](.github/workflows/release.yml) to run the unit tests, build the APK, and attach it to a GitHub Release.

## Notes and FAQ

**Why does free streaming top out around 160 kbps?**
YouTube restricts 256 kbps Opus/AAC streams to signed-in YouTube Premium accounts. On free accounts D'Music picks the highest-bitrate Opus 48 kHz stream available (~130-160 kbps VBR).

**Why do some tracks say Official Music Video is unavailable?**
Video mode checks `MUSIC_VIDEO_TYPE_OMV`, artist identity, title matching, and duration so it does not swap an official song for a fan upload, cover, or short promo clip.

**Privacy and disclaimer**
D'Music sends zero analytics or telemetry. Every external endpoint the app talks to is listed in [PRIVACY.md](PRIVACY.md). Third-party attributions live in [NOTICE.md](NOTICE.md).

D'Music is an independent open-source client under GPL-3.0 and is not affiliated with Google LLC, YouTube, Apple Inc., Spotify AB, or Discord Inc.

## Support

D'Music is free and open source without ads. If you want to support development voluntarily, you can contribute on [Saweria](https://saweria.co/danzyyy19).

## Credits and license

- Inspired by [ytm-rs](https://github.com/grapedjuice/ytm-rs).
- Synced lyrics via Better Lyrics, Unison, and [LRCLib](https://lrclib.net/).
- Community theme presets adapted with credit to each creator inside the Theme Gallery.
- Licensed under the [GNU General Public License v3.0](LICENSE). Copyright 2026 [danzyyy](https://github.com/danzyyy19).

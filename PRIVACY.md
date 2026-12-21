# Privacy Policy — D'Music

**D'Music collects zero analytics, zero telemetry, zero crash tracking, and zero personal data.**

All user settings, listening statistics, search history, and optional Google sign-in credentials stay strictly on your own device.

## What stays strictly on your device
- **Google Sign-In cookies (optional):** Stored locally in encrypted app-private storage (Android Keystore AES-GCM). Never sent to any developer server.
- **Listening statistics & search history:** Stored in a local SQLite database (`danzy_music.db`) with an optional local backup in `Download/DMusic/dmusic_history_backup.json`.
- **Offline audio & lyrics:** Stored locally on your device in the folder you choose.

## External services D'Music connects to directly
D'Music connects directly from your device to the following third-party services only to provide core app functionality:

| Service | Purpose |
| --- | --- |
| `music.youtube.com` / `youtubei.googleapis.com` | Browsing, search, playback streams, and optional signed-in library sync |
| `lyrics.aerimusic.app`, `lrclib.net`, Unison | Fetching synchronized lyrics, romanization, and translations |
| `sponsor.ajay.app` | Optional SponsorBlock segment skipping (can be turned off in Settings) |
| `api.github.com` / `github.com` | Checking and downloading official D'Music APK updates from `danzyyy19/d-music` |
| `api.listenbrainz.org` / `ws.audioscrobbler.com` | Optional scrobbling (only if you enter your own token/keys in Settings) |
| `jam.aerimusic.app` (or custom relay) | Optional Listen Together rooms (only when you create/join a Jam room) |

D'Music is free, open-source software licensed under **GPL-3.0**. You can inspect every network request directly in the source code.

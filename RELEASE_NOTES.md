## D'Music v0.1-beta — Rilis Awal Publik

Selamat datang di rilis beta pertama **D'Music**, aplikasi YouTube Music native Android berbasis Kotlin, Jetpack Compose, dan Jetpack Media3 (ExoPlayer) — ringan, cepat, bebas WebView player, dan kaya fitur kustomisasi.

---

### Fitur Utama
- **Pemutar Musik Native (Media3 ExoPlayer):** Streaming YouTube Music cepat dengan Opus 48 kHz (hingga ~160 kbps VBR untuk akun gratis) & dukungan 256 kbps untuk akun YouTube Premium.
- **30 Tema Visual & Galeri Tema:** Preview asli untuk seluruh tema, pencarian, filter kategori (`Animasi`, `Vinyl`, `Minimal`, `Cover`), serta 4 mode tampilan (**Sistem**, **Gelap**, **Terang**, dan **Ikuti Lagu**).
- **Lirik Karaoke Wave Multi-Bahasa:** Sumber lirik dari Better Lyrics (Apple TTML), Unison, LRCLib, dan YouTube Music dengan sapuan per-huruf (Jepang/Mandarin) & per-kata (Rusia/Korea/Indonesia/Inggris), scroll halus yang menjaga baris aktif tetap di tengah layar, plus progress bar tipis di bawah header album.
- **Mode Full-Screen Karaoke:** Layar lirik bersih tanpa gangguan dengan tombol titik tiga (`⋮`) transparan.
- **Romanisasi & Terjemahan 38 Bahasa:** Sapuan Karaoke Wave di Romanji/Pinyin/KR + pemilih 38 bahasa terjemahan ala Google Translate.
- **Mode Video Musik Official:** Pemutar video `TextureView` berbasis `VISIONOS` HLS & H.264+AAC dengan pencocokan ketat **Official Music Video (`MUSIC_VIDEO_TYPE_OMV`)** agar tidak memutar cover/fan upload/trailer pendek.
- **Pengelola Musik Offline + Lirik Offline:** Unduh `.m4a` atau `.opus` lengkap dengan cover lokal, lirik word-sync, Romanji, dan terjemahan bahasa pilihan — putar 100% offline tanpa internet.
- **Audio DSP & Equalizer:** 10-Band Peaking Biquad Equalizer (10 preset), **Studio Hi-Fi Enhancer** dengan `tanh` soft-limiter anti-distorsi, Crossfade (`0–12s`), Normalisasi `-14 LUFS`, Skip Silence, dan SponsorBlock.
- **Kustomisasi Lengkap:** 10 pilihan font terpisah untuk Sistem & Lirik, gaya logo (`D'Music Wave` / `YT Music Ring`), Banner Beranda kustom (foto galeri/gradien/album), 4 gaya Wave Seekbar, 5 Visualizer Musik, dan Custom Sleep Timer (durasi kustom & jam selesai).
- **Notifikasi Media & Perilaku Tutup Aplikasi:** Kontrol lengkap (`Prev` / `Play-Pause` / `Next`) di notifikasi & lockscreen, serta opsi otomatis hentikan musik saat aplikasi di-swipe tutup.
- **Auto-Updater GitHub:** Pengecekan pembaruan otomatis dari `github.com/danzyyy19/d-music`, tampilan ringkasan rilis, dan unduh + pasang APK langsung di dalam aplikasi.

---

### Perbaikan Bug di Versi Ini
- Memperbaiki scroll lirik agar baris yang sedang dinyanyikan selalu meluncur halus dan tetap berada di tengah layar (tidak turun lalu membanting ke atas).
- Memperbaiki mode Video agar hanya mencocokkan **Official Music Video** asli (validasi `MUSIC_VIDEO_TYPE_OMV`, artis, judul, dan durasi) serta memperbaiki sinkronisasi timestamp `segmentMap`.
- Memperbaiki bug kursor Search & tap sampul album yang menembus ke halaman belakang.
- Memperbaiki bug tombol `Next` hilang di notifikasi media Android.
- Memperbaiki bug akun Google ter-logout saat update APK dan bug musik tetap menyala saat aplikasi di-swipe tutup.
- Memperbaiki bug Romanji menumpuk di baris pertama dan bug spasi hilang pada lirik TTML word-synced.

---

### Cara Instalasi
1. Unduh file **`DMusic-v0.1-beta.apk`** di bagian **Assets** di bawah.
2. Buka file APK di HP Android (Android 8.0+) dan izinkan pemasangan dari sumber tidak dikenal jika diminta.
3. Rilis berikutnya akan terdeteksi otomatis di dalam aplikasi (**Setelan › Tentang & pembaruan**).

---

<sub>Copyright © 2026 **danzyyy** · Dukung pengembangan lewat [Saweria](https://saweria.co/danzyyy19)</sub>

# Changelog

Semua perubahan penting pada **D'Music** dicatat di sini. Setiap rilis di halaman [GitHub Releases](https://github.com/danzyyy19/d-music/releases) juga menampilkan ringkasan lengkap fitur dan perbaikan bug.

---

## [v0.1.1-beta] - 2026-12-21

### Fitur & Perbaikan
- **Konsistensi Signature APK untuk Auto-Update:** Menyeragamkan signing key antara build lokal dan GitHub Actions sehingga pembaruan otomatis di dalam aplikasi selalu bisa ditimpa langsung tanpa uninstall dan tanpa logout akun Google.
- **Tombol "Lihat detail rilis di GitHub ↗":** Ditambahkan langsung di popup pembaruan otomatis (`UpdateAvailableDialog`).
- **Uji Rilis Auto-Updater:** Rilis verifikasi pembaruan otomatis dari `v0.1-beta` ke `v0.1.1-beta`.

---

## [v0.1-beta] - 2026-12-21

Rilis beta publik pertama **D'Music** untuk Android!

### Fitur Baru
- **Pemutar Musik Native (Media3 ExoPlayer):** Streaming YouTube Music cepat dan ringan dengan Opus 48 kHz (hingga ~160 kbps VBR untuk akun gratis) & dukungan 256 kbps untuk akun YouTube Premium.
- **30 Tema Visual & Galeri Tema:** Preview asli untuk seluruh tema, pencarian, filter kategori (`Animasi`, `Vinyl`, `Minimal`, `Cover`), serta 4 mode tampilan (**Sistem**, **Gelap**, **Terang**, dan **Ikuti Lagu**).
- **Karaoke Wave Multi-Bahasa:** Lirik sinkron dari Better Lyrics (Apple TTML), Unison, LRCLib, dan YouTube Music dengan sapuan per-huruf (Jepang/Mandarin) & per-kata (Rusia/Korea/Indonesia/Inggris), ditambah scroll super halus yang menjaga baris aktif selalu berada di tengah layar.
- **Mode Full-Screen Karaoke:** Layar lirik bersih tanpa gangguan dengan tombol menu titik tiga (`⋮`) transparan, serta progress bar tipis interaktif di bawah header album pada mode lirik non-full.
- **Romanisasi & Terjemahan 38 Bahasa:** Sapuan Karaoke Wave di Romanji/Pinyin/KR + pemilih 38 bahasa terjemahan lengkap dengan pencarian.
- **Mode Video Musik Official:** Pemutar video `TextureView` berbasis `VISIONOS` HLS & H.264+AAC dengan pencocokan ketat **Official Music Video (`MUSIC_VIDEO_TYPE_OMV`)** & sinkronisasi timestamp `segmentMap`.
- **Pengelola Musik Offline + Lirik Offline:** Unduh `.m4a` / `.opus` + cover lokal + lirik karaoke offline lengkap (termasuk Romanji & terjemahan bahasa pilihan), dilengkapi Mode Offline, pencarian, urutan, Sync Lirik Offline massal, dan Statistik Lokal.
- **Audio DSP & Equalizer:** 10-Band Peaking Biquad Equalizer (10 preset), **Studio Hi-Fi Enhancer** dengan `tanh` soft-limiter anti-distorsi, Crossfade (`0–12s`), Normalisasi `-14 LUFS`, Skip Silence, dan SponsorBlock.
- **Kustomisasi Lengkap:** 10 pilihan font terpisah untuk Sistem/Aplikasi & Lirik, gaya logo (`D'Music Wave` / `YT Music Ring`), Banner Beranda kustom (foto galeri/gradien/album), 4 gaya Wave Seekbar, 5 gaya Visualizer Musik, dan Custom Sleep Timer (durasi kustom & jam selesai).
- **Notifikasi Media & Perilaku Tutup Aplikasi:** Kontrol lengkap (`Prev` / `Play-Pause` / `Next`) di notifikasi & lockscreen, serta opsi otomatis hentikan musik saat aplikasi ditutup dari Recents.
- **Auto-Updater GitHub & Changelog Langsung:** Pengecekan pembaruan otomatis dari `danzyyy19/d-music`, tombol buka GitHub Releases langsung di aplikasi, ringkasan rilis, dan unduh + pasang APK otomatis.
- **Dukungan Developer & Hak Cipta:** Tautan Saweria (`saweria.co/danzyyy19`) dan atribusi `Copyright © 2026 danzyyy`.

### Perbaikan Bug
- Memperbaiki scroll lirik yang sebelumnya turun ke bawah lalu membanting ke atas; kini baris aktif selalu meluncur halus dan tetap berada di tengah layar.
- Memperbaiki mode Video agar hanya memutar **Official Music Video** asli (validasi `MUSIC_VIDEO_TYPE_OMV`, artis, judul, dan durasi — menolak cover, fan upload, maupun trailer pendek) serta mendukung sinkronisasi intro `segmentMap`.
- Memperbaiki bug kursor Search & tap sampul album yang menembus ke halaman di belakangnya.
- Memperbaiki bug tombol `Next` hilang di notifikasi media Android.
- Memperbaiki bug akun Google ter-logout saat update APK dan bug musik tetap menyala setelah aplikasi di-swipe tutup.
- Memperbaiki bug Romanji menumpuk di baris atas dan spasi hilang pada lirik TTML word-synced.

---

<sub>Copyright © 2026 **danzyyy** · Licensed under [GPL-3.0](LICENSE)</sub>

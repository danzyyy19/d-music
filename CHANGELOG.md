# Changelog

Semua perubahan penting pada **D'Music** dicatat di sini. Setiap rilis di halaman [GitHub Releases](https://github.com/danzyyy19/d-music/releases) juga menampilkan ringkasan lengkap fitur dan perbaikan bug.

---

## [v0.3.2-beta] - 2026-12-21

### Identitas Visual & Kepatuhan Open-Source
- Mengganti seluruh ikon launcher, badge notifikasi minimalis, dan ikon README dengan emblem orisinal **D'Music** (gelombang harmonik + lengkung huruf D, gradien Indigo–Violet–Rose) agar 100% bebas kemiripan merek dagang pihak ketiga.
- Mengganti pilihan `LogoStyle` menjadi 3 gaya orisinal: **D'Music Wave**, **D'Music Vinyl**, dan **D'Music Minimal**.
- Menambahkan disclaimer non-afiliasi resmi di aplikasi & README, `PRIVACY.md`, dan `NOTICE.md`.

---

## [v0.3.1-beta] - 2026-12-21

### Optimasi Performa
- Memisahkan aliran `positionMs` (30Hz) dari `PlaybackUiState` global sehingga halaman **Setelan**, **Beranda**, **Jelajah**, **Cari**, dan **Koleksi** tidak lagi mengalami recomposition 30x/detik saat musik diputar.
- Mengoptimalkan `AeriAnimatedBackdrop` dengan `Modifier.drawWithCache` & caching `ShaderBrush`, serta `contentType` + cache cover tema di Setelan.

### Perbaikan Bug
- **Hapus File Fisik Unduhan Offline:** Menghapus lagu offline di aplikasi kini otomatis ikut menghapus file aslinya di folder `Music/D'Music` maupun folder kustom SAF.
- **Histori Pemutaran & Statistik Persisten:** Checkpoint otomatis tiap 15 detik + saat pause/tutup, tampil real-time bersama **Terakhir Diputar**, serta auto-backup/restore di `Download/DMusic/dmusic_history_backup.json`.

---

## [v0.3-beta] - 2026-12-21

### Fitur Baru
- **Notifikasi Toast Aksi Simpel:** Feedback kapsul minimalis untuk download, favorit, antrean, tema, folder unduhan, dan sinkronisasi lirik.
- **Pemilih Folder Unduhan Kustom:** Pilih folder penyimpanan lagu unduhan di HP (`Setelan › Offline & penyimpanan › Folder hasil unduhan`) atau default `Music/D'Music`.
- **Riwayat Pencarian & Peringkat Original Terpopuler:** Simpan riwayat pencarian + urutkan lagu studio Original & paling populer di atas remix/cover.
- **Smart Autoplay (Ala Spotify):** Rekomendasi otomatis memadukan radio kontekstual + DNA selera lokal tanpa pengulangan.

### Perbaikan Bug
- **Fitur Podcast:** Mendukung penuh episode (`musicMultiRowListItemRenderer`) & acara Podcast (`MPSP...`).
- **Ruang Kosong Scroll Bawah:** Menghapus kelebihan `bottom = 148.dp` di seluruh layar utama agar berhenti rapi tepat di akhir konten.
- **Changelog Lokal & Semver Auto-Updater:** Ringkasan lokal selalu sesuai versi terpasang dan pengecekan rilis selalu memilih versi tertinggi.

---

## [v0.2-beta] - 2026-12-21

### Fitur Baru
- **30 Tema Visual yang Benar-Benar Berbeda:** Palet khas, permukaan, radius, backdrop, dan 7 gaya bingkai sampul (`VinylDisc`, `GlassFrame`, `NeonGlow`, `MaterialExpressive`, `FullBleedCard`, `CinemaFrame`, `Standard`) untuk seluruh 30 tema.
- **Kustomisasi Notifikasi Media:** Pratinjau live, pilih 2 tombol tambahan (`Favorit`, `Acak`, `Ulangi`, `-10d`, `+10d`, `Tutup`), 5 gaya sampul album notifikasi (`Original`, `Kartu Membulat`, `Piringan Vinyl`, `Poster + Glow`, `Minimalis`), dan 3 format subjudul.
- **Tombol Sync Lirik Cepat:** Tombol mengambang **Sync** saat lirik di-scroll manual untuk kembali sinkron ke posisi lagu.
- **Simpan APK Update ke `Download/DMusic/`:** Auto-Updater menyimpan APK di folder Download internal HP dan tidak mengunduh ulang file yang sudah ada.

### Perbaikan Bug
- Deteksi pembaruan otomatis kini berjalan setiap kali aplikasi dibuka atau kembali aktif (`ON_RESUME`).
- Tampilan catatan pembaruan kini dirender rapi tanpa markdown mentah (`###`, `**`, `---`, `<sub>`).
- Posisi auto-scroll lirik kini stabil di ~30% dari atas layar (sedikit di atas tengah) agar baris berikutnya mudah diprediksi, termasuk saat dibuka di tengah lagu.
- Pemeriksaan izin pasang aplikasi & deteksi konflik tanda tangan APK otomatis dengan panduan jelas.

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

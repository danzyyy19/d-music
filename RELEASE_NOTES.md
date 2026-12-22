## D'Music v0.7.0

Rilis besar arsitektur performa, audio, dan stabilitas **D'Music v0.7.0** yang menghadirkan **6 peningkatan inti**: build rilis **R8 + Resource Shrinking + ART Baseline Profiles**, **Cache Audio Disk (`ExoPlayer SimpleCache`)** dengan batas kuota LRU, dukungan penuh **Android Auto (`MediaLibraryService`)**, **Crossfade Dual-Player Equal-Power & Audio Focus Ducking halus**, **Pengenalan Senandung Akustik (*YIN Pitch Contour Fingerprinting*)**, serta **Diagnostik & Auto-Recovery Kesehatan Memori + OkHttp Disk Cache 32 MB**.

### Fitur & Perubahan Utama

#### 1. R8 Minification + Resource Shrinking + Baseline Profiles di Build Rilis
- Mengaktifkan `isMinifyEnabled = true`, `isShrinkResources = true`, aturan lengkap `proguard-rules.pro`, serta **ART Baseline Profiles** (`baseline-prof.txt` + `androidx.profileinstaller`) pada jalur `assembleRelease` & GitHub Actions CI sehingga APK lebih ringan dan waktu buka dingin (*cold start*) lebih cepat.
- Mempertahankan fallback kunci penandatanganan yang konsisten dengan `v0.6.x` agar pembaruan OTA berjalan mulus tanpa perlu *uninstall*.

#### 2. Cache Audio Disk Terkelola (`ExoPlayer SimpleCache` dengan Batas Kuota LRU)
- Stream audio kini dibungkus `CacheDataSource` (`SimpleCache` + `LeastRecentlyUsedCacheEvictor`) dengan kunci stabil per `trackId` (`dmusic_audio_v1_<id>`).
- Lagu yang sering atau baru diputar terbuka instan (0 ms) tanpa menyedot kuota ulang — bahkan saat URL bertanda tangan YouTube berotasi atau jaringan melemah.
- Kuota cache dapat dipilih bebas di **Setelan › Offline & penyimpanan › Cache audio disk** (**Mati**, **100 MB**, **250 MB**, **500 MB**, **1 GB**, **2 GB**).

#### 3. Android Auto `MediaLibraryService` Penuh
- Meningkatkan `MusicPlaybackService` menjadi `MediaLibraryService` penuh dilengkapi `automotive_app_desc.xml` dan filter `MediaBrowserService`.
- Menyajikan pohon katalog siap jelajah di layar mobil (*Terakhir Diputar*, *Musik Offline*, *Playlist*, *Sering Diputar*) beserta dukungan pencarian suara Google Assistant (`onSearch` / `onGetSearchResult`).

#### 4. Crossfade Dual-Player Equal-Power & Audio Focus Ducking Halus
- Menambahkan mesin **Dual-Deck ExoPlayer (Deck A + Deck B)** dengan sinkronisasi 10-Band EQ dan kurva *equal-power* ($\cos^2\theta + \sin^2\theta = 1$) sehingga lagu berikutnya mulai tumpang tindih secara mulus lalu mengambil alih sesi lewat `MediaLibrarySession.setPlayer(...)` tanpa jeda.
- Menambahkan **Smooth Audio Focus Ducking** berbasis kurva kosinus (`1.0 → 0.24` dalam 260 ms, naik kembali dalam 420 ms) agar volume musik meredup dan kembali lembut saat arahan navigasi Maps atau notifikasi berbunyi (dapat diatur di **Setelan › Audio & equalizer**).

#### 5. Pengenalan Senandung Akustik (*YIN Pitch Contour Fingerprinting* Offline/Hybrid)
- Menambahkan mode **Senandung** di dialog **Kenali Lagu** yang langsung menangkap senandung (*"hmm-hmm"*) atau siulan melalui mikrofon dengan algoritma **YIN F0** + penyaringan median 5-frame + osiloskop kontur nada real-time (`Canvas`).
- Kontur interval semitone (*transposition-invariant* — tetap cocok meski dinyanyikan lebih tinggi/rendah) dan kode Parsons dicocokkan via **Dynamic Time Warping (DTW)** terhadap bank melodi bawaan & tabel SQLite `melody_fingerprints` offline, lalu dihidrasi online ke YouTube Music — lengkap dengan tombol 1 ketuk **Simpan nada untuk lagu aktif**.

#### 6. Diagnostik & Auto-Recovery Kesehatan Memori + OkHttp Disk Cache (32 MB)
- Menambahkan cache disk HTTP OkHttp 32 MB (`okhttp_http_cache`) pada klien latar belakang serta mengaitkan `Application.onTrimMemory` / `onLowMemory` ke `AppHealthManager` untuk pembersihan RAM, soket idle, DNS kedaluwarsa, dan berkas sementara secara otomatis.
- Halaman baru **Setelan › Kesehatan & memori** menampilkan pemakaian RAM JVM real-time, rincian seluruh cache (**SimpleCache Audio**, **Coil Sampul**, **Lirik**, **OkHttp**), tombol **Bersihkan** per kategori, tombol 1 ketuk **Optimalkan Memori & Jaringan Sekarang**, serta pemeriksaan cepat izin latar belakang (**Bebas Penghemat Baterai**, **Overlay**, **Notifikasi**).

### Cara Memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** atau **Unduh di Latar** pada dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.7.0.apk`** di bawah dan pasang langsung tanpa perlu *uninstall*.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

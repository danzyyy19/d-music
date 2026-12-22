## D'Music v0.5.2

Pembaruan kritis yang menyelesaikan sampai ke akar masalah pemutaran macet/hilang saat HP terkunci (mode sleep / saat menyetir), merombak Lirik Mini menjadi karaoke transparan mengalir per huruf dengan ukuran teks yang dapat diatur, menambahkan notifikasi status offline otomatis, serta seret-lepas (*drag & drop*) antrean dengan mode **Atur**.

### Perubahan utama

#### Perbaikan Kritis Pemutaran Mode Sleep & Menyetir (Anti-Macet & Anti-Hilang)
- **Gapless Native Pre-Queue di ExoPlayer:** ~35 detik sebelum lagu selesai, lagu berikutnya langsung dimuat ke timeline ExoPlayer secara native sehingga perpindahan lagu saat HP mode *Deep Sleep* berjalan tanpa jeda dan tanpa pernah masuk `STATE_ENDED` yang memicu Android menurunkan Foreground Service.
- **Anti-Hilang Notifikasi & Foreground Service:** Menghapus panggilan `clearMediaItems()` saat retry error/ganti lagu yang sebelumnya langsung menghilangkan notifikasi media Samsung Now Bar, memaksa `onUpdateNotification(..., startInForegroundRequired = true)` selama pemulihan, mengembalikan `START_STICKY`, serta mengubah default `stopOnAppClose` menjadi `false`.
- **Pemulihan Koneksi Otomatis Persisten (`NetworkMonitor`):** Terhubung langsung ke `ConnectivityManager.NetworkCallback`. Saat sinyal terputus atau berpindah menara seluler (4G/5G/Wi-Fi), aplikasi tidak pernah menyerah setelah 1 detik — socket basi langsung dibersihkan, URL YouTube yang terikat IP lama (HTTP 403/410) langsung di-resolve ulang secara instan, dan musik otomatis dilanjutkan di milidetik yang sama begitu sinyal kembali.
- **Buffer Penuh 5 Menit & Buffering Stall Watchdog 14 Detik:** Ukuran buffer diperbesar hingga 5 menit agar seluruh lagu cepat tersimpan di memori (tahan melintasi terowongan/area tanpa sinyal), ditambah *watchdog* yang otomatis memulihkan pemutar bila terjebak berputar (loading) lebih dari 14 detik.
- **97% Lebih Hemat CPU Saat Layar Mati + Bebas Penghemat Baterai:** Ticker pemutar melambat ke 1000ms saat layar mati agar tidak memicu pembunuh aplikasi *Samsung Device Care / Freecess*, dilengkapi tombol 1 ketuk **Bebas penghemat baterai** di **Setelan › Pemutaran**.

#### Fitur Baru & Peningkatan UI
- **Lirik Mini Karaoke Transparan & Bisa Diatur Ukurannya:** Kotak/bingkai dihapus sepenuhnya agar teks mengambang menyatu dengan latar sampul album, menggunakan animasi sapuan karaoke mengalir per huruf seperti layar penuh, dengan ukuran teks lebih besar (default `18 sp`) yang bebas diatur (`14–28 sp`) lewat slider & preset (tahan teks lirik atau ketuk chip **Ukuran**).
- **Notifikasi Tidak Tersambung Internet:** Banner melayang otomatis di dalam aplikasi + notifikasi sistem senyap saat koneksi internet terputus, lengkap dengan pintasan ke daftar lagu **Offline** dan pemulihan otomatis saat kembali online.
- **Geser Antrean dengan Mode "Atur" & Tahan-Seret:** Mengganti tombol panah klik dengan tombol **Atur** di tab Antrean serta gestur **tahan & seret ke atas/bawah** (*drag & drop*) dengan umpan balik haptik dan *auto-scroll* mulus.

#### Perbaikan Bug Krusial Tambahan
- **Widget & Bluetooth Cold-Start Recovery:** Tombol Putar di Widget Layar Utama dan head-unit Bluetooth mobil (`onPlaybackResumption`) kini dapat memulihkan sesi & memutar lagu terakhir bahkan setelah proses aplikasi dibersihkan sistem.
- **Unduhan Offline Lebih Andal:** Pembersihan berkas sementara `.part` bila unduhan gagal agar tidak memakan penyimpanan, plus 3× retry otomatis per segmen dengan *failover* CDN cadangan.
- **Guard Metadata Notifikasi & Jam Guest Sync:** Pengaman `mediaId` saat transisi gapless agar sampul notifikasi tidak tertukar, penerusan perintah tamu Jam untuk `Previous` & `Jump`, serta pengisian ulang Smart Radio otomatis saat kembali online.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.5.2.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

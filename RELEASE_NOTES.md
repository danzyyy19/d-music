## D'Music v0.9.0

Pembaruan besar yang menghadirkan **Dynamic Island khusus HP layar punch-hole** (seperti Samsung Galaxy A56, Pixel, dan Xiaomi), **Pemilih Kualitas Adaptif Wi-Fi vs Data Seluler (4G/5G)**, **Antrean Unduhan Interaktif** dengan opsi **Hanya Unduh Lewat Wi-Fi**, **Playlist Lokal Offline penuh + Simpan Antrean Jadi Playlist**, serta perbaikan lebih dari 25 bug hasil audit mendalam di seluruh lapisan aplikasi.

### Perubahan Utama

#### 1. Dynamic Island Khusus HP Punch-Hole (Samsung Galaxy A56 & Semua Android)
- Mengaktifkan `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS` agar pil benar-benar naik ke area bar status dan membungkus lensa kamera depan fisik seperti iPhone.
- Menambahkan deteksi perangkat keras `DisplayCutout` (`Kalibrasi Otomatis` 1 ketuk di **Setelan › Widget & notifikasi › Dynamic Island Studio**) yang otomatis menyesuaikan mode, jarak kamera, tinggi pil, dan koordinat Y/X perangkat Anda.
- Kustomisasi presisi: **4 mode posisi kamera** (**Tengah**, **Kiri**, **Kanan**, **Bawah**), slider **Ruang lubang kamera / Gap (0–64 dp)**, **Tinggi pil ringkas (28–48 dp)**, **Posisi vertikal Y (-12..120 dp)**, serta pratinjau simulasi lensa kamera punch-hole secara langsung di Studio. Saat mode Tengah aktif, baris lirik/judul otomatis ditempatkan rapi di bawah lubang kamera dan kartu *Expanded* otomatis memberi ruang aman di bagian atas sehingga tidak ada teks maupun sampul yang tertutup lensa kamera.
- Memperbaiki bug gestur geser-atas pada kartu penuh yang sebelumnya tidak sengaja melompat lagu, scrubber melompat saat diseret, kontras warna pada permukaan `Terang`, pembersihan sampul lama saat gagal muat, animator tinggi yang tidak dibatalkan, serta penyesuaian otomatis saat rotasi layar.

#### 2. Kualitas Streaming Adaptif Wi-Fi vs Data Seluler (4G/5G) & Antrean Unduhan Interaktif
- **Kualitas Streaming Adaptif:** Di **Setelan › Audio & equalizer**, kini tersedia pemilih kualitas terpisah untuk **Wi-Fi** dan **Data Seluler (4G/5G)** (`256k+`, `160k`, `128k`, `64k Hemat Data`) lengkap dengan indikator jaringan yang sedang aktif. Saat berpindah ke 4G/5G, pemutaran otomatis memakai tier hemat pilihan Anda.
- **Hanya Unduh Lewat Wi-Fi:** Sakelar baru di **Setelan › Offline & penyimpanan** otomatis menahan unduhan ke status *Menunggu Wi-Fi* saat memakai data seluler lalu langsung melanjutkannya otomatis begitu Wi-Fi kembali tersambung.
- **Antrean Unduhan Interaktif:** Di tab **Koleksi**, setiap unduhan kini menampilkan status real-time (`Mengunduh %`, `Antrean`, `Dijeda`, `Menunggu Wi-Fi`, `Gagal`) beserta tombol **Jeda**, **Lanjutkan** (melanjutkan tepat dari byte berkas `.part` terakhir tanpa mengulang dari 0%), **Unduh paksa pakai data**, **Coba lagi**, **Batalkan**, serta aksi **Jeda semua / Lanjut semua**.

#### 3. Playlist Lokal Offline & "Simpan Antrean Jadi Playlist"
- **Playlist Lokal Offline (Tanpa Login Google):** Buat playlist lokal langsung dari **Koleksi** maupun dialog **Simpan ke Playlist**, ubah judul & deskripsi, atur ulang urutan lagu (naik/turun), hapus lagu, **ekspor ke `.m3u8` (Universal)** atau **`.json` (D'Music)**, dan **impor kembali** file `.m3u8`/`.json` kapan saja. Playlist lokal juga otomatis muncul di **Android Auto** dan ikut tersimpan di **Cadangan JSON**.
- **Simpan Antrean Jadi Playlist:** Tombol **Simpan** baru di bilah atas tab **Antrean (Now Playing)** menyimpan seluruh daftar lagu yang sedang antre menjadi playlist lokal offline dalam 1 ketukan.

#### 4. Perbaikan 25+ Bug Mendalam
- **Audio & Pemutaran:** Memperbaiki `crossfadeTriggered` yang terkunci setelah jeda/seek dan perlindungan terhadap error deck sekunder pada Crossfade Dual-Player; memperbaiki penghapusan media kosong oleh Media3 pada Android Auto & Bluetooth resumption; menambahkan `goAsync()` & promosi FGS cold-start pada tombol Widget Android 14/15; mengganti evictor statis `SimpleCache` menjadi `DynamicLruCacheEvictor` agar perubahan kuota langsung berlaku; memperbaiki jendela 60 lagu pada `saveResumeSnapshot()`, *unshuffle*, `addToQueue()` saat antrean kosong, lirik cache offline, `cancelSleepTimer()` saat ducking aktif, serta proteksi `loadVideoQuality()`.
- **Jaringan, Unduhan & Pengenalan Lagu:** Memperbaiki deteksi `isMetered` / captive portal / double-handoff di `NetworkMonitor` + pembilasan DNS cache saat pindah Wi-Fi↔5G; menolak unduhan korup akibat EOF dini, hanya menghapus berkas lama setelah pengganti sukses, mencegah kebocoran file SAF 0-byte & ekstensi ganda `.opus.ogg`, serta membatalkan tugas saat unduhan dihapus; memperbaiki resolusi tautan pendek `spotify.link/`; memperbaiki filter folder Musik Lokal agar folder seperti `Music/Offline` dan `Music/Online` tidak lagi terblokir oleh aturan `"line/"`; memperbaiki `HumPitchRecognizer` (HAL read parsial, fallback 48 kHz, `CancellationException`) dan `SongRecognizer` (sisa sampel 48 kHz & pembatalan probe paralel).
- **Stabilitas, Privasi & UI:** Menunggu DataStore sebelum `loadHome()` cold-start agar Mode Offline, Proxy Kustom, dan Bahasa langsung berlaku; melengkapi **Cadangan JSON v2** dengan seluruh setelan `v0.8`/`v0.9`, daftar Favorit, dan Playlist Lokal; menghentikan spam `/users/@me` Discord saat token tidak valid; memperbaiki tumpukan `BackHandler` Now Playing vs Setelan, kontras `PosterFull + LightPaper` pada Widget, parser TTML `x-bg` bersarang, kebocoran V8 isolate pada `EjsCipherSolver`, crash `datasyncId` tanpa `||`, kunci duplikat `CommentsTab`, kontras Mode Terang `SleepTimerDialog` & tombol aksen, serta pelindung radius `0` pada `AmbientBackdrop`.

### Cara Memperbarui
- Buka **D'Music**, lalu ketuk **Unduh & Pasang** atau **Unduh di Latar** pada dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.9.0.apk`** di bawah dan pasang langsung tanpa perlu mencopot versi sebelumnya.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

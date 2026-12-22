## D'Music v0.5.1

Pembaruan penyempurnaan menyeluruh untuk rotasi layar tanpa reload, tampilan Landscape adaptif, perbaikan total sinkronisasi Dengarkan Bersama (Jam) dan akurasi Shazam + Senandung/Lirik, Lirik Mini di bawah sampul album, Layar Kunci kustom, serta lokalisasi bahasa lengkap.

### Perubahan utama

#### Perbaikan Bug Kritis
- **Rotasi Portrait ↔ Landscape tanpa reload:** Menambahkan penanganan `configChanges` penuh di `MainActivity` dan menyimpan status splash di ViewModel sehingga memutar layar tidak pernah me-restart aplikasi atau mengulang splash.
- **Perbaikan akar bug Dengarkan Bersama (Jam):**
  - Menyertakan objek `"by": {}` yang diwajibkan oleh `server/src/lib.rs` relay `ytm-rs` sehingga room dan daftar anggota tidak lagi terputus saat host memutar atau mengganti lagu.
  - Sinkronisasi penuh antrean, judul, artis, sampul album, dan posisi milidetik dengan kompensasi latensi buffering, *auto-reconnect* otomatis bila koneksi berkedip, serta dukungan kontrol tamu (`req`) dan pintasan **Karaoke Bersama**.
- **Perbaikan akurasi Shazam + Mode Senandung & Lirik:**
  - Memperbaiki bug formula puncak spektral Shazam (`ln(max(v, 1/64))`), mengutamakan mikrofon `UNPROCESSED` datar, menambahkan filter anti-aliasing 7-tap untuk downsampling 48kHz→16kHz, serta memvalidasi kecocokan judul/artis agar tidak lagi menampilkan lagu yang keliru.
  - Menambahkan tab **Senandung & Lirik** (nyanyikan/ucapkan penggalan lirik via LRCLib + YouTube Music, ditambah pintasan **Dengungkan Nada (Google)**).
- **Jam sapaan real-time akurat:** Sapaan Beranda kini diperbarui otomatis mengikuti jam real-time sesuai kaidah waktu Indonesia (`04.00–10.59` Selamat pagi, `11.00–14.59` Selamat siang, `15.00–17.59` Selamat sore, `18.00–03.59` Selamat malam).

#### Fitur Baru & Penyempurnaan UI
- **Tata letak Landscape adaptif:** Now Playing otomatis berubah menjadi tata letak 2 kolom studio (sampul & Lirik Mini di kiri, kontrol & seekbar di kanan), sedangkan layar jelajah menyatukan Mini-Player dan Navbar Kaca dalam satu bilah bawah yang lega.
- **Lirik Mini 1 baris di bawah sampul album:** Aktifkan langsung dari chip **Lirik Mini** di pemutar (atau Setelan › Lirik); sampul album terangkat halus memberi ruang bagi lirik aktif yang dapat diatur tampilannya (Lirik Asli, Romanisasi, dan/atau Terjemahan).
- **Layar Kunci D'Music yang dapat dikustomisasi:** Dapat diaktifkan/dinonaktifkan di **Setelan › Widget, notifikasi & layar kunci**, lengkap dengan pilihan latar (`Blur Sampul`, `Poster Penuh`, `Gelap Minimal`), gaya jam, lirik layar kunci (`Mati`, `1 Baris Aktif`, `3 Baris Karaoke`), serta tombol **Pratinjau** langsung.
- **Animasi pembuka lebih mulus & Lokalisasi 6 bahasa lengkap:** Koreografi splash D'Music diperhalus dengan *aura bloom* dan gelombang harmonik organik, ditambah dukungan 6 bahasa (`Bahasa Indonesia`, `English`, `Bahasa Melayu`, `日本語`, `한국어`, `Español`) yang bersih dari campuran istilah Inggris di antarmuka Bahasa Indonesia.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.5.1.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

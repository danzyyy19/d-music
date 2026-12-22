## D'Music v0.5.0

Pembaruan besar yang merombak tampilan antarmuka menjadi lebih modern, halus, dan bebas AI slop, menambahkan Playlist Offline, Kapsul Ringkasan Bulanan, animasi pembuka & navbar kaca *liquid-stretch*, sekaligus menuntaskan bug Mode Terang, Sleep/Doze, Listen Together 404, Updater 401, statistik putar, dan notifikasi Samsung One UI.

### Perubahan utama

#### Perbaikan Bug Kritis
- **Mode Terang sempurna di seluruh komponen:** Memperbaiki latar belakang hitam di Mode Terang dengan backdrop pastel lembut, kontras aksen otomatis, teks destruktif/status yang adaptif, dan dialog Kapsul Bulanan buram penuh tanpa tembus layar belakang.
- **Lagu selanjutnya lancar saat HP terkunci (Doze/Sleep):** Menambahkan `PARTIAL_WAKE_LOCK` + `WifiLock` saat transisi antar lagu, prefetch stream menjelang akhir lagu, serta evict koneksi basi & retry otomatis agar musik tidak pernah berhenti di layar mati.
- **Listen Together (Jam) 404 → HTTP 101:** Menyelaraskan jalur WebSocket ke protokol resmi relay `ytm-rs` (`/jam/<KODE>?create=0|1&name=...&v=1`) lengkap dengan keepalive `ping`/`pong`, sinkronisasi offset jam, dan penjelasan fungsi Server Relay di menu lanjutan.
- **Bebas error Update HTTP 401:** Memakai HTTP client bersih dengan `ETag` dan jalur cadangan otomatis ke halaman rilis GitHub (`/releases/latest`, `releases.atom`, `/releases/expanded_assets`) apabila API GitHub terkena batas/401.
- **Statistik putar akurat + foto sampul album:** Memperbaiki bug hitungan putar yang sebelumnya terbuang saat HP terkunci & saat mode ulang 1 lagu, menghapus batas 1.000 riwayat, serta menampilkan sampul album di **Lagu Teratas** dan **Terakhir Diputar**.
- **Notifikasi Media Samsung One UI 2:1:** Merender gaya sampul notifikasi (`Kartu Membulat`, `Piringan Vinyl`, `Poster + Glow`, `Minimalis`, `Original`) pada kanvas lebar `768×384` (2:1) dengan pemangkasan letterbox otomatis dan slot tombol sekunder Media3 1.6 agar tidak terpotong di panel notifikasi Samsung.
- **Layar tetap hidup khusus Lirik & Video:** Opsi jaga layar tetap hidup kini hanya aktif saat membuka tab Lirik (normal/fullscreen) atau Video; halaman lain mengikuti waktu sleep sistem HP.
- **Foto profil asli akun Google & histori pencarian lengkap:** Menampilkan foto asli akun Google di Beranda dan Setelan, serta mencatat lagu/artis/album/playlist yang langsung diketuk dari rekomendasi ke dalam riwayat pencarian bergambar.

#### Fitur Baru & Desain Ulang UI
- **Playlist Offline & penanda unduhan (ala Spotify):** Unduhan satuan masuk ke playlist **Offline**, unduhan playlist tersimpan sebagai playlist offline tersendiri, lagu unduhan selalu diputar dari penyimpanan lokal meski sedang online, dan menampilkan lencana hijau unduhan di semua daftar lagu.
- **Kapsul Ringkasan Bulanan:** Rekap bulanan 4 slide interaktif (total waktu dengar, persona waktu dengar, Top 5 Lagu & Artis, pemilih bulan, dan putar cepat Top Bulan Ini) yang muncul otomatis di Beranda tiap awal bulan dan selalu tersedia di Koleksi.
- **Sakelar & Pemilih Folder Musik Lokal:** Aktif/nonaktifkan pemindaian file musik eksternal dan pilih folder spesifik agar voice note WhatsApp maupun rekaman telepon tidak ikut terbaca.
- **Navbar Kaca *Liquid-Stretch* & Animasi Pembuka:** Navbar bawah melayang kaca tebal dengan kapsul aktif melar halus mengikuti arah perpindahan tab, transisi tab direksional, mini-player kaca senada, sapaan waktu dinamis (`Selamat pagi/siang/sore/malam`), dan animasi splash pembuka logo D'Music.
- **Desain Ulang Bersih:** Merombak ulang tampilan **Koleksi** (transparan menyatu dengan Beranda), **Sleep Timer**, **Kecepatan, Pitch & Sing**, **Dengarkan Bersama**, serta **Banner Beranda** yang kini benar-benar mengikuti tema aktif dengan tombol pena langsung ke pengaturan banner.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.5.0.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

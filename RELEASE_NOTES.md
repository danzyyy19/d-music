## D'Music v0.4.3

Pembaruan ini menghadirkan koleksi Widget Layar Utama dengan studio kustomisasi langsung, perombakan total tampilan halaman Setelan agar selaras dengan seluruh aplikasi, serta perbaikan final bug `401` saat login Discord Rich Presence.

### Yang baru & diperbaiki
- **Widget Layar Utama (4 gaya + pemasangan 1 ketuk):** Pilih antara **Kartu Album (4x2)**, **Kapsul Ringkas (4x1)**, **Piringan Vinyl (2x2)**, dan **Poster Penuh (4x2)**. Atur warna permukaan (ikuti sampul, gelap grafit, terang kertas, atau transparan), bentuk sudut, dan tombol favorit langsung dari **Setelan › Widget Layar Utama** dengan pratinjau lagu yang sedang diputar.
- **Tampilan Setelan diperbarui menyeluruh:** Seluruh sakelar, slider, tombol, dan kolom teks di Setelan kini memakai kontrol studio D'Music yang lebih ramping dan rapi, kontras teks otomatis pada warna sampul terang, kartu pintasan 2x2 (Tema, Widget, Notifikasi, Equalizer), baris navigasi yang tidak memotong judul, serta pratinjau notifikasi media yang menampilkan lagu aktif sungguhan.
- **Perbaikan login Discord 401:** WebView login Discord kini memverifikasi setiap kandidat token ke `/api/v9/users/@me` (HTTP 200) sebelum menutup dialog sehingga token lama yang sudah kedaluwarsa tidak akan tertangkap ulang, mendukung penyimpanan multi-akun Discord, membersihkan sesi khusus `discord.com` saat login ulang tanpa memutus login Google, dan menyediakan tombol 1 ketuk **Masuk Ulang Discord**.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.4.3.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

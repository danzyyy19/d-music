## D'Music v0.4.4

Perbaikan agar foto sampul album selalu tampil di profil Discord Rich Presence serta penyederhanaan total tata letak halaman Setelan menjadi navigasi native yang tenang dan rapi.

### Perubahan utama
- **Foto sampul album & koneksi Discord Rich Presence lebih stabil:** Endpoint `external-assets` kini memakai header klien Discord Android lengkap (`X-Super-Properties` + body JSON murni tanpa tambahan charset), otomatis melewati path lokal `file://` pada lagu unduhan dengan cadangan `i.ytimg.com`, menolak respons `"failed"`, serta mencoba fallback app ID dan percobaan ulang otomatis. Koneksi Gateway juga beralih ke protokol v9 dengan `client_state` dan penjaga generasi agar tidak memutus koneksi dengan kode `4003 Not authenticated` setelah `READY`.
- **Halaman Setelan bersih bergaya aplikasi musik native:** Menghapus seluruh kotak kartu berbingkai, grid bento 2x2, kotak ikon abu-abu, dan emoji di subjudul. Setelan kini tampil sebagai daftar kategori datar yang ringkas dan sejajar rapi, lalu membuka sub-halaman khusus untuk setiap bagian termasuk studio Widget Layar Utama layar penuh dengan bilah segmen berkontras tinggi di Mode Gelap maupun Mode Terang.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.4.4.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

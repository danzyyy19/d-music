## D'Music v0.3.1-beta — Optimasi Performa Scroll 60/120fps & Uji Auto-Update

Pembaruan optimasi performa Compose yang menghilangkan patah-patah saat menggulir **Setelan**, **Beranda**, **Jelajah**, **Cari**, dan **Koleksi** ketika musik sedang diputar, sekaligus menjadi rilis uji langsung untuk pembaruan otomatis dari **`v0.3-beta` → `v0.3.1-beta`**.

---

### Perbaikan Performa & Kelancaran UI
- **Hapus Recomposition 30fps di Root Aplikasi:** Memisahkan pembaruan posisi lagu (`positionMs` 30x/detik) keluar dari state global aplikasi ke komponen leaf progress bar dan layar Now Playing saja. Halaman Setelan, Beranda, Jelajah, Cari, dan Koleksi kini mengalami **0 recomposition/detik** saat musik diputar.
- **Latar Belakang Zero-Allocation (`drawWithCache`):** Meng-cache `Brush` & `ShaderBrush` di latar belakang utama sehingga scroll di atas latar tema tidak lagi membuat alokasi objek baru di setiap frame.
- **Optimasi Daftar Setelan:** Menambahkan `contentType` pada seluruh item `LazyColumn` & `LazyRow` Setelan serta cache satu kali untuk pemindaian thumbnail tema agar guliran terasa ringan dan mulus.

---

### Cara Memperbarui (Auto-Update Test)
- Cukup buka aplikasi **D'Music (`v0.3-beta`)** di HP (atau buka **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**).
- Popup **`Pembaruan D'Music v0.3.1-beta`** akan muncul otomatis dengan catatan perubahan rapi — ketuk **Unduh & Pasang** untuk memperbarui langsung tanpa uninstall dan tanpa logout akun Google!

---

<sub>Copyright © 2026 **danzyyy** · Dukung pengembangan lewat [Saweria](https://saweria.co/danzyyy19)</sub>

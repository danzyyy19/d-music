## D'Music v0.3.1-beta — Scroll 60/120fps, Hapus File Offline & Backup Histori Otomatis

Pembaruan optimasi performa & perbaikan bug penting: guliran halaman Setelan & seluruh aplikasi kini super mulus tanpa patah-patah, penghapusan musik offline ikut membersihkan file fisik di folder HP, serta histori & statistik pemutaran tersimpan real-time dengan backup otomatis agar tidak pernah hilang.

---

### Perbaikan Performa & Kelancaran UI
- **Hapus Recomposition 30fps di Root Aplikasi:** Memisahkan aliran posisi lagu (`positionMs` 30x/detik) keluar dari state global ke komponen progress bar & Now Playing saja. Halaman **Setelan**, **Beranda**, **Jelajah**, **Cari**, dan **Koleksi** kini berjalan mulus dengan **0 recomposition/detik** saat musik diputar.
- **Latar Belakang Zero-Allocation (`drawWithCache`):** Meng-cache `Brush` & `ShaderBrush` di latar belakang utama dan menambahkan `contentType` + cache daftar asset tema di halaman Setelan.

---

### Perbaikan Bug Penting
- **Hapus File Fisik Saat Hapus Lagu Offline:** Menghapus lagu offline (satuan maupun *Hapus Semua*) di aplikasi sekarang otomatis menghapus file audio aslinya di folder hasil unduhan (**`Music/D'Music`** maupun **folder kustom SAF** yang kamu pilih), termasuk untuk lagu yang diunduh pada versi sebelumnya.
- **Histori Pemutaran & Statistik Real-Time + Auto-Backup:**
  - Progres waktu dengar kini disimpan berkala setiap 15 detik, saat pause, pindah lagu, maupun saat aplikasi ditutup — dan langsung memperbarui kartu **Statistik D'Music** di **Koleksi** secara real-time (lengkap dengan total jam/menit, **Top Songs**, dan **Terakhir Diputar**).
  - Otomatis menyimpan cadangan ringan di **`Download/DMusic/dmusic_history_backup.json`** dan memulihkannya otomatis jika database lokal kosong, sehingga histori pemutaran tidak pernah hilang saat update atau reinstall.

---

### Cara Memperbarui (Uji Auto-Update)
- Buka aplikasi **D'Music (`v0.3-beta`)** di HP (atau buka **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**).
- Popup **`Pembaruan D'Music v0.3.1-beta`** akan muncul otomatis — ketuk **Unduh & Pasang** untuk memperbarui langsung tanpa uninstall dan tanpa logout akun Google!

---

<sub>Copyright © 2026 **danzyyy** · Dukung pengembangan lewat [Saweria](https://saweria.co/danzyyy19)</sub>

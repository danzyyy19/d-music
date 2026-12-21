## D'Music v0.3-beta — Podcast, Pencarian Pintar, Folder Unduhan & UI Polish

Pembaruan besar yang menambahkan riwayat & peringkat pencarian lagu original terpopuler, Smart Autoplay cerdas ala Spotify, pemilih folder hasil unduhan, dukungan penuh Podcast, notifikasi toast aksi yang simpel & rapi, serta perbaikan bug ruang kosong scroll & changelog lokal.

---

### Fitur Baru di v0.3-beta
- **Notifikasi Toast Aksi Simpel & Elegan:** Setiap aksi (download mulai/berhasil, tambah/hapus favorit, antrean, ganti tema, ganti folder unduhan, sinkronisasi lirik offline) kini menampilkan kapsul feedback minimalis di atas mini player — bersih, cepat, dan tanpa efek berlebihan.
- **Pilih Folder Hasil Unduhan:** Buka **Setelan › Offline & penyimpanan › Folder hasil unduhan** untuk memilih folder mana saja di penyimpanan internal HP (atau gunakan default `Music/D'Music`) agar kamu selalu tahu letak pasti file lagu yang diunduh.
- **Riwayat Pencarian & Peringkat Lagu Original Terpopuler:**
  - Menyimpan hingga 25 riwayat pencarian terakhir dengan tombol ketuk ulang, hapus satuan, dan hapus semua.
  - Pencarian lagu kini memprioritaskan **versi studio Original & paling populer** di urutan paling atas — bukan lagi tenggelam oleh remix, DJ, koplo, atau cover (kecuali kamu memang mengetik kata remix/cover).
- **Smart Autoplay Cerdas (Ala Spotify):** Lagu berikutnya otomatis dipilih dengan memadukan radio konteks lagu yang sedang diputar dan riwayat selera artis/lagu favoritmu, sambil menyaring agar lagu yang baru diputar tidak berulang.

---

### Perbaikan Bug di v0.3-beta
- **Perbaikan Fitur Podcast:** Menambahkan parser episode `musicMultiRowListItemRenderer` & show `MUSIC_PAGE_TYPE_PODCAST_SHOW_DETAIL_PAGE` sehingga tab chip **Podcast** di Beranda kini menampilkan dan memutar episode serta acara Podcast dengan lancar.
- **Perbaikan Changelog Lokal:** Menu *Lihat ringkasan lokal* kini selalu menampilkan versi & catatan perubahan sesuai versi aplikasi yang terpasang (tidak lagi menampilkan versi lama).
- **Perbaikan Ruang Kosong Scroll Bawah:** Menghapus kelebihan padding bawah (`148dp`) di Setelan, Beranda, Jelajah, Cari, Koleksi, dan Detail sehingga layar berhenti rapi tepat di akhir konten tanpa ruang kosong di bawah.
- **Perbaikan Pembaruan Otomatis Semver:** Auto-Updater kini selalu memilih versi semver tertinggi dari GitHub Releases (tidak terpengaruh urutan API) dan menimpa aplikasi secara langsung tanpa uninstall bagi pengguna **`v0.2-beta` → `v0.3-beta`** (tanda tangan APK identik).

---

### Cara Memperbarui
- **Dari dalam aplikasi (`v0.2-beta`):** Buka D'Music atau masuk ke **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**, lalu ketuk **Unduh & Pasang**. APK disimpan di `Download/DMusic/` dan langsung memperbarui tanpa uninstall & tanpa logout Google!
- **Instalasi manual:** Unduh **`DMusic-v0.3-beta.apk`** di bagian **Assets** di bawah.

---

<sub>Copyright © 2026 **danzyyy** · Dukung pengembangan lewat [Saweria](https://saweria.co/danzyyy19)</sub>

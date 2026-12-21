## D'Music v0.1.1-beta — Pembaruan Auto-Updater & Konsistensi APK

Pembaruan ini menyempurnakan sistem **Pembaruan Otomatis (Auto-Updater)** langsung dari GitHub Releases agar setiap versi baru bisa dipasang secara langsung (*in-place update*) tanpa perlu uninstall dan tanpa kehilangan sesi login Google maupun lagu offline.

---

### Apa yang Baru & Diperbaiki di v0.1.1-beta
- **Konsistensi Signature APK (CI & Lokal):** Menggunakan signing key proyek bersama (`debug.keystore`) sehingga seluruh rilis dari GitHub Actions bisa selalu ditimpa langsung dari dalam aplikasi tanpa error konflik paket dan tanpa logout akun Google.
- **Tombol Detail Rilis GitHub pada Dialog Update:** Menambahkan tombol **"Lihat detail rilis di GitHub ↗"** langsung di popup pembaruan aplikasi agar pengguna bisa memeriksa catatan rilis lengkap sebelum memasang update.
- **Verifikasi End-to-End Auto-Updater:** Memastikan deteksi versi (`0.1-beta` → `0.1.1-beta`), tampilan ringkasan perubahan, progres unduhan, serta peluncuran pemasang APK berjalan mulus.

---

### Cara Memperbarui
- **Dari dalam aplikasi D'Music (`v0.1-beta`):** Buka **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**, lalu ketuk **Unduh & Pasang**.
- **Instalasi manual:** Unduh **`DMusic-v0.1.1-beta.apk`** di bagian **Assets** di bawah lalu pasang di perangkat Android (Android 8.0+).

---

<sub>Copyright © 2026 **danzyyy** · Dukung pengembangan lewat [Saweria](https://saweria.co/danzyyy19)</sub>

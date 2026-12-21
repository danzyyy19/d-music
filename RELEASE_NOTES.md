## D'Music v0.4.5

Perbaikan kritis untuk error sesi Discord `4004` / `401` sesaat setelah login sehingga koneksi Discord Rich Presence stabil dan foto sampul album tampil penuh di profil Discord.

### Perubahan utama
- **Bebas error `4004` / `401` setelah login Discord:** Menghapus spoofing header `Discord-Android` dan `X-Super-Properties` acak yang sebelumnya membuat Discord langsung mencabut token baru. Semua permintaan REST (`/users/@me`, `/external-assets`) dan Gateway v10 kini konsisten memakai identitas Chrome WebView yang sama persis dengan sesi login beserta cookie `CookieManager` resmi `discord.com`.
- **Login WebView tanpa bentrok dua sesi:** WebView login kini langsung dihentikan setelah sesi Discord masuk sebelum OkHttp memverifikasi token, melewati pengecekan ganda `/users/@me`, serta langsung berhenti saat menerima `401` pada `external-assets`.
- **Foto sampul album tampil di profil Discord:** Sampul album lagu aktif (termasuk lagu unduhan offline dengan cadangan `i.ytimg.com`) kini tampil penuh di kartu status "Listening to D'Music".

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.4.5.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

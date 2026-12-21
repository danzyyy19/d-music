## D'Music v0.4.2

Rilis perbaikan menyeluruh hasil audit mendalam untuk Discord Rich Presence, tampilan gambar notifikasi media, serta kestabilan pemutaran, unduhan offline, tema kustom, dan Mode Terang.

### Perbaikan utama
- **Discord Rich Presence tidak lagi macet di "Menghubungkan ke Discord...":** Koneksi WebSocket Gateway kini memakai `OkHttpClient` khusus (`callTimeout = 0`, `readTimeout = 0`, ping 25 detik), memeriksa keabsahan token lewat `/api/v9/users/@me` sebelum membuka Gateway, menangani `onClosing` dan timeout handshake 15 detik, membersihkan sesi lama saat login ulang, serta menampilkan lagu aktif sungguhan pada kartu pratinjau.
- **Tampilan sampul album notifikasi langsung berubah live:** Perubahan gaya sampul (Original, Kartu Membulat, Piringan Vinyl, Poster + Glow, Minimalis) dan subjudul kini langsung diterapkan ke notifikasi Android/Samsung One UI tanpa menjeda lagu melalui `ExoPlayer.replaceMediaItem` dan `EVENT_MEDIA_METADATA_CHANGED`.
- **Tombol Tutup notifikasi aman:** Menekan tombol Tutup di notifikasi tidak lagi membuat pemutaran berikutnya gagal dengan pesan layanan audio belum siap.
- **Perbaikan audit 18 bug tambahan:** Memperbaiki sinkronisasi tamu Listen Together (Jam) di Main thread, mencegah unduhan APK Auto-Updater terpotong di 10 detik dan Podcast/stream fallback terpotong di 9 detik, mencegah unduhan offline menyimpan `.m3u8` sebagai `.m4a` (plus unduhan chunked 512 KB & sampul lokal offline), menjaga warna tema kustom/komunitas, memperbaiki kontras Mode Terang di Now Playing, menyinkronkan offset lirik Video MV, mencegah Crossfade melewati Sleep Timer, memperbaiki drag-cancel seekbar, scroll 10-Band EQ, paginasi playlist >100 lagu, dan izin notifikasi Android 13–15.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.4.2.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

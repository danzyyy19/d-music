## D'Music v0.4.0

Rilis ini berfokus pada kestabilan sesi pemutaran jangka panjang, perbaikan 10-Band Equalizer, pemuatan sampul album yang andal saat berpindah lagu, kontrol geser di mini-player, dan dukungan Discord Rich Presence langsung dari Android.

### Fitur baru
- **Discord Rich Presence (Android Native):** Tampilkan status "Listening to D'Music" lengkap dengan sampul album, durasi lagu, dan tombol tautan di profil Discord melalui Gateway v10. Dapat diatur lewat **Setelan › Koneksi & sosial › Discord Rich Presence** dengan login WebView bawaan atau input token manual.
- **Gestur swipe di mini-player:** Geser mini-player bawah ke kiri untuk lanjut ke lagu berikutnya, atau geser ke kanan untuk kembali ke lagu sebelumnya, dilengkapi haptik dan indikator arah.
- **Pemilih resolusi video langsung:** Atur resolusi video (`Auto`, `1080p`, `720p`, `480p`, `360p`, `240p`) saat memutar Official Music Video di Now Playing.
- **Info lagu & halaman artis/album:** Lihat codec, bitrate, loudness, dan ID video dari ikon info di Now Playing, serta buka halaman artis atau album langsung dengan sekali ketuk.
- **Tab Komentar, Terkait & sinkronisasi Listen Together (Jam):** Tambahan tab Komentar dan Lagu Terkait di Now Playing serta penyambungan sinkronisasi host dan perpindahan lagu otomatis tamu pada sesi Jam.

### Perbaikan bug & performa
- **Bebas melambat saat diputar lama:** Koneksi HTTP dipisah ke 3 pool OkHttp terpisah (interaktif, gambar sampul, dan latar belakang), seluruh request blocking diganti menjadi `executeCancellable`, ditambah circuit breaker per layanan terjemahan dan pembatasan batch MyMemory agar sesi panjang tidak lagi menumpuk thread atau menghambat pencarian dan next lagu.
- **10-Band Equalizer aktif & mulus digeser:** Memperbaiki bug format desimal koma pada lokal bahasa Indonesia (`id_ID`) yang sebelumnya mereset semua band kembali ke `0.0dB`, menambahkan pratinjau DSP 0ms saat slider digeser, memperlebar ruang slider di dialog EQ, dan menyetel headroom agar perubahan bass, vokal, dan treble langsung terdengar.
- **Sampul album tetap muncul saat otomatis next:** Coil 3 kini terhubung ke `SingletonImageLoader` dengan pool HTTP khusus (keep-alive 30 detik, HTTP/2 ping 15 detik, DNS-over-HTTPS fallback), ukuran cache seragam `544px`, preload lagu aktif dan berikutnya, serta auto-retry ke `i.ytimg.com`.
- **Pencarian cepat & akurat:** Memperbaiki peringkat pencarian studio resmi dan menghilangkan retry berlebih agar pencarian selesai di bawah 1 detik, serta mencegah kondisi tombol putar macet saat berpindah lagu cepat.
- **Kontras UI & kebersihan kode:** Memperbaiki kontras teks banner Beranda pada mode Terang, deduplikasi pembaruan layout `MediaSession`, dan merapikan paket sumber ke `com.dmusic.app`.

### Cara memperbarui
- **Dari aplikasi:** Buka **D'Music** lalu ketuk **Unduh & Pasang** pada dialog pembaruan (atau lewat **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**). Pembaruan menggunakan signing key yang sama sehingga tidak perlu uninstall dan akun Google tetap masuk.
- **Manual:** Unduh **`DMusic-v0.4.0.apk`** di bawah lalu pasang langsung di Android 8.0+.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

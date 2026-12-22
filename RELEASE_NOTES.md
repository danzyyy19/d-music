## D'Music v0.8.0

Pembaruan besar untuk keandalan audio harian, tampilan **Dynamic Island ala iPhone yang bisa dikustomisasi penuh**, pembukaan tautan musik langsung dari aplikasi lain, kontrol **Mono & L/R Balance**, serta perbaikan 18 bug hasil audit menyeluruh di seluruh kode.

### Perubahan Utama

#### 1. Auto-Resume Musik Setelah Telpon, Video WhatsApp & Media Lain
- Memperbaiki akar bug yang menyebabkan flag pemutaran terhapus saat panggilan masuk (`AUDIOFOCUS_LOSS_TRANSIENT`) dan saat kontrol ditekan dari notifikasi/Bluetooth/Android Auto.
- Menjaga *Foreground Service* tetap aktif selama masa jeda fokus audio sehingga Android 14/15 tetap mengizinkan aplikasi meminta fokus audio kembali dari latar belakang.
- Menambahkan pemantauan `AudioManager.AudioPlaybackCallback` (API 26+) sehingga ketika musik terjeda karena memutar video WhatsApp, Reels, TikTok, atau YouTube, musik akan otomatis lanjut halus setelah video benar-benar selesai (~1,6 detik) tanpa mengalahkan jeda manual atau cabut headset. Sakelar pengaturan tersedia di **Setelan › Audio & equalizer › Lanjutkan otomatis setelah telpon & video**.

#### 2. Dynamic Island ala iPhone & Studio Kustomisasi Langsung
- Mengganti overlay lama dengan animasi pegas teredam (*damped spring*) yang melebar dan mengempis mulus seperti iPhone, lengkap dengan efek tekan mikro saat disentuh, 5 bilah *waveform* 60fps yang mengambil warna dari sampul album, bilah progres yang bisa langsung digeser/diketuk, ikon vektor modern, gestur geser kiri/kanan dengan *rubber-band* untuk ganti lagu, geser ke atas untuk menutup kartu, dan tahan + seret yang posisinya tersimpan.
- Halaman baru **Dynamic Island Studio** di **Setelan › Widget & notifikasi** menghadirkan pratinjau interaktif yang bisa diketuk langsung untuk melihat bentuk Ringkas dan Penuh, pilihan 3 mode (**Lirik**, **Minimalis**, **Info Lagu**), 4 permukaan (**Hitam OLED**, **Kaca Gelap**, **Adaptif Album**, **Kaca Terang**), 3 ukuran (**Ringkas**, **Sedang**, **Lebar**), penggeser posisi vertikal/horizontal, serta opsi **Sembunyikan di dalam D'Music** dan **Sembunyikan saat dijeda**.

#### 3. Deep Links & Android Share Sheet + Audio Mono & L/R Balance
- **Buka & Bagikan Tautan Langsung:** Ketuk atau bagikan tautan YouTube, YouTube Music, Spotify, atau undangan *Listen Together* (Jam) dari WhatsApp maupun browser langsung ke D'Music untuk langsung memutar atau membuka detailnya.
- **Audio Mono & Keseimbangan Kiri/Kanan (L/R Balance):** Kontrol DSP real-time baru di **Setelan › Audio & equalizer** bagi pengguna satu earphone (TWS sebelah) atau untuk menyetel keseimbangan kanal kiri dan kanan.

#### 4. Audit & Perbaikan 18 Bug Mendalam
- **Audio & EQ:** Memperbaiki lonjakan distorsi -16% pada `softLimit()` di `TenBandEqAudioProcessor` menjadi kurva *soft-knee* kontinu $C^1$ bebas *crackling*; memperbaiki kebocoran referensi ViewModel pada Auto-EQ Bluetooth dengan memindahkannya ke `AppContainer`; memperbaiki pengambilan SponsorBlock & Heatmap setelah transisi Crossfade Dual-Deck; memastikan `addToQueue()` langsung memicu *pre-queue gapless* dan pembaruan snapshot; memperbaiki *double-toggle* Jam Guest; serta membuat kuota cache disk `0 MB` langsung aktif tanpa membuat ulang ExoPlayer.
- **UI, Lirik & Interaksi:** Memperbaiki closure basi pada `WaveSeekbar` dan `DMusicSlider` agar gestur geser tidak melompat ke nilai lama; menjaga seluruh tampilan lirik (Dynamic Island, Layar Kunci, Mode Berkendara, Lirik Mini, dan Kartu Kutipan Lirik) agar lirik tanpa stempel waktu tidak membeku di baris terakhir; memperbaiki tombol unduh gagal agar bisa langsung diketuk untuk mencoba ulang; memperbaiki kontras teks Info Lagu pada Mode Terang.
- **Stabilitas & Privasi:** Menyimpan daftar lagu Favorit secara permanen di SQLite (`DB_VERSION = 7`); membatasi antrean unduh paralel maksimal 3 lagu bersamaan (`Semaphore(3)`) serta memindahkan baca database unduhan keluar dari *Main thread*; menambahkan `goAsync()` pada 3 provider Widget Layar Utama; memperbaiki `onTrimMemory(TRIM_MEMORY_UI_HIDDEN)` & `clearImageCache()` agar tidak memutus soket atau merusak cache Coil saat berpindah aplikasi; serta mengecualikan berkas token Discord dan sesi Google dari *cloud backup* Android (`backup_rules.xml` & `data_extraction_rules.xml`).

### Cara Memperbarui
- Buka **D'Music**, lalu ketuk **Unduh & Pasang** atau **Unduh di Latar** pada dialog pembaruan (atau melalui **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.8.0.apk`** di bawah dan pasang langsung tanpa perlu mencopot versi sebelumnya.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

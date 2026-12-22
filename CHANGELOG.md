# Changelog

Catatan perubahan untuk setiap rilis **D'Music**. Ringkasan versi terbaru juga tampil langsung di dialog pembaruan dalam aplikasi dan di [GitHub Releases](https://github.com/danzyyy19/d-music/releases).

## [v0.9.0] - 2026-12-22

### Dynamic Island Punch-Hole, Kualitas Adaptif, Playlist Lokal & 25+ Perbaikan Bug
- **Dynamic Island khusus HP punch-hole (Samsung Galaxy A56, Pixel, Xiaomi):** Menambahkan `LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS`, deteksi otomatis `DisplayCutout` 1 ketuk (**Kalibrasi Otomatis**), 4 mode kamera (**Tengah**, **Kiri**, **Kanan**, **Bawah**), slider **Ruang lubang kamera (0–64 dp)**, **Tinggi pil ringkas (28–48 dp)**, **Posisi Y (-12..120 dp)**, pratinjau simulasi lensa kamera di Studio, serta teks chin terintegrasi di bawah lensa kamera agar tidak pernah terpotong.
- **Kualitas streaming adaptif Wi-Fi vs Data Seluler (4G/5G):** Pilihan tier bitrate terpisah (`256k+`, `160k`, `128k`, `64k Hemat Data`) untuk Wi-Fi dan Data Seluler di **Setelan › Audio & equalizer**.
- **Antrean unduhan interaktif & Hanya unduh lewat Wi-Fi:** Sakelar Wi-Fi-only dengan lanjut otomatis saat Wi-Fi tersambung, kontrol **Jeda / Lanjutkan (resume `.part`) / Paksa data / Coba lagi / Batalkan** per lagu maupun massal di tab **Koleksi**.
- **Playlist Lokal Offline & Simpan Antrean Jadi Playlist:** Manajemen penuh playlist lokal tanpa login Google (buat, ubah, atur urutan, hapus, ekspor `.m3u8` & `.json`, impor), tombol **Simpan** langsung dari tab **Antrean**, serta integrasi Android Auto dan Cadangan JSON v2.
- **Audit & perbaikan 25+ bug mendalam:** Perbaikan Crossfade Dual-Player, Android Auto/Bluetooth resumption, Widget cold-start FGS, `DynamicLruCacheEvictor`, cold-start DataStore Offline/Proxy/Bahasa, validasi EOF & integritas unduhan offline, `NetworkMonitor` + pembilasan DNS, `ChunkedStreamDataSource`, `LocalMusicScanner` (`Offline`/`Online`), `HumPitchRecognizer`, `SongRecognizer`, `DiscordRpcClient`, `SpotifyTransferClient` (`spotify.link`), `MusicApiClient`, `LyricsParser` TTML, `EjsCipherSolver`, `BackHandler`, `MusicWidgetRenderer`, `CommentsTab`, `AmbientBackdrop`, dan kontras UI Mode Terang.

## [v0.8.0] - 2026-12-22

### Auto-resume audio, Dynamic Island ala iPhone & audit 18 bug
- **Auto-resume telpon, video WhatsApp & media lain:** Memperbaiki bug status pemutaran yang terhapus saat `AUDIOFOCUS_LOSS_TRANSIENT`, menyambungkan seluruh kontrol notifikasi/Bluetooth/Android Auto ke `SmoothAudioFocusManager`, menjaga *Foreground Service* tetap aktif selama jeda fokus audio (Android 15), dan memantau `AudioManager.AudioPlaybackCallback` (API 26+) agar musik otomatis lanjut halus setelah telpon atau video eksternal selesai tanpa mengganggu jeda manual maupun cabut headset.
- **Dynamic Island ala iPhone + Dynamic Island Studio:** Mengganti kapsul statis lama dengan animasi pegas teredam (*damped spring*), efek tekan mikro, 5 bilah *waveform* 60fps berwarna sampul album, *seekbar* interaktif, ikon vektor modern, gestur geser kiri/kanan (*rubber-band*) & geser atas, tahan + seret tersimpan, serta studio kustomisasi langsung di **Setelan › Widget & notifikasi** (3 mode, 4 permukaan, 3 ukuran, posisi Y/X, dan sembunyi otomatis di dalam aplikasi / saat jeda).
- **Deep Links & Android Share Sheet:** Mendukung pembukaan langsung dan menu Bagikan untuk tautan YouTube, YouTube Music, Spotify, serta undangan room Listen Together (Jam).
- **Audio Mono & Keseimbangan Kiri/Kanan (L/R Balance):** Menambahkan kontrol DSP real-time di **Setelan › Audio & equalizer** untuk pemakaian satu earphone maupun kalibrasi kanal stereo.
- **Audit & perbaikan 18 bug mendalam:** Kurva *soft-knee* kontinu $C^1$ pada `TenBandEqAudioProcessor.softLimit()`, perbaikan closure basi pada `WaveSeekbar` & `DMusicSlider`, penyimpanan permanen Favorit di SQLite DB v7, penjaga `LyricSync.None` di 5 tampilan lirik, coba ulang tombol unduh gagal, pembatas 3 unduhan paralel + inisialisasi asinkron di `OfflineDownloadManager`, `goAsync()` pada Widget Layar Utama, pemindahan Auto-EQ Bluetooth ke `AppContainer`, perbaikan `AppHealthManager.onTrimMemory` & `clearImageCache`, perbaikan kontras Mode Terang Info Lagu, serta pengecualian token Discord & sesi Google dari *cloud backup* Android.

## [v0.7.0] - 2026-12-22

### Arsitektur performa, audio & Android Auto
- R8 Minification + Resource Shrinking + ART Baseline Profiles, Cache Audio Disk (`ExoPlayer SimpleCache`), Android Auto `MediaLibraryService` penuh, Crossfade Dual-Player Equal-Power & Audio Focus Ducking halus, Pengenalan Senandung Akustik (YIN Pitch Contour), serta halaman Kesehatan & Memori + OkHttp Disk Cache 32 MB.

## [v0.4.5] - 2026-12-22

### Perbaikan kritis Discord Rich Presence
- **Bebas error `4004` / `401` setelah login Discord:** Menghapus header `Discord-Android` dan `X-Super-Properties` acak yang memicu pencabutan token oleh Discord dalam hitungan milidetik; seluruh panggilan REST (`/users/@me`, `/external-assets`) dan Gateway v10 kini konsisten memakai identitas Chrome WebView yang sama persis dengan sesi login beserta cookie `CookieManager`, `Origin`, dan `Referer` resmi `discord.com`.
- **WebView login bersih & tanpa bentrok sesi:** Menghentikan halaman aktif Discord di WebView sebelum verifikasi token dijalankan, melewati verifikasi ganda `/users/@me` dalam 15 detik pertama setelah login, serta menambahkan pemutus sirkuit `401` pada `external-assets` agar aplikasi tidak pernah mengirim permintaan gagal berulang.
- **Sampul album tampil penuh di profil Discord:** Foto sampul album lagu aktif berhasil diproksi (`HTTP 200 ok=true`) dan tampil bersama judul, artis, album, serta durasi di profil Discord.

## [v0.4.4] - 2026-12-22

### Perbaikan bug & penyempurnaan UI
- **Sampul album & stabilitas koneksi Discord Rich Presence:** Memperbaiki permintaan `external-assets` agar mengirim header `User-Agent: Discord-Android`, `X-Super-Properties` lengkap (termasuk UUID sesi klien), dan body `application/json` murni; memilih URL HTTPS asli (melewati jalur `file://` pada lagu offline) dengan cadangan `i.ytimg.com/vi/<id>/hqdefault.jpg`; menolak respons `"failed"`; menyediakan fallback app ID dan percobaan ulang otomatis 3 detik. Sekaligus memperbaiki putusnya sesi dengan kode `4003 Not authenticated` setelah `READY` melalui Gateway v9, `client_state`, pembatalan `pushJob` saat rekoneksi, dan penjaga generasi pada setiap paket keluar.
- **Setelan bergaya native bersih tanpa kotak kartu/bento:** Menghapus grid bento 2x2, bingkai kartu pada setiap grup, kotak abu-abu di belakang ikon, serta emoji pada subjudul notifikasi; menggantinya dengan halaman utama Setelan yang ringkas (9 kategori datar sejajar) beserta sub-halaman khusus (`Tampilan & tema`, `Widget & notifikasi` dengan studio widget layar penuh dan bilah segmen berkontras tinggi, `Audio & equalizer`, `Pemutaran`, `Lirik & terjemahan`, `Offline & penyimpanan`, `Koneksi & sosial`, `Bahasa & jaringan`, dan `Tentang D'Music`).

## [v0.4.3] - 2026-12-22

### Fitur baru
- **Widget Layar Utama (4 model + kustomisasi live):** Menambahkan 3 widget Android asli (`D'Music Kartu 4x2`, `D'Music Ringkas 4x1`, `D'Music Vinyl 2x2`) beserta studio kustomisasi di **Setelan › Widget Layar Utama** dengan 4 gaya (**Kartu Album**, **Kapsul Ringkas**, **Piringan Vinyl**, **Poster Penuh**), 4 mode permukaan (**Warna Sampul**, **Gelap Grafit**, **Terang Kertas**, **Transparan**), 3 bentuk sudut, tombol favorit opsional, kontrol Putar/Jeda/Berikutnya/Sebelumnya, dan pemasangan 1 ketuk ke layar utama.

### Perbaikan tampilan & bug
- **Desain ulang Setelan dan seluruh dialognya:** Mengganti sakelar besar bawaan Material, slider tebal, tombol dengan bingkai kasar, dan kolom input lama dengan kontrol studio D'Music (`DMusicToggle` 44x24dp, `DMusicSlider`, tombol utama/sekunder berkontras otomatis untuk sampul warna terang seperti kuning/hijau muda, kolom input rata, serta kartu pintasan 2x2 di bagian atas Setelan). Pratinjau di dialog Notifikasi Media kini juga menampilkan lagu aktif beserta sampul aslinya.
- **Perbaikan bug Discord 401 saat login:** Layar login WebView Discord kini memverifikasi setiap token kandidat secara langsung ke `GET /api/v9/users/@me` dan hanya menerima sesi berstatus HTTP 200 (mengabaikan token lama/401 yang tertinggal di WebView), mendukung pembacaan akun multi-sesi (`tokens`), membersihkan penyimpanan khusus `discord.com` saat login ulang tanpa mengganggu akun Google/YouTube Music, serta menampilkan tombol 1 ketuk **Masuk Ulang Discord** saat sesi kedaluwarsa.

## [v0.4.2] - 2026-12-21

### Perbaikan kritis & audit menyeluruh
- **Discord Rich Presence stabil & tidak macet "Menghubungkan...":** Memisahkan `OkHttpClient` WebSocket dengan `callTimeout = 0`, `readTimeout = 0`, dan `pingInterval = 25s`; memvalidasi token via `GET /api/v9/users/@me` sebelum membuka Gateway; menambahkan `onClosing`, generation guard (`AtomicLong`), watchdog handshake 15 detik, parsing ringan untuk payload `READY` besar, pembersihan WebStorage Discord lama sebelum login ulang (tanpa mengganggu login Google), serta kartu pratinjau lagu aktif sungguhan.
- **Sampul album & subjudul notifikasi langsung berubah live:** Memperbarui `MediaItem` secara in-place melalui `exo.replaceMediaItem(...)` (tanpa memutus audio), mengirim `onEvents(EVENT_MEDIA_METADATA_CHANGED)` + `onUpdateNotification` ke Media3, mengganti kompresi ke JPEG ringkas `384x384` dengan bingkai jelas di One UI, dan mereset metadata notifikasi tiap pindah lagu agar sampul lagu lama tidak tersisa.
- **Tombol "Tutup" di notifikasi tidak lagi merusak pemutaran:** Melepas `MediaController` yang terputus saat service berhenti dan menjaga `ensureServiceStarted` dengan `serviceConnectJob` agar pemutaran berikutnya langsung hidup kembali.
- **Listen Together (Jam), Auto-Updater, Podcast & Unduhan Offline:** Memindahkan callback sinkronisasi Jam Guest ke `Dispatchers.Main.immediate`, menghapus batas `callTimeout(10s)` pada unduhan APK Auto-Updater dan `callTimeout(9s)` pada fallback stream/Podcast, memblokir penyimpanan manifest HLS `.m3u8` ke `.m4a` dengan TTL 5 menit untuk `preferVisionOsHls`, mengunduh audio YouTube dalam chunk 512 KB, memakai sampul lokal di Mode Offline, dan memuat lanjutan halaman playlist (>100 lagu) serta seluruh daftar Upload/Musik Lokal di Koleksi.
- **Tema kustom, Mode Terang & kualitas UI:** Menjaga warna tema kustom/komunitas agar tidak tertimpa merah default, memperbaiki kontras teks Mode Terang di panel Terkait/Antrean/Komentar & dialog, menyinkronkan offset lirik saat menonton MV (`videoOffsetMs`), mencegah Crossfade melewati Sleep Timer akhir lagu, memperbaiki seekbar yang terkunci saat drag dibatalkan, menambahkan scroll pada dialog 10-Band EQ, `BackHandler` di Fullscreen Karaoke, dan permintaan izin `POST_NOTIFICATIONS` di Android 13–15.

## [v0.4.1] - 2026-12-21

### Perbaikan bug & performa
- **Romanji & terjemahan cepat tanpa kena limit 429:** Menambahkan endpoint `AndroidTranslate (client=at)` yang mengambil terjemahan sekaligus Romanji dalam 1 permintaan paralel dengan `Unison /translate`, pembaruan UI bertahap (muncul begitu hasil tercepat masuk), romanisasi lokal instan (Hangul, Kana, Sirilik, Arab, Thai), dan cache disk LRU 28 hari (`0 ms` saat lagu diputar ulang).
- **Kenali Lagu (Shazam) berfungsi penuh:** Memindahkan proses FFT & HTTP Shazam ke coroutine terpisah agar perekaman `AudioRecord` tidak lagi overflow/memotong audio di detik ke-4 & ke-8, memakai sumber mikrofon `VOICE_RECOGNITION` (fallback `MIC`/`UNPROCESSED`) dengan dukungan fallback `48 kHz -> 16 kHz`, normalisasi gain otomatis untuk musik ruangan, serta diagnostik error yang jelas.
- **Menu login Discord terbuka mulus:** Memindahkan layar login Discord WebView keluar dari dialog pengaturan (menghilangkan bug dialog bersarang di Android), menambahkan `CookieManager`, `WebChromeClient` dengan bilah progres, pencegahan redirect `discord://`, dan penangkapan sesi otomatis dari header `Authorization` maupun `localStorage`.

## [v0.4.0] - 2026-12-21

### Fitur baru
- **Discord Rich Presence native Android:** Tampilkan status "Listening to D'Music" beserta sampul album, durasi berjalan, dan tombol tautan lagu di profil Discord lewat Gateway v10. Tersedia di **Setelan › Koneksi & sosial › Discord Rich Presence** dengan login WebView bawaan maupun input token manual.
- **Gestur geser di mini-player:** Geser ke kiri pada mini-player bawah untuk lanjut ke lagu berikutnya, atau geser ke kanan untuk kembali ke lagu sebelumnya, lengkap dengan umpan balik haptik dan indikator arah.
- **Pemilih resolusi video langsung:** Ganti kualitas video secara langsung (`Auto`, `1080p`, `720p`, `480p`, `360p`, `240p`) saat memutar Official Music Video.
- **Info lagu & halaman artis/album:** Ketuk ikon info di Now Playing untuk melihat bitrate, codec, loudness, ID video, dan tautan langsung ke halaman artis maupun album.
- **Tab Komentar & Terkait + sinkronisasi Jam Host:** Menambahkan panel Komentar dan Lagu Terkait di Now Playing, serta menyambungkan sinkronisasi host dan perpindahan lagu otomatis tamu pada Listen Together (Jam).

### Perbaikan bug & performa
- **Performa stabil untuk sesi putar panjang:** Memisahkan koneksi OkHttp ke 3 pool terpisah (interaktif, sampul gambar, dan latar belakang), mengganti request blocking dengan `executeCancellable`, menambahkan circuit breaker per layanan terjemahan, serta membatasi permintaan MyMemory agar sesi panjang tidak lagi memperlambat pencarian, terjemahan, atau perpindahan lagu.
- **Perbaikan penuh 10-Band Equalizer:** Memperbaiki bug pemisah desimal koma pada bahasa Indonesia (`id_ID`) yang sebelumnya mereset semua band kembali ke `0.0dB`, menambahkan pratinjau DSP 0ms saat slider digeser, merapikan ukuran dialog agar slider mudah digeser, dan menyetel headroom agar perubahan bass/vokal/treble terdengar jelas.
- **Sampul album anti-kosong saat otomatis ganti lagu:** Menghubungkan Coil 3 ke `SingletonImageLoader` dengan pool HTTP khusus (keep-alive 30 detik, HTTP/2 ping 15 detik, dan fallback DoH), menyatukan ukuran cache `544px`, preload sampul lagu saat ini dan berikutnya, serta auto-retry dengan fallback `i.ytimg.com`.
- **Pencarian akurat & anti-timeout:** Memperbaiki peringkat pencarian agar versi resmi/studio muncul di hasil teratas (seperti *Sesi Potret* oleh eńau & Ari Lesmana) dan mengurangi retry berlebihan agar hasil muncul di bawah 1 detik.
- **Anti-macet saat ganti lagu cepat:** Menambahkan `playbackGeneration`, penghentian `ExoPlayer` instan, dan pembatalan OkHttp `Call` aktif di `ChunkedStreamDataSource` agar tombol putar tidak lagi berputar terus saat pindah lagu.
- **Perbaikan kontras & UI:** Memperbaiki kontras teks banner Beranda di mode Terang, deduplikasi pembaruan layout `MediaSession`, dan merapikan struktur paket kode ke `com.dmusic.app`.

## [v0.3.2-beta] - 2026-12-21

### Identitas visual & kepatuhan open-source
- Mengganti seluruh ikon launcher, badge notifikasi minimalis, dan ikon README dengan emblem orisinal D'Music (gelombang harmonik + lengkung huruf D, gradien merah studio) bebas tepi hitam pada ikon adaptif Samsung One UI.
- Mengganti pilihan `LogoStyle` menjadi 3 gaya orisinal: **D'Music Wave**, **D'Music Vinyl**, dan **D'Music Minimal**.
- Menambahkan disclaimer non-afiliasi di aplikasi & README, `PRIVACY.md`, dan `NOTICE.md`.

## [v0.3.1-beta] - 2026-12-21

### Optimasi performa
- Memisahkan aliran `positionMs` (30Hz) dari `PlaybackUiState` global sehingga halaman Beranda, Jelajah, Cari, Koleksi, dan Setelan tidak lagi mengalami recomposition 30x/detik saat musik diputar.
- Mengoptimalkan backdrop animasi dengan `Modifier.drawWithCache` dan caching `ShaderBrush`, serta caching cover tema di Setelan.

### Perbaikan bug
- Menghapus lagu offline di aplikasi kini otomatis ikut menghapus file fisiknya di `Music/D'Music` maupun folder kustom SAF.
- Histori pemutaran & statistik lokal kini tersimpan lewat checkpoint otomatis tiap 15 detik dan backup/restore di `Download/DMusic/dmusic_history_backup.json`.

## [v0.3-beta] - 2026-12-21

### Fitur baru
- Notifikasi toast kapsul untuk aksi unduhan, favorit, antrean, tema, folder unduhan, dan sinkronisasi lirik.
- Pemilih folder unduhan kustom di **Setelan › Offline & penyimpanan › Folder hasil unduhan**.
- Riwayat pencarian dengan peringkat studio Original terpopuler di atas remix/cover.
- Smart Autoplay yang memadukan radio kontekstual dengan histori lokal tanpa pengulangan.

### Perbaikan bug
- Dukungan penuh episode & acara Podcast (`MPSP...`).
- Menghapus ruang kosong berlebih di akhir scroll layar utama.
- Ringkasan changelog lokal dan perbandingan semver Auto-Updater.

## [v0.2-beta] - 2026-12-21

### Fitur baru
- 30 tema visual dengan palet, permukaan, radius, backdrop, dan 7 gaya bingkai sampul berbeda.
- Kustomisasi notifikasi media (2 tombol tambahan, 5 gaya sampul, 3 format subjudul).
- Tombol cepat **Sync** saat lirik di-scroll manual.
- Penyimpanan APK pembaruan ke `Download/DMusic/` tanpa mengunduh ulang file yang sama.

### Perbaikan bug
- Deteksi pembaruan berjalan setiap kali aplikasi dibuka atau kembali aktif (`ON_RESUME`).
- Catatan pembaruan dirender bersih tanpa tanda markdown mentah.
- Posisi auto-scroll lirik distabilkan di ~30% dari atas layar.
- Pengecekan izin pasang aplikasi dan deteksi konflik tanda tangan APK.

## [v0.1.1-beta] - 2026-12-21

### Fitur & perbaikan
- Menyeragamkan signing key antara build lokal dan GitHub Actions agar pembaruan otomatis tidak logout akun Google.
- Menambahkan tombol buka detail rilis GitHub di dialog pembaruan otomatis.

## [v0.1-beta] - 2026-12-21

Rilis beta publik pertama D'Music untuk Android.

- Pemutar musik native Media3 ExoPlayer dengan streaming Opus 48 kHz dan dukungan 256 kbps untuk akun YouTube Premium.
- 30 tema visual, 4 mode tampilan (Sistem, Gelap, Terang, Ikuti Lagu), 10 font terpisah untuk UI dan lirik, banner Beranda kustom, 4 gaya Wave Seekbar, dan 5 gaya visualizer.
- Lirik karaoke sinkron dari Better Lyrics, Unison, LRCLib, dan YouTube Music lengkap dengan mode layar penuh, Romanji, dan terjemahan 38 bahasa.
- Mode Official Music Video (`MUSIC_VIDEO_TYPE_OMV`), pengelola unduhan offline + lirik offline, 10-Band Equalizer, Studio Hi-Fi Enhancer, Crossfade, `-14 LUFS`, Skip Silence, SponsorBlock, Custom Sleep Timer, dan Auto-Updater GitHub.

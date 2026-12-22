## D'Music v0.6.1

Pembaruan polesan visual & perbaikan **9 bug kritis** hasil audit menyeluruh setelah rilis `v0.6.0`: merombak bilah ikon bawah Now Playing agar melayang bersih tanpa kotak, mengunci seluruh **33 modal** agar hanya bisa ditutup lewat tombol **`X`**, serta memperbaiki sejumlah bug penting pada Kartu Kutipan Lirik, pencarian nyanyi Android 11–15, Auto-EQ Bluetooth, Dynamic Island, dan Mode Berkendara.

### Perubahan utama

#### Polesan UI Pemutar & Penguncian Seluruh Modal
- **Ikon Bawah Now Playing Tanpa Kotak (Frameless Studio Bar):** Menghapus seluruh kotak & bingkai pada 5 tombol bawah pemutar (**Lirik**, **Mini**, **Kartu**, **Antrean**, **Lainnya `···`**) agar tampil lega, bersih, dan menyatu dengan latar album — dilengkapi efek tekan pegas taktil, lencana jumlah antrean kecil di sudut ikon, serta garis titik indikator halus di bawah ikon aktif.
- **Seluruh 33 Modal Hanya Bisa Ditutup Lewat Tombol `X`:** Menetapkan `dismissOnClickOutside = false` di semua dialog (Equalizer, Sleep Timer, Info Lagu, Pilih Font, Lirik Mini, Kartu Lirik, Kontrol Pemutar, Pembaruan, Pengaturan, Konfirmasi, dll.) sehingga ketukan di luar jendela modal tidak lagi menutup modal secara tidak sengaja.

#### Perbaikan 9 Bug Kritis Hasil Audit Mendalam
- **Fix Crash *FileProvider* Saat Membagikan Kartu Kutipan Lirik:** Menambahkan `<cache-path name="shared_cards" path="shared_cards/" />` pada `file_paths.xml` yang sebelumnya memicu `IllegalArgumentException` saat menekan **Bagikan**, meluncurkan chooser pada `Dispatchers.Main`, membersihkan berkas PNG sementara lama, dan mengamankan `bitmap.recycle()` dengan `try/finally`.
- **Fix Pencarian Nyanyi/Senandung Diblokir di Android 11–15:** Menambahkan `<queries>` untuk `android.speech.RecognitionService` pada `AndroidManifest.xml` agar `SpeechRecognizer` tertanam D'Music dikenali dengan benar oleh sistem.
- **Fix Race Condition Simpan Profil EQ Bluetooth:** Menekan **Simpan** di dialog 10-Band Equalizer kini meneruskan langsung status aktif, nama preset, dan 10 nilai fader terbaru secara atomik sehingga profil perangkat Bluetooth tidak lagi menyimpan nilai EQ lama.
- **Fix Kalibrasi Fader Vertikal 10-Band EQ:** Menyesuaikan offset padding `10dp` pada perhitungan posisi sentuhan & seretan sehingga tombol fader mengikuti ujung jari 1:1 dari `-12 dB` hingga `+12 dB`.
- **Fix State Basi Gestur Ketuk Ganda & Status Bar di Mode Berkendara (*Car Mode*):** Menggunakan `rememberUpdatedState` agar label *"Diputar"* / *"Dijeda"* pada ketuk ganda selalu akurat setiap kali ditekan, serta memperbaiki warna ikon status bar yang sebelumnya gelap saat Car Mode dibuka dari Mode Terang.
- **Fix Sinkronisasi Offset Lirik Global & Sampul Album di Dynamic Island:** Dynamic Island kini mengikuti pengaturan offset lirik global (`settings.lyricOffsetMs`) bila lagu tidak memiliki offset khusus, serta menyimpan bitmap sampul terakhir agar foto album tidak pernah tertahan di ikon bawaan saat overlay baru tampil.
- **Fix Ruang Kosong Lirik Mini:** Sampul album tetap berukuran penuh jika seluruh lapisan teks Lirik Mini (*Asli*, *Romanisasi*, *Terjemahan*) sedang dimatikan.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** atau **Unduh di Latar** di dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.6.1.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

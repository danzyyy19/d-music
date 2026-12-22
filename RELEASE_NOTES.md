## D'Music v0.6.0

Rilis besar yang merombak total antarmuka pemutar dan seluruh dialog menjadi gaya studio bersih selaras tema (bebas tampilan *AI slop*), menambahkan **Dynamic Island Lirik**, **Kartu Kutipan Lirik**, **Profil EQ Otomatis per Perangkat Bluetooth**, **Cadangkan & Pulihkan `.json`**, **Mode Berkendara (Car Mode)**, serta peningkatan menyeluruh pada Karaoke 3-Band, pencarian nyanyi langsung di dalam aplikasi, dan unduhan pembaruan di latar belakang.

### Perubahan utama

#### Desain Ulang Pemutar & Seluruh Modal (Studio Craft — Zero AI Slop)
- **Dock Bawah Now Playing Lebih Bersih (5 Tombol + Menu `···`):** Mengganti 12 tombol kecil berjejal di bawah pemutar menjadi 5 tombol simetris (**Lirik**, **Mini**, **Kartu**, **Antrean**, **Lainnya `···`**) dengan panel **Kontrol & Alat Pemutar** yang mengelompokkan EQ, Kecepatan/Pitch/Karaoke, Timer Tidur, Loop A-B, Car Mode, Dynamic Island, dan pengaturan lainnya secara rapi.
- **Sampul Album Tidak Pernah Bergeser Saat Lirik Mini Aktif:** Area Lirik Mini transparan kini menggunakan slot tinggi tetap (*fixed-height*) sehingga sampul album tetap diam stabil tidak bergeser naik-turun saat jumlah baris lirik berubah.
- **10-Band Equalizer Studio Baru:** Mengganti deretan slider horizontal lama dengan **grafik kurva frekuensi Cubic Bezier real-time**, **10 fader mixer vertikal** (`31Hz–16KHz`) yang langsung terlihat berdampingan, dan bilah profil perangkat Bluetooth aktif.
- **Sleep Timer Jam Analog Interaktif + Lencana Status Aktif:** Dial jam melingkar interaktif (`5–120 menit`) lengkap dengan jam berhenti otomatis, ditambah **lencana hitung mundur aktif** tepat di samping label `Opus` di bagian atas Now Playing.
- **Pemilih Font *Type Specimen*, Info Lagu *Liner-Notes*, & Tombol `X` di Semua Modal:** Pemilih font kini memiliki panggung pratinjau langsung judul & lirik sebelum diterapkan; **Info Lagu** tampil dengan hero sampul blur, spesifikasi audio ramah manusia, dan statistik putar pribadi lagu tersebut; setiap dialog dan banner error pemutar (termasuk notifikasi video musik tidak tersedia) kini memiliki tombol tutup **`X`**.

#### Fitur Baru Unggulan
- **Dynamic Island Lirik Mengambang:** Pil lirik elegan di dekat kamera depan yang tetap tampil saat berpindah aplikasi — ketuk untuk membuka kontrol putar (Sebelumnya / Putar-Jeda / Berikutnya) atau seret untuk mengatur posisi.
- **Kartu Kutipan Lirik (*Share Lyrics Card*):** Pilih 1–4 baris lirik favorit, pilih 4 tema editorial (*Warna Album*, *Obsidian*, *Editorial*, *Poster Blur*) dan rasio **Story 9:16** atau **Persegi 1:1**, lalu bagikan langsung ke WhatsApp Status / Instagram Story atau simpan ke Galeri (`1080px PNG`).
- **Profil Equalizer Otomatis per Perangkat Bluetooth:** Mendeteksi otomatis perangkat Bluetooth (TWS / audio mobil), headset kabel/USB, dan speaker HP tanpa izin tambahan — preset 10-Band EQ otomatis beralih begitu perangkat tersambung.
- **Mode Berkendara (*Car Mode*):** Tampilan kokpit kontras tinggi ramah malam dengan tombol ekstra besar (`104dp` Putar/Jeda) serta kontrol gestur layar penuh tanpa melihat layar (**Geser Kiri** = Berikutnya, **Geser Kanan** = Sebelumnya, **Ketuk Ganda** = Putar/Jeda) di Portrait maupun Landscape.
- **Cadangkan & Pulihkan Setelan + Playlist Lokal (`.json`):** Ekspor dan impor tema, EQ, profil Bluetooth, riwayat putar, offset lirik per lagu, serta metadata playlist lokal ke satu berkas `.json` di **Setelan › Offline & penyimpanan**.

#### Perbaikan Kritis & Peningkatan Kualitas
- **Karaoke 3-Band DSP & Cari Lewat Nyanyi 100% di Dalam Aplikasi:** Vocal isolator 3-band baru menjaga bass (`<150Hz`) dan kilau hi-hat (`>4.4kHz`) tetap utuh sambil meredam vokal utama secara nyata, ditambah bar kontrol Karaoke (`Vokal %` & `Pitch`) langsung di layar Lirik. Fitur Nyanyi & Senandung kini memakai pengenalan suara tertanam langsung di D'Music tanpa melempar ke aplikasi Google.
- **Unduh Pembaruan di Latar Belakang & Cek Real-Time Bebas HTTP Error:** Tombol **Unduh di Latar** memungkinkan dialog ditutup sementara unduhan APK terus berjalan dengan progres di notifikasi Android; pengecekan pembaruan memprioritaskan jalur web real-time bebas limit HTTP 401/403.
- **Urutan Rak Beranda Stabil, Total Jam Dengar & Prompt Mulai Ulang:** Memperbaiki bug posisi rak *"Dari koleksi Anda"* yang bertukar dengan *"Mix lagu"* saat klik Refresh; menampilkan **total jam & menit mendengarkan** (hari ini + total keseluruhan) di bawah sapaan Beranda & Koleksi; serta dialog **Mulai Ulang Aplikasi** otomatis saat mengganti bahasa atau memulihkan cadangan.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** atau **Unduh di Latar** di dialog pembaruan (atau lewat **Setelan › Tentang D'Music › Periksa pembaruan sekarang**).
- Atau unduh **`DMusic-v0.6.0.apk`** di bawah dan pasang langsung tanpa perlu uninstall.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

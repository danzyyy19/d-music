## D'Music v0.4.1

Pembaruan perbaikan langsung untuk keterlambatan terjemahan/Romanji lirik, fitur Kenali Lagu (Shazam), dan layar login Discord Rich Presence.

### Perbaikan di v0.4.1
- **Terjemahan & Romanji lirik instan dan tahan limit 429:** Menggunakan endpoint `AndroidTranslate (client=at)` secara paralel dengan `Unison /translate` sehingga terjemahan dan Romanji tetap berjalan cepat bahkan saat `translate.googleapis.com (gtx)` terkena HTTP 429. Dilengkapi romanisasi lokal instan di perangkat (Korea, Kana, Sirilik, Arab, Thai), pembaruan UI bertahap begitu hasil pertama tiba, serta cache disk 28 hari agar lagu yang sudah pernah diputar tampil seketika.
- **Kenali Lagu (Shazam) akurat & tidak memotong rekaman:** Proses ekstraksi sidik jari audio dan permintaan ke Shazam kini berjalan asinkron di coroutine terpisah sehingga buffer `AudioRecord` tidak lagi overflow. Mikrofon memakai `VOICE_RECOGNITION` (fallback `MIC` dan `UNPROCESSED`), mendukung fallback `48 kHz -> 16 kHz`, dan menormalkan volume otomatis untuk musik dari speaker ruangan.
- **Menu login Discord bisa dibuka & menangkap sesi otomatis:** Layar login Discord kini dibuka sebagai dialog layar penuh terpisah (tidak lagi bersarang di dalam dialog pengaturan), dilengkapi `CookieManager`, progres pemuatan, pencegahan redirect ke aplikasi `discord://`, tombol `Ambil Sesi`, dan penangkapan token otomatis dari header `Authorization` segera setelah login berhasil.

### Cara memperbarui
- Buka **D'Music** lalu ketuk **Unduh & Pasang** di dialog pembaruan (atau lewat **Setelan › Tentang & pembaruan › Periksa pembaruan sekarang**). Pembaruan memakai signing key yang sama sehingga tidak perlu uninstall dan akun Google tetap masuk.
- Atau unduh **`DMusic-v0.4.1.apk`** secara manual di bawah ini.

<sub>Copyright 2026 danzyyy · GPL-3.0 · [Saweria](https://saweria.co/danzyyy19)</sub>

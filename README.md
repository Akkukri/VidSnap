# VidSnap

**Aplikasi Android untuk mengunduh video dan foto** dari YouTube, Facebook, Instagram, dan TikTok.
Tampilan dibuat dengan **Kotlin (Jetpack Compose)**, sedangkan logika download memakai **Python (yt-dlp)** lewat Chaquopy.

> Proyek tugas UAS. Dibuat untuk belajar, bukan untuk dipublikasikan di toko aplikasi.
> Versi Windows (Python + PySide6) direncanakan menyusul.

---

## Fitur

- **Tempel link, langsung dikenali.** Aplikasi mendeteksi platform dari link, dan ada tombol *Paste* untuk mengambil link dari clipboard.
- **Tiga mode download** (pilih satu):
  - **Auto**: video dan audio digabung dalam satu file `.mp4`.
  - **Audio**: hanya audio (`.mp3`, atau `.m4a` bila FFmpeg tidak punya encoder MP3).
  - **Mute**: hanya video, tanpa suara.
- **YouTube:** pratinjau thumbnail dan info video, pilihan resolusi dengan perkiraan ukuran file, serta **trimming** (jam:menit:detik mulai dan akhir) yang hanya aktif jika kotaknya dicentang.
- **Trimming sebagian.** Hanya bagian yang dipotong yang diunduh, bukan video penuh (lihat [Cara kerja](#cara-kerja)). Jika gagal, aplikasi otomatis mengunduh penuh lalu memotong.
- **Facebook, Instagram, TikTok:** link yang ditempel langsung masuk antrean download.
- **Antrean dan riwayat:** progress, kecepatan, sisa waktu, tombol batal, retry untuk yang gagal, dan riwayat yang tersimpan.
- Hasil disimpan di folder **Downloads/VidSnap** pada perangkat.

## Tampilan

Desain dibuat di Figma untuk layar Pixel 1080 × 2400 px: halaman Home, halaman YouTube, serta halaman Downloads (In Progress dan History).

<!-- Tambahkan screenshot di folder docs/screenshots lalu hapus tanda komentar:
| Home | YouTube | Downloads |
|---|---|---|
| ![Home](docs/screenshots/home.png) | ![YouTube](docs/screenshots/youtube.png) | ![Downloads](docs/screenshots/downloads.png) |
-->

## Teknologi

| Bagian | Yang dipakai |
|---|---|
| Tampilan | Kotlin, Jetpack Compose, Material 3, Coil |
| Logika download | Python 3.11 lewat [Chaquopy](https://chaquo.com/chaquopy/) |
| Pengunduh | [yt-dlp](https://github.com/yt-dlp/yt-dlp) |
| Penggabung, pemotong, konverter | [FFmpeg](https://ffmpeg.org/) |

Pembagian tugas: **Kotlin untuk tampilan, Python untuk logika download.**

## Struktur proyek

```
app/src/main/
├── java/com/example/vidsnap/
│   ├── MainActivity.kt        # menyalakan Python dan navigasi layar
│   ├── AppViewModel.kt        # alur aplikasi (link -> platform -> YouTube / auto-download)
│   ├── data/                  # model, penghubung ke Python, antrean dan riwayat, penyimpan file
│   └── ui/                    # tema, komponen, dan layar (Home, YouTube, Downloads)
├── python/
│   ├── downloader.py          # logika utama: info video, resolusi, mode, trimming
│   └── bridge.py              # jembatan Kotlin <-> Python (hasil JSON, progress, batal)
├── jniLibs/                   # (tidak disertakan) FFmpeg untuk Android
└── res/                       # logo platform, ikon aplikasi
```

## Menjalankan

1. Pasang **Android Studio** dan **Python 3.11** di PC (Python dipakai Chaquopy saat build).
2. Buka folder proyek ini di Android Studio dan tunggu Gradle Sync selesai (butuh internet).
3. Jika Python tidak ditemukan, isi `buildPython("...python.exe")` di `app/build.gradle.kts`.
4. Jalankan di emulator **x86_64** (misalnya Pixel 1080 × 2400) atau HP Android (arm64).

Versi yang dipakai (sengaja satu paket yang saling cocok): **AGP 8.5.2, Kotlin 1.9.24, Chaquopy 15.0.1**, minSdk 29.
Jangan upgrade tanpa memeriksa kompatibilitas Chaquopy.

> Catatan: Python versi terbaru di PC (mis. 3.15) tidak cocok untuk Chaquopy. Pakai Python 3.11.

### FFmpeg (langkah manual)

File FFmpeg **tidak disertakan** di repositori ini. Tanpa FFmpeg, aplikasi tetap berjalan dalam mode terbatas
(layar YouTube menampilkan peringatan): Auto dibatasi ke satu file (± 360p), trimming dan konversi audio tidak tersedia.

Untuk mengaktifkannya, siapkan build FFmpeg untuk Android (arm64-v8a dan x86_64), lalu taruh di
`app/src/main/jniLibs/<abi>/` dengan nama:

- `ffmpeg` menjadi `libffmpeg.so`
- `ffprobe` menjadi `libffprobe.so`
- `libavcodec.so`, `libavformat.so`, `libavutil.so`, `libavfilter.so`, `libavdevice.so`,
  `libpostproc.so`, `libswresample.so`, `libswscale.so` tetap bernama sama

Lalu **Build -> Clean Project**, **Assemble Project**, dan hapus aplikasi lama dari emulator sebelum menjalankan lagi.

## Cara kerja

```
Tempel link -> detect_platform
   |- YouTube   -> ambil info video -> pilih mode/resolusi/trimming -> Download
   |- TikTok / Facebook / Instagram -> langsung masuk antrean
                               |
                     antrean (maks. 2 download bersamaan)
                               |
                  downloader.py -> yt-dlp -> FFmpeg
                               |
                  Downloads/VidSnap -> Riwayat
```

**Trimming sebagian.** Build FFmpeg di Android yang dipakai proyek ini tidak punya protokol `https`, hanya `http`.
Karena itu, Python menjalankan server kecil di dalam perangkat (`127.0.0.1`) yang meneruskan permintaan rentang
(HTTP Range) ke server asli. FFmpeg membaca dari server kecil itu lewat `http`, sehingga hanya bagian yang
dipotong yang terunduh.

## Status pengujian

| Bagian | Status |
|---|---|
| Download TikTok di emulator | Sudah diuji, berhasil |
| Pemuatan FFmpeg di emulator (`LD_LIBRARY_PATH`) | Berhasil dijalankan |
| Download dan trimming YouTube, Facebook, Instagram | Belum dikonfirmasi |
| Trimming sebagian | Diuji dengan server tiruan di PC, belum dengan YouTube sungguhan |

## Batasan yang diketahui

- **YouTube** membutuhkan runtime JavaScript untuk yt-dlp (di PC dipakai Node.js), yang belum tersedia di Android. Jika gagal, uji TikTok lebih dulu.
- **Foto Instagram** dan konten privat tidak dijamin berhasil (butuh login/cookies).
- **Titik awal klip** bisa mundur beberapa detik ke keyframe terdekat, karena pemotongan dilakukan tanpa re-encode.
- **Audio berformat `.m4a`** jika build FFmpeg tidak punya encoder MP3.
- Download berjalan selama aplikasi terbuka (belum memakai Foreground Service).

## Peringatan

Aplikasi ini dibuat **hanya untuk tujuan belajar dan penggunaan pribadi**.
Unduh hanya konten yang kamu miliki atau yang diizinkan untuk diunduh. Patuhi hak cipta dan ketentuan layanan
masing-masing platform. Pengembang tidak bertanggung jawab atas penyalahgunaan aplikasi ini.
Aplikasi pengunduh YouTube tidak diperbolehkan di Google Play, sehingga proyek ini tidak untuk dipublikasikan di sana.

## Kredit

[yt-dlp](https://github.com/yt-dlp/yt-dlp) · [FFmpeg](https://ffmpeg.org/) ·
[Chaquopy](https://chaquo.com/chaquopy/)

Logo YouTube, Facebook, Instagram, dan TikTok adalah milik masing-masing pemiliknya dan dipakai hanya sebagai
penanda platform.

## Lisensi

MIT License

Copyright (c) 2026 Akkukri

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE.

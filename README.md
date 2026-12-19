# VidSnap – Video & Photo Downloader (Android Studio + Kotlin + Python)

Pembagian tugas (sesuai arahan dosen):
- **Kotlin (Jetpack Compose)** → seluruh tampilan, mengikuti desain Figma (ukuran 1080 × 2400, Pixel).
- **Python (yt-dlp, lewat Chaquopy)** → seluruh logika download.

## Cara membuka
1. Android Studio → **Open** → pilih folder `VidSnap` ini → tunggu Gradle Sync selesai (butuh internet).
2. Pastikan **Python 3.8+ terpasang di PC** (dibutuhkan Chaquopy saat build).
   Jika sync gagal karena Python tidak ditemukan, buka `app/build.gradle.kts` dan aktifkan baris `buildPython(...)`.
3. Buat emulator **Pixel (1080 × 2400)** lalu **Run**.
4. Link akan disimpan ke `Downloads/VidSnap` di perangkat (lihat lewat app Files di emulator).

> Jangan meng-upgrade AGP / Kotlin saat Android Studio menawarkan update. Chaquopy 15.0.1 dipasangkan
> dengan AGP 8.5.2 dan Kotlin 1.9.24. Jika ingin upgrade, cek dulu kompatibilitasnya di chaquo.com/chaquopy/doc.

## Struktur
```
app/src/main/
├── python/
│   ├── downloader.py   ← logika utama (yt-dlp): info video, resolusi, auto/audio/mute, trimming
│   └── bridge.py       ← jembatan Kotlin ↔ Python (hasil dalam JSON, progress, batal)
├── java/com/example/vidsnap/
│   ├── MainActivity.kt         ← menyalakan Python + navigasi layar
│   ├── AppViewModel.kt         ← alur aplikasi (link → platform → YouTube / auto-download)
│   ├── data/                   ← Models, PythonBridge, DownloadRepository (antrean+riwayat), FileSaver
│   └── ui/{theme,components,screens}/  ← Home, YouTube, Downloads (sesuai Figma)
└── res/drawable-nodpi/logo_*.png       ← logo YouTube, Facebook, Instagram, TikTok
```

## Alur aplikasi
- Paste link di Home → `detect_platform`:
  - **YouTube** → halaman YouTube (thumbnail, resolusi, mode, trimming, tombol Download).
  - **Facebook / Instagram / TikTok** → langsung masuk antrean download sesuai mode yang dipilih.
- Ikon download di kanan atas → halaman Downloads (In Progress & History).

## FFmpeg (langkah manual, opsional tapi penting)
Mode **Auto** kualitas tinggi (gabung video+audio), **MP3**, **Mute** untuk sumber tertentu, dan **trimming**
membutuhkan FFmpeg. FFmpeg di PC **tidak** terbaca oleh emulator, jadi harus ada di dalam aplikasi:
1. Siapkan binary FFmpeg untuk Android (arm64-v8a dan x86_64), beri nama `libffmpeg.so`.
2. Taruh di `app/src/main/jniLibs/arm64-v8a/libffmpeg.so` dan `app/src/main/jniLibs/x86_64/libffmpeg.so`.
3. Build ulang. Aplikasi otomatis memakainya.

Tanpa FFmpeg aplikasi tetap jalan dengan mode terbatas (muncul peringatan di halaman YouTube):
Auto = satu file progresif (± 360p), Audio = m4a tanpa konversi, trimming tidak tersedia.

## Batasan yang perlu diketahui
- YouTube butuh runtime JavaScript untuk `yt-dlp`. Di PC dipakai Node.js; di Android belum ada.
  **Uji TikTok dulu, baru YouTube.** Jika YouTube gagal di emulator, kirim pesan errornya.
- Download berjalan selama aplikasi terbuka (belum memakai Foreground Service).
- Foto Instagram dan konten privat tidak dijamin (butuh cookies login).

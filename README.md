# ImScan — Pemindai Dokumen Profesional untuk Android

**© iman.mn_** · Package: `com.imanmn.imscan`

ImScan adalah aplikasi pemindai dokumen Android berbasis **Kotlin + Jetpack Compose + CameraX** dengan mesin pemrosesan citra lokal (*100% on-device*, tanpa ketergantungan cloud atau library native berat) dan desain antarmuka bergaya **Editorial Paper & Ink** (kertas arsip hangat `#F7F5F0`, tinta karbon `#181715`, aksen vermilion `#C83E2B`, dan metadata monospace).

---

## Fitur Utama

1. **Dua Sumber Pemindaian (Kamera & Galeri)**
   - **Pindai Kamera Langsung (CameraX)**: Mendukung mode **1 Halaman** maupun **Batch** (banyak halaman sekaligus), panduan grid rule-of-thirds, bingkai sudut kertas, dan kontrol flash (`Auto` / `Nyala` / `Mati`).
   - **Impor dari Galeri**: Mendukung pemilihan 1 atau hingga 20 foto/gambar sekaligus melalui Android Photo Picker dengan koreksi rotasi EXIF otomatis.

2. **Deteksi Sudut Otomatis & Pelurusan Perspektif 4 Sudut**
   - `EdgeDetector` mendeteksi tepi kertas secara otomatis dengan analisis gradien Sobel.
   - `CropScreen` menyediakan 4 titik sudut yang bisa digeser presisi lengkap dengan **kaca pembesar (loupe) 2.5×** saat jari menggeser sudut.
   - `PerspectiveTransformer` meluruskan foto miring menggunakan **Homography 3×3 + Bilinear Interpolation**.

3. **Studio Kejernihan Real-Time (`DocumentEnhancer`)**
   - Menggunakan **2D Integral Image (Summed-Area Table)** berkecepatan tinggi untuk meratakan pencahayaan, menghapus bayangan lampu/tangan, dan memutihkan kertas yang kekuningan secara lokal.
   - **5 Preset Kurasi**:
     - **Jernih Pro** *(Default)*: Menghapus bayangan, memutihkan latar, mempertahankan warna stempel/tanda tangan, serta menajamkan teks dengan *3×3 Unsharp Mask*.
     - **Dokumen H/P**: Thresholding adaptif halus bergaya *flatbed scanner* (latar putih bersih, teks hitam pekat).
     - **Abu-abu Cetak**: Kontras cetak halus untuk struk, faktur, dan kontrak.
     - **Warna Cerah**: Keseimbangan putih & saturasi untuk KTP, ijazah, dan brosur berwarna.
     - **Asli**: Hanya diluruskan tanpa filter warna.
   - Dilengkapi slider **Atur Manual** (*Putihkan Latar*, *Ketajaman Teks*, *Kontras*, *Kecerahan*) serta tombol **Bandingkan Asli** (*Before/After*).

4. **Manajemen Multi-Halaman & Arsip Lokal**
   - Tambah halaman baru ke dokumen lama (dari Kamera atau Galeri), urutkan ulang halaman, edit ulang sudut/filter, beri kategori (`Kerja`, `Identitas`, `Struk`, `Arsip`), dan pencarian cepat.

5. **Ekspor Fleksibel: Dokumen PDF atau Gambar**
   - **Dokumen PDF**: Pilihan ukuran kertas **A4**, **F4 / Folio**, **Letter**, dan **Sesuai Gambar**, pilihan resolusi **300 DPI / 200 DPI / 120 DPI**, serta opsi margin rapi. Tersimpan langsung ke `Documents/ImScan/` atau langsung dibagikan via WhatsApp/Email/Drive.
   - **Gambar (JPG / PNG Lossless)**: Ekspor halaman tertentu atau semua halaman langsung ke Galeri (`Pictures/ImScan/`) atau bagikan langsung.

---

## Cara Build APK

### Opsi 1 — Otomatis via GitHub Actions (Disarankan)
1. Upload/push seluruh isi folder `imscan-android` ke repository GitHub Anda.
2. Buka tab **Actions** → pilih workflow **Build ImScan APK** (berjalan otomatis setiap `push`, atau klik **Run workflow**).
3. Setelah selesai (~2–3 menit), unduh artefak **ImScan-debug-apk** atau **ImScan-release-apk** dan instal di HP Android Anda.

### Opsi 2 — Lokal di Windows 11
- Buka folder `imscan-android` di **Android Studio**, tunggu Gradle sync selesai, lalu pilih **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
- Atau jalankan `build-apk.bat` jika Gradle 8.7 & Android SDK sudah terpasang di PATH.

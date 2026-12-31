# PRD — LUT Camera

> Status: Baseline Draft (grounded in current codebase `com.example.lutcamera` v1.0)
> Mode: `[MODE: ARCH]`

## 1. Ringkasan Produk
Aplikasi kamera Android native yang menerapkan **3D LUT (`.cube`) secara real-time** pada live preview dan menyimpan hasil foto JPEG ber-LUT ke galeri dengan pipeline warna OpenGL ES 3.0 yang identik antara preview dan capture.

## 2. Masalah & Tujuan
- **Masalah:** Kamera bawaan tidak mendukung import/kustomisasi 3D LUT `.cube` standar industri (Adobe/DaVinci Resolve). Aplikasi editing pasca-foto memutus pengalaman visual saat memotret.
- **Tujuan:**
  1. Live preview 3D LUT mulus (target GPU mid-range, mis. Adreno 616 / Realme XT).
  2. Parity warna 100% antara viewfinder dan JPEG tersimpan.
  3. Pengguna dapat memakai LUT bawaan, mengimpor `.cube`, atau meracik & menyimpan LUT kustom di perangkat (offline-first).

## 3. Target Pengguna
- Fotografer mobile / hobiis film analog yang membawa preset `.cube`.
- Kreator konten yang ingin *look* konsisten langsung dari kamera tanpa tahap editing tambahan.

## 4. Fitur Inti & Status Saat Ini

| ID | Fitur | Status Repo | Acceptance Criteria |
|----|-------|-------------|---------------------|
| F1 | Live Camera Preview + 3D LUT | Ada | Preview `GLSurfaceView` GLES 3.0 + `samplerExternalOES` + `sampler3D`, crop aspect ratio proporsional |
| F2 | Preset LUT Bawaan (10 `.cube`) | Ada | Dimuat dari `assets/luts/` (`analog_*`, `bw_contrast`, `cine_orange_teal`, `cool_teal`, `retro_*`, `warm_film`) + `Original` |
| F3 | Kontrol Intensitas LUT (0–100%) | Ada | Slider real-time (`mix(clamped, graded, uIntensity)`), tersembunyi saat `Original` |
| F4 | Capture JPEG Ber-LUT + EXIF | Ada | Capture via CameraX `MAXIMIZE_QUALITY`, koreksi rotasi EXIF, mirror kamera depan, simpan ke `Pictures/LUTCamera` |
| F5 | Import File `.cube` Eksternal | Ada | SAF `OpenDocument`, validasi `CubeParser`, simpan di `filesDir/luts/`, auto-select |
| F6 | In-App LUT Creator | Ada | 8 slider (`exposure`, `contrast`, `highlights`, `fade`, `saturation`, `temperature`, `tint`, `splitTone`), live preview `17³`, simpan ke `.cube` |
| F7 | Hapus Preset Kustom | Ada | Long-press chip preset non-built-in → dialog konfirmasi → hapus file & cache |
| F8 | Switch Kamera Depan/Belakang | Ada | Toggle `LENS_FACING_BACK` ↔ `LENS_FACING_FRONT` |

## 5. Gap & Kandidat Roadmap (Next Phase)
- **G1 — Test & Observability:** Belum ada unit test (`CubeParser`, `LutGenerator`), instrumented test, atau error state persisten.
- **G2 — Lifecycle & State Resilience:** State UI masih di `MainActivity` (`remember`), belum pakai `ViewModel` / `StateFlow` sehingga rawan hilang saat process death / config change.
- **G3 — UX Kamera Dasar:** Belum ada tap-to-focus/AE lock, pinch-to-zoom, flash toggle, grid, atau thumbnail preview foto terakhir.
- **G4 — Performance Creator & Capture:** `LutGenerator.buildCube()` saat drag slider berjalan sinkron di main thread (`onCreatorParamsChange`); `EglOffscreenProcessor` membuat ulang EGL context di setiap capture.
- **G5 — Export/Share `.cube`:** Belum ada export LUT kustom ke storage eksternal / ShareSheet.
- **G6 — Video & RAW:** Di luar scope v1.x (non-goal).

## 6. Non-Goals (Scope Guard)
- Tidak ada cloud sync, login, atau backend API.
- Tidak mendukung `LUT_1D_SIZE` (eksplisit ditolak di `CubeParser`).
- Tidak mendukung mode landscape (`screenOrientation="portrait"`).
- Tidak ada video recording ber-LUT pada fase ini.

## 7. Metrik Keberhasilan
- **Parity Visual:** Selisih shader preview vs offscreen = 0 (sama-sama `sampler3D` RGBA8 + formula `(clamped * (uLutSize - 1.0) + 0.5) / uLutSize`).
- **Keamanan Memori:** Zero crash OOM saat capture resolusi tinggi (fallback `inSampleSize = 2` aktif).
- **Validasi Import:** 100% file `.cube` invalid ditolak bersih tanpa meninggalkan file korup di `filesDir/luts/`.
- **Waktu Capture-to-Save (Target Next Phase):** < 1.5s pada mid-range device (foto 12MP).

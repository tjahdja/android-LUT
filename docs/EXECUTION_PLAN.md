# Execution Plan & Progress Tracker — LUT Camera

> Last Updated: 2026-12-31
> Mode: `[MODE: DEV]`
> Referensi: [IMPLEMENTATION_PLAN.md](file:///D:/experiment/LUT/docs/IMPLEMENTATION_PLAN.md)

## 1. Status Ringkas

| Fase | Judul | Status | Bukti / Catatan |
|------|-------|--------|-----------------|
| Phase 0 | Dokumentasi Arsitektur (`docs/`) | `PASS` | 6/6 file terbuat & non-empty |
| Phase 1 | Correctness & Perf Quick Wins | `BLOCKED` (code done, build unverified) | 3 file diubah (`+25/-9`), build macet karena env belum lengkap |
| Phase 2 | Unit Test Baseline (`CubeParser`, `LutGenerator`) | `PENDING` | Belum dimulai |
| Phase 3 | `CameraViewModel` + Async LUT Generator | `PENDING` | Belum dimulai |
| Phase 4 | Reusable Offscreen EGL & UX Enhancements | `PENDING` | Belum dimulai |

---

## 2. Yang Sudah Dikerjakan

### Phase 0 — Dokumentasi Arsitektur (`[MODE: ARCH]`) — `PASS`
Seluruh dokumen dibuat di folder `docs/` berbasis pembacaan langsung source code `com.example.lutcamera`:
1. [PRD.md](file:///D:/experiment/LUT/docs/PRD.md) (`3,970` bytes) — Ringkasan produk, 8 fitur inti + status repo, gap roadmap, non-goals, metrik.
2. [TRD.md](file:///D:/experiment/LUT/docs/TRD.md) (`6,530` bytes) — Stack, diagram komponen, kontrak shader & parity warna, error handling, 3 opsi arsitektur + rekomendasi Opsi C.
3. [APP_FLOW.md](file:///D:/experiment/LUT/docs/APP_FLOW.md) (`5,838` bytes) — Diagram navigasi, 6 user journey, state matrix.
4. [DESIGN_BRIEF.md](file:///D:/experiment/LUT/docs/DESIGN_BRIEF.md) (`4,068` bytes) — Design tokens (`#FFB74D`, dark studio UI), tipografi/geometri, struktur layar, aksesibilitas.
5. [BACKGROUND_SCHEMA.md](file:///D:/experiment/LUT/docs/BACKGROUND_SCHEMA.md) (`5,697` bytes) — Storage lokal, model `LutCube`/`LutPreset`/`LutParams`, format `.cube`, sequence diagram threading.
6. [IMPLEMENTATION_PLAN.md](file:///D:/experiment/LUT/docs/IMPLEMENTATION_PLAN.md) (`4,356` bytes) — Blast radius & rencana 4 fase + rollback + checklist release.

### Phase 1 — Correctness & Perf Quick Wins (`[MODE: DEV]`) — `BLOCKED` (Code Done)
Diff aktual: `3 files changed, 25 insertions(+), 9 deletions(-)` (belum di-commit, sesuai aturan No Git Commit).

| File | Perubahan | Masalah yang Ditutup |
|------|-----------|----------------------|
| [LutShaders.kt](file:///D:/experiment/LUT/app/src/main/java/com/example/lutcamera/gl/LutShaders.kt) | `lut.rgbData.position(0)` → `val bufferCopy = lut.rgbData.duplicate(); bufferCopy.position(0)` sebelum `glTexImage3D` | Race condition saat `GLPreview` dan `EglOffscreenProcessor` membaca `LutCube` yang sama |
| [MediaSaver.kt](file:///D:/experiment/LUT/app/src/main/java/com/example/lutcamera/media/MediaSaver.kt) | Format timestamp `yyyyMMdd_HHmmss` → `yyyyMMdd_HHmmss_SSS` | Bentrok nama file jika 2 capture terjadi dalam 1 detik dengan LUT yang sama |
| [LutRepository.kt](file:///D:/experiment/LUT/app/src/main/java/com/example/lutcamera/data/LutRepository.kt) | Ganti `ConcurrentHashMap` unbounded → `LinkedHashMap` access-order LRU (`maxCacheEntries = 10`) dengan helper `cacheGet`/`cachePut`/`cacheRemove` (`synchronized`) | Pertumbuhan memori cache tanpa batas saat import banyak `.cube` besar |

### Blocker Verifikasi Build Phase 1
Percobaan menjalankan `gradle.bat assembleDebug --offline --no-daemon` (dari cache `gradle-9.9.1`) macet tanpa output dan dibatalkan. Pemeriksaan environment:
- `local.properties`: **tidak ada** (`False`)
- `JAVA_HOME`: **kosong**
- `ANDROID_HOME`: **kosong**
- `ANDROID_SDK_ROOT`: **kosong**
- `gradlew.bat`: **tidak ada** di root repo

---

## 3. Checklist Eksekusi Berikutnya

### Unblock Build (Wajib sebelum lanjut verifikasi)
- [ ] Siapkan `local.properties` (isi `sdk.dir=...`) atau buka & sync project di Android Studio.
- [ ] Set `JAVA_HOME` (JDK 17) & `ANDROID_HOME` di environment shell jika ingin verifikasi via CLI.
- [ ] Jalankan build & verifikasi Phase 1:
  ```powershell
  gradle assembleDebug
  ```
- [ ] Jika sukses, ubah status Phase 1 di atas menjadi `PASS`.

### Phase 2 — Unit Test Baseline
- [ ] Tambah `testImplementation("junit:junit:4.13.2")` di `app/build.gradle.kts`.
- [ ] Buat `CubeParserTest` (parse valid `2³`, `DOMAIN_MIN/MAX`, reject `LUT_1D_SIZE`, count mismatch, size > 128).
- [ ] Buat `LutGeneratorTest` (`isIdentity`, round-trip `writeCube` → `CubeParser.parse`, clamp `[0, 1]`).
- [ ] Verifikasi: `gradle testDebugUnitTest`.

### Phase 3 — `CameraViewModel` + Async LUT Generator
- [ ] Buat `ui/CameraViewModel.kt` (`StateFlow<CameraUiState>`).
- [ ] Pindahkan `LutGenerator.buildCube()` dari main thread ke `Dispatchers.Default` dengan `conflate()` / `collectLatest`.
- [ ] Rapikan `MainActivity.kt` (hanya permission, SAF launcher, binding `CameraScreen`).
- [ ] Verifikasi: `gradle testDebugUnitTest assembleDebug` + uji drag slider & rotate/background.

### Phase 4 — Optimasi & UX (Opsional)
- [ ] Reusable `EGLContext` di worker thread khusus (`EglOffscreenProcessor`).
- [ ] Before/after press-and-hold preview.
- [ ] Badge pembeda preset custom vs built-in di `LazyRow`.
- [ ] Pindahkan hardcoded string ke `res/values/strings.xml`.
- [ ] Evaluasi `isMinifyEnabled = true` + ProGuard rules untuk release build.

---

## 4. Aturan Kerja & Rollback
- Tidak ada `git commit` / `git push` tanpa instruksi eksplisit.
- Setiap fase bersifat independen dan backward-compatible (format `.cube`, path `filesDir/luts/`, dan folder `Pictures/LUTCamera` tidak berubah).

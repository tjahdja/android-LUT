# Implementation Plan — LUT Camera (Next Phase)

> Status: Proposal Ready for `[MODE: DEV]`
> Mode: `[MODE: ARCH]` *(tanpa implementasi kode pada tahap ini)*

## 1. Tujuan Arsitektur
Meningkatkan stabilitas, performa, dan testability `LUTCamera` **tanpa** over-engineering:
1. Menutup risiko concurrency & main-thread jank.
2. Memisahkan state UI dari `MainActivity` ke `CameraViewModel`.
3. Membangun baseline test otomatis (`CubeParser`, `LutGenerator`).
4. Menyiapkan fitur UX prioritas tinggi.

## 2. Blast Radius & Dampak File
| Fase | File Terdampak | Risiko |
|------|----------------|--------|
| Phase 1 — Correctness & Perf Quick Wins | `gl/LutShaders.kt`, `media/MediaSaver.kt`, `data/LutRepository.kt` | Rendah |
| Phase 2 — Unit Tests Baseline | `app/build.gradle.kts`, `app/src/test/...` (baru) | Rendah |
| Phase 3 — State Extraction (`ViewModel`) | `MainActivity.kt`, `ui/CameraScreen.kt`, `ui/CameraViewModel.kt` (baru) | Sedang |
| Phase 4 — Offscreen EGL & UX Enhancements | `gl/EglOffscreenProcessor.kt`, `ui/LutCreatorPanel.kt`, `ui/CameraScreen.kt`, `res/values/strings.xml` | Sedang |

## 3. Rencana Bertahap (`[MODE: DEV]`)

### Phase 1 — Correctness & Perf Quick Wins (Low Risk) — *[CODE DONE / BUILD BLOCKED]*
1. **[x] Fix `ByteBuffer` race (`gl/LutShaders.kt`):**
   - Ganti `lut.rgbData.position(0)` menjadi `val bufferCopy = lut.rgbData.duplicate(); bufferCopy.position(0)` sebelum `glTexImage3D`.
2. **[x] Timestamp milidetik (`media/MediaSaver.kt`):**
   - Ubah format `yyyyMMdd_HHmmss` → `yyyyMMdd_HHmmss_SSS` agar 2 capture cepat tidak bentrok nama.
3. **[x] LRU Cache (`data/LutRepository.kt`):**
   - Ganti `ConcurrentHashMap<String, LutCube>` ke bounded `LinkedHashMap` access-order LRU (`maxCacheEntries = 10`, `synchronized`).
4. **[ ] Verifikasi Phase 1:** `assembleDebug` *(tertunda — `JAVA_HOME`, `ANDROID_HOME`, `local.properties` belum tersedia di shell ini)* + test manual switch preset sambil capture cepat. Lihat tracker lengkap di [EXECUTION_PLAN.md](file:///D:/experiment/LUT/docs/EXECUTION_PLAN.md).

### Phase 2 — Unit Test Baseline (TDD Gate)
1. Tambahkan `testImplementation("junit:junit:4.13.2")` (dan `kotlinx-coroutines-test` jika perlu) di `app/build.gradle.kts`.
2. Tambah unit test murni JVM:
   - `CubeParserTest`: parse valid `2³`, `DOMAIN_MIN/MAX`, reject `LUT_1D_SIZE`, reject count mismatch, reject size > 128.
   - `LutGeneratorTest`: `isIdentity` check, `writeCube` → round-trip `CubeParser.parse` menghasilkan cube ukuran & nilai sesuai, clamp `[0, 1]`.
3. **Verifikasi Phase 2:** `./gradlew testDebugUnitTest`.

### Phase 3 — `CameraViewModel` + Async LUT Generator
1. Buat `ui/CameraViewModel.kt` dengan `StateFlow<CameraUiState>` (presets, selectedPreset, activeCube, intensity, isCapturing, isCreatorOpen, creatorParams, creatorCube).
2. Pindahkan `LutGenerator.buildCube()` ke coroutine `Dispatchers.Default` dengan `MutableStateFlow` + `conflate()` / `collectLatest` agar drag slider tidak memblokir main thread.
3. Sederhanakan `MainActivity.kt` agar hanya menangani permission, SAF launcher, dan meneruskan `uiState` + event ke `CameraScreen`.
4. **Verifikasi Phase 3:** `./gradlew testDebugUnitTest assembleDebug` + rotasi/background-foreground check + drag slider di creator panel tanpa frame drop.

### Phase 4 — UX & Optimasi Lanjutan (Opsional per Prioritas)
1. **Reusable EGL Offscreen Context:** Pertahankan `EGLContext` di worker thread khusus selama `CameraController` hidup untuk menurunkan latency capture.
2. **Before/After Compare:** Press-and-hold preview untuk sementara memaksa `uHasLut = 0`.
3. **Badge Custom vs Built-in:** Tanda visual di chip `LazyRow` untuk preset yang dapat dihapus.
4. **i18n Cleanup:** Pindahkan string hardcoded di `MainActivity.kt`, `CameraScreen.kt`, `LutCreatorPanel.kt` ke `res/values/strings.xml`.
5. **Release Hardening:** Evaluasi `isMinifyEnabled = true` + ProGuard rules untuk release build.

## 4. Strategi Rollback
- Setiap fase bersifat independen dan backward-compatible (tidak mengubah format `.cube`, path `filesDir/luts/`, maupun folder `Pictures/LUTCamera`).
- Jika Phase 3 menimbulkan regresi lifecycle `GLSurfaceView`, cukup revert commit/diff Phase 3 tanpa mengganggu perbaikan Phase 1 & test Phase 2.

## 5. Checklist Go/No-Go Sebelum Release
- [ ] `./gradlew testDebugUnitTest` → `PASS`
- [ ] `./gradlew assembleDebug` → `PASS`
- [ ] Uji manual perangkat fisik (mis. Realme XT / Adreno 616): live preview, switch 10 preset, import `.cube` valid/invalid, create & save LUT, delete custom LUT, capture kamera belakang & depan (cek orientasi & mirror).

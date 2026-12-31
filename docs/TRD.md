# TRD — LUT Camera

> Status: Baseline Draft (grounded in `build.gradle.kts`, `AndroidManifest.xml`, `app/src/main/java/com/example/lutcamera/**`)
> Mode: `[MODE: ARCH]`

## 1. Stack & Konfigurasi Platform
- **Bahasa / Build:** Kotlin `2.0.21`, AGP `8.7.3`, JVM Target `17`
- **Android SDK:** `minSdk = 26`, `targetSdk = 35`, `compileSdk = 35`
- **UI:** Jetpack Compose BOM `2024.12.01`, Material 3, `material-icons-extended`, `activity-compose:1.9.3`
- **Kamera:** CameraX `1.4.1` (`camera-core`, `camera-camera2`, `camera-lifecycle`)
- **Grafis:** OpenGL ES `3.0` (`glEsVersion="0x00030000"`, `required="true"`), EGL14 headless offscreen
- **Media / EXIF:** `androidx.exifinterface:exifinterface:1.3.7`, `MediaStore` (Scoped Storage API 29+, `WRITE_EXTERNAL_STORAGE` `maxSdkVersion="28"`)
- **Async:** `kotlinx-coroutines-android:1.9.0`
- **Release Config (saat ini):** `isMinifyEnabled = false`

## 2. Arsitektur Komponen & Boundary

```mermaid
flowchart LR
    UI["Compose UI\nMainActivity / CameraScreen / LutCreatorPanel"]
    Repo["Data Layer\nLutRepository / CubeParser / LutGenerator"]
    Cam["Camera Layer\nCameraController (CameraX)"]
    GLPrev["Preview GL\nLutPreviewRenderer + LutShaders"]
    GLOff["Offscreen GL\nEglOffscreenProcessor + LutShaders"]
    Media["Storage Layer\nMediaSaver (MediaStore)"]
    FS["Disk\nassets/luts/ + filesDir/luts/"]

    UI --> Repo
    UI --> Cam
    UI --> GLPrev
    Repo <--> FS
    Cam -->|"SurfaceTexture"| GLPrev
    Cam -->|"Bitmap + LutCube"| GLOff
    GLOff -->|"Graded Bitmap"| Media
```

### Tanggung Jawab per Modul
| Modul | File | Responsibility | Threading |
|-------|------|----------------|-----------|
| Entry / State | `MainActivity.kt` | Permission gate, state Compose, orkestrasi coroutine | Main |
| UI Kamera | `ui/CameraScreen.kt` | `GLSurfaceView`, top bar, intensity slider, preset strip, shutter, delete dialog | Main |
| UI Creator | `ui/LutCreatorPanel.kt` | 8 grading slider + dialog nama simpan | Main |
| Theme | `ui/theme/Theme.kt` | Material 3 dark palette (`#FFB74D` primary, `#000000` bg) | Main |
| Kamera | `camera/CameraController.kt` | Bind Preview + ImageCapture, decode JPEG + EXIF + mirror, call offscreen GL | Main (bind) / `captureExecutor` / `Dispatchers.Default` / `IO` |
| Data Model | `data/LutModels.kt` | `LutCube(size, rgbData)`, `LutPreset` | Immutable/shared |
| Parser | `data/CubeParser.kt` | Parse `.cube` 3D (`size 2..128`), normalisasi `DOMAIN_MIN/MAX`, RGBA8 direct `ByteBuffer` | IO |
| Generator | `data/LutGenerator.kt` | `LutParams`, `buildCube(size=17)`, `writeCube()` standar Adobe/Resolve | ⚠️ Saat ini Main (target: `Default`) |
| Repository | `data/LutRepository.kt` | Load asset/file, `ConcurrentHashMap` cache, import SAF, save generated, delete | `Dispatchers.IO` |
| Preview GL | `gl/LutPreviewRenderer.kt` | `GLSurfaceView.Renderer` (`RENDERMODE_WHEN_DIRTY`), upload `GL_TEXTURE_3D`, aspect crop | GLThread |
| Offscreen GL | `gl/EglOffscreenProcessor.kt` | Headless EGL14 pbuffer context, `GLUtils.texImage2D`, `glReadPixels` | `Dispatchers.Default` |
| Shaders | `gl/LutShaders.kt` | GLSL ES 3.00 source (preview & offscreen), compile/link helper, `uploadLutTexture3D` | GLThread / Offscreen EGL |
| Media | `media/MediaSaver.kt` | Insert `MediaStore`, compress JPEG Q=95, `IS_PENDING` atomic commit (API 29+) | `Dispatchers.IO` |

## 3. Kontrak Shader & Parity Warna
- **Format Tekstur 3D:** `GL_RGBA8`, `GL_LINEAR` (trilinear hardware interpolation), `GL_CLAMP_TO_EDGE` di sumbu S/T/R.
- **Urutan Data Buffer:** R bervariasi paling cepat, lalu G, lalu B (`bIndex` outer → `gIndex` mid → `rIndex` inner), sesuai spesifikasi `.cube` dan `GL_TEXTURE_3D`.
- **Sampling Formula (Preview & Offscreen identik):**
  ```glsl
  vec3 clamped = clamp(src.rgb, 0.0, 1.0);
  vec3 coord = (clamped * (uLutSize - 1.0) + 0.5) / uLutSize;
  vec3 graded = texture(uLutTex, coord).rgb;
  fragColor = vec4(mix(clamped, graded, uIntensity), src.a);
  ```
- **Half-texel offset (`+ 0.5 / uLutSize`):** Wajib dipertahankan untuk mencegah pergeseran warna di tepi kubus `[0, 1]`.
- **Orientation Offscreen:** `OFFSCREEN_VERTEX` membalik sumbu Y (`1.0 - aTexCoord.y`) agar output `glReadPixels` cocok dengan layout top-to-bottom Android `Bitmap`.

## 4. Kontrak Error Handling & Limitasi
| Risiko / Error | Perilaku Saat Ini | Catatan Arsitektur |
|----------------|-------------------|--------------------|
| `LUT_1D_SIZE` pada `.cube` | Throw `IllegalStateException` | Ditolak di parser; file temp dihapus di `validateAndCache` |
| Jumlah baris data ≠ `size³` | Throw `IllegalArgumentException` | Ditolak eksplisit |
| `LUT_3D_SIZE` di luar `2..128` | Throw `IllegalArgumentException` | Dibatasi demi VRAM |
| Capture JPEG OOM | Fallback `inSampleSize = 2` | Cukup aman untuk sensor 64MP; idealnya pre-compute sample size |
| Dimensi > `GL_MAX_TEXTURE_SIZE` | Scale down proporsional | Query runtime lewat bootstrap pbuffer 1×1 |
| GL Context Loss (preview) | `onSurfaceCreated` reset `lutTexId = 0` & set `lutDirty = true` | Re-upload `activeLut` otomatis |
| Save `MediaStore` gagal | `resolver.delete(uri, null, null)` | Rollback bersih agar tidak ada entry kosong |
| `LutCube.rgbData` thread safety | `ByteBuffer.position(0)` dipanggil di `uploadLutTexture3D` tanpa `duplicate()` | ⚠️ Risiko race jika Preview & Offscreen membaca `LutCube` yang sama bersamaan |

## 5. Keputusan Arsitektur (Opsi & Rekomendasi)

### Topik: Refactor State & Offload CPU/GL Pipeline (Next Phase)
- **Opsi A — Tetap `MainActivity` + patch lokal saja**
  - Pro: Perubahan minimal.
  - Kontra: Main thread jank saat drag slider creator; state hilang saat recreate; sulit diuji unit test.
  - Risiko: Bug concurrency pada `LutCube.rgbData` dan lifecycle leak saat background/foreground.
- **Opsi B — Full Clean Architecture (Multi-module, Hilt, UseCases, Room)**
  - Pro: Skala besar sangat rapi.
  - Kontra: Over-engineering untuk 1-screen app dengan ~10 file Kotlin; memperlambat iterasi.
  - Risiko: Kompleksitas build & boilerplate berlebih.
- **Opsi C — Single-module `CameraViewModel` + `StateFlow` + `duplicate()` buffer + Reusable Offscreen Worker *(Rekomendasi)***
  - Pro: Menghilangkan main-thread blocking di LUT Creator, memisahkan state dari Compose, memperbaiki race condition `ByteBuffer`, dan siap unit test tanpa dependensi DI berat.
  - Kontra: Sentuh `MainActivity`, `CameraScreen`, `LutShaders`, dan tambah 1 `ViewModel`.
  - Risiko: Rendah jika dilakukan bertahap (lihat `IMPLEMENTATION_PLAN.md`).

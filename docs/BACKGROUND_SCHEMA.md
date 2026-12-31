# Background Schema, Storage & Pipeline — LUT Camera

> Status: Baseline Draft (grounded in `CubeParser.kt`, `LutGenerator.kt`, `LutRepository.kt`, `EglOffscreenProcessor.kt`, `MediaSaver.kt`)
> Mode: `[MODE: ARCH]`

## 1. Penyimpanan Data & Skema File

Aplikasi bersifat **100% local / offline-first** tanpa database SQL (Room/SQLite). Seluruh persistensi berbasis filesystem & `MediaStore`.

| Lokasi | Akses | Isi | Format |
|--------|-------|-----|--------|
| `app/src/main/assets/luts/` | Read-only (APK bundle) | 10 preset bawaan | Adobe/Resolve `.cube` 3D LUT |
| `context.filesDir/luts/` | Read/Write (Internal private) | LUT impor & buatan creator | `.cube` 3D LUT, sanitasi nama `[a-zA-Z0-9 _-]` |
| `Pictures/LUTCamera/` (API 29+) | Write via `MediaStore` | Foto hasil jepret | JPEG quality `95`, nama `LUT_yyyyMMdd_HHmmss_<lut>.jpg` |
| Memory (`ConcurrentHashMap`) | In-process | Cache `LutCube` ter-parse | Key: `asset:<filename>` atau `file:<filename>` |

### Daftar Asset Bawaan (`assets/luts/`)
1. `analog_fuji_superia.cube`
2. `analog_ilford_hp5.cube`
3. `analog_kodak_gold.cube`
4. `analog_portra_400.cube`
5. `bw_contrast.cube`
6. `cine_orange_teal.cube`
7. `cool_teal.cube`
8. `retro_70s_vintage.cube`
9. `retro_polaroid_600.cube`
10. `warm_film.cube`

## 2. Skema Model In-Memory

### `LutCube`
| Field | Tipe | Ukuran / Constraint |
|-------|------|---------------------|
| `size` | `Int` | `2..128` (default generator: `17`) |
| `rgbData` | `ByteBuffer` (direct) | `size³ × 4` bytes (RGBA8, alpha konstan `255`) |

- Memori per cube:
  - `17³ × 4` = **19,652 bytes** (~19.2 KB)
  - `33³ × 4` = **143,748 bytes** (~140.4 KB)
  - `64³ × 4` = **1,048,576 bytes** (1.0 MB)
- ⚠️ **Catatan Cache:** `cubeCache` di `LutRepository` belum punya batas ukuran/LRU eviction; untuk puluhan `.cube` `33³` aman, tapi perlu LRU jika user mengimpor banyak file `64³`–`128³`.

### `LutPreset`
| Field | Tipe | Keterangan |
|-------|------|------------|
| `id` | `String` | `"original"`, `"asset:<file>"`, atau `"file:<file>"` |
| `name` | `String` | Title-case hasil `formatName(fileName)` |
| `assetPath` | `String?` | Path relatif di `assets/` (null jika bukan asset) |
| `filePath` | `String?` | Path absolut di `filesDir/luts/` (null jika bukan file user) |
| `isBuiltIn` | `Boolean` | `true` untuk `Original` & asset (tidak boleh dihapus) |

### `LutParams` (Schema Generator)
| Field | Range | Neutral | Urutan Operasi di `LutGenerator.grade()` |
|-------|-------|---------|------------------------------------------|
| `exposure` | `-1f..1f` | `0f` | 1. EV gain (`2^exposure`) |
| `temperature` | `-1f..1f` | `0f` | 2. White balance (`±0.12` R/B) |
| `tint` | `-1f..1f` | `0f` | 2. Green/Magenta shift (`0.08`) |
| `highlights` | `-1f..1f` | `0f` | 3. Rec.709 `luma² × 0.25` |
| `contrast` | `-1f..1f` | `0f` | 4. Scale around `0.5` (`1 + contrast × 0.65`) |
| `splitTone` | `-1f..1f` | `0f` | 5. Shadow/highlight tinting (`0.14`) |
| `saturation` | `-1f..1f` | `0f` | 6. Rec.709 chroma interpolation |
| `fade` | `0f..1f` | `0f` | 7. Matte black lift (`fade × 0.15`) |

## 3. Spesifikasi Format `.cube` yang Didukung
```text
TITLE "Preset Name"
LUT_3D_SIZE 17
DOMAIN_MIN 0.0 0.0 0.0
DOMAIN_MAX 1.0 1.0 1.0
r g b
... (size^3 baris, R berubah tercepat → G → B)
```
- Komentar diawali `#` dan baris kosong diabaikan.
- `LUT_1D_SIZE` ditolak eksplisit.
- Nilai input dinormalisasi dari `[DOMAIN_MIN, DOMAIN_MAX]` ke `[0, 1]` lalu di-quantize ke `0..255`.

## 4. Background Execution & Threading Pipeline

```mermaid
sequenceDiagram
    participant UI as Main Thread
    participant EX as captureExecutor
    participant DEF as Dispatchers.Default
    participant GL as EglOffscreenProcessor
    participant IO as Dispatchers.IO
    participant MS as MediaStore

    UI->>EX: capture.takePicture()
    EX-->>UI: JPEG ByteArray (ImageProxy closed)
    UI->>DEF: decodeWithExifTransform(bytes, mirror)
    DEF->>GL: applyLut(decoded, lut, intensity)
    GL-->>DEF: graded Bitmap (ARGB_8888)
    DEF->>IO: MediaSaver.saveJpeg(context, bitmap, lutName)
    IO->>MS: insert (IS_PENDING=1) → compress Q95 → update (IS_PENDING=0)
    MS-->>IO: Uri
    IO-->>DEF: Uri
    DEF-->>UI: recycle bitmaps (finally) + Toast
```

## 5. Kontrak MediaStore & Atomic Write
1. **Scoped Storage (`SDK_INT >= 29`):**
   - `RELATIVE_PATH = "Pictures/LUTCamera"`
   - `IS_PENDING = 1` saat menulis → `IS_PENDING = 0` setelah `Bitmap.compress(JPEG, 95)` sukses.
2. **Rollback:** Jika `openOutputStream` atau `compress` gagal, `resolver.delete(uri, null, null)` dieksekusi di blok `catch`.
3. **Nama File:** `LUT_yyyyMMdd_HHmmss_<safeLut>.jpg` (`safeLut` max 24 char `[a-zA-Z0-9_-]`).
   - ⚠️ Potensi collision jika 2 capture terjadi dalam 1 detik dengan LUT sama (bisa ditambahkan `SSS` / milidetik pada fase berikut).

## 6. Risiko Threading & Resource saat Ini
- **Race pada `LutCube.rgbData`:** `LutShaders.uploadLutTexture3D()` memanggil `lut.rgbData.position(0)` langsung pada buffer bersama. Solusi: gunakan `lut.rgbData.duplicate().apply { position(0) }`.
- **Main-thread CPU work:** `LutGenerator.buildCube()` dipanggil sinkron dari callback slider `onCreatorParamsChange`. Solusi: debounce/conflate di coroutine `Dispatchers.Default`.
- **EGL context churn:** `EglOffscreenProcessor.applyLut()` membuat & menghancurkan `EGLDisplay/Context/Surface` di setiap capture. Solusi: single-thread reusable EGL worker (opsional fase optimasi).
- **Orientation EXIF output:** Bitmap sudah di-bake rotasinya sebelum compress, jadi tidak perlu menulis tag EXIF ulang; namun metadata kamera (ISO, shutter speed, focal length) tidak disalin ke file output (kandidat enhancement).

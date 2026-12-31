# App Flow & State Machine — LUT Camera

> Status: Baseline Draft (grounded in `MainActivity.kt`, `CameraScreen.kt`, `LutCreatorPanel.kt`)
> Mode: `[MODE: ARCH]`

## 1. Alur Navigasi Tingkat Tinggi
Aplikasi berbentuk **Single-Activity, Single-Screen** dengan panel overlay dan system picker (SAF).

```mermaid
flowchart TD
    Start["App Launch (MainActivity)"]
    PermCheck{"Permissions Granted?\nCAMERA (+ WRITE_EXTERNAL <= API 28)"}
    PermScreen["Permission Gate Screen\n'Grant Permission'"]
    Camera["CameraScreen\n(Live GLES 3.0 Preview)"]
    Creator["LutCreatorPanel\n(Overlay Bottom Sheet)"]
    SaveDlg["SaveLutDialog\n(Input Preset Name)"]
    SAF["SAF OpenDocument\n(Import .cube)"]
    DelDlg["Delete AlertDialog\n(Long-press User Preset)"]
    Gallery["Pictures/LUTCamera\n(MediaStore JPEG)"]

    Start --> PermCheck
    PermCheck -- "No" --> PermScreen
    PermScreen -- "Request & Allow" --> Camera
    PermCheck -- "Yes" --> Camera

    Camera -- "Tap Tune Icon" --> Creator
    Creator -- "Tap Close / Save OK" --> Camera
    Creator -- "Tap Save" --> SaveDlg
    SaveDlg -- "Confirm" --> Camera

    Camera -- "Tap Import Icon" --> SAF
    SAF -- "Valid .cube" --> Camera
    SAF -- "Invalid / Cancel" --> Camera

    Camera -- "Long-press Custom Preset" --> DelDlg
    DelDlg -- "Delete / Cancel" --> Camera

    Camera -- "Tap Shutter" --> Gallery
    Gallery -- "Toast + isCapturing=false" --> Camera
```

## 2. Alur Detail per User Journey

### J1 — Cold Start & Bind Kamera
1. `MainActivity.onCreate()` mengaktifkan `enableEdgeToEdge()`, membuat `LutRepository` dan `CameraController`.
2. Cek izin `CAMERA` (dan `WRITE_EXTERNAL_STORAGE` jika `SDK_INT <= 28`).
3. Jika belum diizinkan → tampilkan layar permission; auto-launch dialog izin sekali lewat `LaunchedEffect(Unit)`.
4. Jika diizinkan → render `CameraScreen`:
   - `LaunchedEffect(Unit)` memuat daftar preset (`Original` + 10 asset + file user).
   - `GLSurfaceView` GLES 3.0 memicu `onSurfaceCreated` → membuat `SurfaceTexture`.
   - `LaunchedEffect(surfaceTexture, lensFacing, lifecycleOwner)` memanggil `cameraController.bind(...)`.
   - CameraX mengirim resolusi preview → `renderer.setBufferSize(w, h)`.

### J2 — Pilih Preset & Atur Intensitas
1. User tap chip preset di `LazyRow` → `selectedPreset` berubah.
2. `repository.loadCube(preset)` (dari `cubeCache` atau parse `.cube` di `Dispatchers.IO`).
3. `activeCube` berubah → `LaunchedEffect(activeCube)` memanggil `renderer.setLut(activeCube)` + `requestRender()`.
4. Jika preset ≠ `Original`, slider intensitas muncul (0%–100%). Drag slider → `renderer.setIntensity(v)` + `requestRender()`.

### J3 — Capture Foto Ber-LUT
1. User tap shutter (saat `!isCapturing`).
2. `showFlash = true` (overlay putih `0.55f` selama `110ms`), `isCapturing = true` (tampil `CircularProgressIndicator`, shutter disabled).
3. `cameraController.captureAndSave(lut, lutName, intensity, mirrorHorizontal)`:
   - Ambil byte JPEG lewat `ImageCapture` di `captureExecutor`.
   - Decode Bitmap + terapkan rotasi EXIF + mirror horizontal jika kamera depan (`Dispatchers.Default`).
   - Jika `lut != null && intensity > 0.001f`, jalankan `EglOffscreenProcessor.applyLut(...)`.
   - Simpan via `MediaSaver.saveJpeg(...)` ke `Pictures/LUTCamera` (`Dispatchers.IO`).
   - Recycle bitmap di blok `finally`.
4. Sukses → Toast `"Saved to Pictures/LUTCamera"`; Gagal → Toast `"Capture failed: ..."`.
5. `isCapturing = false`.

### J4 — Import File `.cube`
1. User tap ikon `FileOpen` → `importLauncher.launch(arrayOf("*/*"))`.
2. Jika `uri == null` → no-op.
3. `repository.importCube(uri)`:
   - Resolve nama display, buat path unik di `filesDir/luts/`.
   - Salin stream ke file tujuan.
   - `validateAndCache(dest)` mem-parse file; jika gagal, `dest.delete()` dan return `Result.failure`.
4. Sukses → reload `presets`, auto-select preset baru, isi `activeCube`, Toast `"Imported: <name>"`.
5. Gagal → Toast `"Invalid .cube: <err>"`.

### J5 — Buat & Simpan LUT Kustom
1. User tap ikon `Tune` → `isCreatorOpen = true`.
2. Saat `isCreatorOpen == true`:
   - Label atas berubah menjadi `"New Custom LUT"`.
   - `previewCube` memakai `creatorCube` dan `previewIntensity` dipaksa `1f`.
   - Bottom control strip diganti `LutCreatorPanel`.
3. User menggeser salah satu dari 8 slider → `creatorParams` berubah → `LutGenerator.buildCube(newParams)` membangun `LutCube(17)` → live preview ter-update.
   - Tombol `Reset` dan `Save` aktif hanya jika `!creatorParams.isIdentity`.
4. User tap `Save` → `SaveLutDialog` (default `"Custom LUT"`).
5. Konfirmasi → `repository.saveGeneratedCube(name, creatorParams)`:
   - Tulis `.cube` ukuran `17³` ke `filesDir/luts/`.
   - Validasi & masukkan ke cache.
   - Reload `presets`, auto-select preset baru, `intensity = 1f`, tutup creator, reset `creatorParams` & `creatorCube`.

### J6 — Hapus Preset Kustom
1. User long-press chip preset.
2. Jika `!preset.isBuiltIn && !preset.isOriginal` → `pendingDelete = preset` → `AlertDialog`.
3. User tap `Delete` → hapus file fisik & entry `cubeCache`, reload `presets`.
4. Jika preset yang dihapus sedang aktif → reset ke `LutPreset.ORIGINAL` dan `activeCube = null`.

## 3. State Matrix (Mode Utama)

| State | `previewCube` | `previewIntensity` | Top Pill | Bottom Area | Shutter |
|-------|---------------|--------------------|----------|-------------|---------|
| Normal (`Original`) | `null` | `intensity` | `"Original"` | Preset strip + Shutter | Aktif |
| Normal (LUT aktif) | `activeCube` | `intensity` (0–1) | `selectedPreset.name` | Slider + Preset strip + Shutter | Aktif |
| Capturing | `activeCube` | `intensity` | `selectedPreset.name` | Sama + Spinner | Disabled |
| Creator Open | `creatorCube` | `1f` (locked) | `"New Custom LUT"` | `LutCreatorPanel` | Tersembunyi |

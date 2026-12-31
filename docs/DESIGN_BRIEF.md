# Design Brief — LUT Camera

> Status: Baseline Draft (grounded in `ui/theme/Theme.kt`, `CameraScreen.kt`, `LutCreatorPanel.kt`)
> Mode: `[MODE: ARCH]`

## 1. Filosofi Visual
- **Viewfinder-first, Dark Studio UI:** Seluruh chrome UI mengambang di atas live preview full-bleed dengan latar belakang gelap/transparan agar tidak mengganggu penilaian warna (color grading accuracy).
- **Zero visual clutter:** Hanya kontrol yang relevan untuk mode saat ini (slider intensitas muncul hanya saat non-`Original`; preset strip diganti panel creator saat mode edit).

## 2. Design Tokens (Saat Ini)

### Warna (`LutCameraTheme` — Dark Only)
| Token | Hex / Value | Penggunaan |
|-------|-------------|------------|
| `primary` | `#FFB74D` (Warm Amber) | Chip terpilih, tombol `Tune` aktif, slider thumb & active track |
| `onPrimary` | `#141414` | Teks/ikon di atas `primary` |
| `background` | `#000000` | Kanvas kamera & permission gate |
| `surface` | `#0E0E0E` | Permukaan Material 3 dasar |
| `onSurface` | `#F5F5F5` | Teks utama |
| Top Scrim | Gradient `#000000` (60% → 0%) | Kontras ikon & pill di atas preview |
| Bottom Scrim | Gradient `#000000` (0% → 80%) | Kontras slider, preset strip, shutter |
| Creator Sheet | `#000000` @ 78% alpha | Background `LutCreatorPanel` agar preview atas tetap terbaca |
| Inactive Chip | `#FFFFFF` @ 16% + border 1dp @ 25% | Preset belum terpilih |
| Top Action Button | `#000000` @ 45% alpha | Lingkaran tombol `Tune`, `FileOpen`, `Cameraswitch` |
| Shutter Flash | `#FFFFFF` @ 55% alpha | Feedback jepret singkat (`110ms`) |

### Tipografi & Geometri
- **Font:** Default Material 3 sans-serif.
- **Ukuran Utama:**
  - Top pill label: `13sp`, `Medium`
  - Creator header: `15sp`, `SemiBold`
  - Preset chip / slider label / persen: `12sp` (`Bold` saat aktif)
  - Creator slider value: `11sp` (`+XX` untuk range negatif–positif)
- **Corner Radius:** Pill/chip `RoundedCornerShape(50)`, creator panel `topStart/topEnd = 20.dp`, tombol ikon & shutter `CircleShape`.
- **Sizing Kontrol:**
  - Top action button: `42dp × 42dp`
  - Shutter button: `76dp × 76dp` (ring luar putih `4dp`, padding `6dp`, lingkaran dalam solid putih / abu saat capturing)
  - Creator scroll list max height: `260dp` (menjaga viewfinder tetap terbuka di bagian atas)
  - Spacing antar action button / chip: `8dp`

## 3. Struktur Layar
1. **Top Bar (`statusBarsPadding`):**
   - Kiri: Pill nama preset aktif / `"New Custom LUT"`.
   - Kanan: `Tune` (toggle creator) · `FileOpen` (import `.cube`) · `Cameraswitch` (depan/belakang).
2. **Canvas Tengah:** `GLSurfaceView` full-bleed `fillMaxSize()`, center-crop aspect ratio.
3. **Bottom Controls (Normal Mode, `navigationBarsPadding`):**
   - Baris 1 (kondisional): Persentase intensitas + Slider.
   - Baris 2: `LazyRow` chip preset (long-press untuk hapus custom preset).
   - Baris 3: Shutter button di tengah.
4. **Bottom Panel (Creator Mode, `navigationBarsPadding`):**
   - Header: `Close` · `"Create LUT"` · `Reset` · `Save`.
   - Body scrollable (`max 260dp`): 8 grading slider (`Exposure`, `Contrast`, `Highlights`, `Fade`, `Saturation`, `Temperature`, `Tint`, `Split Tone`).

## 4. Aksesibilitas & Edge Cases UI
- **Touch Target:** Tombol atas `42dp` (target ideal Material 3 next phase: `48dp` minimum).
- **Safe Area:** `enableEdgeToEdge()` aktif; top bar pakai `statusBarsPadding()`, bottom control & creator panel pakai `navigationBarsPadding()`.
- **Orientasi:** Terkunci `portrait`.
- **Readability Note:** Saat menampilkan preview sangat terang, gradient scrim atas (`60%`) dan bawah (`80%`) menjaga kontras.

## 5. Arah Penyempurnaan UI (Next Phase)
- Tambahkan indikator *non-destructive* / badge kecil pada chip preset **custom vs built-in** agar user tahu mana yang bisa di-long-press untuk dihapus.
- Tambahkan **before/after press-and-hold** pada preview untuk membandingkan `Original` vs LUT aktif.
- Pertimbangkan **live mini histogram** atau **thumbnail foto terakhir** di sebelah shutter button.
- Standarisasi label & error string ke `strings.xml` (siap i18n ID/EN).

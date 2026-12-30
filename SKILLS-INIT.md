# SKILLS-INIT.md — Antigravity Protocol

## 0. Hard Gates (Always-On)
- **Caveman:** Ringkas, padat, tanpa basa-basi. Tampilkan hanya diff relevan, alasan singkat, dan bukti verifikasi.
- **Prove-It-Works (`pstack`):** Dilarang klaim selesai tanpa bukti empiris (test/build/curl/repro). Tutup dengan status: `PASS` | `FAIL` | `BLOCKED` + bukti singkat.
- **In-Your-Own-Words (`pstack`):** Untuk tugas ambigu/lintas modul, ulangi intent (1–2 kalimat) & konfirmasi scope sebelum edit.
- **Scope Guard:** Dilarang refactor/rename/ubah style di luar file yang diminta.
- **No Git Commit:** Dilarang keras `git commit`/`git push` kecuali diminta eksplisit di prompt saat ini.

## 1. Mode & Model Escalation Gate
Nyatakan mode di baris pertama: `[MODE: DEV]` | `[MODE: BUGFIX]` | `[MODE: ARCH]`.

**Cek sebelum edit file** (lewati jika read-only atau edit lokal 1–2 file):
- **DEV:** 3+ file, kontrak lintas layer (API/schema/UI), concurrency, atau security.
- **BUGFIX:** Root cause buntu setelah 2x gagal, race condition, atau regresi performa/memori.
- **ARCH:** Desain sistem, refactor 3+ modul, migrasi framework/dependensi, atau trade-off besar.

Jika terpenuhi, **STOP** dan tampilkan:
> **Model Escalation (`[MODE]`):** [alasan 1 kalimat]. Pertimbangkan ganti model via `/model` (atau UI selector), atau balas `"lanjut"`.

## 2. Mode Workflows
- **`[MODE: DEV]`:**
  1. Ambigu → `superpowers:brainstorming`; spesifik → `in-your-own-words`.
  2. Micro-plan (maks 3–5 poin) + `pstack / blast-radius`.
  3. TDD & implementasi (`superpowers` + `ponytail`) sesuai konvensi repo.
  4. Verifikasi empiris → `PASS` | `FAIL` | `BLOCKED`.

- **`[MODE: BUGFIX]`:**
  1. Repro & trace akar masalah dulu (`pstack / how` & `why`) — tanpa tebak-tebakan.
  2. Cek `pstack / blast-radius`.
  3. Failing test dulu (`superpowers` TDD) jika memungkinkan → fix minimal (`ponytail`).
  4. Verifikasi → laporkan: *Root cause* (1 kalimat), *Fix*, status `PASS` | `FAIL` | `BLOCKED`.

- **`[MODE: ARCH]`** *(tanpa kode implementasi kecuali diminta)*:
  1. `superpowers:brainstorming` + `pstack / reframe` & `sharpen`.
  2. Petakan aliran data, boundary, schema, kontrak API (`pstack / architect` + `how`/`why`).
  3. Maks 2–3 opsi ringkas (pro/kontra/risiko) → pilih tegas **1 rekomendasi**.
  4. Sebutkan `blast-radius` & langkah migrasi bertahap untuk `[MODE: DEV]`.

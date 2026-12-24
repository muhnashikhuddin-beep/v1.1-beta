# `falak-core` — Shared Offline-First Calculation Engine

Otak perhitungan bersama untuk **Kalender Falak (`v1.1-beta`)**, **WISmu (LEDmu)**, dan **Supabase Edge Function `falak-engine`**.

## Sumber Kebenaran
- `falak-core.mjs` dihasilkan otomatis oleh `build-core.mjs` dari `app/src/main/assets/index.html` (zero DOM, ESM murni).
- `extensions.mjs` menambahkan:
  - `computePrayerSchedule` & `computePrayerCache31Days` (jadwal sholat + WIS 12 jam + cache 31 hari LEDmu)
  - `buildWismuAutonomousHisabPayload` (`set_wis_config.hisab` dengan fallback otomatis `cache_31d`)
  - `buildWismuHijriPayload` (`set_hijri_date` dengan batas `maghrib` + cache 31 hari)
  - `computeRashdulQiblatGlobal` & `computeRashdulQiblatDaily` (diporting dari WISmu, memakai ephemeris `v1.1-beta`)
  - `computeEclipsesWithStatus` (termasuk penumbra & status sholat gerhana LF PBNU)
  - `UNIFIED_AGENDA_CATEGORIES` & `UNIFIED_SETTINGS_DEFAULTS`

## Regenerasi & Uji
```bash
node packages/falak-core/build-core.mjs
node packages/falak-core/test-falak-core.mjs
```

## Supabase Project
- Project: `falak-wismu-core` (`hmolmmoqlzjjjrqhqsdx`, region `ap-southeast-1`)
- Edge Function: `https://hmolmmoqlzjjjrqhqsdx.supabase.co/functions/v1/falak-engine`

# PRD Bersama: Kalender Falak (`v1.1-beta`) & WISmu (`wismu`)

- **Sumber kebenaran perhitungan & agenda:** `muhnashikhuddin-beep/v1.1-beta` (`packages/falak-core/`)
- **Aplikasi perangkat keras:** `wismu` (mempertahankan penuh LEDmu, BLE, OTA, Admin OPAQUE, Rukyat Camera, dan sinkron `CalendarContract` 2-arah)
- **Backend cloud (Hybrid Offline-First):** Supabase `falak-wismu-core` (`hmolmmoqlzjjjrqhqsdx`, region `ap-southeast-1`)
  - Edge Function: `https://hmolmmoqlzjjjrqhqsdx.supabase.co/functions/v1/falak-engine`
  - Skema DB + RLS: `supabase/migrations/20261224000001_initial_falak_wismu_schema.sql`

## Kontrak Wajib Bersama
1. **Paritas 0 detik:** `v1.1-beta`, `wismu`, dan Edge Function `falak-engine` memakai kode `falak-core` yang identik.
2. **Offline-first:** Kedua aplikasi dan hardware LEDmu tetap berjalan 100% offline dengan `falak-core` lokal + cache 31 hari.
3. **Default metode:** Ijtima' dan Gerhana selalu mulai dengan **Ephemeris Jean Meeus**; Qath'i dan Taqribi (Tabel No. 16 hal. 79) tetap tersedia.
4. **Pergantian hari:** Masehi berganti pukul `00:00:00` lokal; Hijriyah berganti pada **ghurub astronomis markaz aktif**.
5. **Jadwal sholat & WIS:** Irtifa default Subuh `-19°`, Maghrib `-1°13'`, Isya `-18°`, Dhuha `+4°30'`; ihtiyat `+120s` (Terbit `-120s`); Imsak `-10 menit`; format WIS siklus 12 jam.
6. **Gerhana & Sholat Gerhana:** Mencakup gerhana penumbra, kontak P1/P4 & U1/U4, visibilitas markaz, serta status sunnah sholat gerhana (LF PBNU).
7. **Kiblat & Istiwa' A'dhom:** Arah kiblat dari `v1.1-beta` + **Rashdul Qiblat global & harian** dari WISmu.
8. **Agenda terpadu:** Kategori warna identik `v1.1-beta` (`auto`, `cat_ibadah`, `cat_pendidikan`, `cat_pekerjaan`, `cat_keluarga`, `cat_kesehatan`, `cat_sosial`), prioritas bingkai kalender (Gerhana > Nasional > Islam > Tahunan > Agenda) + maks. 3 titik & `+`, legenda lengkap, anti-bentrok (`preventAgendaConflict`), `annualEvents` (termasuk Haul KH. Zubair Dahlan & Haul KH. Maimoen Zubair), `dailyAlarms` (jam tetap / WIS / offset sholat), impor/ekspor `.ics`, cadangan JSON terpadu, soft delete, dan preservasi `external_source` / `external_event_id` untuk sinkron `CalendarContract` Android.
9. **Adapter LEDmu:** `set_wis_config.hisab` otomatis jatuh ke `fallback_mode: "cache_31d"` bila parameter melampaui batas otonom firmware; `set_prayer_schedule` & `set_hijri_date` selalu membawa cache 31 hari.
10. **Keamanan:** Hanya publishable key di klien; RLS aktif di semua tabel `public`; kredensial BLE/OPAQUE/OTA **tidak pernah** dikirim ke cloud.

## Pengujian Wajib
```bash
node tests/ephemeris-kemenag.cjs
node packages/falak-core/test-falak-core.mjs
node packages/falak-core/test-supabase-client.mjs
```

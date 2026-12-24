#!/usr/bin/env node
/**
 * Contract test suite for packages/falak-core.
 * Verifies parity with v1.1-beta Kemenag/Cibeas tests, eclipses (incl. penumbra & sholat gerhana),
 * prayer schedules, WIS 12-hour format, Rashdul Qiblat (from WISmu), and LEDmu payload adapters.
 */
import assert from 'node:assert/strict';
import {
  calJdFromDate, calDateFromJD, calBuildHisabRange, meeusBuildRange,
  meeusEvaluasiSoreHari, meeusMoonset, meeusNationalScan, MEEUS_SCAN_KEYS,
  computePrayerSchedule, computePrayerCache31Days,
  buildWismuAutonomousHisabPayload, buildWismuHijriPayload,
  computeRashdulQiblatGlobal, computeRashdulQiblatDaily,
  computeEclipsesWithStatus, hfComputeQiblaObj, taq16Screen,
  DEFAULT_LOCATION, setCoreState,
} from './index.mjs';

const day = (y, m, d) => Math.floor(calJdFromDate(y, m, d, 12) + 0.5);
const iso = (jd) => {
  const v = calDateFromJD(jd);
  return `${v.year}-${String(v.month).padStart(2, '0')}-${String(v.day).padStart(2, '0')}`;
};

// 1. Cibeas 2026 Ephemeris parity
setCoreState({ calStandard: 'meeus', mathlaMode: 'indonesia', imkanStd: 'mabims', isbatFollow: false, isbatOverrides: {} });
const e = meeusEvaluasiSoreHari(day(2026, 2, 17), 1447, 9, -(7 + 4 / 60 + 26 / 3600), 106 + 31 / 60 + 52 / 3600, 137, 7);
const ms = meeusMoonset(e);
const ref = { ij: 19 * 3600 + 60 + 1.18, gh: 18 * 3600 + 18 * 60 + 42.61, center: -(1 + 5 / 60 + 8.49 / 3600), elong: 1 + 1 / 60 + 38.88 / 3600, lag: -(3 + 27.15 / 60) };
assert(Math.abs(e.ijLocalSec - ref.ij) < 30, 'ijtimak drift');
assert(Math.abs(e.ghurubSec - ref.gh) < 10, 'ghurub drift');
assert(Math.abs((e.hCenter - ref.center) * 3600) < 60, 'altitude drift');
assert(Math.abs((e.elongasi - ref.elong) * 3600) < 60, 'elongation drift');
assert(Math.abs((ms.lagMinutes - ref.lag) * 60) < 15, 'mukts drift');
assert.equal(e.isLolos, false);
console.log('PASS [1/6] Cibeas 2026 Ephemeris parity');

// 2. 12/12 Kemenag Hijri start dates (1447-1448)
const refs = ['2026-01-20','2026-02-19','2026-03-21','2026-04-19','2026-05-18','2026-06-16','2026-07-16','2026-08-14','2026-09-13','2026-10-12','2026-11-11','2026-12-10'];
const cal = calBuildHisabRange(1446, 1450, -7.16, 112.6, 7, false);
const detail = meeusBuildRange(1446, 1450, -7.16, 112.6, 7, 'indonesia', 'mabims');
for (let i = 0; i < 12; i++) {
  const hm = ((7 + i) % 12) + 1;
  const hy = i < 5 ? 1447 : 1448;
  const key = `${hy}_${hm}`;
  assert.equal(iso(cal.byKey[key].startJD), refs[i], `mismatch for ${key}`);
  assert.equal(detail[key].startJD, cal.byKey[key].startJD);
}
const scan = meeusNationalScan(day(2026, 2, 17), 1447, 9, 'mabims');
assert.equal(scan.rows.length, MEEUS_SCAN_KEYS.length);
assert.equal(scan.hits.length, 0);
console.log('PASS [2/6] 12/12 Kemenag Hijri dates & national scan');

// 3. Eclipses: 21 Feb 2027 penumbral (not sunnah sholat), 9 Mar 2016 solar, Taqribi table 16
const ec2027 = computeEclipsesWithStatus(2027, DEFAULT_LOCATION);
const pen = ec2027.find((x) => x.kind === 'lunar' && x.localDate === '2027-02-21');
assert(pen, 'Expected 2027-02-21 penumbral lunar eclipse');
assert.equal(pen.lunarType, 'penumbral');
assert.equal(pen.prayerStatus.state, 'no', 'Penumbral eclipse must not prescribe sholat khusuf');
const ec2016 = computeEclipsesWithStatus(2016, DEFAULT_LOCATION);
const sol2016 = ec2016.find((x) => x.kind === 'solar' && x.localDate === '2016-03-09');
assert(sol2016 && sol2016.local.visible, 'Expected 2016-03-09 solar eclipse visible at Sarang');
assert.equal(sol2016.prayerStatus.state, 'yes');
assert.equal(taq16Screen(1433, 1, 'lunar').possible, true);
assert.equal(taq16Screen(1433, 1, 'solar').possible, false);
console.log('PASS [3/6] Eclipses (penumbra, solar, LF PBNU prayer status, Taqribi Tabel 16)');

// 4. Prayer schedule + WIS + 31-day cache
const prayer = computePrayerSchedule(2026, 12, 24, DEFAULT_LOCATION);
assert.equal(prayer.zonaStr, 'WIB');
assert.equal(prayer.list.length, 8);
assert(prayer.list[0].sec < prayer.list[1].sec, 'Imsak before Subuh');
assert(prayer.list[6].sec > prayer.list[5].sec, 'Maghrib after Ashar');
assert(prayer.list[4].wis12.includes('WIS'), 'WIS format present');
const cache31 = computePrayerCache31Days('2026-12-24', DEFAULT_LOCATION);
assert.equal(cache31.length, 31);
assert.equal(cache31[0].date, '2026-12-24');
console.log('PASS [4/6] Prayer schedule, WIS 12h, and 31-day LEDmu cache', prayer.times);

// 5. Qibla & Rashdul Qiblat (global + daily from WISmu)
const q = hfComputeQiblaObj(DEFAULT_LOCATION.latDeg, DEFAULT_LOCATION.lonDeg);
assert(q.azDeg > 290 && q.azDeg < 298, `Unexpected Sarang Qibla azimuth: ${q.azDeg}`);
const rqGlobal = computeRashdulQiblatGlobal(2026, 7);
assert.equal(rqGlobal.length, 2);
assert(rqGlobal[0].date.startsWith('2026-05-'), `Unexpected May Rashdul: ${rqGlobal[0].date}`);
assert(rqGlobal[1].date.startsWith('2026-07-'), `Unexpected July Rashdul: ${rqGlobal[1].date}`);
const rqDaily = computeRashdulQiblatDaily(2026, 12, 24, DEFAULT_LOCATION);
assert(Array.isArray(rqDaily.events));
console.log('PASS [5/6] Qibla & Rashdul Qiblat', { azDeg: q.azDeg.toFixed(2), global: rqGlobal.map((x) => `${x.date} ${x.time}`), dailyCount: rqDaily.events.length });

// 6. LEDmu adapters (set_wis_config + set_hijri_date)
const wisCfg = buildWismuAutonomousHisabPayload({}, { hisab_horizon_v2: true });
assert.equal(wisCfg.enabled, true);
assert.equal(wisCfg.fallback_mode, 'autonomous');
const wisCfgManual = buildWismuAutonomousHisabPayload({ decMode: 'manual_thul' }, { hisab_horizon_v2: true });
assert.equal(wisCfgManual.enabled, false);
assert.equal(wisCfgManual.fallback_mode, 'cache_31d');
const hijriPayload = buildWismuHijriPayload(2026, 12, 24, DEFAULT_LOCATION);
assert.equal(hijriPayload.boundary, 'maghrib');
assert.equal(hijriPayload.cache.length, 31);
console.log('PASS [6/6] WISmu LEDmu adapters', { todayHijri: `${hijriPayload.day} ${hijriPayload.month_name} ${hijriPayload.year}`, autonomous: wisCfg.enabled });

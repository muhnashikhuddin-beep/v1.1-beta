/**
 * Shared extensions for Kalender Falak (v1.1-beta) & WISmu (LEDmu).
 * Zero DOM dependencies — compatible with Node.js, Browser ESM, and Deno (Supabase Edge Functions).
 */
import {
  D2R, R2D, sinD, cosD, asinD, acosD,
  CAL_HIJRI_NAMES, CAL_MONTHS_SHORT, NAMA_HARI, NAMA_PASARAN_JAWA,
  HF_MAKKAH_LAT, HF_MAKKAH_LON, MARKAZ_DATA,
  gregToJD, calJdFromDate, calDateFromJD, calFix360, calPad2,
  calcSolarEphemerisUT, calcIrtifaAsharDeg, calcSudutWaktuAM, calcSudutWaktuPM,
  calcMaghribFormulaSec, calFormatWisTime24,
  calComputeEclipsesYear, calComputeLocalLunarEclipse, calComputeLocalSolarEclipse,
  calEvalEclipseIndonesiaSummary, gerhanaPrayerStatus,
  calGregToHijri, calHijriToJD, calHijriMonthLen, calBuildHisabRange,
  calGetPasaran, hfComputeQiblaObj, calGetBodyAltAz, setCoreState, getCoreState,
} from './falak-core.mjs';

export const DEFAULT_LOCATION = Object.freeze({
  markazName: 'Sarang (PP Al-Anwar)',
  latDeg: -(6 + 44 / 60),
  lonDeg: 111 + 40 / 60,
  elevM: 10,
  tz: 7,
});

export const DEFAULT_PRAYER_CONFIG = Object.freeze({
  decMode: 'ephemeris', // 'ephemeris' | 'thul_auto' | 'manual_thul'
  thul: [251, 2, 0],
  irtifa: {
    hMag: -(1 + 13 / 60), // -1° 13' 00"
    hIsya: -18,
    hSub: -19,
    hDhu: 4.5,
  },
  useIht: true,
  ihtiyat: {
    ihtSub: 120,
    ihtTer: -120,
    ihtDhu: 120,
    ihtDzu: 120,
    ihtAsh: 120,
    ihtMag: 120,
    ihtIsy: 120,
  },
  imsakBeforeSec: 600,
});

export const CAL_EVENT_PALETTE = Object.freeze({
  emerald: { hex: '#059669', bg: '#ecfdf5', name: 'Hijau' },
  sky: { hex: '#0284c7', bg: '#f0f9ff', name: 'Biru' },
  orange: { hex: '#ea580c', bg: '#fff7ed', name: 'Jingga' },
  indigo: { hex: '#4f46e5', bg: '#eef2ff', name: 'Indigo' },
  pink: { hex: '#db2777', bg: '#fdf2f8', name: 'Merah muda' },
  teal: { hex: '#0d9488', bg: '#f0fdfa', name: 'Toska' },
  gold: { hex: '#d97706', bg: '#fffbeb', name: 'Emas' },
  red: { hex: '#dc2626', bg: '#fef2f2', name: 'Merah' },
  violet: { hex: '#7c3aed', bg: '#f5f3ff', name: 'Ungu' },
  slate: { hex: '#64748b', bg: '#f1f5f9', name: 'Abu kebiruan' },
});

export const UNIFIED_AGENDA_CATEGORIES = Object.freeze({
  auto: { label: 'Umum / belum berkategori', key: 'emerald', name: 'Hijau', color: '#059669', bg: '#ecfdf5' },
  cat_ibadah: { label: 'Ibadah & kajian', key: 'gold', name: 'Emas', color: '#d97706', bg: '#fffbeb' },
  cat_pendidikan: { label: 'Pendidikan', key: 'sky', name: 'Biru', color: '#0284c7', bg: '#f0f9ff' },
  cat_pekerjaan: { label: 'Pekerjaan & rapat', key: 'orange', name: 'Jingga', color: '#ea580c', bg: '#fff7ed' },
  cat_keluarga: { label: 'Keluarga & pribadi', key: 'pink', name: 'Merah muda', color: '#db2777', bg: '#fdf2f8' },
  cat_kesehatan: { label: 'Kesehatan', key: 'teal', name: 'Toska', color: '#0d9488', bg: '#f0fdfa' },
  cat_sosial: { label: 'Sosial & organisasi', key: 'indigo', name: 'Indigo', color: '#4f46e5', bg: '#eef2ff' },
});

export const CAL_SPECIAL_CATEGORIES = Object.freeze({
  eclipse: { label: 'Gerhana', key: 'violet', color: '#7c3aed', bg: '#f5f3ff' },
  nasional: { label: 'Hari besar nasional', key: 'red', color: '#dc2626', bg: '#fef2f2' },
  islam: { label: 'Hari besar Islam', key: 'gold', color: '#d97706', bg: '#fffbeb' },
  tahunan: { label: 'Acara tahunan', key: 'slate', color: '#64748b', bg: '#f1f5f9' },
});

export const DEFAULT_ANNUAL_EVENTS = Object.freeze([
  { id: 'ann_haul_zubair', title: 'Haul KH. Zubair Dahlan', calType: 'hijri', day: 15, month: 9, note: '15 Ramadhan • PP Al-Anwar Sarang', enabled: true },
  { id: 'ann_haul_maimoen', title: 'Haul KH. Maimoen Zubair', calType: 'hijri', day: 5, month: 12, note: '5 Dzulhijjah • PP Al-Anwar Sarang', enabled: true },
]);

export const UNIFIED_SETTINGS_DEFAULTS = Object.freeze({
  calMode: 'hijri',
  calStandard: 'meeus', // Default Ephemeris Jean Meeus per PRD
  gerhanaMethod: 'ephemeris',
  mathlaMode: 'indonesia',
  imkanStd: 'mabims',
  isbatFollow: true,
  hijriCorr: 0,
  jamFmt: 'lokal', // 'lokal' | 'wis'
  preventAgendaConflict: true,
  location: DEFAULT_LOCATION,
  prayer: DEFAULT_PRAYER_CONFIG,
});

function zoneLabel(tz) {
  if (tz === 7) return 'WIB';
  if (tz === 8) return 'WITA';
  if (tz === 9) return 'WIT';
  return `UTC${tz >= 0 ? '+' : ''}${tz}`;
}

export function fmtSecHHMMSS(sec) {
  const s = ((Math.round(sec) % 86400) + 86400) % 86400;
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const r = s % 60;
  return `${calPad2(h)}:${calPad2(m)}:${calPad2(r)}`;
}

export function fmtSecHHMM(sec, roundUp = false) {
  const adj = roundUp ? Math.ceil(sec / 60) * 60 : Math.round(sec);
  const s = ((adj % 86400) + 86400) % 86400;
  return `${calPad2(Math.floor(s / 3600))}:${calPad2(Math.floor((s % 3600) / 60))}`;
}

/**
 * Pure DOM-free prayer schedule calculation matching v1.1-beta
 * (`calComputePrayerScheduleForYMDWithOpts`).
 */
export function computePrayerSchedule(gY, gM, gD, loc = DEFAULT_LOCATION, opts = {}) {
  const tz = Number.isFinite(loc.tz) ? loc.tz : 7;
  const latDeg = Number(loc.latDeg);
  const lonDeg = Number(loc.lonDeg);
  const zonaStr = zoneLabel(tz);

  const jdDay = gregToJD(gY, gM, gD);
  const jdUTMidday = (jdDay - 0.5) + ((12.0 - tz) / 24.0);
  const eph = calcSolarEphemerisUT(jdUTMidday);

  const decMode = opts.decMode || DEFAULT_PRAYER_CONFIG.decMode;
  const R_mail_ashol = 23 + 26 / 60 + 40 / 3600;
  let D_deg = eph.D_deg;
  if (decMode === 'manual_thul') {
    const [tD, tM, tS] = opts.thul || DEFAULT_PRAYER_CONFIG.thul;
    const L_deg = (((Math.abs(tD) + Math.abs(tM) / 60 + Math.abs(tS) / 3600) % 360) + 360) % 360;
    D_deg = asinD(sinD(L_deg) * sinD(R_mail_ashol));
  } else if (decMode === 'thul_auto') {
    D_deg = asinD(sinD(eph.apparentLon) * sinD(R_mail_ashol));
  }

  const eotHours = eph.eotMin / 60.0;
  const lonDaerah = tz * 15.0;
  const korBujurHours = (lonDaerah - lonDeg) / 15.0;
  const korTotalHours = -eotHours + korBujurHours;
  const mpHours = 12.0 + korTotalHours;

  const irtifa = { ...DEFAULT_PRAYER_CONFIG.irtifa, ...(opts.irtifa || {}) };
  const hMag = irtifa.hMag;
  const hIsya = irtifa.hIsya;
  const hSubuh = irtifa.hSub;
  const hDhuha = irtifa.hDhu;
  const hAshar = calcIrtifaAsharDeg(latDeg, D_deg).hDeg;

  const rSub = calcSudutWaktuAM(hSubuh, latDeg, D_deg);
  const rTer = calcSudutWaktuAM(hMag, latDeg, D_deg);
  const rDhu = calcSudutWaktuAM(hDhuha, latDeg, D_deg);
  const rAsh = calcSudutWaktuPM(hAshar, latDeg, D_deg);
  const rMag = calcMaghribFormulaSec(hMag, latDeg, D_deg, lonDeg, tz, eotHours);
  const rIsy = calcSudutWaktuPM(hIsya, latDeg, D_deg);

  const useIht = typeof opts.useIht === 'boolean' ? opts.useIht : DEFAULT_PRAYER_CONFIG.useIht;
  const iht = { ...DEFAULT_PRAYER_CONFIG.ihtiyat, ...(opts.ihtiyat || {}) };
  const getIht = (k) => (useIht ? (Number.isFinite(iht[k]) ? iht[k] : 0) : 0);
  const imsakBeforeSec = Number.isFinite(opts.imsakBeforeSec)
    ? opts.imsakBeforeSec
    : DEFAULT_PRAYER_CONFIG.imsakBeforeSec;

  const wIstRaw = mpHours * 3600;
  const wSub = (rSub.tPagi + korTotalHours) * 3600 + getIht('ihtSub');
  const wIms = wSub - imsakBeforeSec;
  const wTer = (rTer.tPagi + korTotalHours) * 3600 + getIht('ihtTer');
  const wDhu = (rDhu.tPagi + korTotalHours) * 3600 + getIht('ihtDhu');
  const wDzu = wIstRaw + getIht('ihtDzu');
  const wAsh = wIstRaw + rAsh.tHours * 3600 + getIht('ihtAsh');
  const wMag = rMag.maghribSec + getIht('ihtMag');
  const wIsy = wIstRaw + rIsy.tHours * 3600 + getIht('ihtIsy');

  const rawItems = [
    ['imsak', 'Imsak', wIms],
    ['subuh', 'Subuh', wSub],
    ['terbit', 'Terbit', wTer],
    ['dhuha', 'Dhuha', wDhu],
    ['dzuhur', 'Dzuhur', wDzu],
    ['ashar', 'Ashar', wAsh],
    ['maghrib', 'Maghrib', wMag],
    ['isya', "Isya'", wIsy],
  ];

  const list = rawItems.map(([key, name, sec]) => {
    const wis = calFormatWisTime24(sec, korTotalHours);
    return {
      key,
      name,
      sec: Math.round(sec),
      hhmm: fmtSecHHMM(sec, false),
      hhmmss: fmtSecHHMMSS(sec),
      wis12: wis.str12,
      wis24: wis.str24,
    };
  });

  const times = Object.fromEntries(list.map((it) => [it.key, it.hhmm]));
  const dateIso = `${String(gY).padStart(4, '0')}-${calPad2(gM)}-${calPad2(gD)}`;

  return {
    date: dateIso,
    location: { markazName: loc.markazName || 'Custom', latDeg, lonDeg, tz },
    zonaStr,
    declinationDeg: D_deg,
    eotMin: eph.eotMin,
    korTotalHours,
    ghurubRawSec: Math.round(rMag.maghribSec),
    maghribSec: Math.round(wMag),
    times,
    list,
  };
}

/**
 * Generates a 31-day prayer schedule cache compatible with WISmu LEDmu `set_prayer_schedule`.
 */
export function computePrayerCache31Days(startIso, loc = DEFAULT_LOCATION, opts = {}, days = 31) {
  const [y, m, d] = startIso.split('-').map(Number);
  const startJd = gregToJD(y, m, d);
  const cache = [];
  for (let i = 0; i < days; i++) {
    const dt = calDateFromJD(startJd + i);
    const sched = computePrayerSchedule(dt.year, dt.month, dt.day, loc, opts);
    cache.push({
      date: sched.date,
      times: {
        imsak: sched.times.imsak,
        subuh: sched.times.subuh,
        terbit: sched.times.terbit,
        dhuha: sched.times.dhuha,
        dzuhur: sched.times.dzuhur,
        ashar: sched.times.ashar,
        maghrib: sched.times.maghrib,
        isya: sched.times.isya,
      },
      ghurub_sec: sched.ghurubRawSec,
      kor_total_hours: sched.korTotalHours,
    });
  }
  return cache;
}

/**
 * Converts unified falak-core prayer settings to WISmu LEDmu `set_wis_config.hisab` contract.
 * Automatically disables autonomous mode if settings exceed firmware representable bounds,
 * signaling WISmu to rely on the 31-day precomputed cache instead.
 */
export function buildWismuAutonomousHisabPayload(opts = {}, capabilities = {}) {
  const irtifa = { ...DEFAULT_PRAYER_CONFIG.irtifa, ...(opts.irtifa || {}) };
  const iht = { ...DEFAULT_PRAYER_CONFIG.ihtiyat, ...(opts.ihtiyat || {}) };
  const decMode = opts.decMode || DEFAULT_PRAYER_CONFIG.decMode;
  const horizonSupported = capabilities.hisab_horizon_v2 === true;
  const horizon = horizonSupported ? irtifa.hMag : -0.833;
  const imsakMin = Math.round((opts.imsakBeforeSec ?? DEFAULT_PRAYER_CONFIG.imsakBeforeSec) / 60);
  const fajrDepth = Math.abs(irtifa.hSub);
  const ishaDepth = Math.abs(irtifa.hIsya);
  const dhuha = irtifa.hDhu;

  // Use base ihtiyat 0 and encode per-prayer ihtiyat explicitly in corrections (seconds)
  const useIht = opts.useIht !== false;
  const keys = [
    ['subuh', 'ihtSub'],
    ['terbit', 'ihtTer'],
    ['dhuha', 'ihtDhu'],
    ['dzuhur', 'ihtDzu'],
    ['ashar', 'ihtAsh'],
    ['maghrib', 'ihtMag'],
    ['isya', 'ihtIsy'],
  ];
  const corrections = {};
  let correctionValid = true;
  for (const [wKey, vKey] of keys) {
    const sec = Math.round(useIht ? (iht[vKey] || 0) : 0);
    if (!Number.isFinite(sec) || Math.abs(sec) > 3600) correctionValid = false;
    corrections[wKey] = Math.max(-3600, Math.min(3600, sec));
  }

  const representable =
    decMode === 'ephemeris' &&
    Math.abs(irtifa.hMag - horizon) < 1e-6 &&
    fajrDepth >= 12 && fajrDepth <= 25 &&
    ishaDepth >= 10 && ishaDepth <= 25 &&
    dhuha >= 0 && dhuha <= 15 &&
    Number.isInteger(imsakMin) && imsakMin >= 0 && imsakMin <= 30 &&
    horizon >= -5 && horizon <= 0;

  return {
    enabled: Boolean(representable && correctionValid),
    method: 'custom',
    source: 'falak-core-v1.1-beta',
    fajr_depth_deg: fajrDepth,
    isha_depth_deg: ishaDepth,
    dhuha_alt_deg: dhuha,
    horizon_deg: horizon,
    ihtiyat_min: 0,
    imsak_before_min: imsakMin,
    corrections_sec: corrections,
    fallback_mode: representable && correctionValid ? 'autonomous' : 'cache_31d',
  };
}

/**
 * Generates Hijri conversion + 31-day ghurub-bounded cache compatible with WISmu LEDmu `set_hijri_date`.
 */
export function buildWismuHijriPayload(gY, gM, gD, loc = DEFAULT_LOCATION, opts = {}) {
  const std = opts.calStandard || 'meeus';
  const mathlaMode = opts.mathlaMode || 'indonesia';
  const imkanStd = opts.imkanStd || 'mabims';
  const isbatFollow = Boolean(opts.isbatFollow);
  const isbatOverrides = opts.isbatOverrides || {};
  const hijriCorr = Math.max(-2, Math.min(2, Math.round(Number(opts.hijriCorr) || 0)));

  const prev = getCoreState();
  setCoreState({
    calStandard: std,
    mathlaMode,
    imkanStd,
    isbatFollow,
    isbatOverrides,
    hijriCorr,
    location: loc,
  });

  try {
    const startJd = gregToJD(gY, gM, gD);
    const cache = [];
    for (let i = 0; i < 31; i++) {
      const jd = startJd + i;
      const g = calDateFromJD(jd);
      const h = calGregToHijri(g.year, g.month, g.day);
      const sched = computePrayerSchedule(g.year, g.month, g.day, loc, opts.prayer || {});
      cache.push({
        date: sched.date,
        hijri_day: h.day,
        hijri_month: h.month,
        hijri_year: h.year,
        hijri_month_name: CAL_HIJRI_NAMES[h.month] || '',
        ghurub_sec: sched.ghurubRawSec,
        day_name: NAMA_HARI[calDateFromJD(jd).dow ?? (((jd + 1) % 7) + 7) % 7] || '',
        pasaran: calGetPasaran(jd),
      });
    }
    const today = cache[0];
    return {
      date: today.date,
      day: today.hijri_day,
      month: today.hijri_month,
      year: today.hijri_year,
      month_name: today.hijri_month_name,
      method: std,
      mathla_mode: mathlaMode,
      imkan_std: imkanStd,
      correction_days: hijriCorr,
      boundary: 'maghrib',
      cache,
    };
  } finally {
    setCoreState(prev);
  }
}

/**
 * Ported from WISmu `globalRashdulForYear` — powered by v1.1-beta `calcSolarEphemerisUT`.
 * Computes the two annual Istiwa' A'dhom / Rashdul Qiblat Global events (late May & mid-July).
 */
export function computeRashdulQiblatGlobal(year, tz = 7) {
  const windows = [[120, 175], [176, 230]];
  const zone = zoneLabel(tz);
  return windows.map(([startDay, endDay]) => {
    let best = null;
    for (let dayOfYear = startDay; dayOfYear <= endDay; dayOfYear++) {
      const jd = gregToJD(year, 1, 1) + dayOfYear - 1;
      const g = calDateFromJD(jd);
      const eph = calcSolarEphemerisUT((jd - 0.5) + (12 - HF_MAKKAH_LON / 15) / 24);
      const delta = Math.abs(eph.D_deg - HF_MAKKAH_LAT);
      if (!best || delta < best.delta) {
        best = { jd, g, eph, delta };
      }
    }
    const utcMinutes = 720 - 4 * HF_MAKKAH_LON - best.eph.eotMin;
    const localMinutes = utcMinutes + tz * 60;
    const localSec = Math.round(localMinutes * 60);
    let outJd = best.jd;
    let adjSec = localSec;
    if (adjSec >= 86400) { outJd += 1; adjSec -= 86400; }
    if (adjSec < 0) { outJd -= 1; adjSec += 86400; }
    const dt = calDateFromJD(outJd);
    return {
      date: `${String(dt.year).padStart(4, '0')}-${calPad2(dt.month)}-${calPad2(dt.day)}`,
      label: `${dt.day} ${CAL_MONTHS_SHORT[dt.month - 1]} ${dt.year}`,
      time: fmtSecHHMM(adjSec, false),
      timeFull: fmtSecHHMMSS(adjSec),
      zonaStr: zone,
      declinationDeg: best.eph.D_deg,
      makkahLatDiffDeg: best.delta,
    };
  });
}

function signedTurnDeg(deg) {
  let d = ((deg % 360) + 360) % 360;
  if (d > 180) d -= 360;
  return d;
}

/**
 * Ported from WISmu `findDailyRashdul` — powered by v1.1-beta `calGetBodyAltAz` and `hfComputeQiblaObj`.
 * Finds daily local times when shadows align straight with the Qibla bearing.
 */
export function computeRashdulQiblatDaily(gY, gM, gD, loc = DEFAULT_LOCATION) {
  const tz = Number.isFinite(loc.tz) ? loc.tz : 7;
  const q = hfComputeQiblaObj(loc.latDeg, loc.lonDeg);
  const bearing = q.azDeg;
  const jdDay = gregToJD(gY, gM, gD);
  const jdStart = (jdDay - 0.5) + (5.5 - tz) / 24;
  const jdEnd = (jdDay - 0.5) + (18.5 - tz) / 24;
  const step = 5 / (24 * 60);

  const evalDiff = (jdUT) => {
    const sun = calGetBodyAltAz('sun', jdUT, loc.latDeg, loc.lonDeg);
    const shadowAz = calFix360(sun.az + 180);
    return { value: signedTurnDeg(shadowAz - bearing), alt: sun.alt };
  };

  const results = [];
  let prevJd = jdStart;
  let prev = evalDiff(jdStart);
  for (let jd = jdStart + step; jd <= jdEnd; jd += step) {
    const cur = evalDiff(jd);
    if (
      prev.alt > 2 && cur.alt > 2 &&
      ((prev.value <= 0 && cur.value >= 0) || (prev.value >= 0 && cur.value <= 0)) &&
      Math.abs(prev.value - cur.value) < 30
    ) {
      let lo = prevJd, hi = jd;
      for (let i = 0; i < 24; i++) {
        const mid = 0.5 * (lo + hi);
        const dm = evalDiff(mid);
        if ((prev.value <= 0 && dm.value <= 0) || (prev.value >= 0 && dm.value >= 0)) lo = mid;
        else hi = mid;
      }
      const atJd = 0.5 * (lo + hi);
      if (!results.some((r) => Math.abs(r.jdUT - atJd) * 1440 < 20)) {
        const localFracDay = (atJd + 0.5 + tz / 24) % 1;
        const localSec = ((localFracDay + 1) % 1) * 86400;
        results.push({
          jdUT: atJd,
          sec: Math.round(localSec),
          time: fmtSecHHMMSS(localSec),
          zonaStr: zoneLabel(tz),
          qiblaAzimuthDeg: bearing,
        });
      }
    }
    prev = cur;
    prevJd = jd;
  }
  return {
    date: `${String(gY).padStart(4, '0')}-${calPad2(gM)}-${calPad2(gD)}`,
    qibla: q,
    events: results,
  };
}

/**
 * Convenience wrapper for annual eclipses with local markaz visibility and LF PBNU prayer status.
 */
export function computeEclipsesWithStatus(year, loc = DEFAULT_LOCATION) {
  const tz = Number.isFinite(loc.tz) ? loc.tz : 7;
  const eclipses = calComputeEclipsesYear(year);
  return eclipses.map((e) => {
    const local = e.kind === 'solar'
      ? calComputeLocalSolarEclipse(e.jdMax, loc.latDeg, loc.lonDeg)
      : calComputeLocalLunarEclipse(e, loc.latDeg, loc.lonDeg);
    const prayerStatus = gerhanaPrayerStatus(e, local);
    const dt = calDateFromJD(e.jdMax + tz / 24);
    const localDate = `${String(dt.year).padStart(4, '0')}-${calPad2(dt.month)}-${calPad2(dt.day)}`;
    const peakLocalSec = (((e.jdMax + 0.5 + tz / 24) % 1) + 1) % 1 * 86400;
    return {
      ...e,
      localDate,
      peakLocalTime: fmtSecHHMMSS(peakLocalSec),
      zonaStr: zoneLabel(tz),
      local,
      prayerStatus,
      indonesiaSummary: calEvalEclipseIndonesiaSummary(e),
    };
  });
}

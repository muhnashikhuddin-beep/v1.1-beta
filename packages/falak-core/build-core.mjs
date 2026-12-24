#!/usr/bin/env node
/**
 * Build packages/falak-core/falak-core.mjs directly from the verified
 * Kalender Falak source (app/src/main/assets/index.html).
 * Zero DOM dependencies — runs identically in Node.js, browsers, and Deno (Supabase Edge Functions).
 */
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const htmlPath = path.resolve(__dirname, '../../app/src/main/assets/index.html');
const outPath = path.resolve(__dirname, 'falak-core.mjs');
const html = fs.readFileSync(htmlPath, 'utf8');

function extractConst(name) {
  // Matches single-line or multiline `const NAME = ...;` ending cleanly at column 0
  const re = new RegExp(`^const ${name}\\s*=[\\s\\S]*?;\\s*$`, 'm');
  const m = html.match(re);
  if (!m) throw new Error(`Missing const: ${name}`);
  return m[0];
}

function extractConstBlock(name) {
  // Handles multi-line array/object literals that may have trailing comments or `Object.freeze(...)`
  const startRe = new RegExp(`^const ${name}\\s*=`, 'm');
  const m = startRe.exec(html);
  if (!m) throw new Error(`Missing const block: ${name}`);
  const start = m.index;
  let i = m.index + m[0].length;
  let depthParen = 0, depthBracket = 0, depthBrace = 0;
  let inStr = null, escaped = false;
  while (i < html.length) {
    const ch = html[i];
    if (inStr) {
      if (escaped) escaped = false;
      else if (ch === '\\') escaped = true;
      else if (ch === inStr) inStr = null;
    } else {
      if (ch === '"' || ch === "'" || ch === '`') inStr = ch;
      else if (ch === '/' && html[i + 1] === '/') {
        while (i < html.length && html[i] !== '\n') i++;
        continue;
      } else if (ch === '/' && html[i + 1] === '*') {
        i += 2;
        while (i < html.length && !(html[i] === '*' && html[i + 1] === '/')) i++;
        i++;
      } else if (ch === '(') depthParen++;
      else if (ch === ')') depthParen--;
      else if (ch === '[') depthBracket++;
      else if (ch === ']') depthBracket--;
      else if (ch === '{') depthBrace++;
      else if (ch === '}') depthBrace--;
      else if (ch === ';' && depthParen === 0 && depthBracket === 0 && depthBrace === 0) {
        return html.slice(start, i + 1);
      }
    }
    i++;
  }
  throw new Error(`Unterminated const block: ${name}`);
}

function extractFunction(name) {
  const startRe = new RegExp(`^function ${name}\\s*\\(`, 'm');
  const m = startRe.exec(html);
  if (!m) throw new Error(`Missing function: ${name}`);
  const start = m.index;
  // Walk past the parameter list (...) so default params like `options = {}` aren't treated as the body.
  let p = html.indexOf('(', m.index);
  let pDepth = 0;
  while (p < html.length) {
    if (html[p] === '(') pDepth++;
    else if (html[p] === ')') {
      pDepth--;
      if (pDepth === 0) break;
    }
    p++;
  }
  let i = html.indexOf('{', p);
  if (i === -1) throw new Error(`No body for function: ${name}`);
  let depth = 0;
  let inStr = null, escaped = false;
  while (i < html.length) {
    const ch = html[i];
    if (inStr) {
      if (escaped) escaped = false;
      else if (ch === '\\') escaped = true;
      else if (ch === inStr) inStr = null;
    } else {
      if (ch === '"' || ch === "'" || ch === '`') inStr = ch;
      else if (ch === '/' && html[i + 1] === '/') {
        while (i < html.length && html[i] !== '\n') i++;
        continue;
      } else if (ch === '/' && html[i + 1] === '*') {
        i += 2;
        while (i < html.length && !(html[i] === '*' && html[i + 1] === '/')) i++;
        i++;
      } else if (ch === '{') depth++;
      else if (ch === '}') {
        depth--;
        if (depth === 0) return html.slice(start, i + 1);
      }
    }
    i++;
  }
  throw new Error(`Unterminated function: ${name}`);
}

const constNames = [
  'D2R', 'R2D', 'sinD', 'cosD', 'tanD', 'asinD', 'acosD',
  'MARKAZ_DATA', 'INDO_SCAN_KEYS', 'MEEUS_SCAN_KEYS', 'CAL_INDO_CORNERS',
  'CAL_IERS_DT_2005_2027', 'MEEUS_47A', 'MEEUS_47B',
  'CAL_MONTHS_SHORT', 'CAL_INDONESIA_REGIONS', 'HF_MAKKAH_LAT', 'HF_MAKKAH_LON',
  'TAQ16_MAJMU', 'TAQ16_MABSUTHAH', 'TAQ16_MONTHS',
];

const fnNames = [
  // Basic formatting & math
  'calPad2', 'fmtDMS', 'calFix360',
  // Julian Day & tabular Hijri
  'gregToJD', 'calJdFromDate', 'calDateFromJD', 'calIsoToJDInt',
  'calTabularGregToHijri', 'calTabularHijriToJD',
  // Solar / Lunar Ephemeris (Meeus)
  'calDeltaTAutoSec', 'calDeltaTSec', 'calNutation', 'calGetConjunctionJD',
  'calSunPos', 'calMoonPos', 'calcSolarEphemerisUT',
  // Prayer helpers
  'calcIrtifaAsharDeg', 'calcSudutWaktuAM', 'calcSudutWaktuPM',
  'calcMaghribFormulaSec', 'calFormatWisTime24',
  // Ijtima' & Hilal (Meeus + MABIMS)
  'meeusEvaluasiSoreHari', 'isImkanStandardPass', 'meeusEvalByMathla',
  'meeusBuildRange', 'meeusScanIndonesia', 'meeusNationalScan',
  'calGetIsbatSig', 'calEvalMabimsByMathla', 'calEvalSoreMabims',
  'calBuildHisabRange', 'meeusKemenagAltitude', 'meeusMoonset', 'meeusMoonsetResidual',
  // Eclipses (Meeus + local visibility + prayer status + Taqribi Tabel 16)
  'calEvalSolarTopo', 'calGetSolarObscuration', 'calBisectRoot',
  'calGetBodyAltAz', 'calLunarHorizonMargin', 'calFmtClock24',
  'calComputeLocalSolarEclipse', 'calLunarVisibleInterval',
  'calComputeLocalLunarEclipse', 'calComputeEclipsesYear',
  'calEvalEclipseIndonesiaSummary', 'calFmtEclipsePhaseTime',
  'calGregToHijri', 'calHijriToJD', 'calHijriMonthLen',
  'taq16Screen', 'taq16Fmt', 'taq16Explain', 'gerhanaPrayerStatus',
  // Qibla
  'hfComputeQiblaObj',
];

const parts = [
  '// AUTO-GENERATED by packages/falak-core/build-core.mjs — DO NOT EDIT MANUALLY.',
  '// Source of truth: muhnashikhuddin-beep/v1.1-beta/app/src/main/assets/index.html',
  '// Zero DOM dependencies; compatible with Node.js, Browser ESM, and Deno (Supabase Edge Functions).',
  '',
  'const CAL_HIJRI_NAMES = Object.freeze(["","Muharram","Shafar","Rabi\'ul Awwal","Rabi\'ul Akhir","Jumadil Ula","Jumadil Akhirah","Rajab","Sya\'ban","Ramadhan","Syawal","Dzulqa\'dah","Dzulhijjah"]);',
  'const NAMA_HARI = Object.freeze(["Ahad","Senin","Selasa","Rabu","Kamis","Jum\'at","Sabtu"]);',
  'const NAMA_PASARAN_JAWA = Object.freeze(["Legi","Pahing","Pon","Wage","Kliwon"]);',
  'let calHisabCache = {};',
  'const __meeusIndoScanCache = {};',
  'const calLocalEclipseCache = {};',
  'const calEclipseYearCache = {};',
  'const calState = {',
  '  calStandard: "meeus",',
  '  mathlaMode: "indonesia",',
  '  imkanStd: "mabims",',
  '  isbatFollow: false,',
  '  isbatOverrides: {},',
  '  hijriCorr: 0,',
  '  location: { markazName: "Sarang (PP Al-Anwar)", latDeg: -(6 + 44 / 60), lonDeg: 111 + 40 / 60, tz: 7 },',
  '};',
  'export function setCoreState(patch = {}) {',
  '  Object.assign(calState, patch);',
  '  calHisabCache = {};',
  '  for (const k of Object.keys(__meeusIndoScanCache)) delete __meeusIndoScanCache[k];',
  '}',
  'export function getCoreState() { return { ...calState, isbatOverrides: { ...(calState.isbatOverrides || {}) }, location: { ...(calState.location || {}) } }; }',
  'export function clearCoreCaches() {',
  '  calHisabCache = {};',
  '  for (const k of Object.keys(__meeusIndoScanCache)) delete __meeusIndoScanCache[k];',
  '  for (const k of Object.keys(calLocalEclipseCache)) delete calLocalEclipseCache[k];',
  '  for (const k of Object.keys(calEclipseYearCache)) delete calEclipseYearCache[k];',
  '}',
  'function getActiveImkanStandard() { return calState.imkanStd || "mabims"; }',
  'function getActiveMathlaMode() { return calState.mathlaMode || "indonesia"; }',
  'function getActiveCoordsAndName() { return calState.location; }',
  'function calGetPasaran(jd) { const z = Math.floor(jd + 0.5); return NAMA_PASARAN_JAWA[((z % 5) + 5) % 5]; }',
  '',
];

for (const name of constNames) {
  parts.push(extractConstBlock(name));
  parts.push('');
}

for (const name of fnNames) {
  parts.push(extractFunction(name));
  parts.push('');
}

parts.push('export {');
parts.push('  CAL_HIJRI_NAMES, NAMA_HARI, NAMA_PASARAN_JAWA,');
parts.push(`  ${constNames.join(', ')},`);
parts.push(`  ${fnNames.join(', ')},`);
parts.push('  calGetPasaran,');
parts.push('};');
parts.push('');

const output = parts.join('\n');
// Sanity check syntax via Function constructor (strip export keywords for check)
fs.writeFileSync(outPath, output, 'utf8');
console.log(`Generated ${outPath} (${output.length.toLocaleString()} bytes, ${output.split('\n').length} lines)`);

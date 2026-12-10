// Run from project root: node tests/ephemeris-kemenag.cjs
// Regression of astronomical core, not an Android instrumentation test.
const fs = require('node:fs');
const assert = require('node:assert/strict');
const path = require('node:path');
const html = fs.readFileSync(path.join(__dirname,'../app/src/main/assets/index.html'),'utf8');
const scripts = [...html.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi)].map(m=>m[1]);
for (const src of scripts) new Function(src); // syntax check entire inline script
const constants = ['D2R','R2D','sinD','cosD','tanD','asinD','acosD','CAL_IERS_DT_2005_2027','MEEUS_47A','MEEUS_47B','MARKAZ_DATA','INDO_SCAN_KEYS','MEEUS_SCAN_KEYS','CAL_INDO_CORNERS'];
const functions = ['calJdFromDate','calDateFromJD','calTabularHijriToJD','calDeltaTAutoSec','calDeltaTSec','calNutation','calGetConjunctionJD','calSunPos','calMoonPos','calFix360','meeusEvaluasiSoreHari','isImkanStandardPass','meeusEvalByMathla','meeusBuildRange','meeusScanIndonesia','meeusNationalScan','calGetIsbatSig','calEvalMabimsByMathla','calEvalSoreMabims','calBuildHisabRange','calIsoToJDInt','meeusKemenagAltitude','meeusMoonset','meeusMoonsetResidual'];
const source = [...constants.map(n=>html.match(new RegExp('^const '+n+'\\s*=.*?;\\s*$','ms'))?.[0]),...functions.map(n=>html.match(new RegExp('^function '+n+'\\(.*?^\\}','ms'))?.[0])];
assert(source.every(Boolean),'Extraction missing a function or constant');
new Function('assert', source.join('\n')+`
let calHisabCache = {}; const __meeusIndoScanCache = {}; const calState = {calStandard:'meeus',mathlaMode:'indonesia',isbatFollow:false,isbatOverrides:{}};
function getActiveImkanStandard(){return 'mabims';} function getActiveMathlaMode(){return 'indonesia';}
const day=(y,m,d)=>Math.floor(calJdFromDate(y,m,d,12)+0.5);
const iso=jd=>{const v=calDateFromJD(jd);return [v.year,String(v.month).padStart(2,'0'),String(v.day).padStart(2,'0')].join('-');};
const e=meeusEvaluasiSoreHari(day(2026,2,17),1447,9,-(7+4/60+26/3600),106+31/60+52/3600,137,7);
const moonset=meeusMoonset(e);
// Reference: Ephemeris Hisab Rukyat 2026, pp. 444-454; Cibeas example, elevation 137m.
const ref={ij:19*3600+60+1.18,gh:18*3600+18*60+42.61,center:-(1+5/60+8.49/3600),elong:1+1/60+38.88/3600,lag:-(3+27.15/60)};
const errors={ijtimak_s:e.ijLocalSec-ref.ij,ghurub_s:e.ghurubSec-ref.gh,tinggi_arcsec:(e.hCenter-ref.center)*3600,elongasi_arcsec:(e.elongasi-ref.elong)*3600,mukts_s:(moonset.lagMinutes-ref.lag)*60};
console.log('Cibeas: signed differences vs book',errors);
assert(Math.abs(errors.ijtimak_s)<30); assert(Math.abs(errors.ghurub_s)<10); assert(Math.abs(errors.tinggi_arcsec)<60); assert(Math.abs(errors.elongasi_arcsec)<60); assert(Math.abs(errors.mukts_s)<15);
assert(Math.abs(e.hUpper-e.hCenter-e.sdMoon)<1e-10); assert(Math.abs(e.hCenter-e.hLower-e.sdMoon)<1e-10); assert(!e.isLolos);
const refs=['2026-01-20','2026-02-19','2026-03-21','2026-04-19','2026-05-18','2026-06-16','2026-07-16','2026-08-14','2026-09-13','2026-10-12','2026-11-11','2026-12-10'];
const cal=calBuildHisabRange(1446,1450,-7.16,112.6,7,false);
const detail=meeusBuildRange(1446,1450,-7.16,112.6,7,'indonesia','mabims');
for(let i=0;i<12;i++){const hm=((7+i)%12)+1,hy=i<5?1447:1448,key=hy+'_'+hm; const entry=cal.byKey[key]; assert.equal(iso(entry.startJD),refs[i]); assert.equal(detail[key].startJD,entry.startJD); assert([29,30].includes(entry.length)); console.log(key,iso(entry.startJD));}
const scan=meeusNationalScan(day(2026,2,17),1447,9,'mabims');
assert.equal(scan.rows.length,MEEUS_SCAN_KEYS.length); assert.equal(scan.hits.length,0);
assert.equal(new Set(scan.rows.map(r=>r.key)).size,scan.rows.length);
assert.deepEqual([...new Set(scan.rows.map(r=>r.tz))].sort(),[7,8,9]);
assert.equal(scan.rows.filter(r=>r.kind==='rukyat').length,19);
assert(scan.rows.every(r=>[r.h_deg,r.hHakiki,r.hTopo,r.EL_deg,r.maghribLocalSec,r.umurJam].every(Number.isFinite)));
assert(scan.rows.some(r=>r.key==='uji_79'));
const next=meeusNationalScan(day(2026,2,18),1447,9,'mabims'); assert.equal(next.hits.length,next.rows.length);
const may=meeusNationalScan(day(2026,5,17),1447,12,'mabims'); assert.equal(may.hits.length,may.rows.length);
const dec=meeusNationalScan(day(2026,12,9),1448,7,'mabims'); assert(dec.hits.length>0&&dec.hits.length<dec.rows.length);
console.log('National scan counts', {total:scan.rows.length, sites:scan.rows.filter(r=>r.kind==='rukyat').length, feb17:scan.hits.length, feb18:next.hits.length, may17:may.hits.length, dec9:dec.hits.length});
console.log("Dec 9 passing marks",dec.hits.map(r=>({name:r.name,mar_i:r.h_deg.toFixed(4),elongasi:r.EL_deg.toFixed(4)})));
console.log('PASS: 12/12 predictions, Cibeas, national scans, shared calendar/ijtima core, and JS syntax.');
`)(assert);

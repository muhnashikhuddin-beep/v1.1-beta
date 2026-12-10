"""Regression for Ramadan 1448 and three lunar eclipse types; offline Chromium."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import sys
html=(Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').read_text()
html=html.replace('<head>', '''<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>''',1)
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
 for width in [360,411,1280]:
  page=b.new_page(viewport={'width':width,'height':900},is_mobile=width<600,has_touch=width<600)
  errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.route('**/*',lambda r:r.abort())
  page.set_content(html,wait_until='domcontentloaded',timeout=30000)
  result=page.evaluate('''()=>{
    let n=0;const check=(v,m)=>{if(!v)throw Error(m);n++};const $=id=>document.getElementById(id);
    const loc={latDeg:-6.73,lonDeg:111.66,tz:7,markazName:'Sarang'};
    const day=(e,tz=7)=>{let d=calDateFromJD(e.jdMax+tz/24);return [d.year,d.month,d.day].join('-')};
    const lunar=(y,d)=>calComputeEclipsesYear(y).find(e=>e.kind==='lunar'&&day(e)===d);
    const feb=lunar(2027,'2027-2-21'),march=lunar(2026,'2026-3-3'),aug=lunar(2026,'2026-8-28');
    check(feb&&feb.lunarType==='penumbral'&&feb.magU<0&&feb.magP>0,'Feb eclipse type');
    check(feb.sdU===null&&feb.sdT===0&&feb.sdP>0,'no fictional umbral contacts');
    check(march&&march.lunarType==='total'&&march.sdP>march.sdU&&march.sdU>march.sdT&&march.sdT>0,'total');
    check(aug&&aug.lunarType==='partial'&&aug.sdP>aug.sdU&&aug.sdU>0&&aug.sdT===0,'partial');
    // NASA contacts 04:12:20, 06:12:50, 08:13:19 WIB; approximate Meeus tolerance 5 minutes.
    const target=calJdFromDate(2027,2,21,0)-7/24;
    const seconds=j=>(j-target)*86400;
    check(Math.abs(seconds(feb.jdMax-feb.sdP/1440)-(4*3600+12*60+20))<300,'P1 reference');
    check(Math.abs(seconds(feb.jdMax)-(6*3600+12*60+50))<120,'maximum reference');
    check(Math.abs(seconds(feb.jdMax+feb.sdP/1440)-(8*3600+13*60+19))<300,'P4 reference');
    check(Math.abs(feb.magP-.9266)<.02&&Math.abs(feb.magU+.0569)<.02,'magnitude reference');
    const sar=calComputeLocalLunarEclipse(feb,loc.latDeg,loc.lonDeg);
    check(sar.visible&&sar.cutEnd&&!sar.peakVisible&&!sar.umbra.visible,'Sarang partial phase before moonset');
    check(sar.jdVisStart===sar.jdP1&&sar.jdVisEnd<feb.jdMax,'local vs global maximum');
    const gr=calComputeLocalLunarEclipse(feb,-7.16,112.6);
    check(gr.visible&&Math.abs(seconds(gr.jdVisEnd)-(5*3600+34*60))<240,'Gresik moonset reference');
    check(!calComputeLocalLunarEclipse(feb,-2.54,140.70).visible,'Jayapura below horizon');
    check(calEvalEclipseIndonesiaSummary(feb).count===6,'consistent sampled regions');
    const bound=gerhanaGetHijriYearBounds(1448),range=calGetEclipsesForRange(bound.jdStart,bound.jdEnd,loc,false);
    check(range.list.filter(e=>e.kind==='lunar').length===2,'1448 two lunar eclipses');
    check(range.byIso['2027-02-21'].some(e=>e.id===feb.id),'calendar inclusion');
    const q=computeQathiLunarEclipse(1448,9,loc.latDeg,loc.lonDeg,7),comp=gerhanaCompareEph(q,loc);
    check(comp.found&&comp.visible&&comp.lunarType==='penumbral','Qathi comparator');
    check(gerhanaCompareHtml(q,loc).includes('Jenis gerhana hasil kedua metode berbeda.'),'type difference flagged');
    appApplyTabUI('gerhana');gerhanaState.yearH=1448;gerhanaSetMethod('ephemeris');
    const body=$('gerhanaLunarBody');check(body.textContent.includes('Gerhana Bulan Penumbra')&&body.textContent.includes('21 Februari 2027'),'visible Ramadan card');
    check(body.querySelectorAll('.gerh-item-card').length===2,'two lunar cards');
    check(body.textContent.includes('Puncak global')&&body.textContent.includes('hingga Bulan terbenam'),'peak vs local label');
    calOpenEclipseModal(feb.id,true);let t=$('eclipseModalBody').textContent;
    check(t.includes('Awal Penumbra (P1)')&&t.includes('Akhir Penumbra (P4)')&&!t.includes('Awal Sebagian (U1)')&&!t.includes('Akhir Sebagian (U4)'),'only genuine phases');
    check(t.includes('tidak memasuki umbra')&&t.includes('di bawah ufuk')&&!/NaN|undefined|Infinity/.test(t),'correct modal labels and finite');
    calCloseModal('eclipseModal');
    const augEntry=range.list.find(e=>e.id===aug.id);calOpenEclipseModal(augEntry.id,true);t=$('eclipseModalBody').textContent;
    check(t.includes('Awal Sebagian (U1)')&&t.includes('Akhir Sebagian (U4)')&&!t.includes('Awal Total (U2)'),'partial phases intact');
    calCloseModal('eclipseModal');gerhanaSetMethod('qathi');
    check($('gerhanaLunarBody').textContent.includes('Gerhana Bulan Penumbra • 21 Feb 2027'),'UI comparison correct');
    gerhanaSetMethod('taqribi');check(!$('gerhanaTaq16Host').hidden,'table retained');
    return {checks:n,P1:calFmtEclipsePhaseTime(sar.jdP1,7,false),max:calFmtEclipsePhaseTime(feb.jdMax,7,false),P4:calFmtEclipsePhaseTime(sar.jdP4,7,false),sarangEnd:calFmtEclipsePhaseTime(sar.jdVisEnd,7,false),magP:feb.magP,magU:feb.magU};
  }''')
  assert not errors, errors
  print(width,result,flush=True)
  page.close()
 b.close()

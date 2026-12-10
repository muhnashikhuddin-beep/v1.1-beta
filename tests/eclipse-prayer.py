"""Verify prayer-status presentation separately from astronomical visibility."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import sys
html=(Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').read_text()
html=html.replace('<head>', '''<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>''',1)
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
 for width in [320,411,1280]:
  page=b.new_page(viewport={'width':width,'height':900},is_mobile=width<600,has_touch=width<600)
  errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.route('**/*',lambda r:r.abort())
  page.set_content(html,wait_until='domcontentloaded',timeout=30000)
  result=page.evaluate('''()=>{
   let n=0; const check=(v,m)=>{if(!v)throw Error(m);n++};const $=id=>document.getElementById(id);
   const loc={latDeg:-6.73,lonDeg:111.66,tz:7,markazName:'Sarang'};
   const date=e=>{const d=calDateFromJD(e.jdMax+7/24);return [d.year,d.month,d.day].join('-')};
   const find=(year,kind,d)=>calComputeEclipsesYear(year).find(e=>e.kind===kind&&date(e)===d);
   const feb=find(2027,'lunar','2027-2-21'), dec=find(2011,'lunar','2011-12-10'),nov=find(2011,'solar','2011-11-25'),mar=find(2016,'solar','2016-3-9');
   check(calComputeLocalLunarEclipse(feb,loc.latDeg,loc.lonDeg).visible,'penumbra above horizon');
   check(gerhanaPrayerAt(feb,loc).state==='no','penumbra no sunnah');
   check(gerhanaPrayerAt(dec,loc).state==='yes','lunar umbra visible');
   check(gerhanaPrayerAt(nov,loc).state==='no','solar not visible');
   check(gerhanaPrayerAt(mar,loc).state==='yes','solar visible');
   check(gerhanaPrayerStatus({kind:'lunar',sdU:20,lunarType:'partial'},{visible:true,umbra:{visible:false}}).state==='no','penumbra only despite global partial');
   check(gerhanaPrayerStatus(null,null).state==='unknown','unknown evidence');
   check(![...document.querySelectorAll('.gerhana-m-btn')].some(e=>/^\\d+\\./.test(e.textContent.trim())),'no numbered tabs');
   appApplyTabUI('gerhana');gerhanaState.yearH=1448;
   for(const method of ['ephemeris','qathi','taqribi']){
    gerhanaSetMethod(method);
    const heads=[$('gerhanaSolarHeadTitle'),$('gerhanaLunarHeadTitle')];
    check(heads.every(h=>!/\\(\\d+\\)/.test(h.textContent)),'no count '+method);
    const cards=[...document.querySelectorAll('#gerhanaSolarBody .gerh-item-card,#gerhanaLunarBody .gerh-item-card')];
    check(cards.length>0&&cards.every(c=>c.querySelectorAll('.gerh-prayer-status').length===1&&!c.querySelector('.ecl-vis-pill')),'primary prayer status '+method);
    check(cards.every(c=>c.querySelector('.gerh-prayer-status').scrollWidth<=c.querySelector('.gerh-prayer-status').clientWidth+1),'no clipping '+method);
    if(method==='ephemeris'||method==='qathi'){
      const card=cards.find(c=>c.textContent.includes('21 Februari 2027'));
      check(card&&card.querySelector('.gerh-prayer-status').dataset.prayerState==='no','Ramadan '+method);
      if(method==='qathi')check(card.querySelector('.gerh-prayer-reason').textContent.includes('Acuan: pembanding Ephemeris'),'transparent source');
    }
   }
   gerhanaSetMethod('ephemeris');calOpenEclipseModal(feb.id,true);
   check($('eclipseModalBody').querySelector('.gerh-prayer-status').dataset.prayerState==='no','modal prayer status');
   check($('eclipseModalBody').textContent.includes('Tidak disunnahkan sholat gerhana pada seluruh titik uji Indonesia'),'regional prayer status');
   check($('eclipseModalBody').textContent.includes('Awal Penumbra (P1)'),'astronomy retained');
   calCloseModal('eclipseModal');gerhanaSetMethod('qathi');
   const q=Object.values(gerhanaQathiDetailStore).find(it=>it.kind==='lunar'&&it.blnH===9);gerhanaOpenQathiDetail(q.id);
   check($('gerhanaTaqribiDetailBody').querySelector('.gerh-prayer-status').dataset.prayerState==='no','Qathi detail');
   gerhanaCloseTaqribiDetail();
   return n;
  }''')
  assert not errors, errors
  print(width,result,flush=True)
  page.close()
 b.close()

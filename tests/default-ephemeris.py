"""Test Ephemeris startup, legacy state, manual selection, and reset."""
from pathlib import Path
import sys, json
from playwright.sync_api import sync_playwright
html=(Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').read_text()
def with_store(data):
 return html.replace('<head>', '<head><script>const __testStore='+json.dumps(data).replace('</','<\\/')+';Object.defineProperty(window,"localStorage",{value:{getItem:k=>Object.hasOwn(__testStore,k)?__testStore[k]:null,setItem:(k,v)=>{__testStore[k]=String(v)},removeItem:k=>delete __testStore[k],clear:()=>{for(const k in __testStore)delete __testStore[k]},key:i=>Object.keys(__testStore)[i]??null,get length(){return Object.keys(__testStore).length}}});</script>',1)
with sync_playwright() as p:
 b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
 for width in [360,411,1280]:
  page=b.new_page(viewport={'width':width,'height':870},is_mobile=width<768,has_touch=width<768,timezone_id='Asia/Jakarta')
  errors=[]
  page.on('pageerror',lambda e:errors.append(str(e)))
  page.route('http*://**/*',lambda r:r.abort())
  page.set_content(with_store({}),wait_until='domcontentloaded')
  page.wait_for_function('window.__falakInitialized && window.__meeusDetailCtx')
  print(width, 'fresh:',page.evaluate('''() => {
   const $=id=>document.getElementById(id);let n=0;
   const check=(ok,msg)=>{if(!ok)throw Error(msg);n++};
   const valid=el=>el.textContent.trim()&&!/\\b(?:NaN|Infinity|undefined)\\b/.test(el.textContent);
   check(appHisabMethod==='meeus','startup ijtima');
   check($('inIjtimaMethod').value==='meeus','ijtima select');
   check($('dtIjtimaMethodPills').querySelector('.active').dataset.method==='meeus','ijtima desktop');
   check($('optMethodMeeus').classList.contains('active'),'ijtima modal');
   check(gerhanaState.method==='ephemeris','startup gerhana');
   check($('gerhanaMethodSel').value==='ephemeris','gerhana select');
   check($('btnGerhMetEphemeris').classList.contains('active'),'gerhana active button');
   const standard=calState.calStandard;
   openIjtimaDirect();check(valid($('natijahContainer'))&&!!window.__meeusDetailCtx,'ijtima output');
   for(const m of ['qathi','taqribi','meeus']){onIjtimaMethodSelect(m);check(appHisabMethod===m&&$('inIjtimaMethod').value===m&&valid($('natijahContainer')),'manual ijtima '+m)}
   appApplyTabUI('gerhana');gerhanaState.yearH=1448;gerhanaRenderTab();
   check($('gerhanaLunarHeadTitle').textContent.includes('EPHEMERIS'),'gerhana heading');
   check($('gerhanaLunarBody').textContent.includes('21 Februari 2027'),'Ramadan event');
   for(const m of ['qathi','taqribi','ephemeris']){gerhanaSetMethod(m);check(gerhanaState.method===m&&$('gerhanaMethodSel').value===m&&valid($('gerhanaLunarBody')),'manual gerhana '+m)}
   check(calState.calStandard===standard,'calendar method unchanged');
   onIjtimaMethodSelect('qathi');gerhanaSetMethod('taqribi');
   appApplyTabUI('kalender');openIjtimaDirect();check(appHisabMethod==='qathi','session ijtima');
   appApplyTabUI('gerhana');check(gerhanaState.method==='taqribi','session gerhana');
   const raw=JSON.parse(localStorage.getItem(STORAGE_KEY_FALAK)||'{}');raw.hisabMethod='qathi';raw.markaz='sarang';raw.jamFmt='wis';localStorage.setItem(STORAGE_KEY_FALAK,JSON.stringify(raw));
   return n;
  }'''),flush=True)
  saved=page.evaluate('JSON.parse(JSON.stringify(__testStore))');page.close()
  page=b.new_page(viewport={'width':width,'height':870},is_mobile=width<768,has_touch=width<768,timezone_id='Asia/Jakarta')
  page.on('pageerror',lambda e:errors.append(str(e)))
  page.on('dialog',lambda d:d.accept())
  page.route('**/*',lambda r:r.abort())
  page.set_content(with_store(saved),wait_until='domcontentloaded');page.wait_for_function('window.__falakInitialized && window.__meeusDetailCtx')
  print(width,'legacy + reset:',page.evaluate('''() => {
   let n=0;const check=(ok,msg)=>{if(!ok)throw Error(msg);n++};const $=id=>document.getElementById(id);
   check(appHisabMethod==='meeus'&&$('inIjtimaMethod').value==='meeus','legacy Qathi overridden');
   check(gerhanaState.method==='ephemeris'&&$('gerhanaMethodSel').value==='ephemeris','gerhana restart');
   check($('inMarkaz').value==='sarang'&&$('inJamFmt').value==='wis','other prefs restored');
   onIjtimaMethodSelect('taqribi');gerhanaSetMethod('qathi');
   resetLastState();
   check(appHisabMethod==='meeus'&&$('inIjtimaMethod').value==='meeus','reset ijtima');
   check(gerhanaState.method==='ephemeris'&&$('gerhanaMethodSel').value==='ephemeris','reset gerhana');
   check(normalizeHisabMethod('invalid')==='meeus','invalid method fallback');
   gerhanaSetMethod('invalid');check(gerhanaState.method==='ephemeris','invalid eclipse fallback');
   return n;
  }'''),flush=True)
  assert not errors, errors
  page.close()
 b.close()

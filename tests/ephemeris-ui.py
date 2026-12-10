"""Browser regression: pip install playwright; requires installed Chromium.
Run: python tests/ephemeris-ui.py [chromium executable]
Tests HTML via set_content offline with localStorage fallback for about:blank.
"""
from pathlib import Path
import sys
from playwright.sync_api import sync_playwright
html = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/index.html').read_text()
html=html.replace('<head>','''<head><script>try { localStorage.getItem('test'); } catch(e) { const data={}; Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}}); }</script>''',1)
with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    for width in [411,1280]:
        page=browser.new_page(viewport={'width':width,'height':870},is_mobile=width==411,has_touch=width==411)
        errors=[]
        page.on('pageerror',lambda exc:errors.append(str(exc)))
        page.route('**/*',lambda route:route.abort())
        page.set_content(html,wait_until='domcontentloaded',timeout=30000)
        result=page.evaluate('''() => {
          const fail = msg => {throw new Error(msg);};
          const check = (ok,msg) => {if(!ok)fail(msg);};
          const $=id=>document.getElementById(id);
          const finite=e=>['jdCivilDay','jdGhurubExact','ghurubSec','hb','hTopo','hCenter','hUpper','hLower','elongasi','jdIjtimakUT','ijLocalSec','umurJam'].every(k=>Number.isFinite(e[k]));
          const validText=el=>el.textContent.trim() && !/\\b(?:NaN|undefined|Infinity)\\b/.test(el.textContent);
          calState.isbatFollow=false; calState.calStandard='meeus';
          appApplyTabUI('natijah','kesimpulan');
          ijtimaPageCfg.mathlaMode='indonesia'; ijtimaPageCfg.imkanStd='mabims';
          $('inTahun').value='1447'; $('inBulan').value='8';
          onIjtimaMethodSelect('meeus');
          check(appHisabMethod==='meeus','switch method');
          let tested=0,istikmal=0;
          for (const mode of ['indonesia','markaz']) {
            ijtimaPageCfg.mathlaMode=mode;
            for(let i=0;i<12;i++) {
              const hy=i<5?1447:1448,hm=(7+i)%12+1;
              $('inTahun').value=String(hy); $('inBulan').value=String(hm);
              $('inBulan').dispatchEvent(new Event('change'));
              const ctx=window.__meeusDetailCtx;
              check(ctx.tahunInput===hy&&ctx.bulanInput===hm,'input not applied');
              check(finite(ctx.ev29)&&finite(ctx.ev30),'NaN in computed context '+hy+'/'+hm);
              check(ctx.ev30.jdCivilDay===ctx.ev29.jdCivilDay+1,'day 30 offset');
              const eff=getIjtimaEffectiveParams(), loc=eff.loc, min=Math.floor((hy-1)/3)*3;
              const entries=calBuildHisabRange(min,min+4,loc.latDeg,loc.lonDeg,loc.tz,false,{method:'meeus',mathlaMode:mode,imkanStd:'mabims'}).byKey;
              const prev=entries[(hm===1?hy-1:hy)+'_'+(hm===1?12:hm-1)];
              check(ctx.ev29.jdCivilDay===prev.startJD+28,'day 29/calendar mismatch');
              check(prev.day29JD===ctx.ev29.jdCivilDay,'shared day29JD mismatch');
              check(entries[hy+'_'+hm].startJD===ctx.ev29.jdCivilDay+(ctx.hasIstikmal?2:1),'start/calendar mismatch');
              check(validText($('natijahContainer')),'invalid main result');
              $('natijahContainer').querySelector('.rukyat-detail-direct-btn').click();
              check(validText($('meeusDetailContainer')),'invalid details');
              check($('meeusDetailContainer').textContent.includes('Hakiki geosentrik'),'missing hakiki');
              if(ctx.hasIstikmal) {
                istikmal++;
                $('btnMeeusSwitchDay2930').click();
                check(validText($('meeusDetailContainer'))&&$('meeusDetailContainer').textContent.includes('Sore ke-30 Istikmal'),'invalid day 30 detail');
                $('btnMeeusSwitchDay2930').click();
              }
              ijtimaBackToKesimpulan(); tested++;
            }
          }
          // National comparison: visible even if local markaz passes; test both days and filters.
          ijtimaPageCfg.mathlaMode='indonesia';
          $('inTahun').value='1447'; $('inBulan').value='9';
          $('inBulan').dispatchEvent(new Event('change'));
          let box=$('meeusNationalTest'); check(box,'missing national panel');
          box.open=true; renderMeeusNationalTest();
          check($('nationalRows').rows.length===MEEUS_SCAN_KEYS.length,'incomplete national table');
          check($('nationalRows').querySelectorAll('.national-state.pass').length===0,'unexpected Ramadan first-day pass');
          check(validText($('nationalResultSummary'))&&validText($('nationalRows')),'invalid national output');
          $('nationalDay').value='30'; $('nationalDay').dispatchEvent(new Event('change'));
          check($('nationalRows').querySelectorAll('.national-state.pass').length===MEEUS_SCAN_KEYS.length,'day 30 results');
          $('nationalZone').value='9'; $('nationalZone').dispatchEvent(new Event('change'));
          check($('nationalRows').rows.length>0&&[...$('nationalRows').rows].every(row=>row.textContent.includes('WIT')),'zone filter');
          $('nationalZone').value='all'; $('nationalKind').value='rukyat'; renderMeeusNationalTest();
          check($('nationalRows').rows.length===19,'rukyat filter');
          $('nationalSearch').value='Condrodipo'; $('nationalSearch').dispatchEvent(new Event('input'));
          check($('nationalRows').rows.length===1&&$('nationalRows').textContent.includes('POB Condrodipo'),'search filter');
          check($('nationalDay').value==='30','day selection changed');
          $('nationalStatus').value='fail'; renderMeeusNationalTest();
          check($('nationalRows').textContent.includes('Tidak ada titik'),'empty filter result');
          // Verify local pass does not hide national comparison.
          $('inTahun').value='1447'; $('inBulan').value='12';
          $('inBulan').dispatchEvent(new Event('change'));
          check($('meeusNationalTest').textContent.includes(MEEUS_SCAN_KEYS.length+' dari '+MEEUS_SCAN_KEYS.length),'national panel for all passing');
          box=$('meeusNationalTest'); box.open=true; renderMeeusNationalTest();
          check($('nationalRows').rows.length===MEEUS_SCAN_KEYS.length,'full list when local passes');
          check($('meeusNationalTest').getBoundingClientRect().width<=window.innerWidth,'panel overflows viewport');
          $('nationalSearch').value='Condrodipo'; renderMeeusNationalTest();
          $('nationalRows').querySelector('button').click();
          check(ijtimaPageCfg.locKey==='uji_79' && window.__meeusDetailCtx.markazName.includes('Condrodipo'),'markaz quick selection');
          // Test method switches and return to Meeus using actual handlers.
          onIjtimaMethodSelect('qathi'); check(validText($('natijahContainer')),'Qathi result');
          onIjtimaMethodSelect('taqribi'); check(validText($('natijahContainer')),'Taqribi result');
          onIjtimaMethodSelect('meeus'); check(finite(window.__meeusDetailCtx.ev29)&&validText($('natijahContainer')),'return to Meeus');
          return {tested,istikmal,method:appHisabMethod};
        }''')
        assert not errors,errors
        print(width, result, 'PASS: rendered summaries/details, method switches, calendar dates; no JS runtime errors')
        page.close()
    browser.close()

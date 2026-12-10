"""Verify the transcribed No.16 examples, visibility and browser rendering.
Run: python tests/eclipse-audit.py [path-to-chromium]
"""
from pathlib import Path
from playwright.sync_api import sync_playwright
import sys
html=(Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').read_text()
html=html.replace('<head>','''<head><script>try { localStorage.getItem('test'); } catch(e) { const data={}; Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}}); }</script>''',1)
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    for width in [360,411,1280]:
        page=browser.new_page(viewport={'width':width,'height':900},is_mobile=width<600,has_touch=width<600)
        errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.route('**/*',lambda r:r.abort())
        page.set_content(html,wait_until='domcontentloaded',timeout=30000)
        result=page.evaluate('''()=>{
          let n=0; const check=(ok,msg)=>{if(!ok)throw Error(msg);n++};
          const $=id=>document.getElementById(id);
          const l=taq16Screen(1433,1,'lunar'),s=taq16Screen(1433,1,'solar'),s2=taq16Screen(1416,5,'solar');
          check(l.maj===1411&&l.mab===22&&l.result===5*60+43&&l.possible,'book lunar example');
          check(s.result===21*60+10&&!s.possible,'Muharram solar screen');
          check(s2.result===6*60+56&&s2.possible,'book solar example');
          check(!taq16Screen(1300,1,'solar')&&!taq16Screen(1433,13,'solar'),'reject unavailable');
          let combos=0;
          for(let y=1340;y<=1760;y++) for(let m=1;m<=12;m++)for(let kind of ['solar','lunar']){const t=taq16Screen(y,m,kind);if(!t||t.maj+t.mab!==y||t.result<0||t.result>=21600||t.result!==((t.a+t.b+t.c)%21600))throw Error('bad table '+y+'/'+m);combos++}
          const loc={latDeg:-7.16,lonDeg:112.6,tz:7,markazName:'Gresik'};
          const date=(e,tz=0)=>{const d=calDateFromJD(e.jdMax+tz/24);return [d.year,d.month,d.day].join('-')};
          const els=calComputeEclipsesYear(2011);
          const nov=els.find(e=>e.kind==='solar'&&date(e)==='2011-11-25');
          const dec=els.find(e=>e.kind==='lunar'&&date(e)==='2011-12-10');
          check(!!nov&&!!dec,'historical events');
          check(!els.some(e=>e.kind==='solar'&&date(e)==='2011-12-24'),'no December solar eclipse');
          check(!calComputeLocalSolarEclipse(nov.jdMax,loc.latDeg,loc.lonDeg).visible,'not visible Gresik 2011');
          check(calEvalEclipseIndonesiaSummary(nov).count===0,'no visibility at regional samples');
          check(calComputeLocalLunarEclipse(dec,loc.latDeg,loc.lonDeg).visible,'lunar 2011 visible');
          const g=calComputeEclipsesYear(2016).find(e=>e.kind==='solar'&&date(e)==='2016-3-9');
          check(!!g,'2016 eclipse');
          const local2016=calComputeLocalSolarEclipse(g.jdMax,loc.latDeg,loc.lonDeg);
          check(local2016.visible&&local2016.localType==='Sebagian','Gresik 2016 visible partial');
          check(local2016.jdC1<local2016.jdPeak&&local2016.jdPeak<local2016.jdC4,'ordered local contacts');
          check(Math.abs(local2016.mag-0.8638)<0.06,'Gresik 2016 magnitude within model tolerance');
          check(g.sdP===null&&g.sdU===null,'no invented global contact times');
          const raw=computeTaqribiSolarEclipse(1433,1,loc.latDeg,loc.lonDeg,loc.tz);
          check(!!raw&&!raw.visibleLocal,'old traditional raw candidate preserved');
          check(!gerhanaCompareEph(raw,loc).found,'no corresponding global eclipse');
          const rawL=computeTaqribiLunarEclipse(1433,1,loc.latDeg,loc.lonDeg,loc.tz);
          check(gerhanaCompareEph(rawL,loc).found&&gerhanaCompareEph(rawL,loc).visible,'lunar crosscheck');
          appApplyTabUI('gerhana');gerhanaState.yearH=1433;gerhanaSetMethod('taqribi');
          let host=$('gerhanaTaq16Host');check(!host.hidden&&host.querySelectorAll('tbody tr').length===12,'12 rows visible');
          check(host.querySelector('tbody tr').textContent.includes('5°43′')&&host.querySelector('tbody tr').textContent.includes('21°10′'),'screen values visible');
          check(!Array.from($('gerhanaSolarBody').querySelectorAll('.gerh-item-date')).some(e=>e.textContent.includes('Muharram')),'excluded failed candidate from main cards');
          host.querySelector('details').open=true;
          const row=host.querySelector('tbody tr');row.querySelectorAll('button')[1].click();
          check(gerhanaState.detailOpen&&$('gerhanaTaqribiDetailBody').textContent.includes('Saringan No. 16: Tidak mungkin'),'raw detail flagged');
          check($('gerhanaTaqribiDetailBody').textContent.includes('Tidak ada gerhana global'),'detail comparator');
          gerhanaCloseTaqribiDetail();check(host.querySelector('details').open,'preserve expanded state');
          gerhanaSetMethod('ephemeris');check(host.hidden,'hide non-Taqribi table');
          check(!/NaN|undefined/.test($('gerhanaSolarBody').textContent+$('gerhanaLunarBody').textContent),'finite ephemeris UI');
          gerhanaSetMethod('qathi');check($('gerhanaSolarBody').textContent.includes('Pembanding Ephemeris'),'Qathi comparator');
          gerhanaSetMethod('taqribi');check(!host.hidden&&host.getBoundingClientRect().width<=innerWidth,'responsive table host');
          const range=calGetEclipsesForRange(Math.floor(calJdFromDate(2011,11,25,12)+0.5),Math.floor(calJdFromDate(2011,11,25,12)+0.5),{...loc,tz:9},false);
          check(range.list.length===1&&range.list[0].tzOffset===9,'override timezone');
          return {checks:n,combinations:combos,lunar:taq16Fmt(l.result),solar:taq16Fmt(s.result),local2016:{mag:local2016.mag,pct:local2016.pct,peak:calFmtEclipsePhaseTime(local2016.jdPeak,7,false)}};
        }''')
        assert not errors,errors
        print(width,result,flush=True)
        if width==411:
            page.locator('#gerhanaTaq16Host details').evaluate('(d)=>d.open=true')
            page.locator('#gerhanaTaq16Host').screenshot(path='/mnt/data/falak_tabel_gerhana_1433.png')
        page.close()
    browser.close()

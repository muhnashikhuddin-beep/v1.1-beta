"""Offline smoke/regression suite with Chromium and Playwright.
Uses in-memory localStorage only when the sandbox blocks normal navigation.
Native Android bridge is mocked for the back-button regression, not device tested.
"""
from pathlib import Path
import sys
from playwright.sync_api import sync_playwright
html=(Path(__file__).resolve().parents[1]/'app/src/main/assets/index.html').read_text()
html=html.replace('<head>', '''<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>''',1)
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    for width in [360,411,1280]:
        page=b.new_page(viewport={'width':width,'height':870},is_mobile=width<768,has_touch=width<768,timezone_id='Asia/Jakarta')
        errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.route('**/*',lambda r:r.abort())
        page.set_content(html,wait_until='domcontentloaded',timeout=30000)
        result=page.evaluate('''() => {
          const $=id=>document.getElementById(id); let count=0;
          const check=(ok,msg)=>{if(!ok)throw new Error(msg);count++};
          const valid=el=>el&&el.textContent.trim()&&!/\\b(?:NaN|Infinity|undefined)\\b/.test(el.textContent);
          check(/^Kalender Falak v1\\.[01]$/.test(document.title),'version');
          check($('tab-kalender').classList.contains('active'),'startup calendar');
          for(const tab of ['sholat','natijah','gerhana','hisabfalak','pengaturan','info','kalender']){
            switchTab(tab);check($('tab-'+tab).classList.contains('active'),'navigation '+tab);
          }
          switchTab('hisabfalak');
          for(const sub of ['qiblat','roshdul','wibwis','antar','deklinasi','kalkulator','tahwil']){
            switchHfSubTab(sub);check($('hf-sub-'+sub).classList.contains('active'),'hisab '+sub);
          }
          switchTab('kalender');
          for(const mode of ['masehi','hijri']){
            calSetMode(mode);const title=$('calMonthTitle').textContent;
            calShiftMonth(1);check($('calMonthTitle').textContent!==title,'month next '+mode);
            calShiftMonth(-1);check($('calMonthTitle').textContent===title,'month previous '+mode);
            check(document.querySelectorAll('.cal-cell[data-cal-iso]').length>=28,'calendar cells '+mode);
          }
          calSelectIso('2026-12-09');
          const sched=calComputePrayerScheduleForYMD(2026,12,9);
          check(sched.list.length===8 && sched.list.every(x=>Number.isFinite(x.sec)),'finite prayer times');
          check(sched.list.every((x,i)=>!i||x.sec>sched.list[i-1].sec),'ordered prayer times');
          setGlobalJamFmt('wis');check(isGlobalWisMode(),'WIS');setGlobalJamFmt('zona');check(!isGlobalWisMode(),'civil clock');
          switchTab('sholat');check(valid($('sholatResultContainer')),'prayer rendering');switchTab('kalender');
          calState.calMode='hijri';calState.agendas=[];calState.preventAgendaConflict=true;
          const iso='2026-12-09',prev='2026-12-08';
          const open=()=>calOpenAgendaModal(null,iso); const field=(id,v)=>{$(id).value=v};
          open();calSetAgendaHijriPeriod('malam');check($('agDate').value===prev&&$('agHijriPeriod').value==='malam','night maps to previous civil day');
          field('agStart','01:00');field('agEnd','02:00');calOnAgendaTimeOrDateInput(false);
          check($('agDate').value===iso&&$('agHijriPeriod').value==='siang','after midnight maps to daytime');
          field('agStart','00:00');field('agEnd','01:00');calOnAgendaTimeOrDateInput(false);
          check($('agDate').value===iso&&$('agHijriPeriod').value==='siang','midnight boundary');
          field('agTitle','Uji Pagi');field('agEnd','');calOnAgendaTimeOrDateInput(false);calSaveAgendaFromModal();
          check(calState.agendas.length===0&&$('agendaModal').classList.contains('show'),'empty end rejected');
          field('agEnd','01:00');field('agStart','');calSaveAgendaFromModal();check(calState.agendas.length===0,'empty start rejected');
          field('agStart','00:00');field('agDate','');calSaveAgendaFromModal();check(calState.agendas.length===0,'empty date rejected');
          field('agDate',iso);field('agEnd','01:00');calOnAgendaTimeOrDateInput(true);calSaveAgendaFromModal();
          check(calState.agendas.length===1&&calState.agendas[0].date===iso,'save daytime');
          const id=calState.agendas[0].id;
          open();field('agTitle','Bentrok');field('agStart','00:30');field('agEnd','01:30');calOnAgendaTimeOrDateInput(false);calSaveAgendaFromModal();
          check(calState.agendas.length===1&&$('agendaModal').classList.contains('show'),'overlap prevented');
          field('agStart','01:00');field('agEnd','02:00');calOnAgendaTimeOrDateInput(false);calSaveAgendaFromModal();check(calState.agendas.length===2,'adjacent times allowed');
          open();calSetAgendaHijriPeriod('malam');field('agTitle','Uji Malam');calSaveAgendaFromModal();
          check(calState.agendas.length===3&&calState.agendas[2].date===prev,'save night');
          check(calGetAgendasForHijriCell(iso).length===3&&calGetAgendasByDate(prev).length===1,'hijri and civil calendar mapping');
          calOpenAgendaModal(id);field('agTitle','Edited');calSaveAgendaFromModal();check(calState.agendas.length===3&&calState.agendas.find(a=>a.id===id).title==='Edited','edit');
          calState.agendas=[];calLoadStorage();check(calState.agendas.length===3,'storage restore');
          calDeleteAgenda(id);check(calState.agendas.length===2&&!calState.agendas.some(a=>a.id===id),'delete');
          // Mock native bridge only to confirm no browser-history call when closing a modal.
          const oldBack=history.back;let backCalls=0;history.back=()=>{backCalls++};window.AndroidWidgetBridge={};
          open();calCloseModal('agendaModal');check(backCalls===0&&!$('agendaModal').classList.contains('show'),'native modal close');
          open();check(window.__androidHandleBack()==='HANDLED'&&!$('agendaModal').classList.contains('show')&&backCalls===0,'native back handler');
          delete window.AndroidWidgetBridge;history.back=oldBack;
          return {checks:count,storage:'restored',native:'bridge mock'};
        }''')
        page.wait_for_timeout(250)
        assert not errors, errors
        print(width,result,'PASS')
        page.close()
    b.close()

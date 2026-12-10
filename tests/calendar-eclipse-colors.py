"""Calendar date -> eclipse detail, deterministic semantic categories and mixed dates.
Offline Chromium; Android back bridge and Google import simulated, not device tests.
"""
from pathlib import Path
from playwright.sync_api import sync_playwright
import sys
root=Path(__file__).resolve().parents[1]
html=(root/'app/src/main/assets/index.html').read_text()
html=html.replace('<head>', '''<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>''',1)
(root/'test-output').mkdir(exist_ok=True)
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    for w,h in [(320,640),(411,870),(1280,870)]:
        page=b.new_page(viewport={'width':w,'height':h},is_mobile=w<768,has_touch=w<768,timezone_id='Asia/Jakarta')
        errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.route('**/*',lambda r:r.abort());page.set_default_timeout(8000)
        page.set_content(html,wait_until='domcontentloaded',timeout=30000)
        n=0
        def check(val,msg):
            global n
            assert val,(w,msg)
            n+=1
        def cell(iso):return page.locator(f'#calendarGrid [data-cal-iso="{iso}"]')
        def visible(id):return page.locator('#'+id).is_visible()
        def close(id):
            page.locator(f'#{id} .cal-modal-close').click();page.wait_for_timeout(100)
        # Set a civil date that has a penumbral eclipse and two distinct agenda categories.
        page.evaluate('''()=>{calState.calMode='masehi';calState.viewYear=2027;calState.viewMonth=2;calState.agendas=[{id:'a',title:'Rapat A',date:'2027-02-21',start:'08:00',end:'09:00',color:'cat_pekerjaan'},{id:'b',title:'Rapat B',date:'2027-02-21',start:'10:00',end:'11:00',color:'cat_pekerjaan'},{id:'c',title:'Belajar',date:'2027-02-21',start:'12:00',end:'13:00',color:'cat_pendidikan'},{id:'d',title:'Agenda biasa',date:'2027-02-25',start:'08:00',end:'09:00',color:'auto'},{id:'e',title:'Warna lama',date:'2027-02-23',start:'08:00',end:'09:00',color:'pink'}];calRenderTab()}''')
        ecl=cell('2027-02-21');check('ev-eclipse' in ecl.get_attribute('class'),'eclipse priority over agendas')
        check(ecl.locator('.cal-event-dots i').count()==2,'two secondary categories')
        check(ecl.locator('.cal-ag-badge').inner_text()=='3','agenda count')
        check('ag-emerald' in cell('2027-02-25').get_attribute('class'),'general default green')
        check('ag-pink' in cell('2027-02-23').get_attribute('class'),'legacy chosen color preserved')
        check('ev-tahunan' in cell('2027-02-22').get_attribute('class'),'annual event fixed color')
        check(page.evaluate('''()=>calGetAgendaColorKey({title:'X'})===calGetAgendaColorKey({title:'Y',color:'auto'})&&calGetAgendaColorKey({color:'unknown'})==='emerald' ''') ,'no title hash')
        check(page.evaluate('''()=>Object.values(CAL_AGENDA_CATEGORIES).every(c=>CAL_EVENT_PALETTE[c.key])&&new Set(Object.values(CAL_AGENDA_CATEGORIES).map(c=>c.key)).size===7'''),'fixed category mapping')
        ecl.click()
        if w<768:
            check(visible('calDayModal') and visible('calDayEclipseSection'),'eclipse shown on calendar popup')
            check('Penumbra' in page.locator('#calDayEclipses').inner_text(),'eclipse title')
            check(page.locator('#calDayEclipses [data-prayer-state]').get_attribute('data-prayer-state')=='no','prayer status')
            check(page.locator('#calDayAgendaList [data-agenda-color=orange]').count()==2,'same category same row colors')
            check(page.locator('#calDayAgendaList [data-agenda-color=sky]').count()==1,'different category')
            if w==411:page.screenshot(path=str(root/'test-output/popup-eclipse.png'),animations='disabled')
            page.locator('#calDayEclipses button').click();check(visible('eclipseModal') and page.locator('#calDayModal').evaluate('e=>e.inert'),'detail opens nested')
            check('Awal Penumbra (P1)' in page.locator('#eclipseModalBody').inner_text(),'contact data')
            check(page.locator('#eclipseModalBody .gerh-prayer-status').get_attribute('data-prayer-state')=='no','detail prayer state')
            close('eclipseModal');check(visible('calDayModal') and not page.locator('#calDayModal').evaluate('e=>e.inert'),'close restores parent')
            page.locator('#calDayEclipses button').click();page.evaluate('history.back()');page.wait_for_timeout(180)
            check(visible('calDayModal') and not visible('eclipseModal'),'browser back restores popup')
            page.evaluate('window.AndroidWidgetBridge={}');page.locator('#calDayEclipses button').click();page.evaluate('window.__androidHandleBack()')
            check(visible('calDayModal') and not visible('eclipseModal'),'native back restores popup')
            page.evaluate('delete window.AndroidWidgetBridge');close('calDayModal')
            cell('2027-02-25').click();check(not visible('calDayEclipseSection'),'no stale eclipse on next date');close('calDayModal')
        else:
            check(visible('calAgendaCard'),'desktop date details')
            page.locator('#calAgendaCard .cal-special-pill.eclipse').click();check(visible('eclipseModal'),'desktop eclipse link')
            close('eclipseModal')
        # Explicit category editing and color persistence.
        page.evaluate("calOpenAgendaModal('a')")
        check(page.locator('#agColor').input_value()=='cat_pekerjaan','edit category restored')
        page.locator('#agColor').select_option('cat_ibadah')
        check('Emas' in page.locator('#agCategoryPreview').inner_text(),'category preview')
        page.evaluate('calSaveAgendaFromModal()');page.wait_for_timeout(100)
        check(page.evaluate("calState.agendas.find(a=>a.id==='a').color==='cat_ibadah'"),'save category')
        page.evaluate('calSaveStorage();calState.agendas=[];calLoadStorage()');check(page.evaluate("calState.agendas.find(a=>a.id==='a').color==='cat_ibadah'"),'storage reload')
        page.evaluate("calUpsertAgendaItem({id:'a',title:'Rapat A',date:'2027-02-21',start:'08:00',end:'09:00',color:'auto',source:'google'});")
        check(page.evaluate("calState.agendas.find(a=>a.id==='a').color==='cat_ibadah'"),'legacy import cannot replace category with auto')
        page.evaluate("calOpenAgendaModal('e')");check(page.locator('#agColor').input_value()=='pink' and 'Warna lama' in page.locator('#agColor option:checked').inner_text(),'legacy manual selection retained')
        close('agendaModal')
        page.evaluate("calOpenAgendaModal(null,'2027-02-25')");check(page.locator('#agColor').input_value()=='auto' and page.locator('#agColor option').count()==7,'new agenda choices')
        if w==411:page.screenshot(path=str(root/'test-output/category-editor.png'),animations='disabled')
        close('agendaModal')
        # Hijri mode: same eclipse date, same button and data, no new astronomy changes.
        page.evaluate("calState.calMode='hijri';const d=calGregToHijri(2027,2,21,calState.hijriCorr);calState.viewHYear=d.year;calState.viewHMonth=d.month;calRenderTab()")
        check('ev-eclipse' in cell('2027-02-21').get_attribute('class'),'hijri eclipse marker')
        cell('2027-02-21').click()
        if w<768:
            check(visible('calDayEclipseSection'),'hijri eclipse popup');close('calDayModal')
        # Solar and umbral lunar events also open through calendar, not only penumbra.
        for iso in ['2016-03-09','2011-12-10']:
            yy,mm,_=map(int,iso.split('-'))
            page.evaluate(f"calState.calMode='masehi';calState.viewYear={yy};calState.viewMonth={mm};calRenderTab()")
            check('ev-eclipse' in cell(iso).get_attribute('class'),'historical eclipse marker '+iso)
            cell(iso).click()
            if w<768:
                check(visible('calDayEclipseSection') and page.locator('#calDayEclipses [data-prayer-state]').get_attribute('data-prayer-state')=='yes','sunnah status '+iso)
                page.locator('#calDayEclipses button').click();check(visible('eclipseModal'),'historical detail '+iso);close('eclipseModal');close('calDayModal')
            else:
                page.locator('#calAgendaCard .cal-special-pill.eclipse').click();check(visible('eclipseModal'),'desktop historical detail '+iso);close('eclipseModal')
        # Non-eclipse special events keep semantic colors even with coincident agenda.
        page.evaluate("calState.calMode='masehi';calState.viewYear=2027;calState.viewMonth=1;calState.agendas.push({id:'h',title:'Kerja',date:'2027-01-01',start:'08:00',end:'09:00',color:'cat_pekerjaan'});calRenderTab()")
        check('ev-nasional' in cell('2027-01-01').get_attribute('class') and cell('2027-01-01').locator('.cal-event-dots i').count()>=1,'national holiday priority')
        page.evaluate("switchTab('pengaturan');fsNavigate('tampilan/penanda')")
        check(page.locator('.cal-color-legend').count()==1 and 'Gerhana' in page.locator('.cal-color-legend').inner_text(),'legend in settings')
        check(not errors,errors)
        print(w,n,'PASS',flush=True);page.close()
    b.close()

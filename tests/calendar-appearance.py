"""Calendar appearance: live controls, marker geometry, persistence and agenda access."""
from pathlib import Path
Path("test-output").mkdir(exist_ok=True)
from playwright.sync_api import sync_playwright
import sys
ROOT=Path(__file__).resolve().parents[1]
HTML=(ROOT/'app/src/main/assets/index.html').read_text().replace('<head>', '''<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>''',1)
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    for w,h in [(320,640),(360,740),(411,870),(768,1024),(1280,870)]:
        page=b.new_page(viewport={'width':w,'height':h},is_mobile=w<768,has_touch=w<768,timezone_id='Asia/Jakarta',device_scale_factor=1)
        errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
        page.route('**/*',lambda r:r.abort());page.set_content(HTML,wait_until='domcontentloaded',timeout=30000)
        page.evaluate('''()=>{calSetMode('masehi');calState.viewYear=2027;calState.viewMonth=1;calState.agendas=[{id:'test1',title:'Uji <b>Agenda</b> Panjang Sekali',date:'2027-01-02',start:'08:00',end:'09:00',location:'Masjid',color:'emerald'},{id:'test2',title:'Rapat',date:'2027-01-02',start:'10:00',end:'11:00',color:'sky'},{id:'test3',title:'Agenda Hijri',date:'2027-01-06',start:'08:00',end:'09:00',color:'pink'}];calSaveStorage();calRenderTab();switchTab('pengaturan');fsNavigate('tampilan/kalender')}''')
        def check(v,msg):
            assert v,(w,msg)
        def sel(k,v):page.locator('[data-ca-control="'+k+'"]').select_option(str(v))
        def ck(k,v):page.locator('[data-ca-control="'+k+'"]').set_checked(v)
        def choose(k,v):page.locator('[data-ca-choice="'+k+'"][data-ca-value="'+v+'"]').click()
        sel('main',30);sel('sub',14);sel('market',10);sel('weight',700)
        check(page.evaluate("caPrefs().main===30&&caPrefs().weight===700&&getComputedStyle(document.querySelector('#caPreviewGrid .cal-num-ltr')).fontWeight==='700'"),'font controls')
        page.locator('[data-ca-preview-mode="hijri"]').click()
        check(page.locator('#caPreviewGrid').evaluate("e=>e.classList.contains('rtl')") and page.locator('#caPreviewGrid .cal-num-h').count()==7,'preview mode')
        if w==411:page.screenshot(path='test-output/falak_font_kalender_preview.png',animations='disabled')
        page.evaluate("fsNavigate('tampilan/susunan-kalender')");sel('layout','left');sel('height','roomy');ck('secondary',False);ck('pasaran',False)
        check(page.locator('#caPreviewGrid .cal-num-m').first.is_hidden() and page.locator('#caPreviewGrid .cal-pasaran').first.is_hidden(),'hide companion/pasaran')
        ck('secondary',True);ck('pasaran',True);sel('layout','vertical');sel('height','auto')
        if w==411:page.screenshot(path='test-output/falak_susunan_kalender_preview.png',animations='disabled')
        page.evaluate("fsNavigate('tampilan/penanda')");choose('agenda','sketch');choose('holiday','circle');ck('count',False);ck('label',True);sel('popup','compact')
        check(page.locator('#caPreviewGrid [data-ca-kind=agenda]').first.get_attribute('data-ca-marker')=='sketch','sketch preview')
        check(page.locator('#caPreviewGrid [data-ca-kind=holiday]').first.get_attribute('data-ca-marker')=='circle','holiday preview')
        check(page.locator('#caPreviewGrid .cal-ag-badge').first.is_hidden() and page.locator('#caPreviewGrid .ca-ag-label').first.is_visible(),'count and title options')
        if w==411:page.screenshot(path='test-output/falak_penanda_kalender_preview.png',animations='disabled')
        check(page.evaluate('''()=>{const original=JSON.stringify(caPrefs()),stored=JSON.parse(localStorage.getItem(CAL_STORAGE_KEY));calState.appearance={...CA_DEFAULTS};calLoadStorage();return original===JSON.stringify(caPrefs())&&stored.agendas.length===3}'''),'storage save/restore')
        page.evaluate("switchTab('kalender');calSetMode('masehi');calState.viewYear=2027;calState.viewMonth=1;calRenderTab()")
        ag=page.locator('#calendarGrid [data-cal-iso="2027-01-02"]');hol=page.locator('#calendarGrid [data-cal-iso="2027-01-01"]')
        check(ag.get_attribute('data-ca-marker')=='sketch' and hol.get_attribute('data-ca-marker')=='circle','actual markers')
        check(ag.locator('.ca-ag-label').inner_text()=='Uji <b>Agenda</b> Panjang Sekali' and ag.locator('.ca-ag-label b').count()==0,'escaped title')
        if w<768:
            ag.click();check(page.locator('#calDayModal').is_visible() and page.locator('#calDayModal .cal-agenda-extra').first.is_hidden(),'compact popup')
            check(page.locator('#calDayAgendaList').get_by_text('08:00 - 09:00',exact=False).is_visible(),'time remains')
            check(page.locator('#calDayAgendaList button').filter(has_text='Edit').count()==2,'editor remains')
            page.locator('#calDayModal .cal-modal-close').click()
        # Matrix of both modes, every marker/layout combination, high font size and dense event cells.
        result=page.evaluate('''()=>{let n=0,bad=[];for(const mode of ['hijri','masehi']){calSetMode(mode);if(mode==='hijri'){calState.viewHYear=1448;calState.viewHMonth=7;}else{calState.viewYear=2027;calState.viewMonth=1;}calRenderTab();for(const layout of ['vertical','left','right','inline'])for(const [marker] of CA_MARKERS){calState.appearance=caNormalize({...CA_DEFAULTS,main:32,sub:15,market:12,weight:800,layout,agenda:marker,holiday:marker,label:true});const grid=document.getElementById('calendarGrid');caApplyGrid(grid);const cells=[...grid.querySelectorAll('.cal-cell')];const overflow=cells.filter(c=>c.scrollWidth>c.clientWidth+1||c.scrollHeight>c.clientHeight+1);if(overflow.length)bad.push({mode,layout,marker,over:overflow.slice(0,3).map(c=>({iso:c.dataset.calIso,cw:c.clientWidth,sw:c.scrollWidth,ch:c.clientHeight,sh:c.scrollHeight,children:[...c.querySelectorAll('span')].map(s=>({cl:s.className,sz:getComputedStyle(s).fontSize,sw:s.scrollWidth,cw:s.clientWidth}))}))});if(cells.length<28||grid.getBoundingClientRect().width>innerWidth)bad.push({mode,layout,marker,error:'grid'});n++;}}return {n,bad}}''')
        check(not result['bad'],result['bad'][:2])
        # Show two practical styles and verify reset does not modify agenda data.
        page.evaluate("calState.appearance=caNormalize({...CA_DEFAULTS,agenda:'sketch',holiday:'circle'});calSetMode('masehi');calState.viewYear=2027;calState.viewMonth=1;calRenderTab();window.scrollTo(0,0)")
        if w==411:page.screenshot(path='test-output/falak_kalender_coretan_preview.png',animations='disabled')
        page.evaluate("calState.appearance=caNormalize({...CA_DEFAULTS,agenda:'fill',holiday:'underline',label:true});caApplyGrid(document.getElementById('calendarGrid'))")
        if w==411:page.screenshot(path='test-output/falak_kalender_lingkaran_preview.png',animations='disabled')
        page.evaluate("switchTab('pengaturan');fsNavigate('tampilan/penanda')");page.get_by_role('button',name='Reset tampilan kalender').click()
        check(page.evaluate('JSON.stringify(caPrefs())===JSON.stringify(CA_DEFAULTS)&&calState.agendas.length===3'),'reset appearance only')
        check(page.evaluate('''()=>{const old=caNormalize({main:999,weight:13,layout:'invalid',secondary:'false',agenda:'invalid'});return old.main===0&&old.weight===400&&old.layout==='vertical'&&old.secondary===true&&old.agenda==='box'}'''),'invalid stored values safe')
        check(not errors,errors);print(w,result['n'],'layout/marker combinations + controls/persistence/reset PASS',flush=True);page.close()
    b.close()

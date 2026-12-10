"""Test an actual preceding HTML when supplied, otherwise a synthetic v1.0 storage fixture."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import sys,json
ROOT=Path(__file__).resolve().parents[1]
new=(ROOT/'app/src/main/assets/index.html').read_text()
old=Path(sys.argv[2]).read_text() if len(sys.argv)>2 else None
shim="""<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>"""
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    page=b.new_page(viewport={'width':411,'height':870},timezone_id='Asia/Jakarta');page.route('**/*',lambda r:r.abort())
    page.set_content((old or new).replace('<head>',shim,1),wait_until='domcontentloaded')
    storage=page.evaluate('''()=>{calState.agendas=[{id:'keep_1',title:'Pengajian',date:'2027-01-02',start:'19:00',end:'20:00',source:'lokal',color:'emerald'}];calState.dailyAlarms=[{id:'alarm1',title:'Subuh',time:'04:15',enabled:false}];calState.isbatOverrides={'1448_7':'2026-12-11'};calState.calStandard='meeus';calState.mathlaMode='markaz';calState.preventAgendaConflict=false;calState.nativeCalId='17';calState.nativeCalName='Kalender Uji';calState.nativeCalSyncEnabled=false;calState.appearance={...CA_DEFAULTS,weight:400,main:30,agenda:'sketch',holiday:'circle'};calSaveStorage();saveCurrentState();return Object.fromEntries(Array.from({length:localStorage.length},(_,i)=>{const k=localStorage.key(i);return[k,localStorage.getItem(k)]}))}''')
    page.close()
    page=b.new_page(viewport={'width':411,'height':870},timezone_id='Asia/Jakarta');page.route('**/*',lambda r:r.abort());errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
    injection='<script>for(const [k,v] of Object.entries('+json.dumps(storage).replace('</','<\\/')+'))localStorage.setItem(k,v)</script>'
    page.set_content(new.replace('<head>',shim+injection,1),wait_until='domcontentloaded')
    result=page.evaluate('''()=>{const before=JSON.parse(localStorage.getItem(CAL_STORAGE_KEY));calLoadStorage();let n=0;const ok=(v,msg)=>{if(!v)throw new Error(msg);n++};for(const k of ['agendas','dailyAlarms','isbatOverrides','calStandard','mathlaMode','preventAgendaConflict','nativeCalId','nativeCalName','nativeCalSyncEnabled','appearance'])ok(JSON.stringify(calState[k])===JSON.stringify(before[k]),k);ok(calState.agendas[0].title==='Pengajian','agenda data');ok(caPrefs().main===30&&caPrefs().agenda==='sketch','custom appearance');calSaveStorage();const after=JSON.parse(localStorage.getItem(CAL_STORAGE_KEY));ok(after.agendas[0].id==='keep_1','save after migration');return n}''')
    assert not errors,errors; print('PASS',result,'storage compatibility checks;', 'actual old HTML' if old else 'synthetic fixture',flush=True);b.close()

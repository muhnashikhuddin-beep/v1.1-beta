"""Full JSON migration: actual original APK HTML when supplied; otherwise a v1.1 fixture."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import json, sys, zipfile
ROOT=Path(__file__).resolve().parents[1]
html=(ROOT/'app/src/main/assets/index.html').read_text()
if len(sys.argv)>2:
    with zipfile.ZipFile(sys.argv[2]) as z: old=z.read('assets/index.html').decode()
else: old=html
backup_expression=(ROOT/'migration/Cadangkan-v1.0.ps1').read_text().split("$expression = @'\n",1)[1].split("\n'@",1)[0]
SHIM="""<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>"""
count=0
def check(v,name):
    global count
    assert v,name
    count+=1
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    def new_page(source,storage=None):
        page=b.new_page(viewport={'width':411,'height':870},timezone_id='Asia/Jakarta',accept_downloads=True)
        page.route('**/*',lambda r:r.abort())
        injection='<script>for(const [k,v] of Object.entries('+json.dumps(storage or {}).replace('</','<\\/')+'))localStorage.setItem(k,v)</script>'
        page.set_content(source.replace('<head>',SHIM+injection,1),wait_until='domcontentloaded')
        page.wait_for_function('typeof calState!=="undefined" && typeof calSaveStorage==="function"')
        return page
    page=new_page(old)
    page.evaluate('''()=>{calState.agendas=[{id:'keep_1',title:'Pengajian — malam Jumat',date:'2027-01-02',start:'19:00',end:'20:00',source:'lokal',location:'Masjid',color:'emerald'},{id:'keep_2',title:'Acara',date:'2027-01-03',start:'08:00',end:'09:00',source:'google_2way',nativeCalendarId:'17',nativeEventId:'53',allDay:false}];calState.dailyAlarms=[{id:'alarm1',title:'Subuh',time:'04:15',enabled:false}];calState.isbatOverrides={'1448_7':'2026-12-11'};calState.calStandard='meeus';calState.mathlaMode='markaz';calState.preventAgendaConflict=false;calState.nativeCalId='17';calState.nativeCalName='Kalender Uji';calState.nativeCalSyncEnabled=true;calState.gcalAutoSync=true;calState.gasSyncUrl='https://example.invalid/private';calSaveStorage();saveCurrentState();localStorage.setItem('kalender_falak_saved_places_v1',JSON.stringify([{id:'custom_test',name:'Markaz Uji',lat:[6,0,0,'LS'],lon:[111,0,0,'BT'],tz:7}]));localStorage.setItem('kalender_falak_top_drawer_pinned_v1','1');localStorage.setItem('kalender_falak_top_drawer_height_v1','240');localStorage.setItem('kalender_falak_dt_panels_v1',JSON.stringify({leftW:120,rightW:260}));pnState.enabled=false;localStorage.setItem('kalender_falak_prayer_notif_v1',JSON.stringify(pnState));weSaveState();}''')
    raw=page.evaluate(backup_expression); original=json.loads(raw); page.close()
    check(original['schema']==1 and original['appId']=='com.kalender.falak','old backup metadata')
    check(len(original['storage'])>=8,'old storage groups')
    page=new_page(html); errors=[]; page.on('pageerror',lambda e:errors.append(str(e)))
    page.evaluate("switchTab('pengaturan');fsNavigate('sinkron/cadangan')")
    check(page.get_by_text('Ekspor cadangan lengkap (.json)',exact=True).is_visible(),'export UI')
    # Invalid input must not overwrite current data.
    before=page.evaluate('localStorage.getItem(CAL_STORAGE_KEY)')
    page.locator('#fsFullBackupFile').set_input_files({'name':'bad.json','mimeType':'application/json','buffer':b'{bad json'})
    page.wait_for_function("document.getElementById('fsBackupStatus').textContent.includes('tidak dipulihkan')")
    check(page.evaluate('localStorage.getItem(CAL_STORAGE_KEY)')==before,'malformed no changes')
    for mutation in ['unknown','proto','wrongapp','badagenda','empty']:
        d=json.loads(raw)
        if mutation=='unknown': d['storage']['other']='x'
        elif mutation=='proto': d['storage']['kalender_falak_last_state_v3']='{"__proto__":{"bad":true}}'
        elif mutation=='wrongapp': d['appId']='different.app'
        elif mutation=='badagenda': d['storage']['kalender_falak_kalender_data_v2']='{"agendas":[null]}'
        elif mutation=='empty': d['storage']={}
        check(page.evaluate('(s)=>{try{fbReadBackup(s);return false}catch(e){return true}}',json.dumps(d)),'reject '+mutation)
    # Cancel import must leave state alone.
    page.once('dialog',lambda d:d.dismiss())
    page.locator('#fsFullBackupFile').set_input_files({'name':'cancel.json','mimeType':'application/json','buffer':raw.encode()})
    page.wait_for_timeout(300)
    check(page.evaluate('localStorage.getItem(CAL_STORAGE_KEY)')==before,'cancel no changes')
    # Successful import storage transaction, followed by simulated reload.
    # The restricted browser blocks file:// and HTTP navigations.
    stored=page.evaluate('''(raw)=>{fbRestoreStorage(fbReadBackup(raw));return Object.fromEntries(FB_KEYS.map(k=>[k,localStorage.getItem(k)]).filter(([k,v])=>v!==null))}''',raw)
    page.close()
    page=new_page(html,stored);page.on('pageerror',lambda e:errors.append(str(e)))
    page.wait_for_function("calState.agendas.some(a=>a.id==='keep_1')")
    after=page.evaluate('''()=>({agendas:calState.agendas,dailyAlarms:calState.dailyAlarms,isbatOverrides:calState.isbatOverrides,calStandard:calState.calStandard,mathlaMode:calState.mathlaMode,preventAgendaConflict:calState.preventAgendaConflict,nativeCalId:calState.nativeCalId,nativeCalSyncEnabled:calState.nativeCalSyncEnabled,gcalAutoSync:calState.gcalAutoSync,gasSyncUrl:calState.gasSyncUrl,places:savedCustomPlaces})''')
    expected=json.loads(original['storage']['kalender_falak_kalender_data_v2'])
    for k in ['agendas','dailyAlarms','isbatOverrides','calStandard','mathlaMode','preventAgendaConflict','nativeCalId']:
        check(after[k]==expected[k],k+' restored')
    check(after['nativeCalSyncEnabled']==False and after['gcalAutoSync']==False and after['gasSyncUrl']=='','automatic sync paused')
    check(after['places'][0]['name']=='Markaz Uji','saved markaz restored')
    check(page.evaluate("JSON.parse(localStorage.getItem('kalender_falak_last_state_v3')).jamFmt")==json.loads(original['storage']['kalender_falak_last_state_v3'])['jamFmt'],'clock format restored')
    page.evaluate("switchTab('pengaturan');fsNavigate('sinkron/cadangan')")
    page.evaluate("window.AndroidWidgetBridge={saveTextFile:(name,content,mime)=>{window.exportedBackup=content;return true}}")
    page.get_by_text('Ekspor cadangan lengkap (.json)',exact=True).click()
    saved=json.loads(page.evaluate('window.exportedBackup'))
    check(saved['format']=='kalender-falak-backup','export format')
    check(json.loads(saved['storage']['kalender_falak_kalender_data_v2'])['agendas']==expected['agendas'],'export round trip')
    # Legacy fallback and transactional rollback on quota failure.
    check(page.evaluate('''()=>{const d={format:'kalender-falak-backup',schema:1,appId:'com.kalender.falak',storage:{falak_al_anwar_kalender_data_v1:JSON.stringify({agendas:[]})}};return !!fbReadBackup(JSON.stringify(d))[CAL_STORAGE_KEY]}'''),'legacy fallback')
    check(page.evaluate('''()=>{const a=FB_KEYS[0],b=FB_KEYS[2],prior=localStorage.getItem(a),proto=Object.getPrototypeOf(localStorage)===Storage.prototype?Storage.prototype:localStorage,fn=proto.setItem;proto.setItem=function(k,v){if(k===b)throw new Error('quota');return fn.call(this,k,v)};try{fbRestoreStorage({[a]:'temporary',[b]:'blocked'});return false}catch(e){return localStorage.getItem(a)===prior}finally{proto.setItem=fn}}'''),'rollback partial writes')
    check(not errors,'no runtime errors: '+str(errors))
    print('PASS',count,'full-backup checks;', 'actual APK v1.0 HTML' if len(sys.argv)>2 else 'synthetic fixture',flush=True)
    b.close()

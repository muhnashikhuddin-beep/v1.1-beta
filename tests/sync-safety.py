"""Offline JavaScript regression; Android provider and Google account are not contacted."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import sys
ROOT=Path(__file__).resolve().parents[1]
HTML=(ROOT/'app/src/main/assets/index.html').read_text()
shim="""<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>"""
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    page=b.new_page(viewport={'width':411,'height':870},is_mobile=True,has_touch=True,timezone_id='Asia/Jakarta')
    errors=[];page.on('pageerror',lambda e:errors.append(str(e)));page.route('**/*',lambda r:r.abort())
    page.set_content(HTML.replace('<head>',shim,1),wait_until='domcontentloaded')
    result=page.evaluate('''()=>{
      let n=0;const ok=(v,msg)=>{if(!v)throw new Error(msg);n++};
      const ev=(id,date='2027-01-02',title='Agenda',start='08:00')=>({nativeEventId:String(id),instanceKey:id+'_'+date+'_'+start,date,title,start,end:'09:00',location:''});
      const ag=(id,e,calendar='1')=>({id,...e,nativeCalendarId:calendar,nativeInstanceKey:e.instanceKey,source:'google_2way',color:'emerald'});
      const local=(id,title='Lokal')=>({id,title,date:'2027-01-02',start:'10:00',end:'11:00',source:'lokal'});
      const pull=(events,complete=true,extra={})=>nativeCalApplyPulledData(JSON.stringify({ok:true,calendarId:'1',windowStartIso:'2027-01-01',windowEndIso:'2027-01-31',events,complete,...extra}),true);
      const has=id=>calState.agendas.some(a=>a.id===id);
      const a=ag('a',ev(10)),z=ag('z',ev(11,'2027-01-30')),other=ag('other',ev(12),'2'),loc=local('loc');
      calState.agendas=[a,z,other,loc];pull([ev(10)],false);ok(has('z')&&has('other')&&has('loc')&&has('a'),'truncated keeps absent');
      pull([],false);ok(calState.agendas.length===4,'empty partial keeps all');
      pull([],true,{events:null});ok(calState.agendas.length===4,'malformed list');
      pull([],true,{windowStartIso:''});ok(calState.agendas.length===4,'missing range');
      pull([{title:'bad'}],true);ok(calState.agendas.length===4,'invalid remote entry');
      pull([],true,{ok:false});ok(calState.agendas.length===4,'failed response');
      const outside=ag('outside',ev(40,'2026-12-01'));calState.agendas.push(outside);pull([ev(10)]);ok(!has('z')&&has('outside')&&has('other')&&has('loc')&&has('a'),'complete removes only in-range same calendar');
      pull([ev(10,'2027-01-03')]);ok(has('a')&&calState.agendas.find(x=>x.id==='a').date==='2027-01-03','unique moved event retains id');
      const r1=ag('r1',ev(50,'2027-01-02')),r2=ag('r2',ev(50,'2027-01-09'));calState.agendas=[r1,r2];pull([ev(50,'2027-01-09'),ev(50,'2027-01-16')]);ok(!has('r1')&&has('r2')&&calState.agendas.length===2,'recurrence exact match not consumed');
      pull([ev(50,'2027-01-09'),ev(50,'2027-01-16')]);ok(calState.agendas.length===2,'repeat pull idempotent');
      calState.agendas=[];pull([ev(60),ev(61)]);ok(calState.agendas.length===2&&new Set(calState.agendas.map(x=>x.nativeEventId)).size===2,'different events same title/time retained');
      calState.agendas=[ag('other',ev(60),'2')];pull([ev(60)]);ok(calState.agendas.length===2&&has('other'),'other account not overwritten');
      calState.agendas=[local('new')];window.__onNativeBulkSynced(JSON.stringify([{agendaId:'new',nativeEventId:'80',calendarId:'1'}]),JSON.stringify({ok:false}));ok(JSON.parse(localStorage.getItem(CAL_STORAGE_KEY)).agendas[0].nativeEventId==='80','upload ID persisted after pull failure');
      calState.agendas=[];calLoadStorage();ok(calState.agendas[0].nativeEventId==='80','reload preserves upload ID');
      return n;
    }''')
    assert not errors,errors
    print('PASS',result,'sync safety checks (mocked provider response)',flush=True)
    b.close()

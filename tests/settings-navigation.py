"""UI tests for settings navigation, accessible original controls, date weights and Android back mock."""
from pathlib import Path
Path("test-output").mkdir(exist_ok=True)
from playwright.sync_api import sync_playwright
import sys
ROOT=Path(__file__).resolve().parents[1]
html=(ROOT/'app/src/main/assets/index.html').read_text()
# Offline Chromium, fresh local storage per context (fallback for about:blank).
html=html.replace("<head>", """<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>""",1)
with sync_playwright() as p:
    b=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    for w,h in [(320,640),(411,870),(768,1024),(1280,870)]:
        page=b.new_page(viewport={'width':w,'height':h},is_mobile=w<768,has_touch=w<768,timezone_id='Asia/Jakarta',device_scale_factor=1)
        errors=[];page.on('pageerror',lambda e:errors.append(str(e)))
        page.route('**/*',lambda r:r.abort())
        page.set_default_timeout(6000)
        page.set_content(html,wait_until='domcontentloaded',timeout=30000)
        count=0
        def ok(val,msg):
            global count
            assert val,(w,msg)
            count+=1
        def goto(path):
            page.locator('[data-fs-path="'+path+'"]').click()
            page.wait_for_function('(x)=>fsPath===x',arg=path)
        def back():
            page.locator('.fs-back').click();page.wait_for_timeout(120)
        def visible(id):return page.locator('#'+id).is_visible()
        def active():return page.evaluate("fsPath")
        def no_overflow():
            return page.evaluate("()=>document.documentElement.scrollWidth<=innerWidth+1 && document.querySelector('#setDesktopMain').getBoundingClientRect().right<=innerWidth+1")
        for mode,cls in [('hijri','.cal-num-h'),('masehi','.cal-num-ltr')]:
            page.evaluate('(x)=>calSetMode(x)',mode)
            ok(page.locator('#calendarGrid '+cls).first.evaluate('(e)=>getComputedStyle(e).fontWeight')=='400',mode+' regular')
        page.evaluate("calSetMode('hijri');switchTab('pengaturan')")
        ok(active()=='' and page.locator('.fs-row').count()==7,'root 7 categories')
        ok(page.locator('#setDesktopMain > details.fs-active').count()==0,'root no form shown')
        ok(no_overflow(),'root no horizontal overflow')
        groups=page.evaluate('FS_GROUPS.map(g=>({id:g.id,pages:g.pages.map(x=>({id:x.id,cat:x.cat,parts:x.parts,extra:x.extra}))}))')
        # Check that every original settings form's direct child belongs to a real submenu.
        ok(page.evaluate('''()=>Array.from(document.querySelectorAll('#setDesktopMain > details.set-cat')).every(det=>{const kids=det.querySelector(':scope > .set-cat-body > .form-stack').children;return Array.from(kids).every((x,i)=>FS_GROUPS.some(g=>g.pages.some(p=>p.cat&&det.id==='setCat-'+p.cat&&p.parts.includes(i))))})'''),'all original controls mapped')
        if w==411:
            page.screenshot(path='test-output/falak_pengaturan_utama_preview.png',animations='disabled')
        for group in groups:
            goto(group['id']);ok(page.locator('.fs-row').count()==len(group['pages']),'group '+group['id']);ok(page.locator('#setDesktopMain > details.fs-active').count()==0,'only submenu rows')
            if w==411 and group['id']=='kalender':page.screenshot(path='test-output/falak_pengaturan_submenu_preview.png',animations='disabled')
            for item in group['pages']:
                route=group['id']+'/'+item['id'];goto(route)
                ok(page.locator('.fs-row').count()==0,'one form '+route)
                if item.get('cat'):
                    det=page.locator('#setCat-'+item['cat']);ok(det.is_visible() and page.locator('#setDesktopMain > details.fs-active').count()==1,'active '+route)
                    ok(det.evaluate("(el,parts)=>Array.from(el.querySelector(':scope > .set-cat-body > .form-stack').children).every((x,i)=>x.classList.contains('fs-inactive')===!parts.includes(i))",item['parts']),'parts '+route)
                else:ok(visible('falakSettingsExtra'),'extra '+route)
                ok(no_overflow(),'no horizontal overflow '+route)
                if w==411 and route=='kalender/imkan':page.screenshot(path='test-output/falak_pengaturan_detail_preview.png',animations='disabled')
                back();ok(active()==group['id'],'back to group '+route)
            back();ok(active()=='','back to root '+group['id'])
        goto('lokasi');goto('lokasi/jam')
        old=page.locator('#inJamFmtSet').input_value();new='wis' if old=='zona' else 'zona'
        page.locator('#inJamFmtSet').select_option(new)
        ok(page.evaluate('isGlobalWisMode()')==(new=='wis'),'format time works')
        # Real browser back and forward.
        page.evaluate('history.back()');page.wait_for_function("fsPath==='lokasi'")
        ok(active()=='lokasi','browser back to group')
        page.evaluate('history.forward()');page.wait_for_function("fsPath==='lokasi/jam'")
        ok(active()=='lokasi/jam','browser forward to page')
        back();back();goto('sinkron');goto('sinkron/google');page.locator('#btnSettingsGcalFull').click();ok(visible('gcalModal'),'open google modal');page.locator('#gcalModal .cal-modal-close').click();page.wait_for_timeout(160)
        ok(active()=='sinkron/google' and not visible('gcalModal'),'close modal retains page')
        # Android hardware/header back, mocked JS bridge only.
        page.evaluate('window.AndroidWidgetBridge={};window.__androidHandleBack()');ok(active()=='sinkron','native back one level')
        page.evaluate('window.__androidHandleBack()');ok(active()=='','native back root')
        page.evaluate('window.__androidHandleBack()');ok(page.evaluate("appActiveTab==='kalender'"),'native back to calendar')
        page.evaluate('delete window.AndroidWidgetBridge;isbatOpenFromHisab(1448,7)');page.wait_for_function("fsPath==='kalender/isbat'");ok(visible('isbatDateInput'),'isbat deep link')
        page.evaluate('openAnnualEventsInSettings()');page.wait_for_function("fsPath==='agenda/tahunan'");ok(visible('cardAcaraTahunan'),'annual deep link')
        ok(not errors,'JS errors '+str(errors));print(w,count,'PASS',flush=True)
        page.close()
    b.close()

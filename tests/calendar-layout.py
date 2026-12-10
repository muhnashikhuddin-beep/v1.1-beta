"""Check responsive calendar layout, removed shortcuts, and preserved interactions."""
from pathlib import Path
Path("test-output").mkdir(exist_ok=True)
from playwright.sync_api import sync_playwright
import sys
html = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/index.html').read_text()
html = html.replace('<head>', '''<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>''', 1)
with sync_playwright() as p:
    browser=p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium',headless=True,args=['--no-sandbox','--disable-dev-shm-usage'])
    for w,h in [(320,640),(360,740),(411,870),(768,1024),(1280,870)]:
        page=browser.new_page(viewport={'width':w,'height':h},is_mobile=w<768,has_touch=w<768,timezone_id='Asia/Jakarta')
        errors=[]
        page.on('pageerror',lambda e:errors.append(str(e)))
        page.route('**/*',lambda r:r.abort())
        page.set_content(html,wait_until='domcontentloaded',timeout=30000)
        # August 2026 occupies six weeks; January 2027 occupies six weeks and has a holiday.
        for mode,year,month in [('masehi',2026,8),('masehi',2027,1),('hijri',1448,7)]:
            page.evaluate('''([mode,y,m])=>{calSetMode(mode);if(mode==='masehi'){calState.viewYear=y;calState.viewMonth=m;}else{calState.viewHYear=y;calState.viewHMonth=m;}calRenderTab();}''',[mode,year,month])
            dims=page.evaluate('''()=>{const grid=document.querySelector('#calendarGrid');const cells=[...grid.querySelectorAll('.cal-cell')];return {height:cells[0].getBoundingClientRect().height,count:cells.length,overflow:cells.some(c=>c.scrollWidth>c.clientWidth+1||c.scrollHeight>c.clientHeight+1),gridWidth:grid.getBoundingClientRect().width,cols:getComputedStyle(grid).gridTemplateColumns.split(' ').length,rtl:getComputedStyle(grid).direction,shortcuts:!!document.querySelector('.cal-year-actions,.cal-year-btn')};}''')
            assert dims['count'] in (28,35,42) and dims['cols']==7 and not dims['shortcuts'],dims
            assert dims['gridWidth']<=w and not dims['overflow'],dims
            assert dims['rtl']==('rtl' if mode=='hijri' else 'ltr'),dims
            hierarchy=page.evaluate(r"""mode=>{const cells=[...document.querySelectorAll('#calendarGrid .cal-cell:not(.outside)')];const mainClass=mode==='hijri'?'.cal-num-h':'.cal-num-ltr';const subClass=mode==='hijri'?'.cal-num-m':'.cal-num-hsub';return cells.every(c=>{const main=c.querySelector(mainClass),sub=c.querySelector(subClass),pas=c.querySelector('.cal-pasaran');const a=main.getBoundingClientRect(),b=sub.getBoundingClientRect(),d=pas.getBoundingClientRect();const hj=mode==='hijri'?main:sub,ms=mode==='hijri'?sub:main;return parseFloat(getComputedStyle(main).fontSize)>1.7*parseFloat(getComputedStyle(sub).fontSize)&&a.bottom<=b.top+0.5&&b.bottom<=d.top+0.5&&Math.abs((a.left+a.right)-(b.left+b.right))<=1&&/^[\u0660-\u0669]+$/.test(hj.textContent)&&/^[0-9]+$/.test(ms.textContent)&&Number(ms.textContent)===Number(c.dataset.calIso.slice(-2));});}""",mode)
            assert hierarchy, (w,h,mode,year,month,'date hierarchy')
            if w<768: assert dims['height']>=66,dims
            if mode=='masehi' and month==8: assert dims['count']==42,dims
            cell=page.locator('#calendarGrid .cal-cell:not(.outside)').first
            cell.click()
            assert cell.evaluate("el=>el.classList.contains('selected')")
            if w<768:
                assert page.locator('#calDayModal').is_visible()
                page.locator('#calDayModal .cal-modal-close').click()
                page.wait_for_timeout(100)
            print(w,h,mode,year,month,dims,'PASS',flush=True)
        # Monthly holidays remain accessible and their fold control works.
        page.evaluate("calSetMode('masehi');calState.viewYear=2027;calState.viewMonth=1;calRenderTab();")
        panel=page.locator('#calHolidayList');toggle=page.locator('#calHolidayToggle')
        assert panel.locator('.special-item').count()>0
        if w>=768:
            initial=panel.is_visible(); toggle.click(); assert panel.is_visible()!=initial
            toggle.click(); assert panel.is_visible()==initial
        else:
            assert not panel.is_visible() and not toggle.is_visible()
        if w==411:
            page.evaluate("calSetMode('hijri');calState.viewHYear=1448;calState.viewHMonth=7;calRenderTab();window.scrollTo(0,0);")
            page.screenshot(path='test-output/falak_popup_calendar_preview.png',animations='disabled')
            page.evaluate("calSetMode('masehi');calState.viewYear=2026;calState.viewMonth=12;calRenderTab();window.scrollTo(0,0);")
            page.screenshot(path='test-output/falak_popup_masehi_preview.png',animations='disabled')
        assert not errors,errors
        page.close()
    browser.close()

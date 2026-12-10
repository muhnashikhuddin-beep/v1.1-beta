"""Regression for monthly holiday accordion in Chromium (offline)."""
from pathlib import Path
from playwright.sync_api import sync_playwright
import sys

html = (Path(__file__).resolve().parents[1] / 'app/src/main/assets/index.html').read_text()
html = html.replace('<head>', '''<head><script>try{localStorage.getItem('test')}catch(e){const data={};Object.defineProperty(window,'localStorage',{value:{getItem:k=>Object.hasOwn(data,k)?data[k]:null,setItem:(k,v)=>{data[k]=String(v)},removeItem:k=>delete data[k],clear:()=>{for(const k in data)delete data[k]},key:i=>Object.keys(data)[i]??null,get length(){return Object.keys(data).length}}})}</script>''', 1)
with sync_playwright() as p:
    browser = p.chromium.launch(executable_path=sys.argv[1] if len(sys.argv)>1 else '/usr/bin/chromium', headless=True, args=['--no-sandbox','--disable-dev-shm-usage'])
    for w in (768,1280):
        page = browser.new_page(viewport={'width': w, 'height': 870}, is_mobile=w<768, has_touch=w<768, timezone_id='Asia/Jakarta')
        errors=[]
        page.on('pageerror',lambda e: errors.append(str(e)))
        page.route('**/*',lambda r:r.abort())
        page.set_content(html,wait_until='domcontentloaded',timeout=30000)
        page.evaluate('''() => {calSetMode('masehi'); calState.viewYear=2027; calState.viewMonth=1;calSelectIso('2027-01-01');calRenderTab();}''')
        button=page.locator('#calHolidayToggle')
        panel=page.locator('#calHolidayList')
        card=page.locator('#calHolidayCard')
        n=panel.locator('.special-item').count()
        assert n>0
        assert button.get_attribute('aria-expanded') == str(w>=768).lower()
        assert panel.is_visible() == (w>=768)
        if w>=768: button.click()
        assert not panel.is_visible()
        closed_height=card.bounding_box()['height']
        button.click()
        assert panel.is_visible() and button.get_attribute('aria-expanded')=='true'
        assert card.bounding_box()['height']>closed_height
        assert panel.locator('.special-item').count()==n
        assert button.evaluate('el => el.scrollWidth <= el.clientWidth')
        panel.locator('.special-item').first.click()
        assert page.locator('#holidayModal').evaluate("el => el.classList.contains('show')")
        page.evaluate("calCloseModal('holidayModal',true)")
        assert panel.is_visible()
        # Explicit open and closed choices survive date/month/mode/tab changes.
        page.evaluate("calSelectIso('2027-01-02');calRenderTab();")
        assert panel.is_visible()
        page.evaluate('calShiftMonth(1);calShiftMonth(-1);')
        assert panel.is_visible()
        button.click()
        assert not panel.is_visible() and button.get_attribute('aria-expanded')=='false'
        page.evaluate("switchTab('sholat');switchTab('kalender');calRenderTab();")
        assert not panel.is_visible()
        page.evaluate("calSetMode('hijri');calSetMode('masehi');calState.viewYear=2027;calState.viewMonth=1;calRenderTab();")
        assert not panel.is_visible()
        assert panel.locator('.special-item').count()==n
        assert not errors,errors
        print(w, 'PASS', 'items', n, 'collapsed height', closed_height, 'px')
        page.close()
    browser.close()

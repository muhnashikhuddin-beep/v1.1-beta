const fs=require('fs'), vm=require('vm'),assert=require('assert');
const html=fs.readFileSync(process.argv[2] || require('path').join(__dirname,'../app/src/main/assets/index.html'),'utf8');
for(const m of html.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/gi))new vm.Script(m[1]);
const els={};
for(const [,id] of html.matchAll(/id="(we\w+)"/g))els[id]={style:{},classList:{toggle(){}},setAttribute(){},closest(){return this},add(){},value:''};
const items=[{id:21,mode:'full',style:{opacity:20,layoutStyle:'vertical',outlineStep:0}},{id:22,mode:'full',style:{opacity:81}},{id:23,mode:'center',style:{textAlign:'right'}},{id:24,mode:'compact',style:{layoutStyle:'horizontal'}}];
const ctx={assert,Option:class{},document:{getElementById:id=>els[id],querySelectorAll:()=>[]},localStorage:{getItem(){},setItem(){}},calShowToast(){},updateSettingsCategorySummaries(){},AndroidWidgetBridge:{widgetInstances:()=>JSON.stringify(items),saveWidgetInstance(id,mode,json){const item=items.find(x=>x.id===id&&x.mode===mode);if(!item)return false;item.style=JSON.parse(json);return true}},els,items,__lastWidgetPayloadSig:''};
ctx.window=ctx;
vm.runInNewContext(html.slice(html.indexOf('const WE_STORAGE_KEY'),html.indexOf('function renderSettingsDailyAlarmsSummary'))+`
const getActiveCoordsAndName=()=>({tz:7,name:"Sarang"}), getMarkazNowParts=()=>({year:2026,month:12,day:20,hours:9,minutes:0,nowSec:32400,isoDate:"2026-12-20"}),isGlobalWisMode=()=>false,calGetTodayScheduleCached=()=>({today:{list:[]}}),calGregToHijri=()=>({day:1,month:1,year:1448}),calState={},calJdFromDate=()=>1,NAMA_HARI_INDO=[],calGetPasaran=()=>"Legi",NAMA_BULAN_MASEHI=[],CAL_MONTHS_SHORT=[],BULAN_NAMA_LIST=[],calEscapeHtml=String,calToISO=()=>"2026-12-21";
weInit();assert.equal(els.weOpacity.value,20);assert.equal(els.weLayoutStyle.value,'vertical');
els.weOpacity.value=45;weApplyAndSyncNow();assert.equal(items[0].style.opacity,45);assert.equal(items[0].style.outlineStep,0);assert.equal(items[1].style.opacity,81);
items[0].style.opacity=29;weRefreshInstances();assert.equal(els.weOpacity.value,29);
weChooseInstance(22);weApplyPreset('amoled');assert.equal(items[1].style.presetId,'amoled');assert.equal(items[0].style.opacity,29);
weResetStyle();assert.equal(els.weOpacity.value,78);
weSelectWidgetType('center');assert.equal(els.weAlign.value,'right');els.weAlign.value='left';weOnInputChange();assert.equal(items[2].style.textAlign,'left');
weSelectWidgetType('compact');assert.equal(els.weLayoutStyle.value,'horizontal');items.pop();assert.equal(weOnInputChange(),false);assert.equal(weTarget,null);
els.weOpacity.value=19;weOnInputChange();assert.equal(weStyles.compact.opacity,19);assert.equal(weStyles.full.opacity,78);
`,ctx)
console.log('PASS')

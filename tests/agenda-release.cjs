const fs=require('node:fs'),assert=require('node:assert/strict');
const s=fs.readFileSync('app/src/main/assets/index.html','utf8');
let n=0;
for(const m of s.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/gi)){new Function(m[1]);n++;}
assert(n>=8);
for(const id of ['agLocation','agScanQRButton','agQRGallery','agScanQRVideo','agMapButton'])assert.equal([...s.matchAll(new RegExp('id="'+id+'"','g'))].length,1,id);
for(const name of ['calAgendaNativePlaces','__onNativeAgendaPlaces','searchAgendaPlaces','openExternalUrl','pushAgendaWithNoteToNativeCalendar'])assert(s.includes(name),name);
assert(s.includes('const AG_OVERTURE_ROWS = [];'));
assert(!s.includes('id="agScanQRConfirm"'));
assert(!s.includes('id="agGpsButton"'));
const main=fs.readFileSync('app/src/main/java/com/kalender/falak/MainActivity.java','utf8');
for(const name of ['RESOURCE_VIDEO_CAPTURE','searchAgendaPlaces','openExternalUrl','pushAgendaWithNoteToNativeCalendar'])assert(main.includes(name),name);
console.log('PASS',n,'inline scripts and QR/native bridge checks');

for(const text of ['AG_PROVIDER_KEY','calAgendaProviderSettings','calAgendaRemotePlaces','calAgendaGoogleNormalize','calAgendaGeoapifyNormalize','places:searchText','countrycode:id','query_place_id','provider!=="google"'])assert(s.includes(text),text);
assert(s.includes('extra:"address-api"'));
const get=(start,end)=>s.slice(s.indexOf(start),s.indexOf(end,s.indexOf(start)));
const providers=get('const AG_PROVIDER_KEY=','function calAgendaSearchNorm(');
const norm=get('function calAgendaPlaceNormalize(','function calAgendaRenderPlaceResults(');
const mockStore={getItem:()=>null};
const f=new Function('localStorage','fetch',providers+'\n'+norm+'\nfunction calAgendaSearchNorm(s){return String(s).toLowerCase();}\nreturn {calAgendaProviderConfig,calAgendaGoogleNormalize,calAgendaGeoapifyNormalize,calAgendaGooglePlaceLink,calAgendaRemotePlaces};');
const calls=[];
const api=f(mockStore,async(url,opts)=>{calls.push({url,opts});return {ok:true,json:async()=>url.includes('googleapis')?{places:[{id:'ChIJtest123',displayName:{text:'Test'},formattedAddress:'Alamat'}]}:{features:[{geometry:{coordinates:[111.7,-6.7]},properties:{name:'Test',formatted:'Alamat'}}]}};});
assert.equal(api.calAgendaProviderConfig().provider,'photon');
assert.equal(api.calAgendaGoogleNormalize({places:[{id:'ChIJtest123',displayName:{text:'Test'}},{id:'bad!'}]}).length,1);
assert.equal(new URL(api.calAgendaGooglePlaceLink('ChIJtest123','alamat saya')).searchParams.get('query_place_id'),'ChIJtest123');
assert.equal(api.calAgendaGeoapifyNormalize({features:[{geometry:{coordinates:[111.7,-6.7]},properties:{name:'Test'}}]})[0].lat,'-6.700000');
(async()=>{for(const provider of ['photon','geoapify','google']){const result=await api.calAgendaRemotePlaces('Sarang',{provider,keys:{geoapify:'test',google:'test'}},undefined);assert.equal(result[0].source,provider);}
assert.equal(calls[0].url.includes('photon.komoot.io'),true);
assert.equal(new URL(calls[1].url).searchParams.get('filter'),'countrycode:id');
assert.equal(calls[2].opts.method,'POST');assert.equal(calls[2].opts.headers['X-Goog-Api-Key'],'test');console.log('PASS address provider fixtures');})().catch(e=>{console.error(e);process.exitCode=1;});

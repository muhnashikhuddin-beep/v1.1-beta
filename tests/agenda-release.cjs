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

for(const text of ['AG_PROVIDER_KEY','calAgendaProviderSettings','calAgendaRemotePlaces','calAgendaGoogleNormalize','calAgendaGeoapifyNormalize','places:searchText','countrycode:id','query_place_id','calAgendaManualProvider(provider)&&!forceOnline','!calAgendaManualProvider(provider)'])assert(s.includes(text),text);
assert(s.includes('extra:"address-api"'));
const get=(start,end)=>s.slice(s.indexOf(start),s.indexOf(end,s.indexOf(start)));
const providers=get('const AG_PROVIDER_KEY=','function calAgendaSearchNorm(');
const norm=get('function calAgendaPlaceNormalize(','function calAgendaRenderPlaceResults(');
assert(providers.includes('const calAgendaManualProvider='));
assert(norm.includes('function calAgendaPlaceNormalize('));
const make=(saved,fetch)=>new Function('localStorage','fetch',providers+'\n'+norm+'\nfunction calAgendaSearchNorm(s){return String(s).toLowerCase();}\nreturn {calAgendaProviderConfig,calAgendaManualProvider,calAgendaGoogleNormalize,calAgendaGeoapifyNormalize,calAgendaLocationIQNormalize,calAgendaOpenCageNormalize,calAgendaGooglePlaceLink,calAgendaRemotePlaces};')({getItem:()=>saved},fetch);
const calls=[];
const fixture=async(url,opts)=>{
  calls.push({url,opts});
  const host=new URL(url).hostname;
  const body=host==='places.googleapis.com'?{places:[{id:'ChIJtest123',displayName:{text:'Test'},formattedAddress:'Alamat'}]}:
    host==='us1.locationiq.com'?[{display_name:'Test, Alamat',lat:'-6.7',lon:'111.7'}]:
    host==='api.opencagedata.com'?{results:[{formatted:'Test, Alamat',geometry:{lat:-6.7,lng:111.7}}]}:
    {features:[{geometry:{coordinates:[111.7,-6.7]},properties:{name:'Test',formatted:'Alamat'}}]};
  return {ok:true,json:async()=>body};
};
const api=make(null,fixture);
assert.equal(api.calAgendaProviderConfig().provider,'photon');
for(const provider of ['photon','geoapify','google','locationiq','opencage']){
  assert.equal(make(JSON.stringify({provider,keys:{[provider]:'test'}}),fixture).calAgendaProviderConfig().provider,provider);
  assert.equal(api.calAgendaManualProvider(provider),['google','locationiq','opencage'].includes(provider),provider);
}
assert.equal(make(JSON.stringify({provider:'overture_api'}),fixture).calAgendaProviderConfig().provider,'photon');
assert.equal(api.calAgendaGoogleNormalize({places:[{id:'ChIJtest123',displayName:{text:'Test'}},{id:'bad!'}]}).length,1);
assert.equal(new URL(api.calAgendaGooglePlaceLink('ChIJtest123','alamat saya')).searchParams.get('query_place_id'),'ChIJtest123');
assert.equal(api.calAgendaGeoapifyNormalize({features:[{geometry:{coordinates:[111.7,-6.7]},properties:{name:'Test'}}]})[0].lat,'-6.700000');
assert.equal(api.calAgendaLocationIQNormalize([{display_name:'Invalid',lat:null,lon:'111.7'}]).length,0);
assert.equal(api.calAgendaOpenCageNormalize({results:[{formatted:'Invalid',geometry:{lat:91,lng:111.7}}]}).length,0);
assert.equal(api.calAgendaLocationIQNormalize([{display_name:'Test',lat:'-6.7',lon:'111.7'},{display_name:'Test',lat:'-6.7',lon:'111.7'}]).length,1);
(async()=>{
  for(const provider of ['photon','geoapify','google','locationiq','opencage']){
    const result=await api.calAgendaRemotePlaces('Sarang',{provider,keys:{geoapify:'test',google:'test',locationiq:'test',opencage:'test'}},undefined);
    assert.equal(result[0]?.source,provider,provider+' result source');
  }
  assert.equal(new URL(calls[0].url).hostname,'photon.komoot.io');
  assert.equal(new URL(calls[1].url).searchParams.get('filter'),'countrycode:id');
  assert.equal(calls[2].opts.method,'POST');
  assert.equal(calls[2].opts.headers['X-Goog-Api-Key'],'test');
  assert.equal(new URL(calls[3].url).searchParams.get('countrycodes'),'id');
  assert.equal(new URL(calls[3].url).searchParams.get('key'),'test');
  assert.equal(new URL(calls[4].url).searchParams.get('countrycode'),'id');
  assert.equal(new URL(calls[4].url).searchParams.get('key'),'test');
  console.log('PASS all five address provider fixtures and manual-search rules');
})().catch(e=>{console.error(e);process.exitCode=1;});

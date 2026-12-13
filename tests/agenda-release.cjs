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

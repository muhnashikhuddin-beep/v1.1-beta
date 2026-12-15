const fs = require('node:fs');
const assert = require('node:assert/strict');
const html = fs.readFileSync('app/src/main/assets/index.html','utf8');
const gradle = fs.readFileSync('app/build.gradle','utf8');
const version = gradle.match(/^\s*versionName\s+"([^"]+)"\s*$/m)?.[1];
const build = Number(gradle.match(/^\s*versionCode\s+(\d+)\s*$/m)?.[1]);
const history = JSON.parse(html.match(/const KF_UPDATE_HISTORY = (\[[\s\S]*?\]);\s*function kfRenderAbout/)?.[1] || 'null');
assert(version && Number.isSafeInteger(build) && build>0, 'Invalid Gradle version');
assert.equal(html.match(/<meta name="application-version" content="([^"]+)">/)?.[1],version);
assert.equal(Number(html.match(/<meta name="application-build" content="(\d+)">/)?.[1]),build);
assert(Array.isArray(history) && history.length>0,'Missing update history');
assert.equal(history[0].version,version,'Add a history entry for the new version');
assert.equal(history[0].build,build,'Add a history entry for the new build');
for(let i=0;i<history.length;i++){
 const row=history[i];
 assert(Number.isSafeInteger(row.build)&&row.build>0);
 if(i>0) assert(history[i-1].build>row.build,'Build history must descend without duplicates');
 assert(/^\d{4}-\d{2}-\d{2}$/.test(row.date) && !Number.isNaN(Date.parse(row.date)));
 assert(Array.isArray(row.changes)&&row.changes.length&&row.changes.every(x=>typeof x==='string'&&x.trim()));
}
console.log('PASS update history v'+version+' build '+build);

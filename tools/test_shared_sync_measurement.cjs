// Synthetic DOM and clock. Never loads a media URL, invokes a real browser, or plays media.
const fs=require('node:fs'),vm=require('node:vm'),assert=require('node:assert/strict');
const page=fs.readFileSync(process.argv[2]||'src/main/resources/assets/custommusic/video/shared.html','utf8');
const code=page.match(/<script>([\s\S]*?)<\/script>/)[1];
let clock=1250,callback;
const messages=[];
const video={
  duration:20,currentTime:4.125,readyState:4,paused:false,ended:false,seeking:false,error:null,
  videoWidth:0,videoHeight:0,seekable:{length:0},addEventListener(){},
  play(){throw Error('Unexpected play in synthetic fixture')},load(){throw Error('Unexpected load')},
  pause(){this.paused=true}
};
const status={},card={style:{}};
const context=vm.createContext({URL,console,performance:{now:()=>clock},setInterval(fn){callback=fn},
  document:{querySelector(id){return id==='#v'?video:id==='#status'?status:card}},
  window:{addEventListener(){},customMusicVideoQuery(msg){messages.push(msg.request);msg.onSuccess()}},
  fetch(){throw Error('No network in fixture')}
});
vm.runInContext(code,context);
vm.runInContext("state={position:4000,mode:1,seekRevision:7,volume:.5,stale:false};generation='fixture';received=1000;lastSeek=7;loadedUrl='';",context);
function report(){messages.length=0;callback();return JSON.parse(messages.find(x=>x.startsWith('shared:')).slice(7))}
let measured=report();assert.equal(measured.syncTarget,4.25);assert.equal(measured.time,4.125);assert.equal(measured.seekRevision,7);
// A noncomparable stream or state reports null rather than a fake zero.
vm.runInContext("loadedUrl='https://example.invalid/fixture.m3u8'",context);
assert.equal(report().syncTarget,null);
vm.runInContext("loadedUrl='';video.seeking=true;",context);assert.equal(report().syncTarget,null);
vm.runInContext("video.seeking=false;video.duration=Infinity;",context);assert.equal(report().syncTarget,null);
vm.runInContext("video.duration=20;state.stale=true;",context);assert.equal(report().syncTarget,null);
console.log('PASS: one local same-callback measured target; four incomparable/stale cases null; no media/network.');

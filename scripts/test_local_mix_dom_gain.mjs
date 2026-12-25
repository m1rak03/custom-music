/** Numeric test of the actual local-only destination gain expression in both owned pages. No media or browser. */
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {runInNewContext} from 'node:vm';
let checks=0;
for(const kind of ['audio','video']){
 const html=readFileSync(new URL('../src/main/resources/assets/custommusic/'+kind+'/player.html',import.meta.url),'utf8');
 const fn=html.match(/window\.__cmApplyListenerRoom=\(\)=>\{([^{}]+)\}/);
 assert.ok(fn,kind+' listener output hook');const captureStart=html.indexOf('proc.onaudioprocess=');
 assert.ok(captureStart>0);
 const captureEnd=html.indexOf('ctx.resume()',captureStart);
 assert.ok(!html.slice(captureStart,captureEnd).includes('__cmQuiet'));checks++;
 for(const mute of [false,true])for(const route of [false,true])for(const quiet of [false,true]){
   const g={gain:{value:0.234}},env={window:{__speakerRoute:route,__cmQuiet:quiet},audio:{muted:mute},video:{muted:mute},gain:g,mainGain:g};
   runInNewContext(fn[1],env);
   assert.equal(g.gain.value,route||quiet||(kind==='video'&&mute)?0:1);checks++;
 }
}
console.log(checks+' local HTML output checks passed');

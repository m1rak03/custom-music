// Execute the shipped page's actual handlers with a deterministic media element.
// No remote URL, codec, third-party media, native browser or Minecraft is used.
import assert from 'node:assert/strict';
import vm from 'node:vm';
import fs from 'node:fs';
const html=fs.readFileSync(new URL('../src/main/resources/assets/custommusic/video/player.html',import.meta.url),'utf8');
const code=html.match(/<script>([\s\S]*?)<\/script>/)[1];
function open(lang) {
 const els={},pending=[],blobUrls=new Set();let n=0;
 const el=id=>els[id]??=( {id,style:{},dataset:{},textContent:'',classList:{toggle(){}},files:[],
   addEventListener(){},append(){},setAttribute(){},replaceChildren(){},click(){this.onclick?.();}} );
 const v=el('v');Object.assign(v,{src:'',currentTime:0,readyState:0,error:null,paused:true,
   canPlayType:s=>s.includes('vp8')?'probably':'',play(){this.paused=false;return new Promise((ok,no)=>pending.push({ok,no}));},pause(){this.paused=true;},
   load(){this.error=null;},removeAttribute(k){this[k]='';}});
 const ids=[...html.matchAll(/ id="([^"]+)"/g)].map(m=>m[1]);ids.forEach(el);
 const globals={...els,document:{querySelector:q=>el(q.slice(1)),querySelectorAll:()=>[],createElement:()=>el('added'+n++),addEventListener(){}},
  window:{addEventListener(){}},URL:{createObjectURL:()=>{let u='blob:test/'+(++n);blobUrls.add(u);return u;},revokeObjectURL:u=>blobUrls.delete(u)},setInterval:()=>0,console};
 vm.runInNewContext(code.replaceAll('__LANG__',lang),globals);return {els,pending,blobUrls,v,add(...names){els.files.files=names.map(name=>({name}));els.files.onchange();}};
}
const tick=()=>new Promise(r=>setImmediate(r));
const results=[];
for(const lang of ['ru','en']) {
 const {els,pending,v,blobUrls,add}=open(lang);
 add('first.webm','second.webm');els.next.click();
 assert.equal(els.status.textContent,'second.webm');
 pending.shift().no(Object.assign(new Error(),{name:'AbortError'}));await tick();
 assert.equal(els.status.textContent,'second.webm','cancelled previous source must never overwrite current status');
 assert.equal(blobUrls.size,1);results.push(lang+' superseded source');
 v.error={code:4};v.onerror();
 assert.match(els.status.textContent,/WebM/);assert.doesNotMatch(els.status.textContent,/H\.264/,'must not recommend an unsupported decoder');
 pending.shift().no(Object.assign(new Error(),{name:'NotSupportedError'}));await tick();
 assert.match(els.status.textContent,/WebM/,'promise rejection must preserve actionable decode details');results.push(lang+' capability-based guidance');
 v.error={code:3};v.onerror();assert.match(els.status.textContent,lang==='en'?/decod/i:/декод/i);results.push(lang+' decode');
 v.error={code:2};v.onerror();assert.match(els.status.textContent,lang==='en'?/read/i:/прочит/i);results.push(lang+' read');
 v.error=null;els.play.click();pending.shift().no(Object.assign(new Error(),{name:'NotAllowedError'}));await tick();
 assert.match(els.status.textContent,lang==='en'?/press play/i:/нажмите.*▶/i);results.push(lang+' autoplay');
 els.play.click();els.clear.click();pending.shift().no(Object.assign(new Error(),{name:'NotSupportedError'}));await tick();
 assert.equal(blobUrls.size,0);assert.doesNotMatch(els.status.textContent,/NotSupportedError|\b4\b/);results.push(lang+' clear');
}
console.log(results.length+' checks passed: '+results.join('; '));

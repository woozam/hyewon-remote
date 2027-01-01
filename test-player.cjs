const vm=require('node:vm'),assert=require('node:assert/strict');
const listener={addListener(){}};
let buttons=[], clicks=0, created=0, selected=0,focused=0,restored=0;
const chrome={
 tabs:{query:async()=>[{id:42,windowId:1,url:'https://www.youtube.com/watch?v=example'}],update:async id=>selected=id,create:async()=>{created++;return {id:43,windowId:1,active:true}}},
 windows:{get:async()=>({id:1,state:'minimized'}),update:async(id,opts)=>{if(opts.focused)focused++;if(opts.state==='normal')restored++}},
 runtime:{connectNative:()=>({onDisconnect:listener,onMessage:listener}),onInstalled:listener,onStartup:listener},
 alarms:{onAlarm:listener},action:{onClicked:listener,setBadgeText(){}}
};
function element(label,attr=''){
 return {getBoundingClientRect:()=>({width:10,height:10,bottom:11,top:1,right:11,left:1}),closest:()=>null,
  getAttribute:k=>k==='data-uia'?attr:'',innerText:label,querySelector:()=>null,click:()=>clicks++,dispatchEvent(){}};
}
const env={chrome,URL,innerWidth:1200,innerHeight:900,location:{},getComputedStyle:()=>({visibility:'visible'}),
 document:{querySelectorAll:s=>s==='video'?[element('')]:buttons,querySelector:s=>s.startsWith('.ytp-next')?buttons[0]:null},
 setTimeout:f=>f(),MouseEvent:class {}};
vm.runInNewContext(require('node:fs').readFileSync('dist/Chrome/worker.js','utf8'),env);
(async()=>{
 await env.dispatch(1);assert.equal(selected,42);assert.equal(created,0);
 await env.dispatch(2);assert.equal(created,1);
 for(const [host,skip,next] of [
 ['youtube.com','인트로 건너뛰기','다음 영상'],['netflix.com','skip-intro','next-episode'],
 ['tving.com','오프닝 건너뛰기','다음화 보기'],['coupangplay.com','인트로 스킵','다음 회차'],
 ['disneyplus.com','Skip Intro','Next Episode']]){
  env.location.hostname='www.'+host;
  for(const [cmd,label] of [[6,skip],[7,next]]){
   clicks=0;buttons=[host==='netflix.com'?element('',label):element(label)];
   assert.equal(await env.player(cmd),2);assert.equal(clicks,1);
  }
 }
 env.location.hostname='www.netflix.com';
 buttons=[element('광고 건너뛰기'),element('다음 페이지')];
 assert.equal(await env.player(6),5);assert.equal(await env.player(7),6);
 assert.equal(env.service('https://netflix.com.fake.org/'),-1);
 assert.equal(focused,2);assert.equal(restored,2);
 let active='https://www.tving.com/',focus=true,injected=0;
 chrome.tabs.query=async()=>[{id:66,windowId:3,url:active,active:true}];
 chrome.windows.get=async()=>({id:3,state:'normal',focused:focus});
 chrome.scripting={executeScript:async o=>{injected++;assert.equal(o.target.tabId,66);return [{result:2}]}};
 assert.equal(await env.dispatch(11),12);
 active='https://example.com/';assert.equal(await env.dispatch(12),13);
 active='https://www.youtube.com/';focus=false;
 assert.equal(await env.dispatch(11),12);assert.equal(await env.dispatch(12),13);assert.equal(injected,0);
 focus=true;assert.equal(await env.dispatch(11),2);
 active='https://www.netflix.com/browse';assert.equal(await env.dispatch(11),2);
 assert.equal(injected,2);assert.equal(focused,2);assert.equal(created,1);
 env.document.hasFocus=()=>true;
 env.document.querySelectorAll=()=>[];assert.equal(await env.player(12),13);
 env.document.querySelectorAll=s=>s.includes('profiles-gate')?[element('Profile')]:[];
 assert.equal(await env.player(11),11);
 const video={...element(''),readyState:4,clientWidth:800,ended:false};
 env.document.querySelectorAll=s=>s==='video'?[video]:[element('전체 화면')];
 assert.equal(await env.player(12),2);video.ended=true;assert.equal(await env.player(12),13);
 console.log('OK: active-only account and video controls, focus restoration, Netflix chooser');
 console.log('OK: tab reuse, creation, 10 fixture actions, absent controls and unrelated host');
})();


const domains = ['', 'youtube.com','netflix.com','tving.com','coupangplay.com','disneyplus.com'];
function service(url) {
  if (!url || !url.startsWith('https://')) return -1;
  const host = new URL(url).hostname;
  return domains.findIndex((d,i)=>i && (host===d || host.endsWith('.'+d)));
}
async function activate(id) {
  const matches=(await chrome.tabs.query({})).filter(t=>service(t.url)===id);
  matches.sort((a,b)=>Number(b.audible)-Number(a.audible)||(b.lastAccessed||0)-(a.lastAccessed||0));
  const tab=matches[0]||await chrome.tabs.create({url:'https://www.'+domains[id]+'/',active:true});
  const win=await chrome.windows.get(tab.windowId);
  if(win.state==='minimized')await chrome.windows.update(win.id,{state:'normal'});
  if(!tab.active)await chrome.tabs.update(tab.id,{active:true});
  // Focus after activating the tab, including when the shortcut made a new tab.
  await chrome.windows.update(win.id,{focused:true});
  return tab;
}
// This function runs only in the selected service tab's isolated world.
async function player(cmd) {
  const wait=ms=>new Promise(done=>setTimeout(done,ms));
  const yt=/(^|\.)youtube\.com$/.test(location.hostname);
  function visible(el) {
    if (!el || el.disabled || el.closest('[hidden],[aria-disabled=true],[aria-hidden=true]')) return false;
    const r=el.getBoundingClientRect();
    return r.width>0 && r.height>0 && r.right>0 && r.bottom>0 && r.left<innerWidth && r.top<innerHeight &&
      getComputedStyle(el).visibility==='visible';
  }
  const buttons=()=>[...document.querySelectorAll('button,[role=button],a.ytp-next-button,[data-uia],[data-testid*="skip" i],[data-testid*="next" i]')].filter(visible);
  function labels(b){
    return ['aria-label','title','data-uia','data-testid','id','class'].map(a=>b.getAttribute(a)||'')
      .concat(b.innerText||'',b.querySelector('svg title')?.textContent||'')
      .filter(s=>s.length<160).map(s=>s.toLowerCase().replace(/[\s_–-]+/g,''));
  }
  const find=re=>buttons().find(b=>labels(b).some(s=>re.test(s)));
  if((cmd===11||cmd===12)&&(document.hidden))return cmd===11?12:13;
  if(cmd===11 && yt){
    const avatar=document.querySelector('button#avatar-btn,#avatar-btn button,button.yt-spec-avatar-shape__button');
    if(!visible(avatar))return 7;
    avatar.click();
    for(let i=0;i<12;i++){
      await wait(100);
      if(document.hidden)return 12;
      const option=[...document.querySelectorAll('ytd-compact-link-renderer,yt-list-item-view-model,[role=menuitem]')]
        .find(el=>visible(el)&&/^(계정전환|switchaccount)$/i.test(el.innerText.replace(/\s/g,'')));
      if(option){(option.querySelector('a,button')||option).click();return 9;}
    }
    return 7;
  }
  if(cmd===11){
    if(!/(^|\.)netflix\.com$/.test(location.hostname))return 12;
    const picker=()=>{
      const legacy=document.querySelectorAll('.profiles-gate-container .profile, .profilesGateWrapper .profile, .account-drop-down .profile-link, .account-drop-down .profile, [data-uia="profile-link"], [data-uia^="profile-switcher-"]');
      if([...legacy].some(visible))return true;
      return [...document.querySelectorAll('[role="menuitem"], [role="menu"] a, a[href*="ManageProfiles"]')]
        .some(item=>visible(item)&&/프로필\s*관리|manage profiles/i.test(item.innerText||item.getAttribute('aria-label')||''));
    };
    if(picker())return 11;
    const navButtons=[...document.querySelectorAll('nav button,nav [role=button],[role=navigation] button,[role=navigation] [role=button],header button,header [role=button]')];
    const menu=navButtons.reverse().find(b=>visible(b)&&b.querySelector('img[alt],img[src*="profile"],img[src*="nflximg"]'))||
      [...document.querySelectorAll('.account-menu-item .account-dropdown-button, .account-menu-item, [data-uia="account-menu-button"], [data-uia="account-menu-item"]')].find(visible);
    if(!menu)return 14;
    if(menu.matches('button,[role=button]'))menu.click();
    else for(const type of ['mouseover','mouseenter','mousemove'])
      menu.dispatchEvent(new MouseEvent(type,{bubbles:type!=='mouseenter',view:window}));
    for(let i=0;i<12;i++){
      await wait(100);
      if(document.hidden)return 12;
      if(picker())return 11;
    }
    return 14;
  }
  const video=[...document.querySelectorAll('video')].filter(visible)
    .sort((a,b)=>Number(a.paused)-Number(b.paused)||b.clientWidth-a.clientWidth)[0];
  if(cmd===12&&(!video||video.ended||video.readyState<2||video.clientWidth<160||video.closest(".video-preview, ytd-video-preview, .previewModal--player-container.preview")))return 13;
  if(!video && cmd!==7)return 4;
  if(cmd===9){if(video.paused)await video.play();else video.pause();return 2;}
  const skip=/^(?:오프닝|인트로|시작부분|도입부)(?:건너뛰기|스킵)(?:하기)?$|skip(?:the)?(?:intro|opening)|(?:intro|opening)skip/;
  const next=/^다음(?:화|회차|회|편|에피소드|영상|동영상|회차로)(?:보기|재생|로이동|시청하기|재생하기|\d+초.*)?$|nextepisode|nextvideo|next(?:episode)?playbutton/;
  const full=/^(?:전체화면|전체화면종료|전체화면해제|fullscreen|exitfullscreen)(?:\(f\))?$|controlfullscreen|fullscreenbutton/;
  for(let i=0;i<4;i++){
    if(cmd===12&&(document.hidden||!visible(video)||video.ended))return 13;
    let target;
    if(cmd===7&&yt)target=document.querySelector('.ytp-next-button:not([aria-disabled="true"])');
    if(!visible(target))target=find(cmd===6?skip:cmd===7?next:full);
    if(target){target.click();return 2;}
    if(video)video.dispatchEvent(new MouseEvent('mousemove',{bubbles:true,clientX:innerWidth/2,clientY:innerHeight/2}));
    await wait(140);
  }
  return cmd===6?5:cmd===7?6:7;
}
async function dispatch(cmd){
  if(!Number.isInteger(cmd)||cmd<1||cmd>12||cmd===8||cmd===10)return 7;
  if(cmd<=5){await activate(cmd);return 2;}
  const [tab]=await chrome.tabs.query({active:true,lastFocusedWindow:true});
  const site=service(tab?.url);
  const blocked=cmd===11?12:cmd===12?13:4;
  if(site<1||(cmd===11&&site!==1&&site!==2))return blocked;
  if(cmd===11||cmd===12){
    const w=await chrome.windows.get(tab.windowId);
    if(!w.focused||w.state==='minimized'||tab.pendingUrl)return blocked;
  }
  const [{result}]=await chrome.scripting.executeScript({target:{tabId:tab.id},func:player,args:[cmd]});
  return result||7;
}
let port;
function connect(){
  if(port)return;
  const p=port=chrome.runtime.connectNative('com.woozam.glide');
  p.onDisconnect.addListener(()=>{
    void chrome.runtime.lastError;
    port=null;
    chrome.action.setBadgeText({text:'!'});
    chrome.alarms.create('retry',{delayInMinutes:1});
  });
  chrome.action.setBadgeText({text:''});
  p.onMessage.addListener(async cmd=>{
    let result=7;
    try {result=await dispatch(cmd);}catch{}
    if(port===p)p.postMessage(result);
  });
}
chrome.alarms.onAlarm.addListener(connect);
chrome.action.onClicked.addListener(connect);
chrome.runtime.onStartup.addListener(connect);
chrome.runtime.onInstalled.addListener(connect);
connect();




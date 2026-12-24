(() => {
  const main=document.querySelector("main");
  if(!main)return;
  const status=document.createElement("div");
  status.className="slovo-status";
  status.hidden=true;
  status.setAttribute("role","status");
  main.before(status);
  const notice=document.createElement("div");
  notice.className="slovo-notice";
  notice.hidden=true;
  notice.setAttribute("aria-live","polite");
  main.before(notice);
  function render(mode,detail,again){
    notice.replaceChildren();
    notice.hidden=!mode;
    if(!mode)return;
    const label=document.createElement("strong");
    label.textContent={empty:"暂无内容",loading:"正在读取",error:"未能打开"}[mode];
    const message=document.createElement("span");
    message.textContent=detail;
    notice.append(label,message);
    if(again){
      const b=document.createElement("button");
      b.type="button";
      b.textContent=mode==="empty"?"重新查看":"重试";
      b.onclick=()=>{render(null);again()};
      notice.append(b);
    }
  }
  function network(){
    const off=!navigator.onLine;
    status.hidden=!off;
    status.textContent=off?(document.querySelector("#feedback-form")?"离线 · 可以填写和复制反馈，联网后再提交。":"离线 · 可继续阅读已缓存的内容。下载及外部链接需要联网。"):"";
    const submit=document.querySelector("#feedback-form [type=submit]");
    if(submit)submit.disabled=off;
    for(const link of document.links){
      if(link.origin===location.origin || !/^https?:/.test(link.protocol))continue;
      if(off)link.setAttribute("aria-disabled","true");
      else link.removeAttribute("aria-disabled");
    }
  }
  addEventListener("offline",network);
  addEventListener("online",network);
  addEventListener("pageshow",network);
  network();
  document.addEventListener("click",ev=>{
    const a=ev.target.closest?.("a[aria-disabled=true]");
    if(a&&!navigator.onLine){ev.preventDefault();status.scrollIntoView({block:"nearest"});}
  },true);
  window.slovoState=render;
  if(!main.children.length && !main.textContent.trim())render("empty","此页暂时没有可显示的内容。",()=>location.reload());
  document.addEventListener("error",event=>{
    const el=event.target;
    if(el instanceof HTMLImageElement){
      if(el.dataset.fallback)return;
      el.dataset.fallback="1";
      const retry=document.createElement("button");
      retry.className="slovo-reload";retry.textContent="图片未载入 · 重试";
      el.after(retry);
      retry.onclick=()=>{el.removeAttribute("data-fallback");retry.remove();el.src=el.src;};
      el.addEventListener("load",()=>{retry.remove();delete el.dataset.fallback;},{once:true});
    }
  },true);
  if("serviceWorker" in navigator && isSecureContext)navigator.serviceWorker.register("study-sw.js").catch(()=>{});
})();
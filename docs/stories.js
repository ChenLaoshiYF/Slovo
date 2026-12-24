"use strict";
const originals=[
 {id:"kazan",title:"在喀山问路",ru:"Мы стоим у входа в метро. До набережной можно дойти пешком.",zh:"我们站在地铁入口。从这儿可以步行到河岸。",note:"дойти до 后接第二格，说的是「走到某个终点」。",image:"tram",category:"街头 · 问路"},
 {id:"night-tea",title:"在夜车上要杯茶",ru:"За окном уже темно. Можно мне стакан чая, пожалуйста?",zh:"窗外天已经黑了。请给我一杯茶，好吗？",note:"стакан чая 是「一杯茶」。说茶的分量时，чай 在这里变成第二格 чая。",image:"train",category:"列车 · 用餐"},
 {id:"rain",title:"等雨小一点",ru:"На улице дождь. Посидим здесь ещё немного?",zh:"外面下着雨。我们在这儿再坐一会儿，好吗？",note:"посидим 是 посидеть 的第一人称复数，这里用来提议一起坐一会儿。",image:"cafe",category:"咖啡馆 · 邀约"}
];
const bundled=[
 {id:"platform",title:"读懂车站的指示牌",ru:"Переход на вторую платформу находится в конце зала.",zh:"通往第二站台的通道在大厅尽头。",note:"на вторую платформу 表示通往何处，платформа 在这里用第四格。"},
 {id:"cafe",title:"点一杯外带咖啡",ru:"Мне, пожалуйста, кофе с собой. Сахар не нужен.",zh:"请给我一杯外带咖啡。不用加糖。",note:"с собой 原意是「随身」，在咖啡馆也表示外带。"}
];
const themes={platform:["train","车站 · 指路"],cafe:["cafe","咖啡馆 · 点单"]};
let articles=[],active="";
const list=document.querySelector("#story-list");
const article=document.querySelector("#article");
let turn=null;

function turnStory(direction, update) {
  if (turn) turn.skipTransition();
  if (!document.startViewTransition || document.documentElement.classList.contains("still")) {
    update();
    return;
  }
  document.documentElement.classList.add("turning-story");
  document.documentElement.classList.toggle("backward-turn",direction<0);
  const current=document.startViewTransition(update);
  turn=current;
  current.finished.finally(()=>{
    if (turn!==current)return;
    document.documentElement.classList.remove("turning-story","backward-turn");
    turn=null;
   }).catch(()=>{});
}
document.addEventListener("slovo-motion",()=>{if(turn)turn.skipTransition();});

function openStory(id,updateURL=false) {
  const item=articles.find(v=>v.id===id)||articles[0];
  if (!item)return;
  const direction=articles.indexOf(item)-articles.findIndex(v=>v.id===active);
  const previous=active;
  active=item.id;
  const [image,category]=themes[active]||[item.image||"tram",item.category||"城市 · 短文"];
  const update=()=>{
    if(active!==item.id)return;
    article.querySelector("#story-photo").src="media/journal-"+image+".webp";
    article.querySelector("#story-category").textContent=category;
    for(const [key,target] of [["title","article-title"],["ru","ru"],["zh","zh"],["note","note"]])
      document.getElementById(target).textContent=item[key];
    document.querySelector("#meaning").open=false;
    document.querySelector("#story-status").textContent="";
    list.querySelectorAll("button").forEach(b=>b.setAttribute("aria-pressed",String(b.dataset.id===active)));
    if(updateURL){const url=new URL(location.href);url.searchParams.set("story",active);history.pushState(null,"",url);}
  };
  if(updateURL && previous && previous!==active)turnStory(direction,update);
  else {
    if(turn)turn.skipTransition();
    update();
  }
}
function populate(feed) {
  const valid=feed.filter(item=>["id","title","ru","zh","note"].every(key=>typeof item?.[key]==="string" && item[key].length>0));
  articles=[...new Map([...originals,...bundled,...valid].map(v=>[v.id,v])).values()];
  list.replaceChildren(...articles.map(item=>{
    const b=document.createElement("button");b.type="button";b.dataset.id=item.id;b.textContent=item.title;
    b.onclick=()=>{if(active!==item.id)openStory(item.id,true);};return b;
  }));
  openStory(new URLSearchParams(location.search).get("story"));
}
populate([]);
async function updateReadings(){
 if(!navigator.onLine)return;
 const timer=setTimeout(()=>window.slovoState?.("loading","正在更新篇目，可先读下方短文。"),350);
 const controller=new AbortController();
 const cancel=setTimeout(()=>controller.abort(),8500);
 try{
  const r=await fetch("readings.json",{signal:controller.signal});
  if(!r.ok)throw Error("feed");
  const feed=await r.json();
  if(feed?.version!==1||!Array.isArray(feed.items))throw Error("feed");
  if(!feed.items.length){window.slovoState?.("empty","暂时没有新篇目。下方是本机读本。",updateReadings);return;}
  window.slovoState?.(null);
  if(feed?.version===1 && Array.isArray(feed.items) && feed.items.some(v=>!articles.some(a=>a.id===v.id && a.title===v.title && a.ru===v.ru && a.zh===v.zh && a.note===v.note))) {
    const wasOpen=document.querySelector("#meaning").open;
    populate(feed.items);document.querySelector("#meaning").open=wasOpen;
  }
 }catch{
  window.slovoState?.("error","篇目更新失败，已保留下方读本。",updateReadings);
 }finally{clearTimeout(timer);clearTimeout(cancel);}
}
addEventListener("online",updateReadings);
updateReadings();
document.querySelector("#next-story").onclick=()=>openStory(articles[(articles.findIndex(v=>v.id===active)+1)%articles.length].id,true);
document.querySelector("#share-story").onclick=()=>{
  const url=new URL(location.href);url.searchParams.set("story",active);
  copyAddress(url.href,document.querySelector("#story-status"));
};
addEventListener("popstate",()=>openStory(new URLSearchParams(location.search).get("story")));

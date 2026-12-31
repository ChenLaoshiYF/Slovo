"use strict";
const motionPreference = window.matchMedia("(prefers-reduced-motion: reduce)");

function stored(key) { try { return localStorage.getItem(key); } catch { return null; } }
function save(key, value) { try { localStorage.setItem(key, value); return true; } catch { return false; } }
async function copyAddress(url, status) {
  try { await navigator.clipboard.writeText(url); status.textContent = "链接已复制。"; }
  catch { status.textContent = "可复制此地址：" + url; }
}
const motion = document.querySelector("#motion");
function syncMotion() {
  const reduced = motionPreference.matches || stored("slovo.reduced") === "true";
  document.documentElement.classList.toggle("still", reduced);
  motion.hidden = false;
  motion.disabled = motionPreference.matches;
  motion.textContent = motionPreference.matches ? "已跟随系统减少动效" : "减少动效";
  motion.setAttribute("aria-pressed", String(reduced));
  document.dispatchEvent(new Event("slovo-motion"));
}
motion.addEventListener("click", () => {
  const reduced = !document.documentElement.classList.contains("still");
  if (!save("slovo.reduced", String(reduced))) {
    document.documentElement.classList.toggle("still", reduced);
    motion.setAttribute("aria-pressed", String(reduced));
    document.dispatchEvent(new Event("slovo-motion"));
  } else syncMotion();
});
motionPreference.addEventListener("change", syncMotion);
syncMotion();

function skipPageTurn(event) {
  if (motionPreference.matches || stored("slovo.reduced") === "true") event.viewTransition?.skipTransition();
}
addEventListener("pageswap", skipPageTurn);
addEventListener("pagereveal", skipPageTurn);

function travelCover(){
 const pair=document.querySelector('.lake-pair');if(!pair)return;
 let seq=0;
 const buttons=[...document.querySelectorAll('.edition-nav [data-demo]')];
 const embedded=document.querySelector('#lake-views');
 const views=embedded?JSON.parse(embedded.textContent):{};
 if(embedded)views[0]=[document.querySelector('#lake-wide').src,document.querySelector('#lake-phone').src];
 const shots=[document.querySelector('#lake-wide'),document.querySelector('#lake-phone')];
 for (const button of buttons)button.addEventListener("click",async()=>{
   const k=button.dataset.demo, tic=++seq;
   const imgs=['tablet','phone'].map((kind,i)=>{const im=new Image();im.src=views[k]?.[i]||('media/'+kind+'-'+k+'-0160.webp');return im});
   try{await Promise.all(imgs.map(im=>im.decode()))}catch{if(tic===seq)location.href='guide.html?screen='+k+'#screens';return}
   if(tic!==seq)return;
   pair.dataset.view=k;pair.href='guide.html?screen='+k+'#screens';
   shots.forEach((el,i)=>{
    el.src=imgs[i].src;el.alt=(i?'手机':'平板')+button.textContent;
    if(el.animate&&!document.documentElement.classList.contains('still'))el.animate([{opacity:.6},{opacity:1}],{duration:215,easing:'ease-out'})
   });
   buttons.forEach(b=>b.setAttribute('aria-pressed',String(b===button)));
 });
}
travelCover();

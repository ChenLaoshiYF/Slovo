"use strict";
const motionPreference = window.matchMedia("(prefers-reduced-motion: reduce)");
const finePointer = window.matchMedia("(hover: hover) and (pointer: fine)");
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

function travelCover() {
  const card = document.querySelector("#postcard");
  if (!card) return;
  const captions = {
    tram:["圣彼得堡 · 清晨","Трамвай","晨雾里驶过街道的电车"],
    train:["夜行列车 · 车厢","В дороге","卧铺车窗旁的一杯热茶"],
    cafe:["街角咖啡馆 · 雨天","Кофейня","雨窗另一边的咖啡馆灯光"]
  };
  const image = document.querySelector("#hero-img");
  let current = "tram", request = 0;
  document.querySelectorAll(".edition-nav button").forEach(button => {
    button.addEventListener("click", async () => {
      const key = button.dataset.scene;
      const turn = ++request;
      if (key === current) return;
      const preload = new Image();
      preload.src = "media/journal-" + key + ".webp";
      try { await preload.decode(); } catch { return; }
      if (turn !== request) return;
      current = key;
      image.src = preload.src;
      image.alt = captions[key][2] + "，旅行场景插图";
      document.querySelector("#hero-place").textContent = captions[key][0];
      document.querySelector("#hero-ru").textContent = captions[key][1];
      document.querySelectorAll(".edition-nav button").forEach(b => b.setAttribute("aria-pressed",String(b === button)));
      if (!document.documentElement.classList.contains("still") && image.animate) {
        image.animate([{opacity:.55},{opacity:1}],{duration:360,easing:"ease-out"});
      }
    });
  });
  const canvas = document.querySelector("#ripples");
  const ctx = canvas.getContext("2d");
  if (!ctx) return;
  let width=0,height=0,frame=0,lastMark=0,visible=true,marks=[];
  let lastX=-100,lastY=-100,lens=null;
  function stop() {
    cancelAnimationFrame(frame); frame=0; marks=[]; lens=null;
    card.style.removeProperty("--hx"); card.style.removeProperty("--hy");
    ctx.clearRect(0,0,width,height);
  }
  function resize() {
    const rect=card.getBoundingClientRect(), ratio=Math.min(devicePixelRatio || 1,2);
    width=rect.width; height=rect.height;
    canvas.width=Math.round(width*ratio); canvas.height=Math.round(height*ratio);
    ctx.setTransform(ratio,0,0,ratio,0,0);
  }
  function enabled() { return !document.documentElement.classList.contains("still") && visible && !document.hidden; }
  function draw(now) {
    ctx.clearRect(0,0,width,height);frame=0;
    if (!enabled()) {stop();return;}
    marks=marks.filter(mark => now-mark.t<850);
    if(lens && finePointer.matches && image.naturalWidth) {
      const radius=Math.min(55,width*.1), zoom=1.28;
      const fit=Math.max(width/image.naturalWidth,height/image.naturalHeight)*1.035;
      const ox=(width-image.naturalWidth*fit)*.5, oy=(height-image.naturalHeight*fit)*.55;
      const sx=(lens.x-ox)/fit, sy=(lens.y-oy)/fit, span=radius/(zoom*fit);
      ctx.save();ctx.beginPath();ctx.arc(lens.x,lens.y,radius,0,Math.PI*2);ctx.clip();
      ctx.drawImage(image,sx-span,sy-span,span*2,span*2,lens.x-radius,lens.y-radius,radius*2,radius*2);
      ctx.strokeStyle="rgba(255,247,215,.85)";ctx.lineWidth=2;ctx.stroke();ctx.restore();
    }
    for (const mark of marks) {
      const life=Math.max(0,(now-mark.t)/850);
      const radius=(mark.press?13:3.5)+(mark.press?86:33)*life;
      const opacity=(1-life)*(mark.press?.7:.52);
      ctx.beginPath();ctx.arc(mark.x,mark.y,radius,0,Math.PI*2);ctx.strokeStyle="rgba(236,248,222,"+opacity+")";ctx.lineWidth=1.2;ctx.stroke();
      if (mark.press) {
        ctx.beginPath();ctx.arc(mark.x,mark.y,radius*.7,0,Math.PI*2);
        ctx.strokeStyle="rgba(255,211,161,"+opacity*.8+")";ctx.stroke();
      }
    }
    if (marks.length) frame=requestAnimationFrame(draw);
  }
  function point(e,press) {
    if (!enabled() || (!press && !finePointer.matches)) return;
    const rect=card.getBoundingClientRect(), x=e.clientX-rect.left,y=e.clientY-rect.top;
    if (!press) {
      lens={x,y};
      if (!frame)frame=requestAnimationFrame(draw);
      card.style.setProperty("--hx",((x/width-.5)*-9)+"px");
      card.style.setProperty("--hy",((y/height-.5)*-7)+"px");
    }
    const now=performance.now();
    if (!press && (now-lastMark<44 || Math.hypot(x-lastX,y-lastY)<12))return;
    lastMark=now;lastX=x;lastY=y;
    marks.push({x,y,t:now,press});if(marks.length>16)marks.shift();
    if (!frame)frame=requestAnimationFrame(draw);
  }
  resize();
  if ("ResizeObserver" in window) new ResizeObserver(resize).observe(card);
  else addEventListener("resize",resize);
  if ("IntersectionObserver" in window) new IntersectionObserver(entries=>{
    visible=entries[0].isIntersecting;if (!visible)stop();
  }).observe(card);
  card.addEventListener("pointermove",e=>point(e,false),{passive:true});
  card.addEventListener("pointerdown",e=>point(e,true),{passive:true});
  card.addEventListener("pointerleave",()=>{lens=null;if(enabled() && !frame)frame=requestAnimationFrame(draw);card.style.removeProperty("--hx");card.style.removeProperty("--hy");});
  document.addEventListener("visibilitychange",()=>{if(document.hidden)stop();});
  document.addEventListener("slovo-motion",stop);
}
travelCover();

// Only animate the ambient lettering while the travel card is visible.
function observeEditionDust() {
  const dust = document.querySelector(".edition-dust");
  if (!dust) return;
  let inView = false;
  const update = () => dust.classList.toggle("is-visible", inView && !document.hidden);
  if ("IntersectionObserver" in window) {
    new IntersectionObserver(entries => {
      inView = entries[0].isIntersecting;
      update();
    }).observe(dust);
    document.addEventListener("visibilitychange", update);
  }
}
observeEditionDust();

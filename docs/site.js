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
        image.animate([{opacity:.55},{opacity:1}],{duration:100,easing:"linear"});
      }
    });
  });
}
travelCover();

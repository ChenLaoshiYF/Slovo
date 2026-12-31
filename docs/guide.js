"use strict";
const screenNames=["学习", "斩词", "词库", "搜词", "粒子像", "读本", "对话", "回想三题", "例句", "闯关"];
const screenNotes=["查词、提问，或从上一关继续。", "先回想，再看选项或释义。", "选一本书，按册次和进度继续。", "查词形、听读音，或从照片里找词。", "打开六项记录，看看最近的练习发生了什么变化。", "听原文，逐句读懂一座城市。", "换一个角色，用俄语练习买票、点单和问路。", "先估计把握，再独立作答。", "对照例句，听词在句中怎么读。", "从见面问好开始，分六个阶段练习。"];
const devices=[document.querySelector("#device-wide"),document.querySelector("#device-phone")];
const firstPreview=devices.map(el=>el.getAttribute("src"));
let selection=0;
document.querySelectorAll("#screen-tabs button").forEach(button => {
  button.addEventListener("click", () => {
    const i=Number(button.dataset.screen);
    if (i===selection && devices.every(el=>el.naturalWidth)) return;
    selection=i;
    document.querySelectorAll("#screen-tabs button").forEach(other=>other.setAttribute("aria-pressed",String(other===button)));
    devices.forEach((el,j)=>{
      const path="media/"+(j?"phone":"tablet")+"-"+i+"-0160";
      el.alt=(j?"手机竖屏":"平板横屏")+" · "+screenNames[i];
      el.parentElement.href=path+".webp";
      el.onerror=()=>{el.onerror=null;el.src=path+".webp"};
      el.src=(i===0&&firstPreview[j])||path+"-mini.webp";
    });
    document.querySelector("#screen-note").textContent=screenNames[i]+"页 · "+screenNotes[i];
  });
});
document.querySelector("#copy-site").addEventListener("click",()=>copyAddress(new URL("./",location.href).href,document.querySelector("#copy-status")));

const target=new URLSearchParams(location.search).get("screen");if(/^\d$/.test(target||""))document.querySelector(`[data-screen="${target}"]`).click();

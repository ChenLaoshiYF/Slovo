"use strict";
const screenNames=["学习", "斩词", "词库", "搜词", "粒子像", "读本", "对话", "回想三题", "例句", "闯关"];
const screenNotes=["查词、提问，或从上一关继续。", "先回想，再看选项或释义。", "选一本书，按册次和进度继续。", "查词形、听读音，或从照片里找词。", "打开六项记录，看看最近的练习发生了什么变化。", "听原文，逐句读懂一座城市。", "换一个角色，用俄语练习买票、点单和问路。", "先估计把握，再独立作答。", "对照例句，听词在句中怎么读。", "从见面问好开始，分六个阶段练习。"];
document.querySelectorAll("#screen-tabs button").forEach(button => {
  button.addEventListener("click", () => {
    const i=Number(button.dataset.screen);
    document.querySelectorAll("#screen-tabs button").forEach(other=>other.setAttribute("aria-pressed",String(other===button)));
    const wide=document.querySelector("#device-wide"), phone=document.querySelector("#device-phone");
    wide.src="media/tablet-"+i+"-0160.webp";wide.alt="平板横屏 · "+screenNames[i];
    phone.src="media/phone-"+i+"-0160.webp";phone.alt="手机竖屏 · "+screenNames[i];
    wide.parentElement.href=wide.src;phone.parentElement.href=phone.src;
    document.querySelector("#screen-note").textContent=screenNames[i]+"页 · "+screenNotes[i];
  });
});
document.querySelector("#copy-site").addEventListener("click",()=>copyAddress(new URL("./",location.href).href,document.querySelector("#copy-status")));

const target=new URLSearchParams(location.search).get("screen");if(/^\d$/.test(target||""))document.querySelector(`[data-screen="${target}"]`).click();

"use strict";
const screenNames = ["学习","斩词","词库","搜词","我的"];
const screenNotes = ["在书框里查词或问 AI，也可以接着上次的关卡继续学。","听读音、选释义，或点「我认识」进入下一个词。","在不同册次和考试方向之间选书，横屏一行可以放四册。","输入词形或中文，查看词义、词形用法和查询记录。","看学习提醒、记忆曲线和自己的粒子像。"];
document.querySelectorAll("#screen-tabs button").forEach(button => {
  button.addEventListener("click", () => {
    const i=Number(button.dataset.screen);
    document.querySelectorAll("#screen-tabs button").forEach(other=>other.setAttribute("aria-pressed",String(other===button)));
    const wide=document.querySelector("#device-wide"), phone=document.querySelector("#device-phone");
    wide.src=i?"media/tablet-"+i+".webp":"media/tablet-desk.webp";wide.alt="平板横屏 · "+screenNames[i];
    phone.src="media/phone-"+i+".webp";phone.alt="手机竖屏 · "+screenNames[i];
    document.querySelector("#screen-note").textContent=screenNames[i]+"页 · "+screenNotes[i];
  });
});
document.querySelector("#copy-site").addEventListener("click",()=>copyAddress(new URL("./",location.href).href,document.querySelector("#copy-status")));

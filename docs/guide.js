"use strict";
const screenNames = ["学习","斩词","词库","搜词","我的","读本","对话","精读","填空"];
const screenNotes = ["在搜索框里查词或问 AI，也可以接着上次的关卡继续学。","听读音、选释义，或点「我认识」进入下一个词。","按系列和册次选书，横屏可同时查看今日任务和分类。","输入词形或中文，查看词义、词形用法和查询记录。","看学习提醒、记忆曲线和自己的粒子像。","逐句听俄文，展开译文和用法，点词查义。","切换角色练口语，每个角色各自保留草稿和对话。","逐句听原文，点词看原形和语境。","用自己的摘句练习词形，写完再看答案。"];
document.querySelectorAll("#screen-tabs button").forEach(button => {
  button.addEventListener("click", () => {
    const i=Number(button.dataset.screen);
    document.querySelectorAll("#screen-tabs button").forEach(other=>other.setAttribute("aria-pressed",String(other===button)));
    const wide=document.querySelector("#device-wide"), phone=document.querySelector("#device-phone");
    wide.src=i===2?"media/shelf-0150.png":"media/tablet-"+i+"-0150.png";wide.alt="平板横屏 · "+screenNames[i];
    phone.src="media/phone-"+i+"-0150.png";phone.alt="手机竖屏 · "+screenNames[i];
    wide.parentElement.href=wide.src;phone.parentElement.href=phone.src;
    document.querySelector("#screen-note").textContent=screenNames[i]+"页 · "+screenNotes[i];
  });
});
document.querySelector("#copy-site").addEventListener("click",()=>copyAddress(new URL("./",location.href).href,document.querySelector("#copy-status")));

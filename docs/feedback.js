"use strict";
const form=document.querySelector("#feedback-form");
const title=document.querySelector("#feedback-title");
const detail=document.querySelector("#feedback-detail");
function feedback() {
  title.setCustomValidity(title.value.trim() ? "" : "请写一个标题。");
  detail.setCustomValidity(detail.value.trim() ? "" : "请写下你的反馈。");
  if(!form.reportValidity())return null;
  const category=document.querySelector("#category").value;
  return {
    title:"["+category+"] "+title.value.trim(),
    body:detail.value.trim()
  };
}
form.addEventListener("input",event=>event.target.setCustomValidity?.(""));
form.addEventListener("submit",event=>{
  event.preventDefault();
  if(!navigator.onLine){
    document.querySelector("#feedback-status").textContent="请先复制反馈，联网后再提交。";
    return;
  }
  const data=feedback();
  if(!data)return;
  const url=new URL("https://github.com/ChenLaoshiYF/Slovo/issues/new");
  url.searchParams.set("title",data.title);
  url.searchParams.set("body",data.body);
  window.open(url.href,"_blank","noopener,noreferrer");
});
if(typeof copyAddress==="function") {
  const copyButton=document.querySelector("#copy-feedback");
  copyButton.hidden=false;
  copyButton.addEventListener("click",()=>{
    const data=feedback();
    if(data)copyAddress(data.title+"\n\n"+data.body,document.querySelector("#feedback-status"));
  });
}

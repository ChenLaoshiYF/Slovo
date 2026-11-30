"use strict";
const trips={
 tram:{words:[["tram","трамва́й","有轨电车","Трамвай уже здесь.","电车已经到了。"],["ticket","биле́т","票","Один билет, пожалуйста.","请给我一张票。"],["stop","остано́вка","车站；停靠站","Где остановка?","车站在哪里？"],["street","у́лица","街道","Наша улица тихая.","我们这条街很安静。"]],phrase:["请给我一张票。",["Один","билет,","пожалуйста."]]},
 train:{words:[["train","по́езд","火车","Поезд уже на станции.","火车已经到站了。"],["tea","чай","茶","Я люблю чай.","我喜欢喝茶。"],["window","окно́","窗户","Можно открыть окно?","可以开窗吗？"],["station","вокза́л","火车站","Вокзал рядом.","火车站就在附近。"]],phrase:["我想喝杯茶。",["Я","хочу","чашку","чая."]]},
 cafe:{words:[["coffee","ко́фе","咖啡","Кофе с собой, пожалуйста.","请给我一杯外带咖啡。"],["milk","молоко́","牛奶","Кофе с молоком.","加奶的咖啡。"],["sugar","са́хар","糖","Сахар не нужен.","不用加糖。"],["rain","дождь","雨","На улице дождь.","外面在下雨。"]],phrase:["请给我一杯外带咖啡。",["Кофе","с","собой,","пожалуйста."]]}
};
const all=Object.values(trips).flatMap(s=>s.words), catalogue=new Map(all.map(w=>[w[0],w]));
const params=new URLSearchParams(location.search);
let scene=Object.hasOwn(trips,params.get("scene"))?params.get("scene"):"tram";
let mode=["words","quiz","phrase"].includes(params.get("mode"))?params.get("mode"):"words";
let pos=0,revealed=false,quizIndex=0,quizCorrect=0,quizAnswer=null,selected=[],solved=false,audio=null;
let saved=new Set();
try { const parsed=JSON.parse(stored("slovo.words.v1")||"[]"); if(Array.isArray(parsed))saved=new Set(parsed.filter(key=>catalogue.has(key))); } catch {}
const exercise=document.querySelector("#exercise"), feedback=document.querySelector("#practice-feedback");
function element(tag,text,cls) {
  const el=document.createElement(tag);if(text!=null)el.textContent=text;if(cls)el.className=cls;return el;
}
function button(text,action,cls) {
  const el=element("button",text,cls);el.type="button";el.onclick=action;return el;
}
function say(key) {
  if(audio)audio.pause();
  audio=new Audio("media/voice/"+key+".mp3");
  audio.play().then(()=>{feedback.textContent="正在播放词汐俄语读音。";}).catch(()=>{feedback.textContent="音频未能播放，可以再试一次。";});
}
function storeWords() {
  const ok=save("slovo.words.v1",JSON.stringify([...saved]));
  document.querySelector("#saved-status").textContent=ok?"":"浏览器限制了存储，生词只保留在本次打开的页面里。";
  showSaved();
}
function showSaved(){
  const ul=document.querySelector("#saved-list");ul.replaceChildren();
  if(!saved.size){ul.append(element("li","还没有收藏词。"));return;}
  for(const id of saved){
    const w=catalogue.get(id),li=element("li");
    const play=button(w[1],()=>say(id));play.lang="ru";play.setAttribute("aria-label","听 "+w[1]);
    const remove=button("移除",()=>{saved.delete(id);storeWords();if(mode==="words")render();feedback.textContent="已从生词本移除。";});
    remove.setAttribute("aria-label","移除 "+w[1]);li.append(play,element("span",w[2]),remove);ul.append(li);
  }
}
function wordCard(){
  const words=trips[scene].words,w=words[pos];
  const term=element("h2",w[1],"word");term.lang="ru";
  exercise.append(element("p","词卡 "+(pos+1)+" / "+words.length,"kicker"),term);
  if(revealed){
    const example=element("p",w[3],"example");example.lang="ru";
    exercise.append(element("p",w[2],"word-zh"),example,element("p",w[4],"small"));
  }
  const row=element("div",null,"choices-row");
  row.append(button("听发音",()=>say(w[0])),button(revealed?"收起释义":"看释义",()=>{revealed=!revealed;render();},"strong"),
    button(saved.has(w[0])?"已收藏 · 移除":"收进生词本",()=>{if(saved.has(w[0]))saved.delete(w[0]);else saved.add(w[0]);storeWords();render();}),
    button(pos===words.length-1?"回到第一词":"下一个词",()=>{pos=(pos+1)%words.length;revealed=false;render();}));
  exercise.append(row);
}
function quiz(){
  const words=trips[scene].words;
  if(quizIndex>=words.length){
    exercise.append(element("h2","这一站练完了"),element("p","答对 "+quizCorrect+" / "+words.length+" 道。","example"),button("再练一次",()=>{quizIndex=0;quizCorrect=0;quizAnswer=null;render();},"motion"));return;
  }
  const w=words[quizIndex],term=element("h2",w[1],"word");term.lang="ru";
  exercise.append(element("p","选释义 "+(quizIndex+1)+" / "+words.length,"kicker"),term);
  const box=element("div",null,"quiz-options");
  const choiceIds=[quizIndex,(quizIndex+1)%4,(quizIndex+3)%4];choiceIds.push(...choiceIds.splice(0,(quizIndex+1)%3));
  for(const i of choiceIds){
    const opt=button(words[i][2],()=>{if(quizAnswer!==null)return;quizAnswer=i;if(i===quizIndex)quizCorrect++;render();});
    opt.disabled=quizAnswer!==null;
    if(quizAnswer!==null && (i===quizIndex || i===quizAnswer))opt.dataset.answer=i===quizIndex?"correct":"wrong";
    box.append(opt);
  }
  exercise.append(box);
  if(quizAnswer!==null){
    feedback.textContent=(quizAnswer===quizIndex?"答对了。":"这个词的意思是「"+w[2]+"」。")+" "+w[3]+" "+w[4];
    exercise.append(button(quizIndex===words.length-1?"查看结果":"下一题",()=>{quizIndex++;quizAnswer=null;render();},"motion"));
  }
}
function phrase(){
  const [gloss,words]=trips[scene].phrase;
  exercise.append(element("p","按顺序点选俄语词块","kicker"),element("h2",gloss));
  const line=element("p",selected.length?selected.map(i=>words[i]).join(" "):"点下面的词，拼出这句话。","phrase-line");
  if(selected.length)line.lang="ru";exercise.append(line);
  const tray=element("div",null,"tokens");
  const order=[...words.keys()];order.push(order.shift());order.reverse();if(order[0]===0)[order[0],order[1]]=[order[1],order[0]];
  for(const i of order){
    const b=button(words[i],()=>{selected.push(i);render();});b.lang="ru";b.disabled=selected.includes(i)||solved;tray.append(b);
  }
  const row=element("div",null,"choices-row"),undo=button("撤回一个词",()=>{selected.pop();render();});
  undo.disabled=!selected.length||solved;
  const check=button(solved?"重新拼一次":"核对",()=>{
    if(solved){selected=[];solved=false;render();return;}
    solved=selected.every((id,i)=>id===i);render();
    feedback.textContent=solved?"拼对了。"+words.join(" "):"再看看词序，可以撤回最后一个词。";
  },"strong");
  check.disabled=selected.length!==words.length;
  row.append(undo,check);exercise.append(tray,row);
}
function render(){
  if(audio){audio.pause();audio=null;}
  exercise.replaceChildren();feedback.textContent="";
  document.querySelectorAll("#scene-set button").forEach(b=>b.setAttribute("aria-pressed",String(b.dataset.scene===scene)));
  document.querySelectorAll("#mode-tabs button").forEach(b=>b.setAttribute("aria-pressed",String(b.dataset.mode===mode)));
  if(mode==="words")wordCard();else if(mode==="quiz")quiz();else phrase();
}
function reset(){pos=0;revealed=false;quizIndex=0;quizCorrect=0;quizAnswer=null;selected=[];solved=false;}
function select(nextScene,nextMode){
  if(scene!==nextScene)reset();
  scene=nextScene;mode=nextMode;
  const url=new URL(location.href);url.searchParams.set("scene",scene);url.searchParams.set("mode",mode);history.replaceState(null,"",url);
  render();
}
document.querySelectorAll("#scene-set button").forEach(b=>b.onclick=()=>select(b.dataset.scene,mode));
document.querySelectorAll("#mode-tabs button").forEach(b=>b.onclick=()=>select(scene,b.dataset.mode));
document.addEventListener("visibilitychange",()=>{if(document.hidden&&audio)audio.pause();});
showSaved();render();

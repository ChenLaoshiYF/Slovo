"use strict";
(()=>{
const qs=q=>document.querySelector(q),field=qs('#q'),state=qs('#state'),result=qs('#result'),save=qs('#save');
const normalize=s=>s.toLowerCase().normalize("NFC").replace(/\u0301/g,"").replace(/ё/g,"е").replace(/[‑‐]/g,"-").trim();
const clean=s=>normalize(s).replace(/^[«“"\s(]+|[\s».?!。！？…,:;”")]+$/g,"").replace(/\s+/g," ");
const node=(p,tag,txt,cls)=>{const e=document.createElement(tag);if(cls)e.className=cls;if(txt!=null)e.textContent=txt;p.append(e);return e};
const button=(p,title,fn,cls)=>{const e=node(p,"button",title,cls);e.type="button";e.onclick=fn;return e};
const item=(p,name,small,value=name,full=false)=>{const b=button(p,"",()=>search(value,true),"item"+(full?" full":""));node(b,"span",name);if(small)node(b,"small",small);return b};
let header=[],cache=new Map(),bytes,clock=0,current=null;
const decoder=new TextDecoder(),portable=document.querySelector("#packed");
const MAX=20;
async function block(j){
 if(j<0||j>=header.length-1)return new Map();
 if(cache.has(j)){const m=cache.get(j);cache.delete(j);cache.set(j,m);return m}
 const data=bytes.subarray(header[j][1],header[j+1][1]);
 const stream=new Blob([data]).stream().pipeThrough(new DecompressionStream("deflate"));
 const map=new Map();
 for(const row of (await new Response(stream).text()).split("\n")){
  const at=row.indexOf("\t");if(at<1)throw Error("invalid key");
  map.set(row.slice(0,at),row.slice(at+1));
 }
 cache.set(j,map);if(cache.size>MAX)cache.delete(cache.keys().next().value);
 return map;
}
function find(k){
 let l=0,r=header.length-1;
 while(l<r){const m=l+Math.floor((r-l)/2);if(header[m][0]<=k)l=m+1;else r=m}
 return l-1;
}
async function read(k,other=[]){const value=(await block(find(k))).get(k);return value===undefined?other:JSON.parse(value)}
async function prefix(k){
 const arr=[],word="D"+k;
 for(let i=Math.max(0,find(word));i<Math.min(find(word)+3,header.length-1);i++){
  for(const [key,value] of await block(i)){
   if(key.startsWith(word)&&key!==word)arr.push(JSON.parse(value));
   if((key>word&&!key.startsWith(word))||arr.length>=8)return arr;
  }
 }
 return arr;
}
const entryKey='slovo-offline-15',modeKey=entryKey+'-gray';
let saved=[],gray=false,storeOK=true,masked=false;
try{
 const data=JSON.parse(localStorage.getItem(entryKey)||'[]');
 if(Array.isArray(data))saved=data.filter(v=>Array.isArray(v)&&v.length===2&&v.every(x=>typeof x==='string')).slice(0,500);
 gray=localStorage.getItem(modeKey)==='yes';
}catch(e){storeOK=false}
function material(){document.body.classList.toggle('gray',gray);qs('#material').setAttribute('aria-pressed',String(gray))}
material();
qs('#material').onclick=()=>{gray=!gray;material();try{localStorage.setItem(modeKey,gray?'yes':'no')}catch(e){storeOK=false;refresh()}};
function exists(s){return saved.findIndex(v=>normalize(v[0])===normalize(s))}
function refresh(){
 const titles=qs('#favorites');titles.replaceChildren();
 qs('#mine b').textContent=saved.length;
 qs('#train').disabled=qs('#export').disabled=saved.length===0;
 qs('#train').textContent=masked?'显示释义':'遮住释义';
 if(!saved.length)node(titles,'article','查到词或原句后，点「加入收藏」。','meta');
 if(!storeOK)node(titles,'article','当前环境无法保留收藏，请在关闭前导出。','meta');
 for(const [k,z] of saved){
  if(masked){const b=button(titles,k,()=>{b.textContent=b.textContent===k?k+"　"+z:k},"item");b.setAttribute('aria-label',k+'，点此查看释义')}
  else item(titles,k,z,k,true);
 }
 save.hidden=!current;
 if(current)save.textContent=exists(current[0])<0?"加入收藏":"取消收藏";
}
qs('#mine').onclick=()=>qs('#drawer').scrollIntoView({block:'start'});
qs('#train').onclick=()=>{masked=!masked;refresh()};
save.onclick=()=>{
 if(!current)return;
 const i=exists(current[0]);if(i>=0)saved.splice(i,1);
 else{if(saved.length>=500){state.textContent="最多收藏 500 条，请先导出整理。";return}saved.unshift(current)}
 try{localStorage.setItem(entryKey,JSON.stringify(saved))}catch(e){storeOK=false}
 refresh();
};
qs('#export').onclick=()=>{
 function cell(x){let s=x.replace(/[\r\t\n]+/g,' ').trim();return /^[=+@-]/.test(s)?"'"+s:s}
 const out="\ufeff俄文\t中文\n"+saved.map(pair=>pair.map(cell).join('\t')).join('\n');
 const a=document.createElement("a");a.href=URL.createObjectURL(new Blob([out],{type:"text/tab-separated-values;charset=utf-8"}));a.download="词汐收藏.tsv";a.click();setTimeout(()=>URL.revokeObjectURL(a.href),30000);
};
refresh();
function keyboard(q){let a="qwertyuiop[]asdfghjkl;'zxcvbnm,.",b="йцукенгшщзхъфывапролджэячсмитьбю";return [...q].map(k=>b[a.indexOf(k)]||k).join('')}
function russian(p,s){
 for(const x of s.split(/([А-Яа-яЁё][А-Яа-яЁё́‑‐-]*)/gu)){
  if(/[А-Яа-яЁё]/u.test(x))button(p,x,()=>search(x,true),"txt");
  else p.append(x);
 }
}
async function search(raw,move=false){
 field.value=raw;const ticket=++clock,q=clean(raw);
 if(!bytes)return;
 if(move){drill.open=false;window.scrollTo(0,0)}
 current=null;save.hidden=true;state.textContent='查找中…';
 if(!q){state.textContent='输入后按回车';result.replaceChildren();return}
 const fragment=document.createDocumentFragment(),lemmas=new Map(),cyr=/^[а-я-]+$/u.test(q),han=/^[一-鿿]+$/.test(q);
 let pinned=null,display=null,labels=0;
 const title=txt=>node(fragment,'h2',txt);
 try{
  const note=await read("N"+q);
  const direct=await read((han?"U":"X")+q,null);
  if(direct!==null){
   const [ru,zh,src]=await read("S"+direct);
   if(/[?？]$/.test(raw.trim())===/[?？]$/.test(han?zh:ru)){
    const art=node(fragment,"article");russian(art,ru);node(art,"p",zh);node(art,"p",src,"meta");pinned=[ru,zh];
    if(note.length){node(art,"p",note[4]);lemmas.set(note[3],note[2])}
   }
  }
  if(!pinned&&!cyr&&/[а-я]/u.test(q)){const art=node(fragment,"article");russian(art,raw);node(art,"p","句库未命中，点原文中的单词继续查。","meta")}
  if(cyr){
    if((await read("D"+q)).length)lemmas.set(q,"");
    for(const [k,label] of await read("F"+q))if(!lemmas.has(k))lemmas.set(k,label);
  }else{
    for(const k of await read((han?"Z":"L")+q)){
     if(han){const w=await read("D"+k);if(w[1]&&!w[1].split(/[，；,;、。/]/).some(phrase=>phrase.trim()===q))continue}
     lemmas.set(k,han?"中文反查":"拼读检索");
    }
    if(/^[a-z]{3,32}$/.test(q)){
     const k=keyboard(q);
     if((await read("D"+k)).length)lemmas.set(k,"按俄文键盘转换");
     for(const [base,label] of await read("F"+k))if(!lemmas.has(base))lemmas.set(base,"按俄文键盘转换 · "+k+" "+label);
    }
  }
  let count=0;
  for(const [k,label] of lemmas){
   if(ticket!==clock)return;
   const info=await read("D"+k);if(!info.length)continue;
   const [ru,zh,pos]=info,[stress,ipa,kind,senses=[],partner,aspect,gender]=await read("H"+k);
   if(!display)display=k;
   if(!pinned)pinned=[ru,zh];
   if(++count>2){item(fragment,ru,zh,ru);continue}
   const art=node(fragment,'article');
   const h=node(art,"h1",stress||ru);h.lang='ru';
   const meta=[pos||kind,gender,aspect,ipa].filter(Boolean);if(meta.length)node(art,"p",meta.join("　"),"meta");
   node(art,'p',zh);
   if(label)node(art,'p',label,'meta');
   if(k!==q&&cyr)button(art,'查原形 '+ru,()=>search(ru,true),'txt');
   if(partner)button(art,'对应体 '+partner,()=>search(partner,true),'txt');
   const more=senses.filter(s=>s!==zh);
   if(more.length){const d=node(art,'details');node(d,'summary','其他释义 · '+more.length);for(const s of more)node(d,'p',s)}
   const forms=await read("G"+k);
   if(forms.length){
    const d=node(fragment,"details");node(d,"summary",ru+" 的词形变化 · "+forms.length);
    const table=node(d,"table");
    for(const [name,x] of forms){const tr=node(table,"tr");node(tr,"td",name);node(tr,"td",x)}
   }
  }
  let ids=han&&q.length>1?await read("C"+q.slice(0,2)):cyr?await read("E"+q):[];
  if(!ids.length&&display&&!note.length)ids=await read("E"+display);
  if(note.length&&!cyr){
   const tokens=await read("E"+note[3]);ids=[];
   for(const i of tokens.slice(0,15)){
    const pair=await read("S"+i),usage=await read("N"+clean(pair[0]));
    if(usage[3]===note[3]||clean(pair[0]).split(" ").includes(note[3]))ids.push(i);
   }
  }
  let examples=0;for(const i of ids.slice(0,38)){
   if(ticket!==clock)return;
   if(i===direct)continue;
   const [ru,zh,src]=await read('S'+i);
   if(han&&q.length>1&&!zh.includes(q))continue;
   if(!examples++)title("双语语境");
   const e=item(fragment,ru,zh+'　·　'+src,ru,true);e.dataset.example=String(i);
   if(examples>=4)break;
  }
  if(cyr&&!lemmas.size){
   const guesses=new Set();
   for(const x of await prefix(q))guesses.add(x[0]);
   if(q.length<=22&&q.length>=3)for(let i=0;i<q.length&&guesses.size<6;i++){
    const keys=await read('Y'+q.slice(0,i)+q.slice(i+1));for(const k of keys)guesses.add(k);
   }
   if(guesses.size){title("近似拼写");for(const k of [...guesses].slice(0,6))item(fragment,k,"查看")}
  }
  if(!fragment.childNodes.length)node(fragment,"article","未找到结果。可以试试俄语原形、较短的中文释义或拉丁字母拼读。");
  if(ticket!==clock)return;
  result.replaceChildren(fragment);current=pinned;refresh();state.textContent=lemmas.size?lemmas.size+" 个候选词目":pinned?"句库命中":"本地词典";
 }catch(e){if(ticket===clock){state.textContent="无法读取数据，请重新打开完整文件。";result.replaceChildren()}}
}
for(const [a,b] of [["занимает","动词变位"],["книги","一词多格"],["друзьями","不规则复数"],["大学","中文查俄语"],["privet","拉丁拼读"],["ghbdtn","误切键盘"]])item(qs('#samples'),a,b);
for(const [a,b] of [["Мы стали друзьями.","成为"],["Эта деталь сделана из стали.","钢"],["Сколько стоит билет?","价格"],["Автобус стоит у входа.","位置"]])item(qs('#compare'),a,b);

// A prompt is built from the same sentence and note as the Android reader.
const lessons=JSON.parse(qs('#lessons').textContent),unit=qs('#unit'),drill=qs('#drill');
const responseField=qs('#response'),feedback=qs('#feedback');
let step=0,revision=0,prompt=null;
for(const [i,lesson] of lessons.entries())unit.add(new Option((i+1)+' · '+lesson[0],i));
const group=()=>lessons[unit.selectedIndex][1];
async function exercise(){
 const serial=++revision;
 prompt=null;
 qs('#position').textContent=(step+1)+' / '+group().length;
 qs('#before').disabled=step===0;
 qs('#after').disabled=step===group().length-1;
 responseField.value='';feedback.textContent='';qs('#meaning').textContent='';
 qs('#problem').textContent='正在读取句子…';
 for(const key of ['#judge','#reveal','#inspect'])qs(key).disabled=true;
 if(!bytes){qs('#problem').textContent='请等词典加载完成。';return}
 try{
  const row=await read("N"+clean(group()[step]));if(revision!==serial)return;
  if(row.length!==5)throw Error("sentence missing");
  const [ru,zh,target]=row;
  const blank=ru.replace(/[А-Яа-яЁё\u0301-]+/gu,w=>normalize(w)===normalize(target)?'_____':w);
  if(blank===ru)throw Error('gap');
  qs('#problem').textContent=blank;qs('#meaning').textContent=zh;
  prompt=row;
  for(const key of ['#judge','#reveal','#inspect'])qs(key).disabled=false;
 }catch(e){qs('#problem').textContent='这道题暂时无法打开，请换一句。'}
}
function report(open){
 if(!prompt)return;
 const typed=clean(responseField.value);
 if(!open&&!typed){feedback.textContent='先填一个俄语单词。';responseField.focus();return}
 const right=typed===clean(prompt[2]);
 if(!open&&!right){feedback.textContent='再想想词尾。原形是 '+prompt[3]+'。';responseField.focus();responseField.select();return}
 feedback.textContent=(open?'原句用 ':'答对了，原句用 ')+prompt[2]+'。\n'+prompt[4];
}
qs('#quiz').onsubmit=e=>{e.preventDefault();report(false)};
qs('#reveal').onclick=()=>report(true);
qs('#before').onclick=()=>{if(step>0){step--;exercise()}};
qs('#after').onclick=()=>{if(step+1<group().length){step++;exercise()}};
unit.onchange=()=>{step=0;exercise()};
drill.ontoggle=()=>{if(drill.open&&!prompt)exercise()};
qs('#inspect').onclick=()=>{if(prompt){drill.open=false;search(prompt[0],true)}};
qs('#transfer').onclick=()=>{
 const url=URL.createObjectURL(new Blob(['\ufeff'+group().join('\r\n')+'\r\n'],{type:'text/plain;charset=utf-8'}));
 const link=document.createElement('a');link.href=url;link.download='词汐-'+lessons[unit.selectedIndex][0]+'.txt';link.click();setTimeout(()=>URL.revokeObjectURL(url),4000);
};

qs('#search').onsubmit=e=>{e.preventDefault();search(field.value.trim(),true)};
let wait;field.addEventListener("input",e=>{clearTimeout(wait);++clock;if(!e.isComposing)wait=setTimeout(()=>search(field.value),190)});
document.addEventListener("keydown",e=>{if(e.key==="/"&&!e.ctrlKey&&!e.altKey&&!e.metaKey&&!e.target.closest("input,select,textarea")){e.preventDefault();field.focus();field.select()}});
(async()=>{
 try{
  if(typeof DecompressionStream==="undefined")throw Error("upgrade");
  if(portable){
   const raw=atob(portable.textContent);portable.remove();bytes=new Uint8Array(raw.length);for(let i=0;i<raw.length;i++)bytes[i]=raw.charCodeAt(i);
  }else{
   if('serviceWorker' in navigator&&location.protocol!=="file:"){
    try{await navigator.serviceWorker.register('study-sw.js');await navigator.serviceWorker.ready}catch(e){}
   }
   const locationDB=new URL("media/ru-reference.bin",location.href).href;
   let response;
   if("caches" in window)try{response=await caches.match(locationDB)}catch(e){}
   if(!response||!response.ok)response=await fetch(locationDB);
   if(!response.ok)throw Error("source "+response.status);
   bytes=new Uint8Array(await response.arrayBuffer());
  }
  const d=new DataView(bytes.buffer);if(d.getUint32(0)!==0x534c5631)throw Error('format');
  const n=d.getUint32(4);let p=8,ptr=0;
  for(let i=0;i<n;i++){
   const m=d.getUint16(p),size=d.getUint32(p+2);p+=6;
   header.push([decoder.decode(bytes.subarray(p,p+m)),ptr]);p+=m;ptr+=size;
  }
  if(ptr+p!==bytes.length)throw Error("size");
  for(const a of header)a[1]+=p;
  header.push(["\uffff",bytes.length]);
  qs('#network').textContent=(portable?"离线文件":"本机检索")+" · "+(bytes.length/1e6).toFixed(1)+" MB";
  if(drill.open)exercise();
  await search(field.value||"занимает");
 }catch(e){console.warn("Dictionary unavailable",e.name,e.message);bytes=null;state.textContent=e.message==='upgrade'?"请用支持解压的新版浏览器打开。":"未能读取离线词库，重新联网后刷新或打开完整版 HTML。"}
})();
})();

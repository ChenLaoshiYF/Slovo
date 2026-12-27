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
const dbURL=new URL("media/ru-reference.bin",location.href).href;
const totalBytes=17936704, pending=new Map();
let full=false;
async function getPart(start,end){
 try{return await fetchPart(start,end)}
 catch{if(full)return bytes.subarray(start,end);return fetchPart(start,end)}
}
async function fetchPart(start,end){
 if(full)return bytes.subarray(start,end);
 const req=await fetch(dbURL,{headers:{Range:'bytes='+start+'-'+(end-1)},signal:AbortSignal.timeout?.(12000)});
 if(req.status===206&&req.headers.get('Content-Range')==='bytes '+start+'-'+(end-1)+'/'+totalBytes){
  const part=new Uint8Array(await req.arrayBuffer());
  if(part.length===end-start)return part;
 }
 if(req.status===200){
  const all=new Uint8Array(await req.arrayBuffer());
  if(await valid(all)){bytes=all;full=true;return all.subarray(start,end)}
 }
 throw Error('range');
}
async function valid(all){
 if(all.length!==totalBytes)return false;
 const sha=await crypto.subtle.digest('SHA-256',all);
 return Array.from(new Uint8Array(sha),x=>x.toString(16).padStart(2,'0')).join('')==='9d5710788309c9c2eb610ab26ef472e8a8eb99382fc75175eafb6dd2edb7b669';
}
async function prepareOffline(){
 const label=qs('#network');
 const sources=[dbURL];
 if(location.hostname==='chenlaoshiyf.github.io')sources.unshift('https://cdn.jsdelivr.net/gh/ChenLaoshiYF/Slovo@ba7f5bc58365e9086ed64e49e0eb147a36bca7c4/docs/media/ru-reference.bin');
 for(const url of sources){
  try{
   const r=await fetch(url,{referrerPolicy:'no-referrer',signal:AbortSignal.timeout?.(url===dbURL?240000:40000)});
   if(!r.ok)continue;
   const all=new Uint8Array(await r.arrayBuffer());
   if(!await valid(all))continue;
   bytes=all;full=true;
   if('caches' in window && 'serviceWorker' in navigator){
    await navigator.serviceWorker.ready;
    const cache=await caches.open('slovo-study-0151-site2');
    await cache.put(dbURL,new Response(all,{headers:{'Content-Type':'application/octet-stream'}}));
    label.textContent='离线词典已就绪 · 17.9 MB';
   }else label.textContent='本机检索 · 17.9 MB';
   return;
  }catch{}
 }
 label.textContent='按需查词 · 离线词库未保存';
}
function block(j){
 if(!pending.has(j))pending.set(j,decodeBlock(j).finally(()=>pending.delete(j)));
 return pending.get(j);
}
function warm(keys){
 if(!full)for(const key of keys)block(find(key)).catch(()=>{});
}

async function decodeBlock(j){
 if(j<0||j>=header.length-1)return new Map();
 if(cache.has(j)){const m=cache.get(j);cache.delete(j);cache.set(j,m);return m}
 const data=full?bytes.subarray(header[j][1],header[j+1][1]):await getPart(header[j][1],header[j+1][1]);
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
  warm(["N"+q,(han?"U":"X")+q,...(cyr?["D"+q,"F"+q,"E"+q]:han?["Z"+q,"C"+q.slice(0,2)]:[])]);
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
   warm(["D"+k,"G"+k,"H"+k]);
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
  warm(ids.slice(0,5).map(i=>"S"+i));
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
 }catch(e){if(ticket===clock){state.textContent="词条加载中断，请检查网络。";result.replaceChildren();button(result,"重试",()=>search(raw))}}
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
    try{navigator.serviceWorker.register('study-sw.js').catch(()=>{})}catch(e){}
   }
   const locationDB=new URL("media/ru-reference.bin",location.href).href;
   let response;
   if("caches" in window)try{response=await caches.match(locationDB)}catch(e){}
   if(response?.ok){
    const buf=new Uint8Array(await response.arrayBuffer());
    if(await valid(buf)){bytes=buf;full=true}
   }
   if(!full){
    const payload=Uint8Array.from(atob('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'),c=>c.charCodeAt(0));
    bytes=new Uint8Array(await new Response(new Blob([payload]).stream().pipeThrough(new DecompressionStream('deflate'))).arrayBuffer());
   }
  }
  if(portable)full=true;
  const d=new DataView(bytes.buffer);if(d.getUint32(0)!==0x534c5631)throw Error('format');
  const n=d.getUint32(4);let p=8,ptr=0;
  for(let i=0;i<n;i++){
   const m=d.getUint16(p),size=d.getUint32(p+2);p+=6;
   header.push([decoder.decode(bytes.subarray(p,p+m)),ptr]);p+=m;ptr+=size;
  }
  if(ptr+p!==(full?bytes.length:totalBytes))throw Error("size");
  for(const a of header)a[1]+=p;
  header.push(["\uffff",full?bytes.length:totalBytes]);
  qs('#network').textContent=(portable?"离线文件":"本机检索")+" · "+(bytes.length/1e6).toFixed(1)+" MB";
  if(!full){qs('#network').textContent='按需查词 · 正在准备离线词库';void prepareOffline()}
  if(drill.open)exercise();
  await search(field.value||"занимает");
 }catch(e){console.warn("Dictionary unavailable",e.name,e.message);bytes=null;state.textContent=e.message==='upgrade'?"请用支持解压的新版浏览器打开。":"未能读取离线词库，重新联网后刷新或打开完整版 HTML。"}
})();
})();

(() => {
 "use strict";
 const $=s=>document.querySelector(s),all=s=>Array.from(document.querySelectorAll(s));
 const {stages,units,phrases,speech}=window.POCKET;
 const key="slovo.pocket.course.1", version="slovo-pocket-v1-"+speech.sha256.slice(0,10);
 const voicePath="media/pocket-voice.bin";
 const savedFiles=["pocket.html","slovo.webmanifest","media/pocket-192.png","media/pocket-512.png"];
 const address=f=>new URL(f,location.href).href;
 const isUnit=v=>Number.isInteger(v)&&v>=0&&v<units.length;
 const size=n=>units[n].gap?4:3;
 const validId=s=>typeof s==="string"&&/^\d{1,2}-[0-3]$/.test(s)&&isUnit(+s.split("-")[0])&&+s.split("-")[1]<size(+s.split("-")[0]);
 const validList=(a,test)=>[...new Set((Array.isArray(a)?a:[]).filter(test))];
 const warning=s=>{const x=$("#warning");x.textContent=s;x.hidden=!s};
 const status=s=>{$("#notice").textContent=s};
 const node=(host,tag,text="",css="")=>{const n=document.createElement(tag);n.textContent=text;if(css)n.className=css;host.append(n);return n};
 const btn=(host,text,cmd,css="")=>{const b=node(host,"button",text,css);b.type="button";b.addEventListener("click",cmd);return b};
 function safeLoad(){
   let old={};
   try{old=JSON.parse(localStorage.getItem(key)||"{}")||{}}catch{warning("浏览器限制了存储。离开前请导出记录。")}
   const at=isUnit(old.at)?old.at:0;
   return {schema:1,done:validList(old.done,isUnit),missed:validList(old.missed,validId),at,
      q:Number.isInteger(old.q)&&old.q>=0&&old.q<size(at)?old.q:0};
 }
 let state=safeLoad();
 const padded=n=>String(n).padStart(2,"0");
 const persist=()=>{
    try{localStorage.setItem(key,JSON.stringify(state))}catch{warning("记录暂存于本页，关闭前请导出。")}
    counters();
 };
 function counters(){
    $("#count").textContent=state.done.length+" / 36";
    $("#meter div").style.width=(100*state.done.length/36)+"%";
    $("#meter").setAttribute("aria-valuenow",state.done.length);
    $("#miss").textContent=state.missed.length?"错题 "+state.missed.length:"错题";
    $("#mistakes").textContent=state.missed.length+" 题";
 }
 let page="course",clipURL,playing,voiceTicket=0,voiceBytes,saving=false,promptInstall,workerReady;
 const sha=async data=>[...new Uint8Array(await crypto.subtle.digest("SHA-256",data))].map(n=>n.toString(16).padStart(2,"0")).join("");
 const cacheable=()=>isSecureContext&&"serviceWorker" in navigator&&"caches" in window&&!!crypto.subtle;
 if(cacheable())workerReady=navigator.serviceWorker.register("study-sw.js").then(()=>navigator.serviceWorker.ready).catch(()=>null);
 function stop(){
    ++voiceTicket;
    if(playing){playing.onended=null;playing.onerror=null;playing.pause();playing.removeAttribute("src");playing=null}
    if(clipURL){URL.revokeObjectURL(clipURL);clipURL=null}
    document.querySelectorAll("[aria-busy=true].clip").forEach(x=>{x.removeAttribute("aria-busy");x.textContent=x.dataset.text});
 }
 const raceTimeout=(task,ms)=>new Promise((resolve,reject)=>{
    const id=setTimeout(()=>reject(Error("timeout")),ms);
    Promise.resolve(task).then(resolve,reject).finally(()=>clearTimeout(id));
 });
 async function fetchOK(file,options={},ms=20000){
    const ctrl=new AbortController();let timer;
    const alive=()=>{clearTimeout(timer);timer=setTimeout(()=>ctrl.abort(),ms)};
    alive();
    try{
      const resp=await fetch(address(file),{...options,signal:ctrl.signal});
      if(!resp.ok||resp.redirected||new URL(resp.url).origin!==location.origin)throw Error("response");
      if(!resp.body)return {resp,buf:await resp.arrayBuffer()};
      const parts=[],reader=resp.body.getReader();let bytes=0;
      for(;;){
        const {done,value}=await reader.read();
        if(done)break;
        alive();
        if((bytes+=value.byteLength)>Math.max(5000000,speech.size)){ctrl.abort();throw Error("size")}
        parts.push(value);
      }
      return {resp,buf:await new Blob(parts).arrayBuffer()};
    }finally{clearTimeout(timer)}
 }
 async function validAudio(buf){
    return buf&&buf.byteLength===speech.size&&await sha(buf)===speech.sha256;
 }
 async function cachedAudio(){
    if(voiceBytes)return voiceBytes;
    if(!cacheable())return null;
    try{
       const cache=await caches.open(version);
       const got=await cache.match(address(voicePath));
       if(got){
          const buf=await got.arrayBuffer();
          if(await validAudio(buf))return (voiceBytes=buf);
          await cache.delete(address(voicePath));
       }
    }catch{}
    return null;
 }
 async function bytesFor(line){
    const [at,len,id]=speech.clips[line];
    let whole=await cachedAudio(),clip;
    if(whole)clip=whole.slice(at,at+len);
    else{
       const end=at+len-1;
       const {resp,buf}=await fetchOK(voicePath,{headers:{Range:"bytes="+at+"-"+end}},15000);
       if(resp.status===206&&resp.headers.get("Content-Range")==="bytes "+at+"-"+end+"/"+speech.size)clip=buf;
       else if(resp.status===200&&await validAudio(buf)){voiceBytes=buf;clip=buf.slice(at,at+len)}
       else throw Error("voice range");
    }
    if(clip.byteLength!==len||await sha(clip)!==id)throw Error("clip");
    return clip;
 }
 async function play(b,line,slow=false){
    const halt=b.getAttribute("aria-busy")==="true";
    stop();status("");
    if(halt)return;
    const token=voiceTicket;
    b.dataset.text=b.textContent;b.setAttribute("aria-busy","true");b.textContent="读取中";
    try{
      const buf=await bytesFor(line);
      if(token!==voiceTicket)return;
      const a=playing=new Audio();
      clipURL=URL.createObjectURL(new Blob([buf],{type:"audio/mpeg"}));
      a.src=clipURL;
      a.preservesPitch=true;
      a.playbackRate=slow ? .78 : 1;
      a.onended=()=>{if(token===voiceTicket)stop()};
      a.onerror=()=>{if(token===voiceTicket){stop();status("读音未能播放，请再点一次。")}};
      await a.play();
      if(token===voiceTicket)b.textContent="停止";
    }catch{
      if(token!==voiceTicket)return;
      stop();
      status(navigator.onLine?"读音暂时未载入。可点离线保存全部读音。":"此处还没保存读音，联网后请先保存。");
    }
 }
 function player(host,line,label="听读",slow=false){
    const b=btn(host,label,()=>play(b,line,slow),"clip");b.setAttribute("aria-label",label+"俄语");return b;
 }
 let activeTask=null;
 function showMap(yes){
    $("#map").classList.toggle("visible",yes);
    $("#showMap").setAttribute("aria-expanded",String(yes));
    $("#showMap").textContent=yes?"收起":"选关";
 }
 $("#showMap").onclick=()=>showMap(!$("#map").classList.contains("visible"));
 function map(){
    const box=$("#map");box.replaceChildren();
    stages.forEach((s,k)=>{
       const group=node(box,"details"),title=node(group,"summary",s.title);
       group.open=Math.floor(state.at/6)===k;
       node(title,"span",state.done.filter(x=>Math.floor(x/6)===k).length+"/6","num");
       const pane=node(group,"div","","units");
       for(let t=6*k;t<6*k+6;t++){
         const b=btn(pane,"",()=>start(t));b.dataset.unit=t;
         if(t===state.at)b.setAttribute("aria-current","step");
         node(b,"span",padded(t+1),"num");
         node(b,"span",units[t].title);
         const check=node(b,"span",state.done.includes(t)?"✓":"","done");
         if(state.done.includes(t))check.setAttribute("aria-label","已完成");
       }
    });
 }
 function start(t){
    state.at=t;state.q=0;persist();showMap(false);map();question(false);$("#round").scrollIntoView({block:"nearest"});
 }
 function mix(items){
    const a=items.slice();
    for(let i=a.length-1;i;i--){const j=Math.floor(Math.random()*(i+1));[a[i],a[j]]=[a[j],a[i]]}
    return a;
 }
 function task(t,q){
    const u=units[t];
    if(q===3){
       const g=u.gap;
       return {ru:g.prompt.replace("___",g.answers[0]),zh:"",key:g.answers[0],
               label:"选出合适的词形",prompt:g.prompt,choices:mix(g.answers),tip:g.why,gap:true};
    }
    const [ru,zh]=u.items[q],flipped=q===1;
    let choices=u.items.map(pair=>pair[flipped?0:1]);
    return {ru,zh,key:flipped?ru:zh,label:flipped?"选出俄语表达":"选出对应的中文",
      prompt:flipped?zh:ru,choices:mix(choices),flipped};
 }
 function pageFor(t,q){return t+"-"+q}
 function question(review){
    stop();status("");
    const host=review?$("#again"):$("#round");host.replaceChildren();
    if(review&&!state.missed.length){
       activeTask=null;
       const paper=node(host,"article");
       node(paper,"h2","没有待复习的错题");
       node(paper,"p","答错的题会留在这里。下次独立答对，就会从错题中移除。");
       btn(paper,"回到课程",()=>{location.hash="course"},"primary");
       return;
    }
    const box=review?node(host,"article"):host;
    const [t,q]=review?state.missed[0].split("-").map(Number):[state.at,state.q];
    const id=pageFor(t,q),n=size(t),z=task(t,q);
    const current=activeTask={id,box,right:false,first:true};
    const meta=node(box,"div","","tagline");
    node(meta,"span","第 "+(t+1)+" 关　"+units[t].title);node(meta,"span",review?"纠错练习":(q+1)+" / "+n,"num");
    const title=node(box,"h2",z.prompt,"question");title.tabIndex=-1;
    if(!z.flipped)title.lang="ru";
    node(box,"div",z.label,"kind");
    const audioRow=node(box,"div","","buttons");
    function sounds(){player(audioRow,z.ru);player(audioRow,z.ru,"慢速",true)}
    if(!z.flipped&&!z.gap){
       sounds();
       const blind=btn(audioRow,"遮住原文",()=>{
          const hide=blind.getAttribute("aria-pressed")!=="true";
          title.textContent=hide?"听录音，选中文":z.ru;title.lang=hide?"zh-CN":"ru";
          blind.textContent=hide?"看原文":"遮住原文";blind.setAttribute("aria-pressed",String(hide));
       });
       blind.setAttribute("aria-pressed","false");
    }
    const answers=node(box,"div","","choices");
    const feedback=node(box,"div","","response");feedback.setAttribute("role","status");
    const forward=node(box,"div","","forward");
    z.choices.forEach((val,k)=>{
       const b=btn(answers,"",()=>{
          if(current!==activeTask||current.right||b.disabled)return;
          const wasCorrect=val===z.key;
          b.classList.add(wasCorrect?"ok":"missed");
          b.disabled=true;
          b.querySelector(".mark").textContent=wasCorrect?"正确":"再想想";
          feedback.replaceChildren();
          if(!wasCorrect){
            current.first=false;
            if(!state.missed.includes(id))state.missed.push(id);
            node(feedback,"span",z.gap?"再看一下搭配。"+z.tip:"再选一次。这道题已记到错题里。");
            persist();
            return;
          }
          current.right=true;
          if(review){
            state.missed.shift();
            if(!current.first)state.missed.push(id);
          }
          answers.querySelectorAll("button").forEach(o=>o.disabled=true);
          title.textContent=z.prompt;
          audioRow.replaceChildren();stop();sounds();
          if(z.tip)node(feedback,"b",z.ru).lang="ru";
          node(feedback,"span",z.tip||(z.flipped?z.zh:z.ru));
          if(review&&!current.first)node(feedback,"span","　下次再独立做一遍。");
          if(!review){
             if(q+1<n){state.q=q+1}
             else{
                if(!state.done.includes(t))state.done.push(t);
                state.at=(t+1)%units.length;state.q=0;
                if(t===35&&state.done.length<36)state.at=units.findIndex((u,i)=>!state.done.includes(i));
                map();
             }
          }
          persist();
          const text=review?(state.missed.length?"再练一题":"完成复习"):q+1<n?"下一题":
                  state.done.length===36?"查看本轮结果":t===35?"补齐未学关卡":"下一关";
          btn(forward,text,()=>{
             if(current!==activeTask)return;
             if(!review&&q+1===n&&state.done.length===36){summary();return}
             question(review);
             if(box.getBoundingClientRect().top<0)host.scrollIntoView({block:"start"});
          },"primary");
          if(!review&&q+1===n&&state.done.length<36)node(feedback,"span","　第 "+(t+1)+" 关已完成。");
       });
       node(b,"span","ABC"[k],"key");node(b,"span",val).lang=z.flipped||z.gap?"ru":"zh-CN";node(b,"span","","mark");
    });
 }
 function summary(){
    stop();activeTask=null;
    const host=$("#round");host.replaceChildren();
    node(host,"h2","36 关已完成");
    node(host,"p","共练习了 108 道短句题和 24 道语法题。"+(state.missed.length?"还有 "+state.missed.length+" 道错题待复习。":"没有待复习的错题。"));
    const tools=node(host,"div","","buttons");
    btn(tools,state.missed.length?"复习错题":"练生活口语",()=>{location.hash=state.missed.length?"review":"phrases"},"primary");
    btn(tools,"重练第一关",()=>start(0));
 }
 const themes=["全部场景",...new Set(phrases.map(x=>x[0]))];
 for(const name of themes)node($("#theme"),"option",name).value=name;
 const clean=s=>s.toLowerCase().replace(/ё/g,"е").replace(/[\s\u0301、.?!？！。，,]/gu,"");
 function phrasesView(){
    stop();status("");
    const query=clean($("#filter").value),name=$("#theme").value;
    const rows=phrases.filter(([cat,ru,zh])=>(name===themes[0]||cat===name)&&(!query||[cat,ru,zh].some(x=>clean(x).includes(query))));
    $("#size").textContent=rows.length+" 句";
    let i=0;
    const box=$("#lines");box.replaceChildren();
    const hide=$("#hideZh").getAttribute("aria-pressed")==="true";
    function show(){
       const more=box.querySelector(".more");if(more)more.remove();
       const end=Math.min(rows.length,i+18);
       for(;i<end;i++){
          const [cat,ru,zh]=rows[i];
          const row=node(box,"div","","row"),words=node(row,"div");node(words,"small",cat);
          node(words,"p",ru).lang="ru";
          const def=node(words,"p",zh,"translation");
          if(hide){
             def.hidden=true;
             const toggle=btn(words,"看中文",()=>{def.hidden=false;toggle.remove()},"reveal");
          }
          player(row,ru);
       }
       if(i<rows.length)btn(box,"再显示 "+Math.min(18,rows.length-i)+" 句",show,"more");
    }
    if(!rows.length){
       const e=node(box,"div","","empty");node(e,"p","这个场景里没有匹配的句子。");
       btn(e,"查看全部场景",()=>{$("#theme").selectedIndex=0;$("#filter").value="";phrasesView()});
    }else show();
 }
 $("#theme").onchange=$("#filter").oninput=phrasesView;
 $("#hideZh").onclick=function(){
    const on=this.getAttribute("aria-pressed")!=="true";
    this.setAttribute("aria-pressed",String(on));this.textContent=on?"显示中文":"遮住中文";
    phrasesView();
 };
 async function offlineState(){
    if(saving)return;
    const text=$("#savedState");
    if(!cacheable()){
       $("#save").disabled=true;
       text.textContent="当前浏览器不支持离线存储。请用近期版本的系统浏览器打开。";
       return;
    }
    try{
       const cache=await caches.open(version);
       const manifest=await Promise.all(savedFiles.map(p=>cache.match(address(p))));
       const complete=manifest.every(Boolean)&&!!(await cache.match(address(voicePath)))&&!!(await cachedAudio());
       if(saving)return;
       $("#offlineLabel").textContent=complete?"已保存课程和读音":"保存离线课程";
       text.textContent=complete?"已在此浏览器保存。可断网打开随身版。":"尚未保存完整课程。";
       $("#save").textContent=complete?"重新保存":"保存课程和读音";
    }catch{text.textContent="浏览器存储不可用，请检查剩余空间。"}
 }
 function refreshOnline(){
    $("#connection").textContent=navigator.onLine?"当前在线":"离线 · 记录保存在本机";
    if(!saving)$("#save").disabled=!navigator.onLine||!cacheable();
 }
 async function save(){
    if(saving||!cacheable())return;
    const state=$("#savedState"),progress=$("#savedProgress");
    saving=true;progress.hidden=false;progress.value=0;$("#save").disabled=true;
    const path=address(voicePath),block=98304,parts=[];
    try{
       state.textContent="正在保存课文…";
       if(!await raceTimeout(workerReady,35000))throw Error("offline service");
       const storage=await caches.open(version);
       let count=0;
       await Promise.all(savedFiles.map(async f=>{
          let entry;
          for(let tries=0;tries<3&&!entry;tries++){
             try{entry=await fetchOK(f,{cache:"force-cache"},35000)}catch(e){if(tries===2)throw e}
          }
          const {buf,resp}=entry;
          if(!buf.byteLength)throw Error("empty");
          if(f==="pocket.html"){
             const s=new TextDecoder().decode(buf);
             if(!s.includes(speech.sha256)||!s.includes("window.POCKET="))throw Error("release");
          }
          const headers={"Content-Type":resp.headers.get("Content-Type")||"application/octet-stream"};
          await storage.put(address(f),new Response(buf,{headers}));progress.value=++count;
       }));
       state.textContent="正在保存俄语读音…";
       const cached=await cachedAudio();
       if(cached&&!await storage.match(path))await storage.put(path,new Response(cached));
       if(!cached){
         // Resume at a verified range boundary. The complete voice pack is checked before activation.
         let total=0,blob=null,head=0;
         const allParts=Math.ceil(speech.size/block);
         async function lane(){
           while(head<allParts&&!blob){
             const i=head++,from=i*block,to=Math.min(speech.size-1,from+block-1);
             const id=path+"?v=2&piece="+i;
             let part=await (await storage.match(id))?.arrayBuffer();
             if(!part||part.byteLength!==to-from+1){
               part=null;
               for(let attempt=0;attempt<5;attempt++){
                 try{
                   const {resp,buf}=await fetchOK(voicePath,{headers:{Range:"bytes="+from+"-"+to}},35000);
                   if(resp.status===200&&await validAudio(buf)){blob=buf;break}
                   if(resp.status!==206||resp.headers.get("Content-Range")!=="bytes "+from+"-"+to+"/"+speech.size||
                      buf.byteLength!==to-from+1)throw Error("voice range");
                   part=buf;await storage.put(id,new Response(part));break;
                 }catch(e){if(!navigator.onLine||attempt===4)throw e;await new Promise(r=>setTimeout(r,300*(attempt+1)))}
               }
             }
             if(blob)break;
             parts[i]=part;total+=part.byteLength;
             progress.value=4+Math.floor(93*total/speech.size);
             state.textContent="保存读音　"+(total/1e6).toFixed(1)+" / "+(speech.size/1e6).toFixed(1)+" MB";
           }
         }
         const tasks=await Promise.allSettled([lane(),lane(),lane()]);
         if(!blob&&tasks.some(r=>r.status==="rejected"))throw Error("network");
         const all=blob||await new Blob(parts).arrayBuffer();
         if(!await validAudio(all)){
           await Promise.all(Array.from({length:allParts},(_,i)=>storage.delete(path+"?v=2&piece="+i)));
           throw Error("integrity");
         }
         await storage.put(path,new Response(all,{headers:{"Content-Type":"application/octet-stream"}}));
         voiceBytes=all;
         await Promise.all(Array.from({length:allParts},(_,i)=>storage.delete(path+"?v=2&piece="+i)));
       }
       progress.value=100;saving=false;
       await offlineState();
    }catch(err){
       state.textContent=err.name==="QuotaExceededError"?"存储空间不足，请清理后再试。":
          err.message==="release"?"网页刚刚更新，请刷新再试。":
          err.message==="integrity"?"读音包不完整，请重新保存。":"还没保存完整。联网后点继续，已保存的片段会保留。";
       $("#save").textContent="继续保存";
    }finally{saving=false;progress.hidden=true;refreshOnline()}
 }
 $("#save").onclick=save;
 window.addEventListener("beforeinstallprompt",event=>{
    event.preventDefault();promptInstall=event;$("#install").hidden=false;
 });
 $("#install").onclick=async()=>{
    if(!promptInstall)return;
    await promptInstall.prompt();promptInstall=null;$("#install").hidden=true;
 };
 $("#export").onclick=()=>{
    const a=node($("#offline"),"a");a.hidden=true;
    const url=URL.createObjectURL(new Blob([JSON.stringify(state)],{type:"application/json"}));
    a.href=url;a.download="Slovo-pocket-"+new Date().toISOString().slice(0,10)+".json";a.click();a.remove();
    setTimeout(()=>URL.revokeObjectURL(url),20000);
    $("#io").textContent="已请求保存本机记录。";
 };
 $("#import").onclick=()=>$("#file").click();
 $("#file").onchange=async e=>{
    const file=e.target.files[0];if(!file)return;
    try{
       if(file.size>40000)throw Error();
       const data=JSON.parse(await file.text());
       if(data.schema!==1||!Array.isArray(data.done)||!Array.isArray(data.missed)||!data.done.every(isUnit)||
           !data.missed.every(validId)||!isUnit(data.at)||!Number.isInteger(data.q)||data.q<0||data.q>=size(data.at))throw Error();
       if(!state.done.length&&!state.missed.length&&state.at===0&&state.q===0){state.at=data.at;state.q=data.q}
       state.done=validList([...state.done,...data.done],isUnit);
       state.missed=validList([...state.missed,...data.missed],validId);
       persist();$("#io").textContent="已合并。共完成 "+state.done.length+" 关，待复习 "+state.missed.length+" 题。";
    }catch{$("#io").textContent="无法读取这份记录，请选择随身版导出的 JSON 文件。"}
    e.target.value="";
 };
 function view(){
   page=location.hash.slice(1);
   if(!["course","review","offline","phrases"].includes(page))page="course";
   all("main>section").forEach(el=>el.hidden=el.id!==page);
   all("nav a").forEach(link=>{
     if(link.hash==="#"+page)link.setAttribute("aria-current","page");else link.removeAttribute("aria-current");
   });
   stop();activeTask=null;status("");showMap(false);counters();
   if(page==="course"){map();question(false)}
   if(page==="review")question(true);
   if(page==="phrases")phrasesView();
   if(page==="offline")void offlineState();
   window.scrollTo(0,0);
 }
 window.addEventListener("hashchange",view);
 window.addEventListener("offline",refreshOnline);window.addEventListener("online",refreshOnline);
 window.addEventListener("pagehide",stop);
 document.addEventListener("keydown",e=>{
    if(!activeTask||e.repeat||e.altKey||e.ctrlKey||e.metaKey||e.defaultPrevented)return;
    if(["SELECT","INPUT","TEXTAREA"].includes(document.activeElement.tagName))return;
    let b;
    if(/^[123]$/.test(e.key))b=activeTask.box.querySelectorAll(".choices button")[Number(e.key)-1];
    if(e.key==="Enter"&&document.activeElement.tagName!=="BUTTON")b=activeTask.box.querySelector(".forward button");
    if(b){e.preventDefault();b.click()}
 });
 refreshOnline();view();
 if(cacheable())caches.has(version).then(yes=>{if(yes)void offlineState()}).catch(()=>{});
})();


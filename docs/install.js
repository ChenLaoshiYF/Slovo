(() => {
  "use strict";
  const box = document.querySelector('#install .downloads');
  if (!box || !crypto.subtle || !window.AbortController || !location.protocol.startsWith('http')) return;
  const info = document.createElement("div");
  info.className = "small";
  const note = document.createElement('span');
  note.setAttribute('role','status');
  const control = document.createElement('button');
  control.type='button';
  control.hidden=true;
  const progress = document.createElement('progress');
  progress.hidden=true;
  progress.style.cssText="width:100%;height:8px;accent-color:#1f5fa8";
  const alt=document.createElement('a');
  alt.textContent='GitHub 备用下载';
  alt.hidden=true;
  const manual=document.createElement('a');
  manual.hidden=true;
  info.append(progress,document.createElement('br'),note,'　',control,'　',manual,'　',alt);
  box.after(info);
  note.textContent="选好架构后请保持本页打开。公开模型可从魔搭获取，校验失败会从本站补齐。";
  const hex=async b=> Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',b)),x=>x.toString(16).padStart(2,'0')).join('');
  let active=false, objectURL;
  const mb=n=>(n/1000000).toFixed(1);
  async function start(link){
    if(active)return;
    active=true;
    const url=new URL(link.href);
    const name=url.pathname.split('/').pop();
    const version=url.pathname.split('/').at(-2).slice(1);
    const controller=new AbortController();
    const signal=controller.signal;
    let cache;
    if(objectURL){URL.revokeObjectURL(objectURL);objectURL=null;manual.removeAttribute('download');manual.removeAttribute('href')}
    alt.href=url.href;
    alt.hidden=false;
    manual.hidden=true;
    progress.hidden=false;
    progress.value=0;
    control.hidden=false;
    control.textContent="暂停";
    control.onclick=()=>controller.abort();
    note.textContent="正在准备 "+name;
    const fetchData=async (path,ms,change=()=>{},block=null)=>{
      if(signal.aborted)throw Error('cancelled');
      const ac=new AbortController(), stop=()=>ac.abort();
      let timer;
      const activity=()=>{clearTimeout(timer);timer=setTimeout(stop,ms)};
      signal.addEventListener('abort',stop,{once:true});
      activity();
      try{
        const opts={signal:ac.signal,cache:'no-store',priority:'high'};
        // Request identity bytes. Compressed HTTP representations cannot safely
        // be resumed by their decoded offsets.
        if(block)opts.headers={Range:'bytes='+block.offset+'-'+(block.data.length-1)};
        const r=await fetch(path,opts);
        if(!r.ok)throw Error('HTTP '+r.status);
        if(block){
          const total=block.data.length;
          if(r.status===206){
            const expected='bytes '+block.offset+'-'+(total-1)+'/'+total;
            if(r.headers.get('Content-Range')!==expected){
              stop();throw Error('unexpected range');
            }
          }else if(r.status===200){block.offset=0}
          else throw Error('partial response');
        }
        const parts=[];
        let size=0;
        const add=value=>{
          activity();
          if(block){
            if(block.offset+value.byteLength>block.data.length){stop();throw Error('oversize')}
            block.data.set(value,block.offset);
            block.offset+=value.byteLength;
            change(block.offset);
          }else{
            size+=value.byteLength;
            if(size>2097152){stop();throw Error('oversize')}
            parts.push(value);
          }
        };
        if(r.body){
          const reader=r.body.getReader();
          while(true){
            const {done,value}=await reader.read();
            if(done)break;
            add(value);
          }
        }else add(new Uint8Array(await r.arrayBuffer()));
        if(block){
          if(block.offset!==block.data.length)throw Error('truncated');
          return block.data.buffer;
        }
        return await new Blob(parts).arrayBuffer();
      }finally{clearTimeout(timer);signal.removeEventListener('abort',stop)}
    };
    try {
      async function load(path){
        for(let i=0;i<3;i++){
          try{return JSON.parse(new TextDecoder().decode(await fetchData(path,15000+i*6500)))}
          catch(e){if(signal.aborted||i===2)throw e}
        }
      }
      function embedded(){
        const file=document.getElementById("slovo-release");
        if(!file)return null;
        const release=JSON.parse(file.textContent),meta=release.packages[name];
        if(!meta||release.version!==version||!meta.list||!release.hashes)throw Error("stale page");
        const table=atob(release.hashes),indices=atob(meta.list);
        if(table.length%32||indices.length%2)throw Error("format");
        const hashes=[];
        for(let i=0;i<table.length;i+=32){
          let id="";
          for(let x=0;x<32;x++)id+=table.charCodeAt(i+x).toString(16).padStart(2,"0");
          hashes.push(id);
        }
        meta.ids=[];
        for(let i=0;i<indices.length;i+=2)meta.ids.push(hashes[indices.charCodeAt(i)+256*indices.charCodeAt(i+1)]);
        return [meta,release];
      }
      const [spec,stable]=embedded()||await Promise.all([load('packages/'+version+'-'+name+'.json'),load('updates/stable.json')]);
      const reference=Object.values(stable.assets).find(a=>a.url===url.href);
      if(!reference || !spec || reference.sha256!==spec.sha256 || reference.size!==spec.size ||
         spec.block<65536 || spec.block>2097152 || spec.ids.length!==Math.ceil(spec.size/spec.block) ||
         !spec.ids.every(id=>/^[0-9a-f]{64}$/.test(id)))throw Error('manifest');
      try{cache=await caches.open('slovo-apk-'+version)}catch{}
      const chunks=new Array(spec.ids.length);
      progress.max=spec.size;
      let next=0,bytes=0,started=performance.now(),received=0,lastPaint=0;
      const inflight=new Map();
      function paint(force=false){
        const now=performance.now();
        if(signal.aborted || (!force&&now-lastPaint<250))return;
        lastPaint=now;
        const partial=[...inflight.values()].reduce((a,b)=>a+b,0);
        progress.value=Math.min(spec.size,bytes+partial);
        const rate=(received+partial)/Math.max(1,(now-started)/1000);
        const speed=rate>0&&now-started>1500?' · '+(rate>1e6?mb(rate)+' MB/s':Math.ceil(rate/1000)+' KB/s'):'';
        note.textContent=name+' · '+mb(progress.value)+' / '+mb(spec.size)+' MB'+speed;
      }
      // Public GGUF bytes are used only when they exactly match a verified APK block.
      // Never send a user's queries, account, cache state, or file contents.
      const weights="https://www.modelscope.cn/models/unsloth/Qwen3-0.6B-GGUF/resolve/master/Qwen3-0.6B-Q4_K_M.gguf";
      const general=[],modelGroups=[],special=new Set();
      if(Array.isArray(spec.q4)&&spec.block===524288){
        for(const row of spec.q4){
          if(!Array.isArray(row)||row.length!==3||!row.every(Number.isSafeInteger))continue;
          const [first,count,offset]=row;
          if(first<0||count<=0||offset<0||offset+count*spec.block>396705472||(first+count)*spec.block>spec.size)continue;
          const batch=navigator.connection?.saveData?3:8;
          for(let k=0;k<count;k+=batch){
            const items=[];
            for(let j=k;j<Math.min(count,k+batch);j++){
              const i=first+j;
              if(!special.has(i)){special.add(i);items.push(i)}
            }
            if(items.length)modelGroups.push([items,offset+(items[0]-first)*spec.block]);
          }
        }
      }
      for(let i=0;i<chunks.length;i++)if(!special.has(i))general.push(i);
      function commit(i,data,network){
        if(chunks[i])return;
        chunks[i]=new Blob([data]);
        bytes+=data.byteLength;
        if(network)received+=data.byteLength;
        paint(bytes===spec.size);
      }
      async function cached(i,expected){
        try{
          const hit=await cache?.match("packages/"+spec.ids[i]+".bin");
          if(!hit)return;
          const data=await hit.arrayBuffer();
          if(data.byteLength===expected&&await hex(data)===spec.ids[i])return data;
        }catch{}
      }
      let group=0,errors=0;
      async function modelWorker(){
        while(!signal.aborted&&group<modelGroups.length){
          const [items,start]=modelGroups[group++];
          if(errors>=3){general.push(...items);continue}
          const absent=[];
          for(const i of items){
            if(signal.aborted)return;
            const local=await cached(i,spec.block);
            if(local)commit(i,local,false);
            else absent.push(i);
          }
          while(!signal.aborted&&absent.length){
            const first=absent.shift();
            let last=first;
            while(absent[0]===last+1)last=absent.shift();
            const from=start+(first-items[0])*spec.block;
            const size=spec.block*(last-first+1);
            const stop=new AbortController(),cancel=()=>stop.abort();
            let timer=setTimeout(cancel,28000);
            signal.addEventListener("abort",cancel,{once:true});
            try{
              if(errors>=3)throw Error("source");
              const response=await fetch(weights,{headers:{Range:"bytes="+from+"-"+(from+size-1)},
                 referrerPolicy:"no-referrer",credentials:"omit",signal:stop.signal,cache:"no-store"});
              if(response.status!==206||!response.body)throw Error("range");
              const reader=response.body.getReader(),buf=new Uint8Array(size);
              let pos=0;
              for(;;){
                const {done,value}=await reader.read();
                if(done)break;
                if(pos+value.length>size)throw Error("oversize");
                clearTimeout(timer);timer=setTimeout(cancel,28000);
                buf.set(value,pos);pos+=value.length;
                inflight.set(first,pos);paint();
              }
              if(pos!==size)throw Error("short");
              inflight.delete(first);
              for(let i=first;i<=last;i++){
                if(signal.aborted)return;
                const begin=(i-first)*spec.block;
                const data=buf.subarray(begin,begin+spec.block);
                const id=spec.ids[i];
                if(await hex(data)!==id)throw Error("checksum");
                if(cache)try{await cache.put("packages/"+id+".bin",new Response(data))}catch{}
                commit(i,data,true);errors=0;
              }
            }catch{
              errors++;
              for(let i=first;i<=last;i++)if(!chunks[i])general.push(i);
            }finally{
              clearTimeout(timer);cancel();inflight.delete(first);
              signal.removeEventListener("abort",cancel);
            }
          }
        }
      }
      async function worker(){
        while(!signal.aborted && next<general.length){
          const i=general[next++], id=spec.ids[i], path='packages/'+id+'.bin';
          const expected=Math.min(spec.block,spec.size-i*spec.block);
          let data=await cached(i,expected);
          if(!data){
            const block={offset:0,data:new Uint8Array(expected)},resume=path+'?partial=1';
            try{
              const saved=await cache?.match(resume);
              if(saved){
                const b=new Uint8Array(await saved.arrayBuffer());
                if(b.length<expected){block.data.set(b);block.offset=b.length}
              }
            }catch{}
            let stalls=0;
            try{
              while(stalls<6&&!signal.aborted){
                const before=block.offset;
                try{
                  const buf=await fetchData(path,25000+stalls*10000,sz=>{inflight.set(i,sz);paint()},block);
                  if(await hex(buf)===id){data=buf;received+=expected;break}
                  block.offset=0;
                }catch{
                  if(block.offset===expected)block.offset=0;
                }
                if(block.offset<=before)stalls++;
                inflight.set(i,block.offset);
                if(!signal.aborted&&stalls)await new Promise(ok=>setTimeout(ok,Math.min(4000,300*2**stalls)));
              }
              if(!data)throw Error('part');
              try{
                await cache?.put(path,new Response(data));
                await cache?.delete(resume);
              }catch{}
            }finally{
              inflight.delete(i);
              if(!data&&block.offset&&block.offset<expected){
                try{await cache?.put(resume,new Response(block.data.slice(0,block.offset)))}catch{}
              }
            }
          }
          if(signal.aborted)return;
          commit(i,data,false);
        }
      }
      let failed=false;
      const jobs=Array.from({length:navigator.connection?.saveData?2:5},async()=>{
        try{await worker()}
        catch(err){if(!signal.aborted){failed=true;controller.abort()}}
      });
      // The generic queue is authoritative, even if the model host declines ranges.
      const modelJobs=Array.from({length:navigator.connection?.saveData?1:3},async()=>{
        try{await modelWorker()}catch{errors=3}
      });
      await Promise.all([...jobs,...modelJobs]);
      if(!signal.aborted){
        general.length=0;next=0;
        for(let i=0;i<chunks.length;i++)if(!chunks[i])general.push(i);
        await Promise.all(Array.from({length:navigator.connection?.saveData?2:5},async()=>{
          try{await worker()}catch{if(!signal.aborted){failed=true;controller.abort()}}
        }));
      }
      if(failed)throw Error('network');
      if(signal.aborted || bytes!==spec.size)throw Error('interrupted');
      const file=new Blob(chunks,{type:'application/vnd.android.package-archive'});
      if(objectURL)URL.revokeObjectURL(objectURL);
      objectURL=URL.createObjectURL(file);
      manual.href=objectURL;
      manual.download=name;
      manual.textContent='重新保存';
      manual.hidden=false;
      control.hidden=true;
      note.textContent='所有分段已校验。若未弹出保存提示，请点重新保存。';
      manual.click();
      try{if(cache)await caches.delete('slovo-apk-'+version)}catch{}
    }catch(error){
      note.textContent=signal.aborted&&error.message!=='network'?'已暂停，继续时会复用已缓存的部分。':'网络中断或文件未通过校验，可继续下载或使用备用链接。';
      controller.abort();
      control.textContent='继续下载';
      control.onclick=()=>start(link);
    }finally{active=false}
  }
  for(const link of box.querySelectorAll('a[href$=".apk"]')){
    link.addEventListener('click',e=>{
      if(e.metaKey||e.ctrlKey||e.shiftKey||e.altKey)return;
      e.preventDefault();
      start(link);
    });
  }
})();

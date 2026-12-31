(() => {
  "use strict";
  const box = document.querySelector('#install .downloads');
  if (!box || !crypto.subtle || !window.AbortController || !location.protocol.startsWith('http')) return;
  const info = document.createElement("div");
  info.className = "small download-state";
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
  info.append(progress,note,control,manual,alt);
  progress.setAttribute('aria-label','安装包下载进度');
  const patch=document.createElement('div');
  patch.className='upgrade-source';
  const pick=document.createElement('input');
  pick.type='file';
  pick.accept='.apk,application/vnd.android.package-archive';
  pick.hidden=true;
  const browse=document.createElement('button');
  browse.type='button';
  browse.textContent='选旧安装包';
  const clear=document.createElement('button');
  clear.type='button';
  clear.textContent='移除';
  clear.hidden=true;
  const explain=document.createElement('span');
  explain.setAttribute('aria-live','polite');
  const resetText='可选。升级时在本机比对，只下载有变化的部分。文件不会上传。';
  explain.textContent=resetText;
  browse.onclick=()=>pick.click();
  function picked(){
    const file=pick.files[0];
    explain.textContent=file?'已选 '+mb(file.size)+' MB。请点上方对应的架构。':resetText;
    clear.hidden=!file;
  }
  pick.onchange=picked;
  clear.onclick=()=>{pick.value='';picked()};
  patch.append(pick,browse,clear,explain);
  box.after(info,patch);
  note.textContent="选好架构后请保持本页打开。模型可从魔搭获取，词库可从项目仓库读取。每段均校验。";
  const hex=async b=> Array.from(new Uint8Array(await crypto.subtle.digest('SHA-256',b)),x=>x.toString(16).padStart(2,'0')).join('');
  let active=false, objectURL;
  const mb=n=>(n/1000000).toFixed(1);
  async function start(link){
    if(active)return;
    active=true;
    browse.disabled=clear.disabled=true;
    const previous=pick.files[0];
    const links=box.querySelectorAll('a[href$=".apk"]');
    for(const target of links){
      target.classList.toggle('chosen-arch',target===link);
      target.setAttribute('aria-disabled','true');
    }
    const url=new URL(link.href);
    const name=url.pathname.split('/').pop();
    const version=url.pathname.split('/').at(-2).slice(1);
    const controller=new AbortController();
    const signal=controller.signal;
    let cache,newRelease,refreshCheck;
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
        if(!r.ok){
          if(r.status===404 && path.startsWith('packages/')){
            refreshCheck??=fetchData("updates/stable.json",8000)
              .then(raw=>JSON.parse(new TextDecoder().decode(raw))).catch(()=>null);
            const live=await refreshCheck;
            if(!signal.aborted && /^\d+\.\d+\.\d+$/.test(live?.versionName) && live.versionName!==version){
              newRelease=live.versionName;
              controller.abort();
            }
          }
          throw Error('HTTP '+r.status);
        }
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
        if(!file || !file.textContent.trimEnd().endsWith('}'))return null;
        let release;
        try{release=JSON.parse(file.textContent)}catch{return null}
        const meta=release.packages?.[name];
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
      // While HTML is streaming the <script> element itself may be present
      // many seconds before its JSON text arrives. Avoid parsing a prefix.
      if(document.readyState==="loading"){
        note.textContent="已选 "+name+"，正在接收校验清单…";
        await new Promise(done=>{
          const ready=()=>{
            clearTimeout(timer);
            document.removeEventListener("DOMContentLoaded",ready);
            signal.removeEventListener("abort",ready);
            done();
          };
          const timer=setTimeout(ready,15000);
          document.addEventListener("DOMContentLoaded",ready);
          signal.addEventListener("abort",ready,{once:true});
        });
        if(signal.aborted)throw Error("cancelled");
      }
      let manifest=embedded();
      if(!manifest){
        note.textContent="正在获取 "+name+" 的校验清单…";
        try {
          manifest=await Promise.all([load('packages/'+version+'-'+name+'.json'),load('updates/stable.json')]);
        }catch(error){
          manifest=embedded();
          if(!manifest)throw error;
        }
      }
      if(signal.aborted)throw Error("cancelled");
      const [spec,stable]=manifest;
      const reference=Object.values(stable.assets).find(a=>a.url===url.href);
      if(stable.versionName && stable.versionName!==version)throw Error('version');
      if(!reference || !spec || reference.sha256!==spec.sha256 || reference.size!==spec.size ||
         spec.block<65536 || spec.block>2097152 || spec.ids.length!==Math.ceil(spec.size/spec.block) ||
         !spec.ids.every(id=>/^[0-9a-f]{64}$/.test(id)))throw Error('manifest');
      try{cache=await caches.open('slovo-apk-'+version)}catch{}
      const chunks=new Array(spec.ids.length);
      progress.max=spec.size;
      let next=0,bytes=0,received=0,lastPaint=0,reused=0;
      const recent=[];
      let siteBytes=0;
      const sources=new Map(),packed=new Map();
      if(previous){
        explain.textContent='正在本机比对…';
        try{
          const tag=await hex(await previous.slice(-4096).arrayBuffer());
          const found=spec.reuse?.find(old=>old.size===previous.size&&old.tail===tag);
          if(found){
            for(const [first,count,at] of found.runs){
              if(![first,count,at].every(Number.isSafeInteger)||first<0||count<1||at<0||
                first+count>chunks.length || at+count*spec.block>previous.size)continue;
              for(let j=0;j<count;j++)sources.set(first+j,at+j*spec.block);
            }
            explain.textContent='已识别 '+found.version+'，正在逐段校验。';
          }else explain.textContent='没有匹配这份旧文件，将正常下载。';
        }catch{explain.textContent='文件无法读取，将正常下载。'}
      }
      if(typeof DecompressionStream==='function'&&Array.isArray(spec.compressed)){
        for(const [i,n] of spec.compressed){
          if(Number.isSafeInteger(i)&&Number.isSafeInteger(n)&&n>0&&n<spec.block)packed.set(i,n);
        }
      }
      async function expand(raw,expected){
        const reader=new Blob([raw]).stream().pipeThrough(new DecompressionStream('gzip')).getReader();
        const output=new Uint8Array(expected);
        let pos=0;
        for(;;){
          const {value,done}=await reader.read();
          if(done)break;
          if(pos+value.length>expected){await reader.cancel();throw Error('oversized stream')}
          output.set(value,pos);pos+=value.length;
        }
        if(pos!==expected)throw Error('compressed length');
        return output.buffer;
      }
      const inflight=new Map();
      function paint(force=false){
        const now=performance.now();
        if(signal.aborted || (!force&&now-lastPaint<250))return;
        lastPaint=now;
        const partial=[...inflight.values()].reduce((a,b)=>a+b,0);
        progress.value=Math.min(spec.size,bytes+partial);
        recent.push([now,received]);
        while(recent.length>1&&recent[1][0]<now-8000)recent.shift();
        const dt=now-recent[0][0];
        const rate=(received-recent[0][1])/Math.max(1,dt/1000);
        const speed=rate>0&&dt>1800?' · '+(rate>1e6?mb(rate)+' MB/s':Math.ceil(rate/1000)+' KB/s'):'';
        note.textContent=name+' · '+mb(progress.value)+' / '+mb(spec.size)+' MB'+speed;
        progress.setAttribute('aria-valuetext',mb(progress.value)+' / '+mb(spec.size)+' MB');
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
      function commit(i,data){
        if(chunks[i])return;
        chunks[i]=new Blob([data]);
        bytes+=data.byteLength;
        paint(bytes===spec.size);
      }
      async function cached(i,expected){
        if(sources.has(i)){
          const start=sources.get(i);
          try{
            const bytes=await previous.slice(start,start+expected).arrayBuffer();
            if(bytes.byteLength===expected&&await hex(bytes)===spec.ids[i]){
              reused+=bytes.byteLength;
              if(!signal.aborted&&(reused===bytes.byteLength||i%20===0))explain.textContent='已复用 '+mb(reused)+' MB · 本地校验通过';
              return bytes;
            }
          }catch{}
        }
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
            if(local)commit(i,local);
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
                buf.set(value,pos);pos+=value.length;received+=value.length;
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
                commit(i,data);errors=0;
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
      // Pull only data files already published in this exact project tag.
      // The website can finish the entire download by itself. Never send a file,
      // a credential, a search term or a secret to either public endpoint.
      const reserved=new Set(),readers=new Set();
      let primaryDone=false,releaseTimer;
      const eligible=Array.isArray(spec.resources)&&spec.block===524288&&/^\d+\.\d+\.\d+$/.test(version)
        ?spec.resources.filter(row=>{
          if(!Array.isArray(row)||row.length!==4||!row.slice(0,3).every(Number.isSafeInteger))return false;
          const [first,count,start,path]=row;
          return first>=0&&count>0&&count<=64&&start>=0&&start<spec.block&&(first+count)*spec.block<=spec.size&&
            typeof path==="string"&&/^(?:app\/src\/main\/assets\/(?:lexicon|ru-reference|speech-denis|voices-supplements|professions|dictionary-details|example-model)\.bin|tools\/vocabulary-parts\/catalog-\d{3}\.part)$/.test(path);
        }).sort((a,b)=>b[1]-a[1]):[];
      async function resourceWorker(api){
        if(primaryDone||signal.aborted||sources.size||navigator.connection?.saveData||!eligible.length||
          typeof ReadableStream!=="function"||siteBytes>2*1024*1024)return;
        const repo="ChenLaoshiYF/Slovo";
        let requests=0;
        for(const [from,count,offset,path] of eligible){
          if(primaryDone||signal.aborted||(api&&requests>=4))return;
          // Preserve the public API quota. Use it only for long, contiguous reads.
          if(api!==Boolean(count>=24))continue;
          if(from<=(general[next+5]??Infinity)||reserved.has(from))continue;
          let start=-1,end=0;
          for(let n=0;n<count;n++){
            if(primaryDone||signal.aborted)return;
            const i=from+n;
            if(!chunks[i]){
              const data=await cached(i,spec.block);
              if(data)commit(i,data);
            }
            if(chunks[i]){
              if(start>=0)break;
            }else{if(start<0)start=i;end=i}
          }
          if(start<0||end-start<2||start<=(general[next+4]??Infinity))continue;
          const mark=new AbortController(), stop=()=>mark.abort();
          let timer;
          const watch=()=>{clearTimeout(timer);timer=setTimeout(stop,30000)};
          const url=api?'https://api.github.com/repos/'+repo+'/contents/'+path+'?ref=v'+version:
            'https://raw.githubusercontent.com/'+repo+'/v'+version+'/'+path;
          const lo=offset+(start-from)*spec.block,hi=lo+(end-start+1)*spec.block-1;
          const headers={Range:'bytes='+lo+'-'+hi};
          if(api)headers.Accept="application/vnd.github.raw+json";
          readers.add(stop);
          signal.addEventListener("abort",stop,{once:true});
          for(let i=start;i<=end;i++)reserved.add(i);
          let i=start;
          try{
            requests++;watch();
            const response=await fetch(url,{headers,credentials:"omit",referrerPolicy:"no-referrer",signal:mark.signal,cache:"no-store"});
            if(response.status!==206||!response.body||Number(response.headers.get('Content-Length'))!==hi-lo+1)return;
            const remaining=Number(response.headers.get('X-RateLimit-Remaining'));
            const reader=response.body.getReader(),block=new Uint8Array(spec.block);
            let used=0;
            for(;;){
              const {value,done}=await reader.read();
              if(done)break;
              watch();received+=value.length;
              for(let pos=0;pos<value.length;){
                if(i>end||primaryDone||signal.aborted)return;
                const n=Math.min(spec.block-used,value.length-pos);
                block.set(value.subarray(pos,pos+n),used);
                pos+=n;used+=n;
                if(used===spec.block){
                  if(await hex(block)!==spec.ids[i])return;
                  inflight.delete(i);
                  commit(i,block);
                  try{await cache?.put("packages/"+spec.ids[i]+".bin",new Response(block))}catch{}
                  i++;used=0;
                }else{inflight.set(i,used);paint()}
              }
            }
            if(i!==end+1||(api&&!(remaining>16)))return;
          }catch{return}
          finally{
            clearTimeout(timer);stop();readers.delete(stop);
            signal.removeEventListener("abort",stop);
            if(i<=end)inflight.delete(i);
            for(let n=start;n<=end;n++)reserved.delete(n);
          }
        }
      }
      // On good links or upgrades the normal path finishes without any extra request.
      let helpers=[];
      if(eligible.length&&!sources.size&&!navigator.connection?.saveData){
        releaseTimer=setTimeout(()=>{
          helpers=[resourceWorker(true),resourceWorker(false)].map(job=>job.catch(()=>{}));
        },4800);
      }
      async function worker(){
        while(!signal.aborted && next<general.length){
          const i=general[next++], id=spec.ids[i], path='packages/'+id+'.bin';
          const expected=Math.min(spec.block,spec.size-i*spec.block);
          if(chunks[i]||reserved.has(i))continue;
          let data=await cached(i,expected);
          // For modern browsers use a smaller transfer, then verify the original
          // APK block. Corrupt, unavailable or unsupported streams take the raw path.
          if(!signal.aborted&&!data&&packed.has(i)){
            const packedSize=packed.get(i);
            const packedPath='packages/'+id+'.z.bin',resume=packedPath+'?bytes='+packedSize;
            const block={offset:0,data:new Uint8Array(packedSize)};
            try{
              const saved=await cache?.match(resume);
              if(saved){
                const b=new Uint8Array(await saved.arrayBuffer());
                if(b.length<packedSize){block.data.set(b);block.offset=b.length}
              }
            }catch{}
            let retries=0, attempts=0;
            while(!signal.aborted&&!data&&retries<2&&attempts++<12){
              const before=block.offset;
              let transferred=before;
              try{
                const z=await fetchData(packedPath,24000+retries*12000,sz=>{
                  siteBytes+=Math.max(0,sz-transferred);received+=Math.max(0,sz-transferred);transferred=sz;
                  inflight.set(i,Math.floor(sz*expected/packedSize));paint()
                },block);
                const bytes=await expand(z,expected);
                if(await hex(bytes)===id)data=bytes;
                break;
              }catch{
                if(block.offset<=before||block.offset===packedSize)retries++;
                if(block.offset===packedSize)break;
              }
            }
            inflight.delete(i);
            try{
              if(data)await cache?.put(path,new Response(data));
              if(signal.aborted&&block.offset>0&&block.offset<packedSize)await cache?.put(resume,new Response(block.data.slice(0,block.offset)));
              else await cache?.delete(resume);
            }catch{}
          }
          if(signal.aborted)return;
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
                  let transferred=before;
                  const buf=await fetchData(path,25000+stalls*10000,sz=>{
                    siteBytes+=Math.max(0,sz-transferred);received+=Math.max(0,sz-transferred);transferred=sz;
                    inflight.set(i,sz);paint()
                  },block);
                  if(await hex(buf)===id){data=buf;break}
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
          commit(i,data);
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
      primaryDone=true;clearTimeout(releaseTimer);
      for(const stop of readers)stop();
      await Promise.all(helpers);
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
      if(previous)explain.textContent='旧包复用了 '+mb(reused)+' MB。原文件保留在本机。';
      note.textContent='所有分段已校验。若未弹出保存提示，请点重新保存。';
      manual.click();
      try{if(cache)await caches.delete('slovo-apk-'+version)}catch{}
    }catch(error){
      note.textContent=error.message==='version'?'已发布新版本，请刷新页面。':signal.aborted&&error.message!=='network'?'已暂停，继续时会复用已缓存的部分。':'网络中断或文件未通过校验，可继续下载或使用备用链接。';
      controller.abort();
      if(newRelease||error.message==="version"||error.message==="stale page"){
        note.textContent=newRelease?"已更新到 "+newRelease+"，请重新选择安装包。":"安装包已更新，请重新选择。";
        control.textContent="载入新版";
        control.onclick=()=>{
          const target=new URL(location.href);
          target.hash="install";
          target.searchParams.set('version',newRelease||String(Date.now()));
          location.replace(target.href);
        };
        return;
      }
      control.textContent='继续下载';
      control.onclick=()=>start(link);
    }finally{
      active=false;
      browse.disabled=clear.disabled=false;
      for(const target of links)target.removeAttribute('aria-disabled');
    }
  }
  if(location.hash==="#install"&&document.readyState==="loading"){
    requestAnimationFrame(()=>document.getElementById("install").scrollIntoView({block:"start",behavior:"instant"}));
  }
  for(const link of box.querySelectorAll('a[href$=".apk"]')){
    link.addEventListener('click',e=>{
      if(e.metaKey||e.ctrlKey||e.shiftKey||e.altKey)return;
      e.preventDefault();
      start(link);
    });
  }
})();

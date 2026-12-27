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
  note.textContent="点击架构从本站下载，完成校验后保存。下载期间请保持本页打开。";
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
    alt.href=url.href;
    alt.hidden=false;
    manual.hidden=true;
    progress.hidden=false;
    progress.value=0;
    control.hidden=false;
    control.textContent="暂停";
    control.onclick=()=>controller.abort();
    note.textContent="正在准备 "+name;
    const fetchData=async (path,ms)=>{
      const ac=new AbortController(), stop=()=>ac.abort();
      const timer=setTimeout(stop,ms);
      signal.addEventListener('abort',stop,{once:true});
      try{
        const r=await fetch(path,{signal:ac.signal,cache:'no-store'});
        if(!r.ok)throw Error('HTTP '+r.status);
        return await r.arrayBuffer();
      }finally{clearTimeout(timer);signal.removeEventListener('abort',stop)}
    };
    try {
      const load=async path=>JSON.parse(new TextDecoder().decode(await fetchData(path,25000)));
      const [index,stable]=await Promise.all([load('packages/'+version+'.json'),load('updates/stable.json')]);
      const spec=index[name];
      const reference=Object.values(stable.assets).find(a=>a.url===url.href);
      if(!reference || !spec || reference.sha256!==spec.sha256 || reference.size!==spec.size || !spec.ids.every(id=>/^[0-9a-f]{64}$/.test(id)))throw Error('manifest');
      try{cache=await caches.open('slovo-apk-'+version)}catch{}
      const chunks=new Array(spec.ids.length);
      progress.max=spec.size;
      let next=0,bytes=0;
      async function worker(){
        while(!signal.aborted && next<chunks.length){
          const i=next++, id=spec.ids[i], path='packages/'+id+'.bin';
          let data;
          try{
            const stored=await cache?.match(path);
            if(stored){
              const buf=await stored.arrayBuffer();
              if(await hex(buf)===id)data=buf;
            }
          }catch{}
          if(!data){
            for(let n=0;n<5&&!signal.aborted;n++){
              try{
                const buf=await fetchData(path,30000+n*12000);
                if(await hex(buf)===id){data=buf;break}
              }catch{}
            }
            if(!data)throw Error('part');
            try{await cache?.put(path,new Response(data))}catch{}
          }
          if(signal.aborted)return;
          chunks[i]=new Blob([data]);
          bytes+=data.byteLength;
          progress.value=bytes;
          note.textContent=name+' · '+mb(bytes)+' / '+mb(spec.size)+' MB';
        }
      }
      await Promise.all(Array.from({length:6},worker));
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
      try{await caches.delete('slovo-apk-'+version)}catch{}
    }catch{
      note.textContent=signal.aborted?'已暂停，继续时会复用已缓存的部分。':'网络中断或文件未通过校验，可继续下载或使用备用链接。';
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

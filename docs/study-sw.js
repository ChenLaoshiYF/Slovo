const name9="slovo-study-lake-0160";
const base=new URL(self.registration.scope);
const pocketName="slovo-pocket-v1-b600b4320c";
const local=["pocket.html","pocket.css","pocket-data.js","pocket.js","slovo.webmanifest","updates.html","dictionary.html","dictionary.css","dictionary.js","index.html","guide.html","learn.html","practice.html","stories.html","feedback.html","site.css","site.js","study-state.js","study-state.css","guide.js","practice.js","stories.js","feedback.js","readings.json","install.js","previews.js"];
const urlFor=file=>new URL(file,base).href;
const db=urlFor("media/ru-reference.bin");
const previous=["slovo-study-lake-2","slovo-study-lake-1","slovo-study-0151-site7","slovo-study-0151-site6","slovo-study-0151-site5","slovo-study-0151-site4","slovo-study-0151-site3","slovo-study-0151-site2"];
self.addEventListener("install",event=>event.waitUntil((async()=>{
 // No background crawl during a first visit. Copy only an already validated offline dictionary.
 const cache=await caches.open(name9);
 for(const old of previous){
   if(!await caches.has(old))continue;
   try{
     const last=await caches.open(old),prev=await last.match(db);
     if(!prev?.ok || prev.redirected || !["default","basic"].includes(prev.type))continue;
     const data=await prev.clone().arrayBuffer();
     if(data.byteLength!==17936704)continue;
     const id=Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",data)),n=>n.toString(16).padStart(2,"0")).join("");
     if(id==="9d5710788309c9c2eb610ab26ef472e8a8eb99382fc75175eafb6dd2edb7b669"){
       await cache.put(db,prev);
       break;
     }
   }catch{}
 }
 await self.skipWaiting();
})()));
self.addEventListener("activate",event=>event.waitUntil(self.clients.claim()));
async function fallback(file){
 const key=urlFor(file);
 if(["pocket.html","slovo.webmanifest","media/pocket-192.png","media/pocket-512.png"].includes(file)&&await caches.has(pocketName)){
    const saved=await (await caches.open(pocketName)).match(key);
    if(saved)return saved;
 }
 for(const old of previous){
   if(!await caches.has(old))continue;
   const saved=await (await caches.open(old)).match(key);
   if(saved?.ok)return saved;
 }
}
self.addEventListener("fetch",event=>{
 const req=event.request,u=new URL(req.url);
 if(req.headers.has("range")||req.method!=="GET"||u.origin!==base.origin||!u.pathname.startsWith(base.pathname))return;
 const file=u.pathname.slice(base.pathname.length)||"index.html";
 const media=/^media\/[a-zA-Z0-9_-]+\.(png|jpe?g|webp|svg)$/.test(file);
 if(!media&&!local.includes(file))return;
 const key=urlFor(file),app=["pocket.html","dictionary.html","slovo.webmanifest"].includes(file);
 const saved=caches.open(name9).then(c=>c.match(key)).catch(()=>undefined);
 // A cached copy must remain usable even after a slow or interrupted refresh.
 // Never abort a response after returning its headers to a document.
 let persist;
 const request=(async()=>{
    const copy=await saved;
    if(copy&&(media||app)&&req.cache!=="reload"&&!u.search)return copy;
    try{
      const fresh=await fetch(req);
      if(!fresh.ok)return copy||await fallback(file)||fresh;
      if(!fresh.redirected&&fresh.type==="basic"){
        const clone=fresh.clone();
        persist=caches.open(name9).then(cache=>cache.put(key,clone)).catch(()=>{});
      }
      return fresh;
    }catch{
      return copy||await fallback(file)||new Response("当前离线，请联网后重试。",{status:503,headers:{"Content-Type":"text/plain; charset=utf-8"}});
    }
 })();
 event.waitUntil(request.then(()=>persist).catch(()=>{}));
 event.respondWith((async()=>{
   const copy=await saved;
   if(copy&&req.cache!=="reload"&&!u.search){
      return Promise.race([request,new Promise(r=>setTimeout(()=>r(copy),3500))]);
   }
   return request;
 })());
});
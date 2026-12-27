const name9="slovo-study-0151-site6";
const base=new URL(self.registration.scope);
const pocketName="slovo-pocket-v1-b600b4320c";
const local=["pocket.html","pocket.css","pocket-data.js","pocket.js","slovo.webmanifest","updates.html","dictionary.html","dictionary.css","dictionary.js","index.html","guide.html","learn.html","practice.html","stories.html","feedback.html","site.css","site.js","study-state.js","study-state.css","guide.js","practice.js","stories.js","feedback.js","readings.json","install.js"];
const urlFor=file=>new URL(file,base).href;
self.addEventListener("install",event=>event.waitUntil((async()=>{
 const cache=await caches.open(name9);
 // The critical entry points include their CSS and JS in the Pages build.
 // Other pages are saved after their first successful visit.
 const shell=['index.html','dictionary.html','updates.html','guide.html'];
 await Promise.allSettled(shell.map(async file=>{
   const res=await fetch(urlFor(file),{cache:"reload",signal:AbortSignal.timeout?.(12000)});
   if(res.ok&&!res.redirected)await cache.put(urlFor(file),res);
 }));
 // The offline database did not change in this patch. Preserve a complete previous copy.
 const key=urlFor("media/ru-reference.bin");
 for(const oldName of ["slovo-study-0151-site5","slovo-study-0151-site4","slovo-study-0151-site3","slovo-study-0151-site2"]){
   if(!await caches.has(oldName))continue;
   try{
     const prev=await (await caches.open(oldName)).match(key);
     if(!prev?.ok || prev.redirected || !["default","basic"].includes(prev.type))continue;
     const data=await prev.clone().arrayBuffer();
     if(data.byteLength!==17936704)continue;
     const id=Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256",data)),n=>n.toString(16).padStart(2,"0")).join("");
     if(id==="9d5710788309c9c2eb610ab26ef472e8a8eb99382fc75175eafb6dd2edb7b669"){await cache.put(key,prev);break}
   }catch{}
 }
 await self.skipWaiting();
})()));
self.addEventListener("activate",event=>event.waitUntil((async()=>{
 for(const key of await caches.keys())if(key.startsWith("slovo-study-")&&key!==name9)await caches.delete(key);
 await self.clients.claim();
})()));
self.addEventListener("fetch",event=>{
 const req=event.request;
 const u=new URL(req.url);
 if(req.headers.has("range"))return;
 if(req.method!=="GET"||u.origin!==base.origin||!u.pathname.startsWith(base.pathname))return;
 const file=u.pathname.slice(base.pathname.length)||"index.html";
 const media=/^media\/[a-zA-Z0-9_-]+\.(png|jpe?g|webp|svg)$/.test(file);
 const dictionary=["dictionary.html","dictionary.css","dictionary.js","media/ru-reference.bin"].includes(file);
 if(file==="media/ru-reference.bin")return;
 if(!dictionary&&!media&&!local.includes(file))return;
 const key=urlFor(file);
 event.respondWith((async()=>{
   const cache=await caches.open(name9);
   let saved=await cache.match(key);
   if(!saved&&["pocket.html","slovo.webmanifest","media/pocket-192.png","media/pocket-512.png"].includes(file)&&await caches.has(pocketName))
      saved=await (await caches.open(pocketName)).match(key);
   if(saved&&(media||dictionary||file==="pocket.html"||file==="slovo.webmanifest")&&req.cache!=="reload")return saved;
   try{
     const fresh=await fetch(req,saved?{signal:AbortSignal.timeout?.(4500)}:{});
     if(!fresh.ok)return saved||fresh;
     if(!fresh.redirected&&fresh.type==="basic")await cache.put(key,fresh.clone()).catch(()=>{});
     return fresh;
   }catch(error){
     if(saved)return saved;
     return new Response("",{status:503});
   }
 })());
});

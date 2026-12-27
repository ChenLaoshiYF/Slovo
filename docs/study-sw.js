const name9="slovo-study-0151-site4";
const base=new URL(self.registration.scope);
const local=["updates.html","dictionary.html","dictionary.css","dictionary.js","index.html","guide.html","learn.html","practice.html","stories.html","feedback.html","site.css","site.js","study-state.js","study-state.css","guide.js","practice.js","stories.js","feedback.js","readings.json","install.js"];
const urlFor=file=>new URL(file,base).href;
self.addEventListener("install",event=>event.waitUntil((async()=>{
 const cache=await caches.open(name9);
 // The critical entry points include their CSS and JS in the Pages build.
 // Other pages are saved after their first successful visit.
 const shell=['index.html','dictionary.html','updates.html','guide.html'];
 await Promise.allSettled(shell.map(async file=>{
   const res=await fetch(urlFor(file),{cache:"default",signal:AbortSignal.timeout?.(12000)});
   if(res.ok&&!res.redirected)await cache.put(urlFor(file),res);
 }));
 // The offline database did not change in this patch. Preserve a complete previous copy.
 const oldName="slovo-study-0151-site3";
 if(await caches.has(oldName)){
   const key=urlFor("media/ru-reference.bin");
   const previous=await (await caches.open(oldName)).match(key);
   if(previous?.ok && !previous.redirected && ["default","basic"].includes(previous.type)){
     const data=await previous.clone().arrayBuffer();
     if(data.byteLength===17936704 && new DataView(data).getUint32(0)===0x534c5631){
       await cache.put(key,previous);
     }
   }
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
   const saved=await cache.match(key);
   if(saved&&(media||dictionary))return saved;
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

const name9="slovo-study-0150-site1";
const base=new URL(self.registration.scope);
const local=["updates.html","dictionary.html","dictionary.css","dictionary.js","index.html","guide.html","learn.html","practice.html","stories.html","feedback.html","site.css","site.js","study-state.js","study-state.css","guide.js","practice.js","stories.js","feedback.js","readings.json"];
const urlFor=file=>new URL(file,base).href;
self.addEventListener("install",event=>event.waitUntil((async()=>{
 const cache=await caches.open(name9);
 await Promise.all(local.map(async file=>{
   const res=await fetch(urlFor(file),{cache:"reload"});
   if(!res.ok)throw Error(file);
   await cache.put(urlFor(file),res);
 }));
 await self.skipWaiting();
})()));
self.addEventListener("activate",event=>event.waitUntil((async()=>{
 for(const key of await caches.keys())if(key.startsWith("slovo-study-")&&key!==name9)await caches.delete(key);
 await self.clients.claim();
})()));
self.addEventListener("fetch",event=>{
 const req=event.request;
 const u=new URL(req.url);
 if(req.method!=="GET"||u.origin!==base.origin||!u.pathname.startsWith(base.pathname))return;
 const file=u.pathname.slice(base.pathname.length)||"index.html";
 const media=/^media\/[a-zA-Z0-9_-]+\.(png|jpe?g|webp|svg)$/.test(file);
 const dictionary=["dictionary.html","dictionary.css","dictionary.js","media/ru-reference.bin"].includes(file);
 if(!dictionary&&!media&&!local.includes(file))return;
 const key=urlFor(file);
 event.respondWith((async()=>{
   const cache=await caches.open(name9);
   const saved=await cache.match(key);
   if((media||dictionary)&&saved)return saved;
   try{
     const fresh=await fetch(req);
     if(!fresh.ok)return saved||fresh;
     if(!fresh.redirected&&fresh.type==="basic")await cache.put(key,fresh.clone()).catch(()=>{});
     return fresh;
   }catch(error){
     if(saved)return saved;
     return new Response("",{status:503});
   }
 })());
});

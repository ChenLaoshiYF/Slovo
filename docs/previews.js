(() => {
  "use strict";

  const show=image=>{
    const src=image.dataset.pendingSrc;
    if(!image.hasAttribute("src")&&src)image.src=src;
    image.removeAttribute("data-pending-src");
  };
  if(!("IntersectionObserver" in window)){
    document.querySelectorAll("img[data-pending-src]").forEach(show);
    return;
  }
  const check=new IntersectionObserver(list=>{
    for(const e of list)if(e.isIntersecting){check.unobserve(e.target);show(e.target)}
  },{rootMargin:"32px"});
  const start=()=>document.querySelectorAll("img[data-pending-src]").forEach(i=>check.observe(i));
  // Wait for the browser to restore the anchor before considering previews.
  if(location.hash)requestAnimationFrame(()=>requestAnimationFrame(start));else start();
})();
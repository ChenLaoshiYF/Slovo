const first={title:document.querySelector("#article-title").textContent,ru:document.querySelector("#ru").textContent,zh:document.querySelector("#zh").textContent,note:document.querySelector("#note").textContent};
async function readings(){
  const response=await fetch("readings.json");
  if(!response.ok)return;
  const data=await response.json();
  if(data.version!==1||!Array.isArray(data.items))return;
  const list=[first,...data.items];
  const host=document.querySelector("#choices");
  list.forEach((item,index)=>{
    const button=document.createElement("button");
    button.textContent=item.title;button.setAttribute("aria-pressed",String(index===0));
    button.addEventListener("click",()=>{
      host.querySelectorAll("button").forEach(other=>other.setAttribute("aria-pressed",String(other===button)));
      for(const [key,id] of [["title","article-title"],["ru","ru"],["zh","zh"],["note","note"]])document.getElementById(id).textContent=item[key];
      document.querySelector("#meaning").open=false;
    });host.append(button);
  });
}
readings().catch(()=>{});

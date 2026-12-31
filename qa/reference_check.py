"""Reopen the offline dictionary in a new browser process after a real interruption."""
from pathlib import Path
import argparse,os,tempfile,time,json,re
from pocket_check import test_site,sync_playwright
def main():
    p=argparse.ArgumentParser()
    p.add_argument("out",type=Path)
    p.add_argument("--channel",default="msedge")
    p.add_argument("--url")
    p.add_argument("--http1",action="store_true",help="Test HTTP/1.1 as a separate direct connection")
    args=p.parse_args();out=args.out;out.mkdir(exist_ok=False)
    with test_site(out,args.url) as base,tempfile.TemporaryDirectory() as profile,sync_playwright() as pw:
        errors=[];events=[];url=base+"dictionary.html"
        info={"url":url,"http1Only":args.http1,"resumeClicks":0,"proxies":False,"searches":[]}
        def browser(offline=False):
            ctx=pw.chromium.launch_persistent_context(profile,headless=True,channel=args.channel or None,
              args=["--no-proxy-server"]+(["--disable-http2"] if args.http1 else []),viewport={"width":360,"height":800},locale="zh-CN")
            ctx.set_offline(offline)
            pg=ctx.pages[0] if ctx.pages else ctx.new_page()
            pg.set_default_timeout(120000 if args.url else 18000)
            pg.on("pageerror",lambda e:errors.append(str(e)))
            pg.on("response",lambda res:events.append(res.request.headers.get("range","")) if res.url.endswith("ru-reference.bin")and res.status==206 else None)
            pg.goto(url,wait_until="domcontentloaded")
            pg.locator("#result").get_by_text("查原形",exact=False).first.wait_for()
            return ctx,pg
        def snapshot(stem):
            assert pg.evaluate("document.documentElement.scrollWidth <= innerWidth")
            pg.screenshot(path=out/(stem+".png"))
        def query(q,part):
            pg.locator("#q").fill(q);pg.locator("#q").press("Enter")
            pg.wait_for_function("s=>document.querySelector('#result').textContent.includes(s)",arg=part)
            info["searches"].append([q,part])
            print("query passed",q,part)
        ctx,pg=browser()
        try:
            query("Мы стали друзьями.","过去时复数")
            query("大学","университет")
            pg.wait_for_timeout(5700);snapshot("01-first")
            pg.get_by_text("保存离线词典",exact=False).first.wait_for()
            assert "正在准备" not in pg.locator("#network").inner_text()
            assert not any(x=="bytes=0-262143" for x in events)
            if not args.url:
                def faults(route):
                    header=route.request.headers.get("range","")
                    if header=="bytes=0-262143" and "corrupt" not in info:
                        info["corrupt"]=True
                        return route.fulfill(status=206,headers={"content-range":"bytes 0-262143/17936704"},body=b"X"*262144)
                    if header=="bytes=262144-524287" and "drop" not in info:
                        info["drop"]=True;return route.abort()
                    if header and int(header.split("=")[1].split("-")[0])>600000:
                        time.sleep(.035)
                    route.continue_()
                pg.route("**/media/ru-reference.bin",faults)
            pg.locator("#network button").first.click()
            pg.wait_for_function("()=> /[1-9]\\.[0-9] \\/ 17\\.9/.test(document.querySelector('#network').textContent)")
            pg.locator("#network button").first.click()
            pg.get_by_text("保存已暂停",exact=False).first.wait_for()
            snapshot("02-paused")
            info["verifiedParts"]=pg.evaluate("async ()=>(await (await caches.open('slovo-reference-9d57107883')).keys()).length")
            assert 0<info["verifiedParts"]<69
            print("paused with",info["verifiedParts"])
        finally:ctx.close()
        events.clear()
        ctx,pg=browser()
        try:
            pg.locator("#network button").first.click()
            end=time.monotonic()+(7200 if args.url else 50)
            previous=time.monotonic()
            while True:
                text=pg.locator("#network").inner_text()
                if "离线词典已就绪" in text:break
                if time.monotonic()>=end:raise TimeoutError(text)
                if args.url and "继续保存" in text:
                    print("recover",text)
                    snapshot("interrupted")
                    assert info["resumeClicks"]<10
                    info["resumeClicks"]+=1
                    pg.get_by_role("button",name="继续保存",exact=True).click()
                if time.monotonic()-previous>=25:
                    print(text,len(events));previous=time.monotonic()
                pg.wait_for_timeout(850 if args.url else 150)
            snapshot("03-stored")
            info["resumed"]=len([x for x in events if x and int(x.split("=")[1].split("-")[0])%262144==0])
            print("new parts",info["resumed"])
            unique={x for x in events if x and int(x.split("=")[1].split("-")[0])%262144==0}
            info["uniqueRequests"]=len(unique)
            assert info["resumed"]>0 and len(unique)<=69-info["verifiedParts"]+2,(info,events)
            assert pg.evaluate("!navigator.serviceWorker.controller || location.protocol==='https:'||location.hostname==='127.0.0.1'")
        finally:ctx.close()
        ctx,pg=browser(True)
        try:
            pg.get_by_text("本机检索 · 17.9 MB",exact=False).first.wait_for()
            for q,part in [("занимает","查原形"),("Мы стали друзьями.","过去时复数"),("大学","университет"),("библиотека","图书馆")]:
                query(q,part)
                snapshot("04-"+q[:4])
            info["offline"]=True
        finally:ctx.close()
        assert not errors,errors
        if not args.url:assert info.get("drop") and info.get("corrupt")
        (out/"result.json").write_text(json.dumps(info,indent=2,ensure_ascii=False),encoding="utf-8")
        print("PASS")
if __name__=="__main__":main()


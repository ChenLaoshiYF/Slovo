"""Browser QA for the installable pocket course. Use an empty output directory.
Without --url, serve a local copy of the published HTML with byte-range support.
The oracle reads the app's source lessons, never the state of the running test page.
"""
from pathlib import Path
import argparse,functools,hashlib,os,json,re,shutil,sys,tempfile,threading,time
from contextlib import contextmanager
from http.server import SimpleHTTPRequestHandler,ThreadingHTTPServer
from playwright.sync_api import sync_playwright
ROOT=Path(__file__).resolve().parents[1]
sys.path.insert(0,str(ROOT/'tools'))
import pack_site
os.environ['NO_PROXY']='*'
assets=ROOT/'app/src/main/assets'
read=lambda p:json.loads(p.read_text(encoding='utf8'))
units=read(assets/'course-desk.json')['units']+read(assets/'trail-lessons.json')['units']
expected=[[(row[0] if i==1 else row[1]) for i,row in enumerate(u['items'])]+([u['gap']['answers'][0]] if 'gap' in u else [])for u in units]
assert len(expected)==36 and sum(map(len,expected))==132
@contextmanager
def test_site(out,live):
    if live:
        yield live.rstrip('/')+'/'
        return
    web=out/'web'
    shutil.copytree(ROOT/'docs',web)
    pack_site.inline_entrypoints(web)
    class Handler(SimpleHTTPRequestHandler):
        def log_message(self,*args):pass
        def do_GET(self):
            part=self.headers.get('Range','')
            if part and self.path.endswith('.bin'):
                f=Path(self.translate_path(self.path));sz=f.stat().st_size
                m=re.fullmatch(r'bytes=(\d+)-(\d+)',part)
                assert m is not None
                a,b=map(int,m.groups()); assert 0<=a<=b<sz
                self.send_response(206)
                self.send_header('Content-Range','bytes '+str(a)+'-'+str(b)+'/'+str(sz))
                self.send_header('Content-Length',str(b-a+1));self.send_header('Accept-Ranges','bytes')
                self.send_header('Content-Type','application/octet-stream');self.end_headers()
                with f.open('rb')as src:src.seek(a);self.wfile.write(src.read(b-a+1))
                return
            return super().do_GET()
    server=ThreadingHTTPServer(('127.0.0.1',0),functools.partial(Handler,directory=str(web)))
    thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
    try:yield 'http://127.0.0.1:'+str(server.server_port)+'/'
    finally:server.shutdown();server.server_close()
def run(p,area,base,out,live,channel,limit=False):
    evidence={'url':base,'noProxy':True,'app':'pocket','examples':[],'levels':[],'screen':[]}
    errors=[]
    def browser(offline):
        kw={'headless':True,'accept_downloads':True,'args':['--no-proxy-server'],
             'viewport':dict(width=360,height=800),'device_scale_factor':1,'locale':'zh-CN'}
        if channel:kw['channel']=channel
        ctx=p.chromium.launch_persistent_context(str(area),**kw)
        ctx.set_offline(offline)
        page=ctx.pages[0] if ctx.pages else ctx.new_page()
        page.set_default_timeout(90000 if live else 10000)
        page.on('pageerror',lambda e:errors.append(str(e)[:220]))
        return ctx,page
    ctx,page=browser(False)
    def shot(name):
        page.screenshot(path=str(out/(name+'.png')),full_page=True)
        geom=page.evaluate('''() => {
          const vw=innerWidth;
          let failures=[];
          for(const item of document.querySelectorAll("button,a,summary,.question,select,input,main")){
             const r=item.getBoundingClientRect();
             if(!r.height||!r.width||!item.checkVisibility()||item.matches(".skip"))continue;
             if(r.right>vw+.5||r.x<-.5||item.clientWidth&&item.scrollWidth>item.clientWidth+2)
               failures.push(item.textContent.slice(0,50));
          }
          return {vw,sw:document.documentElement.scrollWidth,failures}
        }''')
        evidence['screen'].append(dict(id=name,**geom))
        if geom['failures'] or geom['vw']<geom['sw']:raise AssertionError((name,geom))
    def listen(selector):
        page.evaluate('''() => {window.soundQA=[];if(!window.listening){window.listening=true;
           for(const type of ["playing","ended","error"])document.addEventListener(type,e=>{if(e.target instanceof HTMLAudioElement)window.soundQA.push(type)},true);
           const original=HTMLMediaElement.prototype.play;
           HTMLMediaElement.prototype.play=function(...a){
             if(this instanceof HTMLAudioElement){
              for(const type of ["playing","ended","error"])this.addEventListener(type,()=>window.soundQA.push([type,this.duration,this.playbackRate]),{once:true});
             }return original.apply(this,a)}
        }}''')
        page.locator(selector).first.click()
        page.wait_for_function("()=>window.soundQA.some(v=>v[0]==='ended')",timeout=30000)
        log=page.evaluate("()=>window.soundQA")
        assert log[0][0]=='playing' and log[0][1]>.25 and not any(x[0]=='error'for x in log),log
        evidence['examples'].append(log[:2])
    try:
        start=time.monotonic()
        page.goto(base,wait_until='domcontentloaded')
        page.locator('a[href="pocket.html"]').first.click()
        page.wait_for_selector('#round .choices button')
        evidence['startSeconds']=round(time.monotonic()-start,3)
        print('loaded',evidence['startSeconds'],flush=True)
        shot('01-start')
        listen('#round .clip')
        page.locator('nav a[href="#offline"]').click()
        page.locator('#save').click()
        page.wait_for_function("()=>/已在此浏览器保存|请刷新|还没保存完整|空间不足|不完整/.test(document.querySelector('#savedState').textContent)",timeout=600000 if live else 42000)
        shot('02-saved')
        assert '已在此浏览器保存' in page.inner_text('#savedState'),page.inner_text('#savedState')
        evidence['offlineStorage']=page.inner_text('#savedState')
        evidence['savedInSeconds']=round(time.monotonic()-start,3)
        print('saved',evidence['savedInSeconds'],flush=True)
        page.goto('about:blank');ctx.close()
        ctx,page=browser(True)
        page.goto(base+'pocket.html',wait_until='domcontentloaded')
        page.wait_for_selector('#course:not([hidden])')
        assert not page.evaluate('navigator.onLine')
        assert not page.evaluate('document.querySelector("#warning").textContent')
        evidence['coldOffline']=True
        page.locator('#round .buttons button').last.click()
        assert '听录音' in page.inner_text('#round h2')
        listen('#round .clip:nth-child(2)')
        shot('03-listening')
        page.locator('nav a[href="#phrases"]').click()
        page.select_option('#theme','车票')
        page.locator('#filter').fill('вокзал123')
        assert '没有匹配' in page.inner_text('#lines')
        page.select_option('#theme','全部场景')
        page.locator('#filter').fill('火车站')
        assert page.locator('#lines .row').count()>0
        page.locator('#hideZh').click()
        assert not page.locator('#lines .row .translation').first.is_visible()
        page.locator('#lines .reveal').first.click()
        assert page.locator('#lines .row .translation').first.is_visible()
        listen('#lines .clip')
        shot('04-phrases')
        page.locator('nav a[href="#course"]').click()
        page.locator('#showMap').click()
        assert page.locator('#map .units button').count()==36
        shot('05-map')
        page.locator('#showMap').click()
        for width,height in [(320,640),(360,770),(390,844),(768,1024),(1180,820),(1440,900)]:
            page.set_viewport_size(dict(width=width,height=height))
            shot('size-'+str(width))
        page.set_viewport_size(dict(width=360,height=800))
        print('cold re-open + audio OK',flush=True)
        count=0
        for t,lesson in enumerate(expected):
            if limit and t>0:break
            for k,correct in enumerate(lesson):
                assert '第 '+str(t+1)+' 关' in page.inner_text('.tagline')
                options=page.locator('#round .choices button')
                texts=options.locator('span:nth-child(2)').all_text_contents()
                assert len(set(texts))==3 and texts.count(correct)==1,(t,k,correct,texts)
                if t==k==0:
                    options.nth((texts.index(correct)+1)%3).click()
                    assert page.locator('#round .forward button').count()==0
                    assert '错题 1'==page.inner_text('#miss')
                    shot('06-error')
                if k==0:shot('level-'+str(t+1).zfill(2))
                options.nth(texts.index(correct)).click()
                assert page.locator('#round button.ok').count()==1
                if k==3:assert units[t]['gap']['why'] in page.inner_text('#round .response')
                count+=1
                page.locator('#round .forward button').click()
                if t==0 and k==0:
                    page.reload(wait_until='domcontentloaded')
                    assert '2 / 3' in page.inner_text('#round .tagline')
            evidence['levels'].append({'number':t+1,'title':units[t]['title'],'items':len(lesson)})
            (out/'running.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf8')
            if (t+1)%6==0:print('passed',t+1,count,flush=True)
        if not limit:assert count==132 and '36 关已完成' in page.inner_text('#round')
        evidence['correct']=count
        shot('07-summary')
        page.locator('#miss').click()
        page.locator('#review button').get_by_text(expected[0][0],exact=True).click()
        page.locator('#again .forward button').click()
        assert '没有待复习' in page.inner_text('#again')
        page.locator('nav a[href="#offline"]').click()
        with page.expect_download()as dl:page.click('#export')
        dl.value.save_as(out/'study.json')
        history=read(out/'study.json')
        assert len(history['done'])==(1 if limit else 36) and not history['missed']
        page.set_input_files('#file',dict(name='broken.json',mimeType='application/json',buffer=b'{"done":[999]}'))
        page.wait_for_function("()=>document.getElementById('io').textContent.includes('无法读取')")
        page.set_input_files('#file',out/'study.json')
        page.wait_for_function("()=>document.getElementById('io').textContent.includes('已合并')")
        evidence['importVerified']=True
        shot('08-import')
        assert not errors,errors
    except Exception:
        if not page.is_closed():
            page.screenshot(path=str(out/'failure.png'));print('failed at',page.url,page.locator('body').inner_text()[:365])
        raise
    finally:
        ctx.close()
        evidence['errors']=errors
        (out/'proof.json').write_text(json.dumps(evidence,ensure_ascii=False,indent=2),encoding='utf8')
if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('out',type=Path);parser.add_argument('--url',default='')
    parser.add_argument('--channel',default='msedge' if os.name=='nt' else '')
    parser.add_argument('--quick',action='store_true')
    args=parser.parse_args()
    out=args.out.resolve();out.mkdir(exist_ok=False,parents=True)
    with tempfile.TemporaryDirectory(prefix='slovo-pocket-')as temp,test_site(out,args.url)as base,sync_playwright()as p:
        run(p,Path(temp),base,out,bool(args.url),args.channel,args.quick)
    print('PASS')


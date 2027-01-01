"""Build an immutable, deduplicated APK pool from the public release only."""
import gzip, base64, hashlib, pathlib, json, sys, shutil, urllib.request, re, struct, zipfile
def inline_entrypoints(web):
    """One critical request. Images and the full reference can finish independently."""
    for name in ('index.html','dictionary.html','guide.html','updates.html','pocket.html'):
        path = web/name
        raw = path.read_text(encoding='utf-8')
        scripts = []
        def embed_script(match):
            text = (web/match[1]).read_text(encoding='utf-8')
            assert '</script' not in text.lower()
            scripts.append('<script>\n'+text+'\n</script>')
            return ''
        def embed_style(match):
            text=(web/match[1]).read_text(encoding='utf-8')
            assert '</style' not in text.lower()
            return '<style>'+text+'</style>'
        raw=re.sub(r'<script (?:defer )?src="([\w.-]+\.js)(?:\?[^"]+)?"(?: defer)?></script>',embed_script,raw)
        raw=re.sub(r'<link rel="stylesheet" href="([\w.-]+\.css)(?:\?[^"]+)?">',embed_style,raw)
        assert scripts and '</body>' in raw
        if name in ('guide.html','updates.html'):
            # Retain the official release link if JS is unavailable.
            assert any("const box = document.querySelector('#install .downloads')" in s for s in scripts)
        raw=re.sub(r'<img(?![^>]+\bloading=)',r'<img loading="lazy"',raw)
        def small(stem):
            path = web/'media'/(stem+'-mini.webp')
            return 'data:image/webp;base64,'+base64.b64encode(path.read_bytes()).decode('ascii')
        raw=raw.replace('url("media/slovo-lake.webp")','url("'+small('slovo-lake')+'")')
        if name=="guide.html":
            # Keep the first screenshot pair in the page even on a cold mobile connection.
            # The anchors always point to the full-resolution originals.
            for kind in ("tablet","phone"):
                raw=raw.replace('src="media/'+kind+'-0-0161.webp"', 'src="'+small(kind+'-0-0161')+'"',1)
        if name=="index.html":
            # Render both device views and the selector even when external media stalls.
            for kind in ("tablet","phone"):
                raw=raw.replace('src="media/'+kind+'-0-0161.webp"', 'src="'+small(kind+'-0-0161')+'"',1)
            slides={str(k):[small(x+'-'+str(k)+'-0161') for x in ('tablet','phone')] for k in (1,4)}
            raw=raw.replace('</body>','<script type="application/json" id="lake-views">'+json.dumps(slides)+'</script></body>')
            for pos in ('center 56%','center'):
                expr='url("media/altai-lake.webp") '+pos+'/cover'
                raw=raw.replace(expr,expr+',url("'+small('altai-lake')+'") '+pos+'/cover')
        if name=="updates.html":
            raw=raw.replace('src="media/dock-0161.webp"', 'src="'+small('dock-0161')+'" srcset="media/dock-0161.webp 2x"')
        if name in ("index.html","guide.html","updates.html"):
            if name=="index.html":
                posters=[]
                for scene in ('tram','train','cafe'):
                    preview=base64.b64encode((web/'media'/(scene+'-small.webp')).read_bytes()).decode()
                    selector='.route-visual[data-scene-preview="'+scene+'"]'
                    raw=raw.replace('<span class="route-visual"><img loading="lazy" src="media/journal-'+scene,
                                    '<span class="route-visual" data-scene-preview="'+scene+'"><img loading="lazy" src="media/journal-'+scene)
                    if scene=='tram':
                        selector='#picture,'+selector
                    posters.append(selector+'{--scene:url(data:image/webp;base64,'+preview+')}')
                posters.append('.route-visual[data-scene-preview]{position:relative}.route-visual[data-scene-preview]>img{position:relative}#picture::before,.route-visual[data-scene-preview]::before{content:"";position:absolute;inset:0;background:var(--scene) center 55%/cover;filter:none}')
                raw=raw.replace('</head>','<style>'+''.join(posters)+'</style></head>')
            def defer(m):
                img=m[0]
                if 'src="media/site-qr.png"' in img:
                    png=base64.b64encode((web/'media/site-qr.png').read_bytes()).decode()
                    return img.replace('src="media/site-qr.png"','src="data:image/png;base64,'+png+'"')
                if 'id="hero-img"' in img:return img.replace('fetchpriority="high"','fetchpriority="low"')
                # The page is functional without JS. Keep one visible image for each element.
                return img.replace(' src="',' data-pending-src="',1).replace('<img ','<img fetchpriority="low" ',1)+'<noscript>'+img+'</noscript>'
            raw=re.sub(r'<img\b[^>]+ src="media/[^"]+"[^>]*>',defer,raw)
            raw=raw.replace('</head>','<style>img[data-pending-src]:not([src]){visibility:hidden}</style><noscript><style>img[data-pending-src]{display:none!important}</style></noscript></head>')
            scripts.append('<script>\n'+(web/'previews.js').read_text(encoding='utf8')+'\n</script>')
        path.write_text(raw.replace('</body>','\n'.join(scripts)+'\n</body>'),encoding='utf-8')


# The same model in every ABI is an original, uncompressed public artifact.
# Only whole, byte-identical APK blocks can be reused. All blocks always remain
# available from Pages too. Unknown/new quantizations take the basic path.
PUBLIC_Q4 = 'ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a'
def stored_region(zip_file, plain, entry):
    a = zip_file.getinfo(entry)
    if a.compress_type != zipfile.ZIP_STORED or a.flag_bits & 1:
        return None
    plain.seek(a.header_offset)
    assert plain.read(4) == b'PK\x03\x04'
    plain.seek(a.header_offset+26)
    start = a.header_offset+30+sum(struct.unpack('<HH',plain.read(4)))
    return start,a.file_size

def shared_model(apk,block):
    runs=[]
    h=hashlib.sha256()
    with zipfile.ZipFile(apk) as z, apk.open('rb') as fp:
        offset=0
        for i in range(8):
            entry=f'assets/ai/qwen-q4.part{i}'
            if entry not in z.namelist():return []
            region=stored_region(z,fp,entry)
            if region is None:return []
            start,size=region
            fp.seek(start)
            h.update(fp.read(size))
            first=(start+block-1)//block
            count=(start+size)//block-first
            if count>0:runs.append([first,count,offset+first*block-start])
            offset+=size
    return runs if h.hexdigest()==PUBLIC_Q4 and offset==396705472 else []

def resource_runs(apk,block):
    """Eligible static assets in the same version of the open source repository.
    Entire aligned interior blocks only. No headers, APK signature or code.
    """
    runs=[]
    def add(start,size,path):
        first=(start+block-1)//block
        count=(start+size)//block-first
        if count>0:
            runs.append([first,count,first*block-start,path])
    with zipfile.ZipFile(apk) as z, apk.open('rb') as fp:
        for lang in ("chi_sim","eng","rus"):
            path="assets/ocr/"+lang+".traineddata"
            if path in z.namelist():
                region=stored_region(z,fp,path)
                if region:add(*region,"app/src/main/"+path)
        for item in ('speech-denis','voices-supplements','ru-reference',
                     'dictionary-details','lexicon','professions','example-model','topic-library'):
            key='assets/'+item+'.bin'
            if key not in z.namelist():continue
            region=stored_region(z,fp,key)
            if not region:continue
            start,size=region
            if item=='topic-library':
                part=4*1024*1024
                for i,off in enumerate(range(0,size,part)):
                    add(start+off,min(size-off,part),f'tools/vocabulary-parts/catalog-{i:03d}.part')
            else:
                add(start,size,'app/src/main/'+key)
    return runs

def optional_packs(web,index):
    """Spend remaining storage on the most useful compressed copies.
    The complete plain SHA pool remains an independent, compatible fallback.
    """
    pool=web/'packages'
    direct=set()
    sizes={}
    for spec in index.values():
        direct.update(spec['ids'][i] for start,count,_ in spec['q4'] for i in range(start,start+count))
        sizes.update({h:0 for h in spec['ids']})
    spare=min(128000000,943000000-sum(f.stat().st_size for f in web.rglob('*') if f.is_file()))
    # Avoid recompressing the already quantized GGUF.
    if spare<=0:return
    todo=[]
    for h in sorted(set(sizes)-direct):
        raw=(pool/(h+'.bin')).read_bytes()
        z=gzip.compress(raw,compresslevel=7,mtime=0)
        if len(z)<=len(raw)*.965:
            todo.append((len(z)/len(raw),h,z))
    for _,h,z in sorted(todo):
        if len(z)>spare:continue
        (pool/(h+'.z.bin')).write_bytes(z)
        spare-=len(z)
        sizes[h]=len(z)
    for name,spec in index.items():
        spec['compressed']=[[i,sizes[h]] for i,h in enumerate(spec['ids']) if sizes[h]]
        print(name,'compressed savings',sum(spec['block']-n for i,n in spec['compressed'] if i+1<len(spec['ids'])),
              'reuse',[(m['version'],sum(c*spec['block'] for _,c,_ in m['runs'])) for m in spec.get('reuse',[])])

def inline_manifests(web,manifest,index):
    """A single shared hash list saves two blocking requests for each installer.
    Keep the normal files as independently checkable records and a fallback."""
    ids={}
    variants={}
    for name,spec in index.items():
        numbers=[ids.setdefault(k,len(ids)) for k in spec['ids']]
        deltas=base64.b64encode(struct.pack('<'+'H'*len(numbers),*numbers)).decode()
        variants[name]={k:v for k,v in spec.items() if k!='ids'}|{'list':deltas}
    payload={'version':manifest['versionName'],'assets':manifest['assets'],
             'hashes':base64.b64encode(bytes.fromhex(''.join(ids))).decode(),'packages':variants}
    raw=json.dumps(payload,separators=(',',':'),ensure_ascii=True)
    assert '<' not in raw and len(raw)<180000
    for name in ('guide.html','updates.html'):
        target=web/name
        text=target.read_text(encoding='utf-8')
        assert '<body' in text and 'id="slovo-release"' not in text
        target.write_text(text.replace('</body>','<script type="application/json" id="slovo-release">'+raw+'</script></body>'),encoding='utf-8')

def build(web, folder):
    inline_entrypoints(web)
    manifest = json.loads((web/'updates/stable.json').read_text())
    ver = manifest['versionName']
    assert re.fullmatch(r'\d+\.\d+\.\d+', ver)
    pool = web/'packages'
    pool.mkdir(exist_ok=True)
    index = {}
    for item in manifest['assets'].values():
        url = item['url']
        name = url.rsplit('/', 1)[1]
        assert re.fullmatch(r'Slovo-(?:ARM32|ARM64|x86_64)\.apk', name)
        assert url == f'https://github.com/ChenLaoshiYF/Slovo/releases/download/v{ver}/{name}'
        apk = folder/name
        if not apk.exists():
            with urllib.request.urlopen(url, timeout=120) as response, apk.open('wb') as out:
                shutil.copyfileobj(response, out)
        sha = hashlib.sha256()
        ids = []
        with apk.open('rb') as fp:
            while data := fp.read(512*1024):
                key = hashlib.sha256(data).hexdigest()
                ids.append(key)
                sha.update(data)
                (pool/(key+'.bin')).write_bytes(data)
        assert sha.hexdigest() == item['sha256'] and apk.stat().st_size == item['size']
        index[name] = dict(sha256=sha.hexdigest(), size=apk.stat().st_size, ids=ids, block=512*1024, q4=shared_model(apk,512*1024))
    from apk_reuse import compile_sources
    path=pathlib.Path(__file__).with_name('reuse-sources.json')
    sources=json.loads(path.read_text(encoding='utf-8')) if path.exists() else {}
    precise=path.with_name("upgrade-runs.json")
    upgrades=json.loads(precise.read_text(encoding="utf-8")) if precise.exists() else {}
    for name,spec in index.items():
        older={k:v for k,v in sources.get(name,{}).items() if k!=ver}
        spec['reuse']=compile_sources(folder/name,spec['block'],older)
        # Only signed targets with the exact recorded digest can use these ranges.
        exact=upgrades.get(name,{}).get(spec['sha256'],{})
        if exact:
            spec['reuse']=list(exact.values())+[item for item in spec['reuse'] if item['version'] not in exact]
        spec['resources']=resource_runs(folder/name,spec['block'])
    optional_packs(web,index)
    inline_manifests(web,manifest,index)
    total = sum(p.stat().st_size for p in web.rglob('*') if p.is_file())
    print(len(list(pool.glob('*.bin'))),total)
    if total > 950000000:
        raise RuntimeError('Pages size guard')
    for name, row in index.items():
        (pool/(ver+'-'+name+'.json')).write_text(json.dumps(row,separators=(',',':')))
    (pool/(ver+'.json')).write_text(json.dumps(index,separators=(',',':')))
if __name__ == '__main__':
    build(pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[2]))

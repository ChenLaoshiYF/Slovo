"""Build an immutable, deduplicated APK pool from the public release only."""
import hashlib, pathlib, json, sys, shutil, urllib.request, re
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
        path.write_text(raw.replace('</body>','\n'.join(scripts)+'\n</body>'),encoding='utf-8')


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
        index[name] = dict(sha256=sha.hexdigest(), size=apk.stat().st_size, ids=ids, block=512*1024)
    total = sum(p.stat().st_size for p in web.rglob('*') if p.is_file())
    print(len(list(pool.glob('*.bin'))),total)
    if total > 950000000:
        raise RuntimeError('Pages size guard')
    for name, row in index.items():
        (pool/(ver+'-'+name+'.json')).write_text(json.dumps(row,separators=(',',':')))
    (pool/(ver+'.json')).write_text(json.dumps(index,separators=(',',':')))
if __name__ == '__main__':
    build(pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[2]))

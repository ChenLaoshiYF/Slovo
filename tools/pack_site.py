"""Build an immutable, deduplicated APK pool from the public release only."""
import hashlib, pathlib, json, sys, shutil, urllib.request, re
def build(web, folder):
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
            while data := fp.read(2*1024*1024):
                key = hashlib.sha256(data).hexdigest()
                ids.append(key)
                sha.update(data)
                (pool/(key+'.bin')).write_bytes(data)
        assert sha.hexdigest() == item['sha256'] and apk.stat().st_size == item['size']
        index[name] = dict(sha256=sha.hexdigest(), size=apk.stat().st_size, ids=ids)
    total = sum(p.stat().st_size for p in web.rglob('*') if p.is_file())
    print(len(list(pool.glob('*.bin'))),total)
    if total > 950000000:
        raise RuntimeError('Pages size guard')
    (pool/(ver+'.json')).write_text(json.dumps(index,separators=(',',':')))
if __name__ == '__main__':
    build(pathlib.Path(sys.argv[1]),pathlib.Path(sys.argv[2]))

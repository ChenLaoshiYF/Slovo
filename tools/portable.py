"""Produce an Android-matched website binary and a genuinely self-contained HTML file."""
from pathlib import Path
import base64,sys,hashlib,shutil,json,re
r=Path(__file__).resolve().parents[1];src=r/'app/src/main/assets';docs=r/'docs';out=Path(sys.argv[1])
db=src/'ru-reference.bin'
shutil.copyfile(db,docs/'media/ru-reference.bin')
def enc(f):return base64.b64encode(f.read_bytes()).decode()
s=(docs/'dictionary.html').read_text(encoding="utf8")
bounds=[('校园与六格',6),('数量与格',12),('同形词辨析',21),('方向与位置',29),('学俄语',38),('出行与点餐',45),('第三格与介词',55),('职业与动词体',63),('交谈与时间',70)]
rows=[line.split('|') for line in (r/'tools/russian-context.tsv').read_text(encoding='utf8').splitlines() if line]
assert len(rows)==70 and all(len(row)==5 for row in rows)
lessons=[];begin=0
for topic,stop in bounds:
 lessons.append([topic,[row[0] for row in rows[begin:stop]]]);begin=stop
data=json.dumps(lessons,ensure_ascii=False,separators=(',',':')).replace('<',r'\u003c')
s,n=re.subn(r'(<script type="application/json" id="lessons">).*?(</script>)',lambda m:m[1]+data+m[2],s,flags=re.S)
assert n==1
(docs/'dictionary.html').write_text(s,encoding='utf8',newline='\n')

version=re.search(r"versionName\s+'([0-9.]+)'",(r/'app/build.gradle').read_text(encoding='utf8'))[1]
s=re.sub(r'<footer><span>[0-9.]+</span>','<footer><span>'+version+' · 离线版</span>',s)
css=(docs/'dictionary.css').read_text(encoding="utf8")
# The offline HTML cannot rely on a sibling media folder, a manifest, or an installable PWA.
s=re.sub(r'<link rel="(?:manifest|apple-touch-icon)"[^>]*>','',s)
for image in ("journal-train.webp","slovo-lake.webp","altai-lake.webp"):
 ref="media/"+image
 if ref in css or ref in s:
  encoded='data:image/webp;base64,'+enc(docs/ref)
  css=css.replace(ref,encoded)
  s=s.replace(ref,encoded)
assert "url(\"media/" not in css
js=(docs/'dictionary.js').read_text(encoding="utf8")
assert '</script' not in js and '</style' not in css
s=s.replace('<link rel="stylesheet" href="dictionary.css">','<style>'+css+'</style>').replace('<template id="bundled"></template>','<script type="application/octet-stream" id="packed">'+enc(db)+'</script>')
s,n=re.subn(r'<script src="dictionary\.js(?:\?[^"]*)?"></script>',lambda m:'<script>'+js+'</script>',s)
assert n==1 and '<script src=' not in s and 'id="packed"' in s and '<template id="bundled">' not in s
s=s.replace('<meta charset="utf-8">',"""<meta charset="utf-8"><meta http-equiv="Content-Security-Policy" content="default-src 'none'; img-src data:; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'none'; base-uri 'none'; form-action 'none'">""")
out.write_text(s,encoding="utf8")
print(out.name,out.stat().st_size,hashlib.sha256(db.read_bytes()).hexdigest())

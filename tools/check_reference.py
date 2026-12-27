"""Exhaustive block, key, posting, lemma and translation-pair integrity checks."""
from pathlib import Path
import sys,struct,zlib,json,collections,re,bisect
path=Path(sys.argv[1]) if len(sys.argv)>1 else Path(__file__).resolve().parents[1]/'app/src/main/assets/ru-reference.bin'
terms={};count=collections.Counter();total=0
with path.open('rb') as f:
 magic,n=struct.unpack('>II',f.read(8));assert magic==0x534c5631
 headers=[]
 for i in range(n):
  ln,sz=struct.unpack('>HI',f.read(6));headers.append((f.read(ln).decode(),sz))
 last=''
 for k,sz in headers:
  raw=zlib.decompress(f.read(sz));assert len(raw)<=48000
  for index,ln in enumerate(raw.split(b'\n')):
   a,b=ln.split(b'\t',1);a=a.decode()
   assert index or k==a
   assert last<a and len(a.encode('utf-16-le'))==len(a)*2,a
   terms[a]=b;last=a;count[a[0]]+=1
 assert not f.read()
def v(k):return json.loads(terms[k])
for k,b in terms.items():
 x=json.loads(b)
 if k[0]=='F':
  for base,label in x:assert 'D'+base in terms;total+=1
 if k[0] in 'LYZ':assert all('D'+z in terms for z in x)
 if k[0]=='N':assert 'D'+x[3] in terms and x[2] in x[0] and x[4] and 'X'+k[1:] in terms
 if k[0]=='H':assert 'D'+k[1:] in terms and x[3] and len(x)==7
 if k[0]=='G':assert 'D'+k[1:] in terms and all(len(row)==2 for row in x)
 if k[0] in 'EC':assert all('S'+str(z) in terms for z in x)
 if k[0] in 'XU':assert 'S'+str(x) in terms
 if k[0]=='S':assert len(x)==3 and all(x)
cases={'занимает':'занимать','друзьями':'друг','книги':'книга','красную':'красный','университетом':'университет','москве':'москва','меня':'я','помогите':'помочь','временем':'время','занимаюсь':'заниматься','читать':'читать'}
for word,base in cases.items():
 if word!=base:assert base in dict(v('F'+word)),word
assert {'стать','сталь'}<=dict(v('Fстали')).keys()
assert all(n in dict(v('Fкниги'))['книга'] for n in ['单数 · 属格','复数 · 主格','复数 · 宾格'])
assert 'привет' in v('Lprivet') and 'москва' in v('Lmoskva')
assert 'книга' in v('Z书')
assert not any(e in v('Z书') for e in ('монстр','олимп'))
assert 'Fпо' not in terms and not any(row[0]!='вы' for row in v('Fвы'))
assert count['N']==70 and 'мама' in dict(v('Fмаме')) and 'мочь' in dict(v('Fмогу'))
assert v('Hмама')[1] and v('Hзанимать')[1]
steel=v('Eсталь')
assert v('Xмы стали друзьями') not in steel and v('Xэта деталь сделана из стали') in steel
assert 'ректор' not in v('Z大学')
for keyname in [word for word in terms if word[0]=='N']:
 note=v(keyname)
 assert v('X'+keyname[1:]) in v('E'+note[3]),keyname
print(dict(blocks=n,keys=len(terms),groups=dict(count),links=total,size=path.stat().st_size))
for k in ['Fздравствуйте','Fпрошу','Fстали','Fкниги','Fменя','Fмоскве','Fзанимает','Lprivet','Lmoskva','Z大学','Z书','Dгород','Dзанимать']:
 print(k,v(k) if k in terms else '—')
print('PASS')

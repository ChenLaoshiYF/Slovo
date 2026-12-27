"""Build Slovo's read-only, independently compressed Russian morphology & example blocks.
Host-only dependencies pymorphy3==2.0.6 pymorphy3-dicts-ru==2.4.417150.4580142 opencc-python-reimplemented==0.1.7.
Rebuild from the repository's dictionary and lesson assets. No external service at runtime.
"""
import gzip,sqlite3,sys,os,json,re,struct,zlib,tempfile,shutil,time,unicodedata
from pathlib import Path
from collections import defaultdict,Counter
from opencc import OpenCC
import pymorphy3
from dict_zh_ru import supplement
TOOLS=Path(__file__).parent
assert len(sys.argv)>2, "Usage: build_reference.py output.bin chinese-wiktionary-russian.jsonl"
A=Path(__file__).resolve().parents[1]/'app/src/main/assets'
dest=Path(sys.argv[1]) if len(sys.argv)>1 else A/'ru-reference.bin'
start=time.monotonic()
def key(v):return unicodedata.normalize('NFC',v.lower().strip()).replace('ё','е').replace('\u0301','').replace('‑','-')
def data(n):return json.loads((A/(n+'.json')).read_text(encoding='utf8'))
def js(v):return json.dumps(v,ensure_ascii=False,separators=(',',':'))
ru=re.compile(r'[а-яё]+(?:-[а-яё]+)*')
cc=OpenCC('t2s')
d={}
with tempfile.TemporaryDirectory() as folder:
 for n in ['lexicon','dictionary-details']:
  db=Path(folder)/(n+'.db')
  with gzip.open(A/(n+'.bin'),'rb') as source,db.open('wb') as output:shutil.copyfileobj(source,output,1024*1024)
  c=sqlite3.connect(db)
  if n=='lexicon':
   for k,r,zh,pos in c.execute('select k,ru,zh,pos from lex'):d[k]=[r,zh,pos]
   base=list(c.execute('select f,k from forms'))
  else:
   entries={k:json.loads(v)for k,v in c.execute('select k,body from entries')}
   indexed=list(c.execute('select f,k,label from forms'))
  c.close()
for k,e in entries.items():
 if k not in d and e.get('senses'):d[k]=[e.get('word',k),e['senses'][0],e.get('pos','')]
books=data('shelves')['words'];books.update(data('supplements'));books.update(data('dictionary-shortcuts'))
for k,v in books.items():d[k]=v[:3]
evidence=data('review-evidence')
for k,v in evidence.items():
 if 'meaning' in v and k in d:d[k][1]=v['meaning']
# Original short glosses for missing core function words, place names and high-frequency irregulars.
essential={}
for item in '''я 我|ты 你|он 他|она 她|оно 它|мы 我们|вы 你们、您|они 他们、她们、它们|себя 自己|кто 谁|что 什么|который 哪一个、……的|этот 这个|тот 那个|мой 我的|твой 你的|наш 我们的|ваш 你们的、您的|свой 自己的|весь 全部、整个|каждый 每个|какой 什么样的|чей 谁的
Москва 莫斯科|Петербург 彼得堡|Санкт-Петербург 圣彼得堡|Россия 俄罗斯|Китай 中国|Пекин 北京|Сиань 西安|Шанхай 上海|Европа 欧洲|Сибирь 西伯利亚|Волга 伏尔加河|Урал 乌拉尔|Казань 喀山|Новосибирск 新西伯利亚|Владивосток 符拉迪沃斯托克、海参崴
быть 是、存在|есть 吃|стать 成为、开始|сталь 钢|замок 城堡或锁，重音不同|стоит 值得、价格为或站着，需看重音|стоить 价值为、值得|стоять 站立、位于|помочь 帮助|мочь 能够|хотеть 想要|дать 给|взять 拿、取|пойти 步行去、出发|уйти 离开|ехать 乘车去|идти 走、步行前往|поехать 乘车出发|знать 知道、认识|прочитать 读完|написать 写完|говорить 说、讲|сказать 说出|делать 做|сделать 做完|учиться 学习、上学|изучать 学习、研究|нравиться 使……喜欢|любить 爱、喜欢|видеть 看见|жить 生活、居住|ждать 等待|понять 理解|купить 买到|купаться 游泳、洗澡
в 在、进入|на 在……上、到|по 沿着、按|с 和、从|к 向、到|у 在……旁、某人有|от 从、离开|из 从……中|для 为了、给|о 关于|без 没有|за 在……后面、为|под 在……下面|при 在……时、在……旁|и 和、并且|а 而、但是|но 但是|не 不|нет 没有、不|да 是、对|это 这是、这个|ли 是否|же 表示强调|как 怎样、像|где 在哪里|куда 去哪里|когда 什么时候|здесь 这里|там 那里|пожалуйста 请、不客气|спасибо 谢谢|хорошо 好、很好|очень 很、非常|сейчас 现在|уже 已经|ещё 还、再|только 只、刚刚
один 一|два 二|три 三|четыре 四|пять 五|сколько 多少|человек 人|время 时间|друг 朋友|русский 俄语的、俄罗斯人|язык 语言、舌头|красный 红色的|хороший 好的|большой 大的|новый 新的|университет 大学|книга 书|дом 房子、家|город 城市|вода 水|день 天、白天|сегодня 今天|завтра 明天|вчера 昨天|мир 世界、和平'''.replace('\n','|').split('|'):
 r,zh=item.split(' ',1);k=key(r)
 essential[k]=[r,zh,'地名' if r[0].isupper() else '']
 if k not in books:d[k]=essential[k]
for item in (TOOLS/'ru-core-extra.txt').read_text(encoding='utf8').strip().replace('\n','|').split('|'):
 r,zh=item.split(' ',1);k=key(r)
 if k not in essential:essential[k]=[r,zh,'']
 if k not in d:d[k]=essential[k]
for k in "я ты он она оно мы вы они себя мой твой наш ваш".split():
 if k in d:d[k][2]='代词'
summary=supplement(sys.argv[2],d,key,cc)
# Keep the simple learner's reading separate from the name Том.
d['том']=['том','卷、册。Том 也可作人名汤姆。','名词']
notes={}
# Collect uses without conflating an automatic translation with an attested example.
pairs=[];seen=set()
def add(r,z,src):
 r=r.strip();z=z.strip()
 if any(ord(c)>0xffff for c in z+r) or re.search(r'傻逼|他妈的|操你|阴茎|性交|做爱|口交|鸡巴|пизд|хуй|ебать|бляд',z+r,re.I):return
 if not 2<=len(r)<=155 or not 1<=len(z)<=140 or not re.search('[А-Яа-яЁё]',r) or not re.search('[一-鿿]',z):return
 k=key(r).strip('.!?… ')
 if k in seen:return
 seen.add(k);pairs.append([r,cc.convert(z),src])
for line in (TOOLS/'russian-context.tsv').read_text(encoding='utf8').strip().splitlines():
 r,z,focus,lemma,note=line.split('|')
 assert focus in r and key(lemma) in d,(r,focus,lemma)
 notes[key(r).strip('.!?… ')]=[r,z,focus,key(lemma),note]
 add(r,z,'词汐 · 句型辨析')
for name in ('course-desk','trail-lessons'):
 for unit in data(name)['units']:
  for line in unit['items']:add(*line[:2],'词汐课程')
for cat in data('life-guide'):
 for row in cat['items']:add(*row[1:3],'在俄生活');add(*row[3:5],'在俄生活')
for k,v in evidence.items():
 if v.get('line') and not v.get('machine'):add(*v['line'][:2],'词汐例句' if len(v['line'])<3 or not v['line'][2] else 'Tatoeba · '+str(v['line'][2]))
for e in entries.values():
 for row in e.get('examples',[]):add(*row[:2],('Tatoeba · '+str(row[2])) if len(row)>2 and row[2] else '词汐例句')
for r,v in data('photo_sentences').items():add(r[:1].upper()+r[1:],v[0],'Tatoeba · '+str(v[1]))
freq=Counter(t for r,z,_ in pairs for t in ru.findall(key(r)))
print('pairs',len(pairs),'lemmas',len(d),flush=True)
forms=defaultdict(dict);tables={}
isolated=set("вы ты он она они по в на да к за с и а я у мы со во об от как не или до но при про из для без из-за под через между кто где чтобы если что".split())
def link(f,k,tag):
 f=key(f)
 if k not in d or not ru.fullmatch(f) or not d[k][1]:return
 if f in isolated and f!=k:return
 if '短尾' in tag and (len(f)<3 or len(f)*2<len(k)):return
 forms[f].setdefault(k,[])
 if tag and tag not in forms[f][k]:forms[f][k].append(tag)
for f,k in base:
 if k!=f:link(f,k,'')
for f,k,label in indexed:link(f,k,label)
for k,e in entries.items():
 for tag,val,*_ in e.get('forms',[]):
  for f in re.split(r'[,/;]',val):link(f,k,tag)
 if e.get('lemma'):link(k,key(e['lemma']),e.get('formLabel',''))
posnames={'VERB':'动词','INFN':'动词','NOUN':'名词','NPRO':'代词','ADJF':'形容词','NUMR':'数词','ADJS':'短尾形容词','GRND':'副动词','ADVB':'副词','PREP':'前置词','CONJ':'连词','PRCL':'语气词','INTJ':'感叹词'}
pron={'1per':'第一人称','2per':'第二人称','3per':'第三人称'}
def label(t):
 parts=[]
 if t.POS=='VERB':
  if t.mood=='impr':parts.append('命令式')
  else:parts.append({'past':'过去时','pres':'现在时','futr':'将来时'}.get(t.tense,''))
  if t.person in pron:parts.append(pron[t.person])
 if t.POS=='GRND':parts.append('副动词')
 if t.POS=='ADJS':parts.append('短尾')
 if t.gender in ['masc','femn','neut'] and t.POS in ['ADJF','VERB','ADJS']:parts.append({'masc':'阳性','femn':'阴性','neut':'中性'}[t.gender])
 if t.number and (not t.gender or t.POS not in ['ADJF','VERB','ADJS']):parts.append('复数' if t.number=='plur' else '单数')
 if t.case:parts.append({'nomn':'主格','gent':'属格','datv':'与格','accs':'宾格','ablt':'工具格','loct':'前置格','loc2':'第二前置格','gen2':'部分格','voct':'呼格','acc2':'第二宾格'}.get(t.case,''))
 return ' · '.join(p for p in parts if p)
m=pymorphy3.MorphAnalyzer()
# Expand dictionary-listed regular forms only. No guesser, no word-ending substitution.
for i,(k,v) in enumerate(d.items()):
 if len(k)>30 or not ru.fullmatch(k):continue
 if i%15000==0:print('morph',i,len(forms),round(time.monotonic()-start),flush=True)
 if k in entries and entries[k].get('forms') and k not in essential and k not in books:continue
 parses=[x for x in m.parse(v[0].lower().replace('\u0301','')) if x.is_known and key(x.normal_form)==k and x.tag.POS in posnames]
 if not parses:continue
 p=parses[0]
 if not v[2]:v[2]=posnames[p.tag.POS]
 if p.tag.POS not in ['NOUN','NPRO','NUMR','ADJF','INFN']:continue
 if k in entries and entries[k].get('lemma'):continue
 rows=[]
 for x in p.lexeme:
  if x.tag.POS not in ['NOUN','NPRO','NUMR','ADJF','ADJS','VERB','GRND'] or 'Infr' in x.tag or 'Erro' in x.tag or 'Arch' in x.tag or 'Abbr' in x.tag:continue
  f=key(x.word);tag=label(x.tag)
  if not tag or not ru.fullmatch(f):continue
  if k not in forms.get(f,{}) or not forms[f][k] or not entries.get(k,{}).get('forms'):link(f,k,tag)
  if not entries.get(k,{}).get('forms') and [tag,x.word] not in rows:rows.append([tag,x.word])
 if rows:tables[k]=rows
# Overrides where the same spelling has more than one correct interpretation.
for f,k,tag in [('стали','стать','过去时 · 复数'),('стали','сталь','单数 · 属格'),('стали','сталь','单数 · 与格'),('москве','москва','单数 · 前置格'),('москве','москва','单数 · 与格')]:link(f,k,tag)
for focal,lemma,tag in [('денег','деньги','复数 · 属格'),('деньгами','деньги','复数 · 工具格'),('деньгам','деньги','复数 · 与格'),('могу','мочь','现在时 · 第一人称 · 单数'),('можем','мочь','现在时 · 第一人称 · 复数'),('можете','мочь','现在时 · 第二人称 · 复数'),('может','мочь','现在时 · 第三人称 · 单数'),('могут','мочь','现在时 · 第三人称 · 复数'),('мог','мочь','过去时 · 阳性'),('могли','мочь','过去时 · 复数'),('могла','мочь','过去时 · 阴性'),('могло','мочь','过去时 · 中性'),('лет','год','复数 · 属格')]:link(focal,lemma,tag)
# Fill case and person information from attested uses. No guessed analyses.
for token in freq:
 if token in forms or token in d or len(token)<2:continue
 for p in m.parse(token):
  if not p.is_known or p.normal_form==p.word or p.tag.POS not in posnames:continue
  tag=label(p.tag)
  if tag:link(token,key(p.normal_form),tag)
items={}
def keep(k,v):items[k]=js(v)
for k,v in d.items():keep('D'+k,v)
for k,v in notes.items():keep('N'+k,v)
for k,v in summary.items():
 if v[4] and key(v[4]) not in d:v[4]=''
 keep('H'+k,v)
for k,v in tables.items():keep('G'+k,v)
for f,candidates in forms.items():
 rows=sorted(candidates.items(),key=lambda x:(x[0]!=f,x[0] not in essential,x[0] not in books,-freq[x[0]],x[0]))
 keep('F'+f,[[k,' / '.join(tags[:7])] for k,tags in rows[:12]])
print('forms',len(forms),'tables',len(tables),flush=True)
post=defaultdict(list);zhpost=defaultdict(list);chinese=defaultdict(list);exact={};reverse={}
for i,(r,z,source) in enumerate(pairs):
 keep('S'+str(i),[r,z,source])
 terms=set(ru.findall(key(r))); bases=set()
 # A surface word may have unrelated lemmas. Use an annotated reading when given.
 # Otherwise, index the literal spelling and unambiguous inflections only.
 note=notes.get(key(r).strip('.!?… '))
 for t in terms:
  variants=forms.get(t,{})
  if note and key(note[2])==t:bases.add(note[3])
  elif len(variants)==1 and (t not in d or t in variants):bases.update(variants)
 for token in terms|bases:post[token].append(i)
 for bigram in set(z[j:j+2] for j in range(len(z)-1)):
  if re.fullmatch('[一-鿿]{2}',bigram):zhpost[bigram].append(i)
 exact.setdefault(key(r).rstrip('.!！。?？ '),i)
 zn=z.rstrip('。.！!？? ')
 if len(zn)>=2:reverse.setdefault(zn,i)
for k,v in post.items():
 def priority(i):
  text=key(pairs[i][0]);annotation=notes.get(text.strip('.!?… '))
  return (not (annotation and annotation[3]==k),k not in ru.findall(text),i>=500,abs(len(text)-34),i)
 v.sort(key=priority)
 keep('E'+k,v[:150])
for k,v in zhpost.items():keep('C'+k,v[:100])
for k,v in exact.items():keep('X'+k,v)
for k,v in reverse.items():keep('U'+k,v)
abc=dict(zip('абвгдеёжзийклмнопрстуфхцчшщъыьэюя','a b v g d e yo zh z i y k l m n o p r s t u f kh ts ch sh shch _ y _ e yu ya'.split()))
def latin(k):return ''.join(abc.get(t,t)for t in k).replace('_','')
trans=defaultdict(list);spells=defaultdict(list)
for k in sorted(d,key=lambda k:(k not in essential,k not in books,-freq[k],len(k),k)):
 word,gloss,pos=d[k]
 if not ru.fullmatch(k):continue
 translit=latin(word.lower().replace('́',''))
 for a in {translit,latin(k),translit.replace('kh','h'),translit.replace('y','i')}:
  if a and len(trans[a])<5:trans[a].append(k)
 if k in essential or k in books or freq[k]>0 or k in summary:
  if 3<=len(k)<=18:
   for j in range(len(k)):spells[k[:j]+k[j+1:]].append(k)
  gloss=re.sub(r'〈[^〉]*〉|（[^）]*）|【[^】]*】|<[^>]*>|\([^)]*\)','',gloss)
  for z in re.split('[（）/〈〉，、；。 ,;…]+',gloss):
   if z=='大学' and k=='ректор':continue
   if len(z)==1 and k not in essential and k not in books and gloss!=z:continue
   if 1<=len(z)<=10 and re.fullmatch('[一-鿿]+',z) and len(chinese[z])<8:chinese[z].append(k)
for keyname,mapping in [('L',trans),('Y',spells),('Z',chinese)]:
 for k,v in mapping.items():keep(keyname+k,list(dict.fromkeys(v))[:15])
# The directory is small enough to read once. Each independent deflate block is read on demand.
chunks=[];group=[];length=0
def pack():
 if group:chunks.append((group[0].split(b'\t')[0],zlib.compress(b'\n'.join(group),6)))
for k in sorted(items):
 if '\t' in k or '\n' in k:continue
 b=k.encode()+b'\t'+items[k].encode()
 if length+len(b)>48000:pack();group=[];length=0
 group.append(b);length+=len(b)+1
pack()
temp=dest.with_suffix('.part')
with temp.open('wb') as o:
 o.write(struct.pack('>II',0x534c5631,len(chunks)))
 for k,b in chunks:o.write(struct.pack('>HI',len(k),len(b))+k)
 for _,b in chunks:o.write(b)
os.replace(temp,dest)
stats=dict(notes=len(notes),details=len(summary),ipa=sum(bool(a[1])for a in summary.values()),attestedTokens=sum(freq.values()),coveredTokens=sum(n for t,n in freq.items() if t in d or t in forms),lexemes=len(d),forms=len(forms),links=sum(min(12,len(v))for v in forms.values()),tablesAdded=len(tables),pairs=len(pairs),russianKeys=len(post),zhKeys=len(zhpost),latin=len(trans),blocks=len(chunks),size=dest.stat().st_size)
dest.with_suffix('.stats.json').write_text(json.dumps(stats,indent=2))
print(stats,round(time.monotonic()-start))

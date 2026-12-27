"""Merge the Chinese Wiktionary Russian export. Keep citations in notices, no guessed phonetic data."""
from collections import defaultdict
from pathlib import Path
import json,re,hashlib
def supplement(path,lex,key,cc):
 summary={}; additions=0
 pos={'noun':'名词','verb':'动词','adj':'形容词','adv':'副词','prep':'前置词','intj':'感叹词','name':'专有名词','pron':'代词','conj':'连词','particle':'语气词','num':'数词','det':'限定词','contraction':'缩写','phrase':'短语','proverb':'谚语'}
 for line in Path(path).open(encoding='utf8'):
  v=json.loads(line)
  if v.get('lang_code')!='ru' or v.get('pos') not in pos:continue
  word=v['word'];k=key(word)
  if not re.fullmatch(r'[а-я]+(?:-[а-я]+)*',k) or len(k)>54:continue
  gloss=[]
  for sense in v.get('senses',[]):
   if sense.get('form_of') or 'form-of' in sense.get('tags',[]):continue
   for phrase in sense.get('glosses',[]):
    if len(phrase)>120 or not re.search('[一-鿿]',phrase) or re.search(r'的(?:第[一二三]|複數|單數|变格|過去|現在|主格|所有格|不定式|變格|命令式)|譯項|翻譯請求',phrase):continue
    phrase=cc.convert(phrase.strip())
    if phrase and phrase not in gloss:gloss.append(phrase)
  if not gloss:continue
  stress=word;partner='';aspect='';gender=''
  for form in v.get('forms',[]):
   value=form.get('form','');fkey=key(value);tags=form.get('tags',[])
   if 'canonical' in tags and fkey==k:stress=value
   if tags in (['perfective'],['imperfective']) and fkey!=k and re.fullmatch(r'[а-я-]+',fkey):
    partner=value;aspect='未完成体' if tags==['perfective'] else '完成体'
  for t,meaning in [('feminine','阴性'),('masculine','阳性'),('neuter','中性')]:
   if t in v.get('tags',[]):gender=meaning
  ipas=[]
  for sound in v.get('sounds',[]):
   ipa=sound.get('ipa','').strip()
   if re.fullmatch(r'\[[^][\n]{1,68}\]',ipa) and ipa not in ipas:ipas.append(ipa)
  title=pos[v['pos']]
  # Distinguish a pronoun/preposition from a homographic letter or noun.
  if k in lex and lex[k][2] in ('代词','前置词','连词','语气词','感叹词') and title!=lex[k][2]:continue
  if k in summary and summary[k][2]!=title:continue
  item=summary.setdefault(k,[stress,'',title,[],partner,aspect,gender])
  if ipas and not item[1]:item[1]='  '.join(ipas[:2])
  for phrase in gloss:
   if phrase not in item[3] and len(item[3])<8:item[3].append(phrase)
  if k not in lex:
   lex[k]=[stress,'；'.join(gloss[:2]),title]
   additions+=1
  if not lex[k][2]:lex[k][2]=title
 print('zh-dict',len(summary),'new',additions,flush=True)
 return summary

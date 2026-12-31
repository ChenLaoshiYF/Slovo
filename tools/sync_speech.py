"""Share the exact public offline phrase audio on iOS, HarmonyOS and the web.
Run after export_pocket.py and pocket_voice.py. No account or network required.
"""
from pathlib import Path
import hashlib,json,shutil
root=Path(__file__).resolve().parents[1]
media=root/'docs/media'
speech=media/'pocket-voice.bin'
voice=json.loads((media/'pocket-voice.json').read_text(encoding='utf-8'))
data=speech.read_bytes()
assert len(data)==voice['size'] and hashlib.sha256(data).hexdigest()==voice['sha256']
words={}
for phrase,(start,size,ident) in voice['clips'].items():
    assert start>=0 and size>0 and start+size<=len(data) and hashlib.sha256(data[start:start+size]).hexdigest()==ident
    words[phrase]=[start,size]
entries=[]
for line in (root/'app/src/main/assets/ru-scenarios.txt').read_text(encoding='utf-8-sig').splitlines():
    if not line.strip():continue
    group,ru,zh=line.split('|')
    start,size=words[ru]
    entries.append(dict(topic=group,ru=ru,zh=zh,start=start,size=size))
assert len(entries)==len(set(e['ru'] for e in entries))==256
def write(path,content):
    path.write_bytes((json.dumps(content,ensure_ascii=False,separators=(',',':'))+'\n').encode('utf8'))
for folder in (root/'apple/Slovo/Content',root/'harmony/entry/src/main/resources/rawfile'):
    write(folder/'daily.json',entries)
    write(folder/'daily-voice.json',words)
    shutil.copyfile(speech,folder/'daily.mp3')
print(len(entries),'bilingual phrases',len(set(e['topic']for e in entries)),'situations',len(words),'voice clips')


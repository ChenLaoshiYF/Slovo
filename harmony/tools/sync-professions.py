"""Pack only the bilingual core of Slovo's own Android catalog. Python 3.11+."""
import gzip
import json
from pathlib import Path
import sqlite3
import sys

root = Path(__file__).resolve().parents[1]
src = root.parent / 'app/src/main/assets/professions.bin'
output = root / 'entry/src/main/resources/rawfile/professions.json'
db = sqlite3.connect(':memory:')
db.deserialize(gzip.decompress(src.read_bytes()))
subjects = []
for group, section, title in db.execute('SELECT id, section, title FROM subjects ORDER BY ord'):
    rows = db.execute('SELECT ru,zh,pos FROM terms WHERE core=1 AND g=? ORDER BY rank', (group,))
    items = [dict(ru=ru, zh=zh, pos=pos, subject=title) for ru, zh, pos in rows]
    assert items and all(t['ru'] and t['zh'] for t in items)
    subjects.append(dict(section=section, title=title, items=items))
assert len(subjects) == 26 and sum(len(s['items']) for s in subjects) == 447
payload = json.dumps(subjects, ensure_ascii=False, separators=(',', ':')).encode('utf8')
if '--check' in sys.argv:
    assert output.read_bytes() == payload
else:
    output.write_bytes(payload)
print('26 subjects / 447 terms /', len(payload), 'bytes')

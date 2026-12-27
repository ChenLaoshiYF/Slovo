"""Build standalone iOS resources from a Slovo 0.13 Android release (Python 3.11+)."""
from pathlib import Path
import gzip
import json
import sqlite3
import sys
import zipfile

ROOT = Path(__file__).resolve().parents[1] / 'Slovo' / 'Content'


def write_json(name, obj):
    (ROOT / name).write_text(json.dumps(obj, ensure_ascii=False, separators=(',', ':')), encoding='utf-8')


def export_professions(compressed):
    subjects = []
    with sqlite3.connect(':memory:') as db:
        db.deserialize(gzip.decompress(compressed))
        db.row_factory = sqlite3.Row
        for subject in db.execute('SELECT id, section, title FROM subjects ORDER BY ord'):
            rows = db.execute('SELECT k AS id, ru, zh, pos FROM terms WHERE g=? AND core=1 ORDER BY rank, k',
                              (subject['id'],))
            items = [dict(row) for row in rows]
            if not items:
                raise ValueError(f"Missing terms in {subject['title']}")
            subjects.append(dict(subject, items=items))
    write_json('professions.json', subjects)


def pack(apk):
    def read(name):
        return apk.read('assets/' + name)

    def load(name):
        return json.loads(read(name))

    shelves = load('shelves.json')
    evidence = load('review-evidence.json')
    words = load('supplements.json')
    words.update(shelves['words'])
    study = {}
    for key, row in words.items():
        note = evidence.get(key, {})
        line = note.get('line', []) if not note.get('machine') else []
        study[key] = dict(ru=row[0], zh=row[1], pos=row[2], stress=note.get('stress', ''),
                          ipa=note.get('ipa', ''), example=line[:2], ids=[str(i) for i in line[2:4]])
    book_words = {key for book in shelves['books'] for key in book['words']}
    assert book_words <= study.keys()
    write_json('study.json', dict(books=shelves['books'], words=study))

    with (ROOT / 'voice.pack').open('wb') as out:
        index = {}

        def add(key, sound):
            assert key not in index and len(sound) > 300
            index[key] = [out.tell(), len(sound)]
            out.write(sound)

        for entry in apk.namelist():
            if entry.startswith('assets/voices/') and entry.endswith('.mp3'):
                add(Path(entry).stem, apk.read(entry))
        packed = read('voices-supplements.bin')
        for line in read('voices-supplements.tsv').decode().splitlines():
            key, start, length = line.split('\t')
            add(key, packed[int(start):int(start) + int(length)])
        assert book_words <= index.keys()
        write_json('voice.json', index)

    for name in ('lexicon', 'dictionary-details'):
        compressed = read(name + '.bin')
        with sqlite3.connect(':memory:') as db:
            db.deserialize(gzip.decompress(compressed))
            assert db.execute('pragma quick_check').fetchone() == ('ok',)
        (ROOT / (name + '.gz')).write_bytes(compressed)
    photos = [s for s in load('photography.json')['scenes']
              if s['id'] in ('karelia_shore', 'neva_evening', 'altai_autumn')]
    for scene in photos:
        (ROOT / (scene['id'] + '.webp')).write_bytes(read('scenery/' + scene['id'] + '/photo.webp'))
    write_json('photos.json', photos)
    for name in ('CC-BY-SA-3.0.txt', 'CC-BY-SA-4.0.txt'):
        (ROOT / name).write_bytes(read('notices/' + name))
    for name in ('life-guide.json', 'course-desk.json', 'trail-lessons.json', 'learning-pitfalls.json'):
        if 'assets/' + name in apk.namelist():
            (ROOT / name).write_bytes(read(name))
    if 'assets/professions.bin' in apk.namelist():
        export_professions(read('professions.bin'))
    print(len(shelves['books']), 'books,', len(book_words), 'unique words,', len(index), 'recordings')


if __name__ == '__main__':
    with zipfile.ZipFile(sys.argv[1], metadata_encoding='utf-8') as source:
        pack(source)


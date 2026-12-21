"""Regenerate the professional index from Slovo's existing dictionary, without network access."""
from collections import OrderedDict
import gzip
from pathlib import Path
import re
import sqlite3
import unicodedata

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parent / "src/main/assets"
LABEL = re.compile(r"^([а-яё.-]+\.)(?=[, ]|$)")


def key(value: str) -> str:
    return unicodedata.normalize("NFC", value).lower().replace("́", "").replace("ё", "е")


def build():
    source = sqlite3.connect(":memory:")
    source.deserialize(gzip.decompress((ASSETS / "topic-library.bin").read_bytes()))
    output = sqlite3.connect(":memory:")
    output.executescript("""
        CREATE TABLE subjects(id TEXT PRIMARY KEY, section TEXT, title TEXT, ord INTEGER);
        CREATE TABLE terms(g TEXT, k TEXT, ru TEXT, zh TEXT, pos TEXT, rank INTEGER,
                           previous INTEGER, core INTEGER, PRIMARY KEY(g,k)) WITHOUT ROWID;
    """)
    subjects = OrderedDict()
    labels = {}
    for line in (HERE / "professions.txt").read_text(encoding="utf-8").splitlines():
        if not line or line.startswith("#"):
            continue
        if line.startswith("["):
            group, section, title, tags = line[1:-1].split("|")
            assert group not in subjects
            output.execute("INSERT INTO subjects VALUES (?,?,?,?)", (group, section, title, len(subjects)))
            subjects[group] = OrderedDict()
            for tag in tags.split():
                assert tag not in labels
                labels[tag] = group
        else:
            ru, zh = line.split("|")
            k = key(ru)
            assert k not in subjects[group] and zh and ru
            original = source.execute("SELECT pos FROM words WHERE k=?", (k,)).fetchone()
            pos = "短语" if " " in ru else (original[0] if original and original[0] else "名词")
            subjects[group][k] = (ru, zh, pos, None, 1)

    # Preserve every existing professional entry and its previous zero-based review position.
    for group, in source.execute("SELECT id FROM groups WHERE zone='pro' ORDER BY ord"):
        rows = source.execute("""
          SELECT w.k,w.ru,w.pos,m.rank,m.gloss,w.gloss FROM members m JOIN words w ON w.k=m.k
          WHERE m.g=? ORDER BY m.rank,m.k""", (group,))
        old = OrderedDict()
        for previous, (k, ru, pos, rank, gloss, fallback) in enumerate(rows):
            if k in subjects[group]:
                ru, gloss, pos, _, core = subjects[group].pop(k)
            else:
                core = int(rank < 900000)
                if not gloss:
                    gloss = fallback
                elif gloss.startswith(("俄释", "英释")) and not fallback.startswith(("俄释", "英释")):
                    gloss += "\n通用义 · " + fallback
            old[k] = (ru, gloss, pos, previous, core)
        merged = OrderedDict((k, v) for k, v in old.items() if v[-1])
        merged.update(subjects[group])
        merged.update(old)
        subjects[group] = merged

    # An explicit dictionary label must start an individual sense. Never match
    # text buried in a definition or infer the field from the spelling of a word.
    for k, ru, pos, article, fallback in source.execute("""
      SELECT r.k,r.ru,w.pos,r.gloss,w.gloss FROM ru_index r JOIN words w ON w.k=r.k
      WHERE w.form=0 AND r.gloss!='' ORDER BY r.ru"""):
        for sense in article.split("；"):
            sense = sense.strip()
            tag = LABEL.match(sense)
            if not tag or tag[1] not in labels:
                continue
            group = labels[tag[1]]
            if k in subjects[group] or len(sense) <= len(tag[1]) + 2:
                continue
            gloss = "俄释 · " + sense
            if 0 < len(fallback) <= 48 and re.search("[一-鿿]", fallback) and not fallback.startswith(("俄释", "英释")):
                gloss += "\n通用义 · " + fallback
            subjects[group][k] = (ru, gloss, pos, None, 0)

    for group, terms in subjects.items():
        rows = [(group, k, ru, zh, pos, rank, prev, core)
                for rank, (k, (ru, zh, pos, prev, core)) in enumerate(terms.items())]
        output.executemany("INSERT INTO terms VALUES (?,?,?,?,?,?,?,?)", rows)
    output.executescript("""
        CREATE INDEX by_rank ON terms(g,rank);
        CREATE INDEX by_key ON terms(k);
        CREATE INDEX by_core ON terms(core,k);
        CREATE INDEX by_previous ON terms(g,previous);
    """)
    assert output.execute("PRAGMA integrity_check").fetchone()[0] == "ok"
    count = output.execute("SELECT count(*),count(distinct k),sum(core),count(previous) FROM terms").fetchone()
    print(len(subjects), "groups; entries / unique / bilingual core / preserved", count)
    print(output.execute("SELECT g,count(*),sum(core) FROM terms GROUP BY g").fetchall())
    print("new spellings outside base dictionary", sum(1 for (k,) in output.execute("SELECT DISTINCT k FROM terms WHERE core=1")
        if not source.execute("SELECT 1 FROM words WHERE k=?", (k,)).fetchone()))
    assert output.execute("SELECT count(*) FROM terms WHERE zh='' OR ru=''").fetchone()[0] == 0
    assert count[-1] == source.execute("SELECT sum(n) FROM groups WHERE zone='pro'").fetchone()[0]
    (ASSETS / "professions.bin").write_bytes(gzip.compress(output.serialize(), compresslevel=6, mtime=0))


if __name__ == "__main__":
    build()

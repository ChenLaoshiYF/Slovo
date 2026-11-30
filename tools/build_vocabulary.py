"""Build the offline topic catalogue from the app's dictionaries and a Kaikki enwiktionary Russian JSONL.gz."""
import argparse
import gzip
import json
import re
import shutil
import sqlite3
import tempfile
import unicodedata
from pathlib import Path
from russian_vocabulary import read_russian

HERE = Path(__file__).resolve().parent
ASSETS = HERE.parent / "app/src/main/assets"
ZONES = {
    "all": ("大词典", "全部词条、原形与词形"),
    "daily": ("日常区", "吃饭、出行、购物与居家"),
    "exam": ("考试专区", "OpenRussian 分级词表"),
    "pro": ("专业区", "政治、化工、历史与建筑等"),
    "local": ("地方俚语区", "按地区收录当地用语和口语"),
    "grammar": ("语法句型", "从格的搭配到复合句"),
}
# Each topic is attached to an individual sense in the source dictionary.
GROUPS = {
    "all": ("all", "全部词条", ""),
    "ruedition": ("all", "俄语维基词典 · 完整词目", ""),
    "head": ("all", "一般词条与表达", ""),
    "form": ("all", "收录的屈折词形", ""),
    "pos_n": ("all", "名词", ""), "pos_v": ("all", "动词", ""),
    "pos_adj": ("all", "形容词", ""), "pos_adv": ("all", "副词", ""),
    "pos_proper": ("all", "专有名称", ""), "pos_phrase": ("all", "短语与句子", ""),
    "pos_function": ("all", "代词、数词与虚词", ""), "pos_other": ("all", "其他与词性待标", ""),
    "food": ("daily", "饮食与点餐", "food cooking baking beverages cuisine"),
    "travel": ("daily", "交通与出行", "transport railways road public-transport cycling"),
    "home": ("daily", "家庭与居住", "furniture family household kinship"),
    "clothes": ("daily", "衣着与购物", "clothing fashion shopping footwear"),
    "weather": ("daily", "天气与季节", "weather meteorology"),
    "culture": ("daily", "音乐、电影与演出", "music film theater dance"),
    "politics": ("pro", "政治与公共事务", "politics government diplomacy elections"),
    "chem": ("pro", "化学与化工", "chemistry organic-chemistry inorganic-chemistry chemical-engineering petrochemistry"),
    "history": ("pro", "历史与考古", "history archaeology heraldry"),
    "build": ("pro", "建筑与施工", "architecture construction civil-engineering carpentry masonry"),
    "tech": ("pro", "计算机与信息技术", "computing programming computer-hardware Internet software"),
    "economy": ("pro", "经济与金融", "economics finance banking commerce"),
    "petersburg": ("local", "圣彼得堡", "Saint-Petersburg St.-Petersburg"),
    "siberia": ("local", "西伯利亚", "Siberia Siberian"),
    "ural": ("local", "乌拉尔", "Urals Ural"),
    "moscow": ("local", "莫斯科", "Moscow"),
    "south": ("local", "俄罗斯南部", "Southern-Russia Kuban Don-Cossack"),
    "base": ("grammar", "日常表达", ""),
    "cases": ("grammar", "格与动词搭配", ""),
    "complex": ("grammar", "条件、让步与复合句", ""),
    "aspect": ("grammar", "动词体与运动动词", ""),
}
POS = dict(noun="名词", verb="动词", adj="形容词", adv="副词", name="专名", prep="前置词", phrase="短语",
           num="数词", pron="代词", conj="连词", intj="感叹词", particle="语气词", proverb="谚语", det="限定词")
AVOID = {"vulgar","offensive","derogatory","slur","obscene","sexuality","sexual","pornographic","ethnic-slur"}
RUSSIAN = re.compile(r"[А-Яа-яЁё][А-Яа-яЁё́ .,!?’?–—-]*")


def key(word):
    return unicodedata.normalize("NFC", word).lower().strip().replace("́", "").replace("ё", "е").replace("‑", "-").replace("‐", "-")


def unpack(path, directory):
    dest = directory / (path.stem + ".sqlite")
    with gzip.open(path, "rb") as source, dest.open("wb") as target:
        shutil.copyfileobj(source, target)
    return sqlite3.connect(dest)


def build(data, chinese_path, russian_path, directory):
    words, members, topic_map = {}, {}, {}
    for group, (_, _, tags) in GROUPS.items():
        for tag in tags.split():
            topic_map.setdefault(tag, []).append(group)
    def member(group, k, priority, meaning=""):
        if (group, k) not in members or priority < members[group, k][0]:
            members[group, k] = (priority, meaning)
    lex = unpack(ASSETS/"lexicon.bin", directory)
    for k, ru, zh, pos in lex.execute("select k,ru,zh,pos from lex"):
        words[k] = [ru, zh, pos, False]
    lex.close()
    details = unpack(ASSETS/"dictionary-details.bin", directory)
    for k, body in details.execute("select k,body from entries"):
        d = json.loads(body)
        row = words.setdefault(k, [d.get("word", k), "；".join(d.get("senses", [])[:2]), d.get("pos", ""), False])
        row[3] = bool(d.get("lemma"))
    details.close()
    # Use Chinese Wiktionary's explicit inflection annotations, including ones absent from the detailed database.
    for line in chinese_lines(chinese_path):
        k = key(line.get("word",""))
        senses = line.get("senses", [])
        if k in words and senses and all(s.get("form_of") or "form-of" in s.get("tags",[]) for s in senses):
            words[k][3] = True
    witnessed = set()
    with gzip.open(data,"rt",encoding="utf8") as f:
        for line in f:
            entry = json.loads(line)
            ru = entry.get("word","")
            if not RUSSIAN.fullmatch(ru):
                continue
            k, pos = key(ru), POS.get(entry.get("pos"), "")
            for sense in entry.get("senses",[]):
                tags = set(sense.get("tags",[]))
                if sense.get("form_of") or tags.intersection({"form-of","no-gloss","misspelling"}):
                    continue
                glosses = sense.get("glosses",[])
                if not glosses: continue
                gloss = "英释 · "+glosses[-1]
                if k not in words: words[k]=[ru, gloss, pos, False]
                if k not in witnessed and words[k][3]:
                    words[k] = [ru, gloss, pos, False]
                witnessed.add(k)
                topics = set(sense.get("topics",[]))
                if (tags | topics) & AVOID: continue
                for tag in sorted(tags | topics):
                    for group in topic_map.get(tag, ()):
                        if GROUPS[group][0] == "local" and (entry.get("pos") == "name" or "place" in tags): continue
                        member(group,k,1000000,gloss)
    russian = read_russian(russian_path,key,POS,words,member)
    # Prioritize familiar Chinese entries in browsable subject lists.
    for asset in ("shelves.json","supplements.json"):
        j=json.loads((ASSETS/asset).read_text("utf8"))
        for k,v in j.get("words",j).items():
            if isinstance(v,list) and len(v)>=2 and v[1]:
                words[k] = [v[0],v[1],(v[2] if len(v)>2 else "") or words.get(k,["","",""])[2],False]
    levels = json.loads((HERE/"exam-levels.json").read_text("utf8"))
    for level,rank,ru,accent,eng,pos in levels:
        GROUPS[level]=("exam",level+" 分级词表","")
        k=key(ru)
        words.setdefault(k,[ru,"英释 · "+eng,POS.get(pos,""),False])
        member(level,k,rank)
    counts = {}
    for line in (HERE/"vocabulary-content.txt").read_text("utf8").splitlines():
        if not line or line.startswith("#"):continue
        group,ru,zh=line.split("|",2)
        assert group in GROUPS
        k=key(ru)
        words.setdefault(k,[ru,zh,"句型" if GROUPS[group][0]=="grammar" else "",False])
        counts[group]=counts.get(group,0)+1
        member(group,k,counts[group],zh)
    dbpath=directory/"topic-library.sqlite"
    db=sqlite3.connect(dbpath)
    db.executescript("""
      create table words(k text primary key,ru text not null,gloss text not null,pos text not null,form integer not null,part text not null) without rowid;
      create index by_part on words(part,k);
      create index by_form on words(form,k);
      create table members(g text,k text,rank integer,gloss text,primary key(g,k)) without rowid;
      create index by_rank on members(g,rank,k);
      create table ru_index(ru text primary key,k text,gloss text) without rowid;
      create index ru_word on ru_index(k,ru);
      create table groups(id text primary key, zone text,title text,n integer,ord integer);
    """)
    classes={"名词":"n","动词":"v","形容词":"adj","副词":"adv","专名":"proper","专有名词":"proper",
             "短语":"phrase","句型":"phrase","谚语":"phrase"}
    for label in ("语气词","数词","代词","前置词","限定词","连词","感叹词"):
        classes[label]="function"
    def part(v):
        return "pos_" + classes.get(v[2],"phrase" if " " in v[0] else "other")
    db.executemany("insert into words values(?,?,?,?,?,?)",((k,*v,part(v)) for k,v in words.items()))
    db.executemany("insert into ru_index values(?,?,?)",((ru,k,"；".join(glosses)) for ru,(k,glosses,_) in russian.items()))
    db.executemany("insert into members values(?,?,?,?)",((g,k,v[0],v[1]) for (g,k),v in members.items()))
    forms=sum(v[3] for v in words.values())
    stats=dict(all=len(words),ruedition=len(russian),head=len(words)-forms,form=forms)
    stats.update(db.execute("select g,count(*) from members group by g").fetchall())
    stats.update(db.execute("select part,count(*) from words group by part").fetchall())
    for order,(g,(zone,title,_)) in enumerate(GROUPS.items()):
        if stats.get(g,0): db.execute("insert into groups values(?,?,?,?,?)",(g,zone,title,stats[g],order))
    assert db.execute("select count(*) from members left join words using(k) where words.k is null").fetchone()[0]==0
    db.commit()
    db.close()
    out=ASSETS/"topic-library.bin"
    with dbpath.open("rb") as f,out.with_suffix(".part").open("wb") as handle,gzip.GzipFile(fileobj=handle,mode="wb",mtime=0,filename="") as dst:
        shutil.copyfileobj(f,dst)
    out.with_suffix(".part").replace(out)
    parts=HERE/"vocabulary-parts"
    parts.mkdir(exist_ok=True)
    with out.open("rb") as packed:
        for n,chunk in enumerate(iter(lambda:packed.read(4*1024*1024),b"")):
            (parts/f"catalog-{n:03d}.part").write_bytes(chunk)
    for part in parts.glob("catalog-*.part"):
        if int(part.stem.split("-")[1])>n: part.unlink()
    print(stats, out.stat().st_size)


def chinese_lines(path):
    with path.open(encoding="utf8") as f:
        for line in f: yield json.loads(line)


if __name__ == "__main__":
    parser=argparse.ArgumentParser()
    parser.add_argument("english",type=Path)
    parser.add_argument("chinese",type=Path)
    parser.add_argument("russian",type=Path)
    args=parser.parse_args()
    with tempfile.TemporaryDirectory() as temp: build(args.english,args.chinese,args.russian,Path(temp))

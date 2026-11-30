"""Read the complete Russian-language section of the Russian Wiktionary snapshot."""
import gzip
import json
from collections import defaultdict

CATEGORIES={
    "Политические термины":"politics", "Дипломатические термины":"politics",
    "Химические термины":"chem", "Химические элементы":"chem", "Нефтегазовые термины":"chem",
    "Архитектурные термины":"build", "Строительные термины":"build",
    "Исторические термины":"history", "Археологические термины":"history",
    "Компьютерные термины":"tech", "Программистские термины":"tech", "Компьютерный жаргон":"tech",
    "Экономические термины":"economy", "Финансовые термины":"economy", "Банковские термины":"economy",
    "Кулинарные термины":"food", "Железнодорожные термины":"travel", "Автомобильные термины":"travel",
    "Метеорологические термины":"weather", "Музыкальные термины":"culture", "Театральные термины":"culture",
    "Кинематографические термины":"culture", "Предметы одежды":"clothes", "Мебель":"home"
}
EXCLUDE={"Бранные выражения","Нецензурные выражения","Вульгарные выражения","Сексуальные термины","Порнографические термины"}


def read_russian(path, key, pos_titles, words, member):
    records={}
    chinese=defaultdict(list)
    with gzip.open(path,"rt",encoding="utf8") as f:
        for line in f:
            d=json.loads(line)
            if d.get("lang_code")!="ru":continue
            ru=d["word"]
            k=key(ru)
            record=records.setdefault(ru,[k,[],True])
            pos=pos_titles.get(d.get("pos"),"")
            if k in words and not words[k][2] and pos: words[k][2]=pos
            for tr in d.get("translations",[]):
                if tr.get("lang_code") in ("zh","cmn") and tr.get("word"):
                    value=tr["word"].strip()
                    if value not in chinese[k] and len(chinese[k])<8: chinese[k].append(value)
            for s in d.get("senses",[]):
                tags=set(s.get("tags",[]))
                forms=[q.get("word","") for q in s.get("form_of",[]) if q.get("word")]
                is_form=bool(forms or "form-of" in tags)
                if not is_form:record[2]=False
                gloss="；".join(s.get("glosses",[])).strip()
                if not gloss and forms: gloss="词形来源 · "+", ".join(forms)
                if not gloss:continue
                if gloss not in record[1]:record[1].append(gloss)
                cats={c["name"].split("/")[0] if isinstance(c,dict) else c.split("/")[0] for c in s.get("categories",[])}
                if is_form or cats & EXCLUDE:continue
                for cat in sorted(cats.intersection(CATEGORIES)):
                    member(CATEGORIES[cat],k,900000,"俄释 · "+gloss)
            if k not in words and record[1]:
                words[k]=[ru,"俄释 · "+record[1][0],pos,record[2]]
            elif k in words and record[1] and not record[2]:
                words[k][3]=False
    for ru,(k,glosses,form) in records.items():
        row=words.setdefault(k,[ru,"原词典暂缺释义","",form])
        if chinese.get(k) and (row[1].startswith(("英释 · ","俄释 · ")) or row[1]=="原词典暂缺释义"):
            row[1]="；".join(chinese[k])
    return records

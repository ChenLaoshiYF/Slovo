"""Create a self-contained HarmonyOS data pack from a local Slovo Android build."""
import gzip
import json
from pathlib import Path
import sqlite3
import sys
import zipfile


def prepare(source: Path) -> None:
    project = Path(__file__).resolve().parents[1]
    res = project / "entry/src/main/resources"
    raw = res / "rawfile"
    media = res / "base/media"
    raw.mkdir(parents=True, exist_ok=True)
    media.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(source, metadata_encoding="utf-8") as apk:
        def asset(name: str) -> bytes:
            return apk.read("assets/" + name)

        books = json.loads(asset("shelves.json"))
        evidence = json.loads(asset("review-evidence.json"))
        words = {**json.loads(asset("supplements.json")), **books["words"]}
        cards = []
        cases = ["主格", "属格", "与格", "宾格", "工具格", "前置格"]
        labels = [f"{number} · {case}" for number in ["单数", "复数"] for case in cases]
        details = sqlite3.connect(":memory:")
        details.deserialize(gzip.decompress(asset("dictionary-details.bin")))
        audio = bytearray(asset("voices-supplements.bin"))
        ranges = {}
        for line in asset("voices-supplements.tsv").decode().splitlines():
            key, offset, size = line.split("\t")
            ranges[key] = (int(offset), int(size))

        for key, entry in words.items():
            row = details.execute("SELECT body FROM entries WHERE k=?", (key,)).fetchone()
            body = json.loads(row[0]) if row else {}
            info = evidence.get(key, {})
            forms = dict(body.get("forms", []))
            table = [forms.get(label, "") for label in labels] if "单数 · 主格" in forms else []
            if key not in ranges:
                sound = asset(f"voices/{key}.mp3")
                ranges[key] = len(audio), len(sound)
                audio.extend(sound)
            start, size = ranges[key]
            assert size > 0 and start + size <= len(audio), key
            line = info.get("line", [])
            cards.append({
                "key": key,
                "word": info.get("stress") or body.get("stress") or entry[0],
                "meaning": entry[1],
                "pos": " · ".join(filter(None, [entry[2], body.get("gender", "")])),
                "ipa": info.get("ipa", ""),
                "ru": line[0] if line else "",
                "zh": line[1] if line else "",
                "machine": bool(info.get("machine")),
                "credit": ("Tatoeba #" + " · #".join(str(n) for n in line[2:4] if n))
                          if len(line) >= 4 and line[2] else "",
                "cases": table, "start": start, "size": size
            })
        shelves = []
        for book in books["books"]:
            ordered = list(dict.fromkeys(key for key in book["words"] if key in words))
            assert ordered
            shelves.append({"title": book["title"], "keys": ordered})
        payload = {"books": shelves, "cards": cards}
        (raw / "library.json").write_text(json.dumps(payload, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")
        (raw / "voices.mp3").write_bytes(audio)
        (media / "neva.webp").write_bytes(asset("scenery/neva_evening/photo.webp"))
        print(len(shelves), "books,", len(cards), "words,", sum(bool(c["cases"]) for c in cards), "case tables")


if __name__ == "__main__":
    prepare(Path(sys.argv[1]))

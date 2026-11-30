"""Snapshot OpenRussian's published levels. Install requests and beautifulsoup4 to refresh."""
import concurrent.futures
import json
import time
from pathlib import Path

import requests
from bs4 import BeautifulSoup

ROOT = Path(__file__).resolve().parent


def page(level, start):
    for attempt in range(4):
        try:
            url = "https://en.openrussian.org/list/all"
            response = requests.get(url, params={"level": level, "start": start}, timeout=25)
            response.raise_for_status()
            node = BeautifulSoup(response.content, "html.parser").find(id="__NEXT_DATA__")
            data = json.loads(node.string)["props"]["pageProps"]
            assert data["filterLevel"] == level and data["start"] == start
            return data
        except (requests.RequestException, AttributeError, AssertionError, ValueError):
            if attempt == 3:
                raise
            time.sleep(1 + attempt * 2)


def main():
    rows = []
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
        for level in ("A1", "A2", "B1", "B2", "C1", "C2"):
            first = page(level, 0)
            size = len(first["entries"])
            entries = list(first["entries"])
            if size:
                for rest in pool.map(lambda start: page(level, start), range(size, first["total"], size)):
                    entries.extend(rest["entries"])
            assert len(entries) == first["total"] and len({e["wordId"] for e in entries}) == len(entries)
            print(level, len(entries), flush=True)
            for e in entries:
                rows.append([level, e["rank"], e["bare"], e.get("accented") or e["bare"], "; ".join(e["majorTranslations"]), e.get("pos") or ""])
    output = ROOT / "exam-levels.json"
    output.write_text(json.dumps(rows, ensure_ascii=False, separators=(",", ":")), encoding="utf8")


if __name__ == "__main__":
    main()

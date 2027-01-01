"""Build exact signed APK reuse maps including shared blocks across ZIP entry boundaries."""
from pathlib import Path
import argparse
from collections import Counter
import hashlib
import json
import zipfile
import mmap

def digest(file):
    with file.open("rb") as f:
        return hashlib.file_digest(f, "sha256").hexdigest()

def map_upgrade(source, target, old_version, expected, block=524288):
    if digest(source) != expected.lower():
        raise ValueError("Unexpected source APK")
    with zipfile.ZipFile(source) as old, zipfile.ZipFile(target) as new:
        diffs = Counter()
        for f in new.infolist():
            if f.filename not in old.NameToInfo:
                continue
            prior = old.getinfo(f.filename)
            if f.CRC == prior.CRC and f.compress_size == prior.compress_size:
                diffs[prior.header_offset-f.header_offset] += f.compress_size
    # Use ZIP offsets only as hints. Verify byte equality including padding.
    choices = list(dict.fromkeys([0]+[k for k,_ in diffs.most_common(16)]))
    runs = []
    with source.open("rb") as stream, target.open("rb") as dest, mmap.mmap(stream.fileno(),0,access=mmap.ACCESS_READ) as data:
        for index in range(target.stat().st_size//block):
            part = dest.read(block)
            for shift in choices:
                at = index*block+shift
                if at<0 or at+block>len(data) or data[at:at+block]!=part:
                    continue
                if runs and runs[-1][0]+runs[-1][1]==index and runs[-1][2]+runs[-1][1]*block==at:
                    runs[-1][1]+=1
                else:
                    runs.append([index,1,at])
                break
        return dict(version=old_version, size=len(data), tail=hashlib.sha256(data[-4096:]).hexdigest(),runs=runs)

def main():
    args=argparse.ArgumentParser(description=__doc__)
    for name in ("source","target","version","sha256","package"):
        args.add_argument(name)
    opts=args.parse_args()
    target=Path(opts.target)
    row=map_upgrade(Path(opts.source),target,opts.version,opts.sha256)
    path=Path(__file__).with_name("upgrade-runs.json")
    table=json.loads(path.read_text(encoding="utf8")) if path.exists() else {}
    table.setdefault(opts.package,{}).setdefault(digest(target),{})[opts.version]=row
    path.write_text(json.dumps(table,sort_keys=True,indent=2)+"\n",encoding="utf8")
    print("Remaining bytes",target.stat().st_size-sum(count*524288 for _,count,_ in row["runs"]))

if __name__=="__main__":
    main()

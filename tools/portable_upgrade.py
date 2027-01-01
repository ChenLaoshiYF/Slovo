"""Local-only upgrade for users with a matching old APK. No file goes to the network."""
import argparse
import base64
import gzip
import hashlib
import json
from pathlib import Path
from upgrade_map import digest, map_upgrade

def make(source, target, version, expected, output):
    spec=map_upgrade(source,target,version,expected)
    runs=spec['runs']
    segments=[]
    patch=bytearray()
    cursor=0
    with target.open('rb') as f:
        for index,count,offset in runs+[[None,0,0]]:
            end=index*524288 if index is not None else target.stat().st_size
            if end>cursor:
                f.seek(cursor)
                segments.append([0,len(patch),end-cursor])
                patch.extend(f.read(end-cursor))
            if count:
                segments.append([1,offset,count*524288])
            cursor=end+count*524288
    h=hashlib.sha256()
    with source.open('rb') as f:
        for old,start,length in segments:
            f.seek(start)
            h.update(f.read(length) if old else patch[start:start+length])
    assert h.hexdigest()==digest(target)
    payload=dict(tail=spec["tail"],size=spec["size"],sha=h.hexdigest(),segments=segments,
                 compressed=base64.b64encode(gzip.compress(patch,6,mtime=0)).decode())
    html=Path(__file__).with_name("portable_upgrade.html").read_text(encoding="utf8")
    output.write_text(html.replace("__DATA__",json.dumps(payload,separators=(",",":"))).replace("__OLD__",version).replace("__NEW__",target.name),encoding="utf8")
    print(output.stat().st_size,h.hexdigest())

if __name__=="__main__":
    p=argparse.ArgumentParser()
    p.add_argument("source",type=Path)
    p.add_argument("target",type=Path)
    p.add_argument("version")
    p.add_argument("expected")
    p.add_argument("output",type=Path)
    make(**vars(p.parse_args()))

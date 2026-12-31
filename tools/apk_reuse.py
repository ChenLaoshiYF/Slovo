"""Compile maps for optional, offline reuse of a previously saved, public APK.

Only digest/offset metadata goes into tools/. The browser never uploads the
selected file and still authenticates each candidate block against the *new*
APK. APK signing blocks, Central Directory and ZIP headers are never rebuilt.
"""
import argparse
import hashlib
import json
from pathlib import Path
import struct
import zipfile

def tag(stream, length):
    stream.seek(max(length-4096,0))
    return hashlib.sha256(stream.read(4096)).hexdigest()

def regions(path):
    with zipfile.ZipFile(path) as directory,path.open('rb') as stream:
        for entry in directory.infolist():
            length=entry.compress_size
            if length<524288 or entry.flag_bits&1:
                continue
            stream.seek(entry.header_offset)
            assert stream.read(4)==b'PK\x03\x04'
            stream.seek(entry.header_offset+26)
            start=entry.header_offset+30+sum(struct.unpack('<HH',stream.read(4)))
            stream.seek(start)
            h=hashlib.sha256()
            for offset in range(0,length,2**20):
                h.update(stream.read(min(length-offset,2**20)))
            yield h.hexdigest(),start,length

def describe(path):
    size=path.stat().st_size
    with path.open('rb') as stream:
        return {'size':size,'tail':tag(stream,size),
                'bodies':{h:[start,length] for h,start,length in regions(path)}}

def compile_sources(apk, block, choices):
    if not choices:
        return []
    bodies=list(regions(apk))
    result=[]
    for version, old in choices.items():
        maps=[]
        for h,start,length in bodies:
            same=old['bodies'].get(h)
            if not same or length!=same[1]:
                continue
            first=(start+block-1)//block
            count=(start+length)//block-first
            if count<=0:
                continue
            offset=same[0]+first*block-start
            if offset<0 or offset+count*block>old['size']:
                raise ValueError('Invalid offset')
            maps.append([first,count,offset])
        if maps:
            result.append({'version':version,'tail':old['tail'],'size':old['size'],'runs':maps})
    return result

def main():
    p=argparse.ArgumentParser()
    p.add_argument('path',type=Path,help='Metadata JSON bundled with the build tools only')
    p.add_argument('version')
    p.add_argument('name',choices=['Slovo-ARM64.apk','Slovo-x86_64.apk','Slovo-ARM32.apk'])
    p.add_argument('source',type=Path)
    p.add_argument('sha256',help='Expected digest of public signed APK')
    opt=p.parse_args()
    with opt.source.open('rb')as stream:
        if hashlib.file_digest(stream,'sha256').hexdigest()!=opt.sha256:
            raise ValueError('The previous installer did not pass public release verification')
    versions=json.loads(opt.path.read_text(encoding='utf-8')) if opt.path.exists() else {}
    versions.setdefault(opt.name,{})[opt.version]=describe(opt.source)
    opt.path.write_text(json.dumps(versions,sort_keys=True,indent=2)+'\n',encoding='utf-8')

if __name__=='__main__':
    main()

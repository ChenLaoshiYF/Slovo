"""Make the optional offline audio pack for Slovo Pocket. Needs piper-tts, ONNX Runtime and FFmpeg.
Use the original ru_RU-denis-medium voice with adjacent .onnx.json configuration.
Each MP3 is self-contained, addressable by byte range and integrity checked.
"""
from pathlib import Path
import json, os, sys, subprocess as sp, shutil, hashlib, argparse
ROOT=Path(__file__).resolve().parents[1]
def lines():
    assets=ROOT/'app/src/main/assets'
    for name in ['course-desk','trail-lessons']:
        for u in json.loads((assets/(name+'.json')).read_text(encoding='utf8'))['units']:
            for ru,zh in u['items']:yield ru
            if 'gap' in u:
                g=u['gap']
                yield g['prompt'].replace('___',g['answers'][0])
    for line in (assets/'ru-scenarios.txt').read_text(encoding='utf8').splitlines():
        yield line.split('|')[1]
def sha(data):return hashlib.sha256(data).hexdigest()
def run(a):
    if a.runtime:sys.path.append(str(a.runtime.resolve()))
    import onnxruntime as ort
    import numpy as np
    from piper import PiperVoice
    from piper.config import PiperConfig,SynthesisConfig
    from piper.phonemize_espeak import ESPEAK_DATA_DIR
    opt=ort.SessionOptions()
    opt.intra_op_num_threads=2;opt.inter_op_num_threads=1
    opt.add_session_config_entry('session.intra_op.allow_spinning','0')
    out=a.out.resolve();out.mkdir(exist_ok=True,parents=True)
    mp3=out/'clips';mp3.mkdir(exist_ok=True)
    phon=ESPEAK_DATA_DIR
    if not str(phon).isascii() and str(out).isascii():
        phon=out/'espeak-ng-data'
        if not phon.exists():shutil.copytree(ESPEAK_DATA_DIR,phon)
    sess=ort.InferenceSession(str(a.model),sess_options=opt,providers=['CPUExecutionProvider'])
    config=PiperConfig.from_dict(json.loads(a.model.with_suffix('.onnx.json').read_text(encoding='utf8')))
    voice=PiperVoice(session=sess,config=config,espeak_data_dir=phon,download_dir=out)
    settings=SynthesisConfig(length_scale=1.055,noise_scale=.54,noise_w_scale=.62)
    ff=shutil.which('ffmpeg')
    rows={};data=bytearray();volumes=[]
    strings=list(dict.fromkeys(lines()))
    for i,line in enumerate(strings):
        if a.limit and i>=a.limit:break
        if not line.strip() or '_' in line:raise ValueError(line)
        target=mp3/(sha(line.encode())+'.mp3')
        if not target.exists():
            chunks=list(voice.synthesize(line,syn_config=settings))
            rate=chunks[0].sample_rate
            raw=b''.join(x.audio_int16_bytes for x in chunks)
            samples=np.frombuffer(raw,dtype='<i2').astype(float)
            if len(samples)<.26*rate or np.sqrt(np.mean(samples**2))<300:raise RuntimeError('invalid waveform '+line)
            buf=sp.check_output([ff,'-nostdin','-v','error','-f','s16le','-ar',str(rate),'-ac','1','-i','pipe:0',
                '-c:a','libmp3lame','-b:a','40k','-ar','22050','-map_metadata','-1','-write_xing','0','-id3v2_version','0','-f','mp3','pipe:1'],input=raw,creationflags=getattr(sp,'CREATE_NO_WINDOW',0))
            if not 1200<len(buf)<120000:raise RuntimeError('bad size '+line)
            target.write_bytes(buf)
        buf=target.read_bytes()
        rows[line]=[len(data),len(buf),sha(buf)]
        data.extend(buf)
        if (i+1)%32==0:print(i+1,len(data),flush=True)
    meta=dict(sha256=sha(data),size=len(data),clips=rows)
    (out/'pocket-voice.bin').write_bytes(data)
    (out/'pocket-voice.json').write_text(json.dumps(meta,ensure_ascii=False,separators=(',',':')),encoding='utf8')
    print(len(rows),len(data),meta['sha256'])
if __name__=='__main__':
    p=argparse.ArgumentParser()
    p.add_argument('--model',type=Path,required=True)
    p.add_argument('--runtime',type=Path)
    p.add_argument('--out',type=Path,required=True)
    p.add_argument('--limit',type=int,default=0)
    run(p.parse_args())

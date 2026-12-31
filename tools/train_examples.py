"""Rebuild Slovo's offline cross-language example retriever on CPU.
Inputs: bundled ru-reference.bin only. No messages, accounts or lookup history.
Requires Python 3.11+, PyTorch, numpy, OpenCC (t2s). No network.
"""
import os, sys, re, json, argparse, zlib, math, struct, hashlib, time
from pathlib import Path
from collections import Counter, defaultdict
os.environ.setdefault('OMP_NUM_THREADS','3')
os.environ.setdefault('MKL_NUM_THREADS','3')
import numpy as np
import torch
import torch.nn.functional as F
from opencc import OpenCC

SEED=30109
DIM=96
VOCAB=40000
CC=OpenCC("t2s")
RE_RU=re.compile('[а-я]+')
RE_ZH=re.compile('[\u4e00-\u9fff]+')
def digest(p):
    with open(p,'rb') as f:return hashlib.file_digest(f,'sha256').digest()

def stream(path):
    with path.open('rb') as f:
        magic,n=struct.unpack('>II',f.read(8));assert magic==0x534c5631
        headers=[]
        for _ in range(n):
            length,size=struct.unpack('>HI',f.read(6))
            headers.append((f.read(length).decode(),size))
        for i,(first,size) in enumerate(headers):
            if first[0] not in 'DS' and i+1<n and headers[i+1][0][0] not in 'DS':
                f.seek(size,1);continue
            for line in zlib.decompress(f.read(size)).split(b'\n'):
                if line[:1] in (b'D',b'S'):
                    key,raw=line.split(b'\t',1)
                    yield key.decode(),json.loads(raw)

def clean(x):
    return x.lower().replace('\u0301','').replace('ё','е')
def grams(text):
    text=clean(text)
    result=[]
    for word in RE_RU.findall(text):
        result.append('w'+word)
        if len(word)>2:
            s='^'+word+'$'
            for i in range(len(s)-2):result.append('r'+s[i:i+3])
            if len(word)>4:result.append('p'+word[:4])
    for word in RE_ZH.findall(text):
        result.extend(word)
        for i in range(len(word)-1):result.append(word[i:i+2])
    return list(dict.fromkeys(result))
def data(path):
    sentences={};dictionary={}
    tr={}
    for key,x in stream(path):
        if key[0]=='S':
            if len(x)<3 or len(x[0])>175 or len(x[1])>92:continue
            ru=' '.join(RE_RU.findall(clean(x[0])))
            if not ru or not RE_ZH.search(x[1]):continue
            for ch in RE_ZH.findall(x[1]):
                for c in ch:
                    if c not in tr:tr[c]=CC.convert(c)
            sentences[int(key[1:])]=(ru,x[1])
        elif key[0]=='D':
            if len(key)>23 or not RE_RU.fullmatch(clean(key[1:])):continue
            short=re.sub(r'〔.*?〕|\[.*?\]|（.*?）|\(.*?\)','',x[1]).strip()
            if not short or re.match('[а-яА-ЯЁёa-zA-Z]',short):continue
            words=[w for w in re.split('[；,，;\\s。/、]+',short)[:4] if RE_ZH.fullmatch(w) and 1<=len(w)<=7]
            if words:dictionary[clean(key[1:])]=' '.join(dict.fromkeys(words[:3]))
    simple={a:b for a,b in tr.items() if a!=b and len(b)==1}
    conv=str.maketrans(simple)
    sentences={i:(r,z.translate(conv)) for i,(r,z) in sorted(sentences.items())}
    return sentences,[(r,z.translate(conv)) for r,z in sorted(dictionary.items())],simple

def components(pairs):
    # Every member of a component shares a side, directly or transitively.
    ids=list(pairs)
    parent={i:i for i in ids}
    def root(i):
        while parent[i]!=i:
            parent[i]=parent[parent[i]];i=parent[i]
        return i
    owners={}
    for i in ids:
        r,z=pairs[i]
        for key in (r,''.join(RE_ZH.findall(z))):
            if key in owners:parent[root(i)]=root(owners[key])
            else:owners[key]=i
    groups=defaultdict(list)
    for i in ids:groups[root(i)].append(i)
    return [g for _,g in sorted(groups.items())]

def split(pairs,rng):
    groups=components(pairs)
    rng.shuffle(groups)
    hold=[];dev=[];train=[]
    for g in groups:
        if len(g)==1 and len(pairs[g[0]][0].split())>=3 and len(hold)<512:hold.extend(g)
        elif len(g)==1 and len(pairs[g[0]][0].split())>=3 and len(dev)<512:dev.extend(g)
        else:train.extend(g)
    assert len(hold)==len(dev)==512
    return train,dev,hold

def feature_data(pairs,train,dic):
    df=Counter()
    queries=[v for i in train for v in pairs[i]]
    for x in queries:df.update(grams(x))
    for r,z in dic:
        df.update(grams(r));df.update(grams(z))
    entries=sorted(((a,b) for a,b in df.items() if b>=2),key=lambda k:(-k[1],k[0]))[:VOCAB]
    lut={f:i for i,(f,n) in enumerate(entries)}
    weights=np.array([max(.15,min(1.8,math.log((len(queries)+1)/(v+1))/6))*(1.6 if f.startswith('w') else .55 if f.startswith('r') else 1.) for f,v in entries],dtype=np.float32)
    return lut,weights

class Index:
    def __init__(self,lut,weights):
        self.lut=lut
        self.weights=torch.from_numpy(weights)
        self.net=torch.nn.EmbeddingBag(len(lut),DIM,mode="sum",sparse=True)
        with torch.no_grad():self.net.weight.normal_(mean=0,std=.1)
    def indices(self,s):
        return [self.lut[f] for f in grams(s) if f in self.lut][:256]
    def inputs(self,pairs):
        return [(self.indices(r),self.indices(z)) for r,z in pairs]
    def encode(self,seq):
        flat=[];offsets=[]
        for row in seq:offsets.append(len(flat));flat.extend(row)
        x=torch.tensor(flat,dtype=torch.long)
        return F.normalize(self.net(x,torch.tensor(offsets),per_sample_weights=self.weights[x]),dim=-1)
    def batch(self,items):
        a,b=zip(*items)
        return self.encode(a),self.encode(b)

def metrics(ranks):
    return {k:round(float(np.mean(v)),5) for k,v in [('R1',ranks<=1),('R5',ranks<=5),('MRR',1./ranks)]}
def scores(m):
    def rank(a):
        return 1+(a>np.diag(a)[:,None]).sum(1)+.5*((a==np.diag(a)[:,None]).sum(1)-1)
    return {'ru-zh':metrics(rank(m)),'zh-ru':metrics(rank(m.T))}
@torch.no_grad()
def evaluate(model,dev):
    ru,zh=model.batch(dev)
    return scores((ru@zh.T).numpy())

def train(model,train,dic,dev,epochs):
    opt=torch.optim.Adagrad(model.net.parameters(),lr=.14,initial_accumulator_value=.001)
    rng=np.random.default_rng(SEED)
    original=evaluate(model,dev)
    print('initial',original,flush=True)
    best=-1;best_state=None;best_epoch=0
    for e in range(epochs):
        if e in (5,11,15):opt.param_groups[0]['lr']*=.65
        schedule=train*2+[dic[i] for i in rng.choice(len(dic),min(len(dic),18000),replace=False)]
        rng.shuffle(schedule)
        losses=[]
        for start in range(0,len(schedule),384):
            batch=schedule[start:start+384]
            if len(batch)<2:continue
            a,b=model.batch(batch)
            sim=(a@b.T)*18.
            label=torch.arange(len(batch))
            loss=(F.cross_entropy(sim,label)+F.cross_entropy(sim.T,label))*.5
            opt.zero_grad(set_to_none=True)
            loss.backward()
            opt.step()
            losses.append(float(loss.detach()))
        val=evaluate(model,dev)
        score=sum(x['MRR'] for x in val.values())
        if score>best:
            best=score;best_state=model.net.weight.detach().clone();best_epoch=e+1
        print('epoch',e+1,round(np.mean(losses),4),val,flush=True)
    with torch.no_grad():model.net.weight.copy_(best_state)
    return best_epoch,original

def literal(pairs,dic):
    from scipy.sparse import csr_matrix
    meanings=dict(dic)
    lut={}
    def matrix(rows):
        a=[];b=[]
        for i,row in enumerate(rows):
            for x in row:
                lut.setdefault(x,len(lut))
                a.append(i);b.append(lut[x])
        return a,b
    def tocsr(ab):
        a,b=ab
        m=csr_matrix((np.ones(len(a),dtype=np.float32),(a,b)),shape=(len(pairs),len(lut)))
        norms=np.sqrt(m.multiply(m).sum(1)).A1.clip(.001)
        return m.multiply((1/norms)[:,None])
    ru=matrix([grams(' '.join(meanings.get(w,'') for w in r.split())) for r,z in pairs])
    zh=matrix([grams(z) for r,z in pairs])
    return scores((tocsr(ru)@tocsr(zh).T).toarray())
def write_bytes(f,s):
    data=s.encode('utf8')
    assert 0<len(data)<255
    f.write(bytes([len(data)]));f.write(data)
def quantize(x):
    peak=np.maximum(abs(x).max(1),.000001)
    return np.rint(x/peak[:,None]*127).clip(-127,127).astype('i1'),peak/127.
@torch.no_grad()
def export(model,path,ref,pairs,simple,dev):
    emb=model.net.weight.detach().cpu().numpy()
    qw,scales=quantize(emb)
    model.net.weight.copy_(torch.from_numpy(qw*scales[:,None]))
    effect=evaluate(model,dev)
    ru,zh=model.batch(model.inputs(pairs.values()))
    features=F.normalize(ru+zh,dim=-1).numpy()
    mat,sc=quantize(features)
    norms=1/np.sqrt((mat.astype(np.float32)**2).sum(1)).clip(1.)
    path.parent.mkdir(exist_ok=True,parents=True)
    with path.open('wb') as f:
        f.write(struct.pack('>5I',0x53564D31,DIM,len(model.lut),len(pairs),len(simple)))
        f.write(digest(ref))
        for x,y in sorted(simple.items()):f.write(struct.pack('>HH',ord(x),ord(y)))
        for feat,i in model.lut.items():
            write_bytes(f,feat);f.write(struct.pack('>f',scales[i]*float(model.weights[i])));f.write(qw[i].tobytes())
        for i,sid in enumerate(pairs):f.write(struct.pack('>If',sid,norms[i]))
        f.write(mat.tobytes())
    examples={}
    for s in ['图书馆','我想坐火车去莫斯科','我的朋友喜欢读书','怎么去车站','什么时候出发','外面下雨了','去银行换钱','Я люблю читать книги.','Мне нужно к врачу','университет','билет','экзамен','想喝水','多少钱','迷路了','我没有时间']:
        x=model.encode([model.indices(s)]).numpy()[0]
        y=mat.astype(np.float32).dot(x)*norms
        examples[s]=[(int(i),round(float(y[i]),4),list(pairs.values())[i]) for i in np.argsort(-y)[:3]]
    return effect,examples

def main():
    ap=argparse.ArgumentParser()
    folder=Path(__file__).resolve().parents[1]/'app/src/main/assets'
    ap.add_argument('--reference',type=Path,default=folder/'ru-reference.bin')
    ap.add_argument('--output',type=Path,default=folder/'example-model.bin')
    ap.add_argument('--epochs',type=int,default=16)
    ap.add_argument('--report',type=Path,required=True)
    ap.add_argument('--threads',type=int,default=3)
    args=ap.parse_args()
    torch.set_num_threads(args.threads)
    torch.manual_seed(SEED);rng=np.random.default_rng(SEED)
    pairs,dic,simple=data(args.reference)
    train_ids,dev,held=split(pairs,rng)
    blocked={pairs[i][0] for i in dev+held}
    dic=[v for v in dic if v[0] not in blocked]
    lut,weights=feature_data(pairs,train_ids,dic)
    model=Index(lut,weights)
    def select(ids):return [pairs[i] for i in ids]
    def inputs(ids):return model.inputs(select(ids))
    lex=[(r,z) for r,z in model.inputs(dic) if r and z]
    print('examples',len(pairs),'dictionary',len(lex),'features',len(lut),flush=True)
    initial=evaluate(model,inputs(held))
    size,initial_dev=train(model,inputs(train_ids),lex,inputs(dev),args.epochs)
    final=evaluate(model,inputs(held))
    baseline=literal(select(held),dic)
    effect,examples=export(model,args.output,args.reference,pairs,simple,inputs(held))
    report=dict(train=len(train_ids),dictionary=len(lex),dev=len(dev),test=len(held),seed=SEED,
                epochs=args.epochs,selected=size,features=len(lut),dim=DIM,torch=torch.__version__,
                ref_sha256=digest(args.reference).hex(),model_sha256=digest(args.output).hex(),
                size=args.output.stat().st_size,untrained=initial,lexical=baseline,
                trained=final,int8_embeddings=effect,query_examples=examples)
    args.report.write_text(json.dumps(report,ensure_ascii=False,indent=2),encoding='utf8')
    print('trained',final,'lexical',baseline,'quantized',effect,flush=True)
if __name__=='__main__':main()


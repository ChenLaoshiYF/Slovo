"""Continue the shipped Qwen3 GGUF translation LoRA, not the general chat adapter.
Requires a local Qwen3 configuration, matching GGUF base, zhconv, tokenizers, PyTorch,
Transformers and gguf-py from llama.cpp b7371. No learner text and no network.
"""
import argparse
import json
import random
import re
from pathlib import Path

from zhconv import convert
import gguf
import torch
from tokenizers import Regex, Tokenizer, models, pre_tokenizers
from transformers import Qwen3Config, Qwen3ForCausalLM

root = Path(__file__).resolve().parents[1]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("base")
parser.add_argument("config")
parser.add_argument("output")
parser.add_argument("--resume")
parser.add_argument("--steps",type=int,default=320)
parser.add_argument('--device',choices=['cpu','cuda'],default='cpu')
parser.add_argument('--threads',type=int,default=4)
parser.add_argument('--lr',type=float,default=0.000075)
args=parser.parse_args()
torch.set_num_threads(args.threads)
device=args.device
print('loading',device,args.steps,flush=True)
base,config,output=args.base,args.config,args.output
rng = random.Random(947)
torch.manual_seed(947)
reader = gguf.GGUFReader(base)
def strings(key):
    field = reader.fields[key]
    return [bytes(field.parts[i]).decode() for i in field.data]

vocab = {token: i for i, token in enumerate(strings("tokenizer.ggml.tokens"))}
tok = Tokenizer(models.BPE(vocab, [tuple(m.split(" ", 1)) for m in strings("tokenizer.ggml.merges")]))
tok.pre_tokenizer = pre_tokenizers.Sequence([
    pre_tokenizers.Split(Regex(r"(?i:'s|'t|'re|'ve|'m|'ll|'d)|[^\r\n\p{L}\p{N}]?\p{L}+|\p{N}| ?[^\s\p{L}\p{N}]+[\r\n]*|\s*[\r\n]+|\s+(?!\S)|\s+"), behavior="isolated"),
    pre_tokenizers.ByteLevel(add_prefix_space=False, use_regex=False),
])
tok.add_special_tokens(["<|im_start|>", "<|im_end|>", "<think>", "</think>"])
cfg = Qwen3Config.from_pretrained(config, local_files_only=True)
with torch.device("meta"):
    model = Qwen3ForCausalLM(cfg)
model.to_empty(device=device)
if device=="cuda":model.to(dtype=torch.bfloat16)
names = dict(attn_k="self_attn.k_proj", attn_q="self_attn.q_proj", attn_v="self_attn.v_proj",
             attn_output="self_attn.o_proj", attn_norm="input_layernorm", ffn_norm="post_attention_layernorm",
             attn_q_norm="self_attn.q_norm", attn_k_norm="self_attn.k_norm",
             ffn_down="mlp.down_proj", ffn_gate="mlp.gate_proj", ffn_up="mlp.up_proj")
params = dict(model.named_parameters())
with torch.no_grad():
    for t in reader.tensors:
        if t.name.startswith("blk."):
            _, i, name, _ = t.name.split(".")
            target = "model.layers."+i+"."+names[name]+".weight"
        else:
            target = {"token_embd.weight":"model.embed_tokens.weight","output_norm.weight":"model.norm.weight"}[t.name]
        # Dequantize large matrices by row to keep memory bounded.
        if t.data.ndim==2 and t.data.shape[0]>512:
            for start in range(0,t.data.shape[0],512):
                end=min(start+512,t.data.shape[0])
                values=gguf.dequantize(t.data[start:end],t.tensor_type).copy()
                params[target][start:end].copy_(torch.from_numpy(values))
        else:
            params[target].copy_(torch.from_numpy(gguf.dequantize(t.data,t.tensor_type).copy()))
    print("dequantized",flush=True)
    model.tie_weights()
    # Recreate non-persistent rotary buffers after meta-device initialization.
    rot = type(model.model.rotary_emb)(config=cfg).to(device)
    model.model.rotary_emb = rot
model.requires_grad_(False)
class Adapt(torch.nn.Module):
    def __init__(self, original):
        super().__init__()
        self.original = original
        self.a = torch.nn.Parameter(torch.empty(8, original.in_features,device=device))
        torch.nn.init.kaiming_uniform_(self.a,a=5**.5)
        self.b = torch.nn.Parameter(torch.zeros(original.out_features,8,device=device))
    def forward(self, x):
        return self.original(x) + ((x.float() @ self.a.T) @ self.b.T).to(x.dtype)

adapters = {}
for i in range(cfg.num_hidden_layers-8,cfg.num_hidden_layers):
    attn = model.model.layers[i].self_attn
    for name in ("v","o"):
        attr = name+"_proj"
        layer = Adapt(getattr(attn,attr))
        setattr(attn,attr,layer)
        adapters[f"blk.{i}.attn_{'output' if name=='o' else 'v'}.weight"] = layer
if args.resume:
    tensors={t.name:t for t in gguf.GGUFReader(args.resume).tensors}
    with torch.no_grad():
        for name,layer in adapters.items():
            for suffix,parameter in (("a",layer.a),("b",layer.b)):
                parameter.copy_(torch.from_numpy(tensors[name+".lora_"+suffix].data.copy()))
corpus = json.loads((root/"app/src/main/assets/photo_sentences.json").read_text(encoding="utf8"))
pairs = [(ru[0].upper()+ru[1:], convert(v[0],"zh-cn")) for ru,v in corpus.items() if 8<len(ru)<100 and 3<len(v[0])<60]
rng.shuffle(pairs)
instruction = "中文译成俄语，俄文译成中文。忠实保留否定、人名、数字、时态和体。只输出译文。 /no_think"
def sample(pair, reverse):
    ru,zh = pair
    src,tgt = (zh,ru) if reverse else (ru,zh)
    prefix = tok.encode("<|im_start|>system\n"+instruction+"<|im_end|>\n<|im_start|>user\n"+src+"<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n").ids
    end = tok.encode(tgt+"<|im_end|>").ids
    return prefix+end, [-100]*len(prefix)+end
def loss(batch):
    seq, labels = zip(*batch)
    n = max(map(len, seq))
    ids=torch.tensor([s+[151643]*(n-len(s)) for s in seq],device=device)
    labs=torch.tensor([s+[-100]*(n-len(s)) for s in labels],device=device)
    hidden=model.model(input_ids=ids,use_cache=False).last_hidden_state[:,:-1]
    selected=labs[:,1:]!=-100
    logits=model.lm_head(hidden[selected]).float()
    return torch.nn.functional.cross_entropy(logits,labs[:,1:][selected])

from ru_course_pairs import curriculum,unseen
import time
def score(items):
    examples=[sample(p,d) for p in items for d in [False,True]]
    losses=[]
    with torch.no_grad():
        for i in range(0,len(examples),2):losses.append(float(loss(examples[i:i+2])))
    return sum(losses)/len(losses)
def dump(out):
    writer=gguf.GGUFWriter(str(out),"qwen3")
    writer.add_type("adapter");writer.add_string("adapter.type","lora");writer.add_float32("adapter.lora.alpha",8.)
    for name,layer in adapters.items():
        for suffix,param in (("a",layer.a),("b",layer.b)):
            writer.add_tensor(name+".lora_"+suffix,param.detach().half().cpu().numpy())
    writer.write_header_to_file(); writer.write_kv_data_to_file(); writer.write_tensors_to_file(); writer.close()
general=pairs[:32]
probe=unseen()
rhold,zhold=map(set,zip(*(general+probe)))
def allowed(p):return p[0] not in rhold and p[1] not in zhold
general_pool=[p for p in pairs[1312:] if allowed(p)]
grammar=[p for p in curriculum() if allowed(p)]
situations=[tuple(row.split("|")[1:]) for row in (root/"app/src/main/assets/ru-scenarios.txt").read_text(encoding="utf8").splitlines() if row]
# Only the first 160 scenarios were available for this run. Keep them out of both splits.
situations=[p for p in situations[:160] if allowed(p)]
# Keep the original, independent 64-direction loss check; report an additional
# 64-direction challenge. Checkpoint comparison uses development pairs only.
rng.shuffle(situations)
dev=situations[:16]
situations=[p for p in situations[16:] if all(x not in p for pair in dev for x in pair)]
a,b=map(set,zip(*dev))
general_pool=[p for p in general_pool if p[0] not in a and p[1] not in b]
grammar=[p for p in grammar if p[0] not in a and p[1] not in b]
print("data",len(general_pool),len(grammar),len(situations),flush=True)
before=[score(x) for x in [dev,general,probe]]
print("before",before,flush=True)
opt=torch.optim.AdamW([p for p in model.parameters() if p.requires_grad],lr=args.lr)
start=time.monotonic()
history=[]
best=float("inf")
best_state=None
for step in range(args.steps):
    if step==args.steps*3//4:opt.param_groups[0]["lr"]*=.55
    batch=[sample(rng.choice(general_pool),step%2==0),sample(rng.choice(grammar),True),
           sample(rng.choice(situations if step%2==0 else grammar),step%3!=0)]
    if step%2==1:batch.append(sample(rng.choice(general_pool),False))
    opt.zero_grad(set_to_none=True)
    value=loss(batch)
    value.backward()
    torch.nn.utils.clip_grad_norm_([p for p in model.parameters() if p.requires_grad],1.)
    opt.step()
    if step%10==0:print("step",step,round(value.item(),5),round(time.monotonic()-start,1),flush=True)
    if (step+1)%80==0 or step==args.steps-1:
        metric=score(dev)
        print("checkpoint",step+1,metric,flush=True)
        history.append((step+1,metric))
        if metric<best:
            best=metric
            best_state=[p.detach().clone() for p in model.parameters() if p.requires_grad]
            dump(Path(output).with_suffix(".partial.gguf"))
if best_state is None:raise RuntimeError('No model was evaluated')
with torch.no_grad():
    for p,x in zip([p for p in model.parameters() if p.requires_grad],best_state):p.copy_(x)
after=[score(x) for x in [dev,general,probe]]
print("after",after,flush=True)
Path(output).with_suffix(".json").write_text(json.dumps(dict(before=before,after=after,history=history,device=device,steps=args.steps,torch=torch.__version__,lr=args.lr),indent=2),encoding="utf8")
dump(output)

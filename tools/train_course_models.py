"""Train and evaluate Russian study LoRA weights against the exact GGUF shipped to users.
python train_course_models.py BASE.gguf OUTPUT.gguf
Dependencies: torch (CUDA), transformers, tokenizers, zhconv and llama.cpp b7371 gguf-py.
"""
import argparse
import hashlib
import json
import random
from pathlib import Path

import gguf
import torch
from tokenizers import Regex, Tokenizer, models, pre_tokenizers
from transformers import Qwen2Config, Qwen2ForCausalLM
from zhconv import convert

root = Path(__file__).resolve().parents[1]
args = argparse.ArgumentParser()
args.add_argument("base", type=Path)
args.add_argument("output", type=Path)
args = args.parse_args()
rng = random.Random(1837)
torch.manual_seed(1837)
reader = gguf.GGUFReader(args.base)
def meta(name):
    return reader.get_field("qwen2." + name).contents()
def strings(name):
    field = reader.get_field("tokenizer.ggml." + name)
    return [bytes(field.parts[i]).decode() for i in field.data]

vocab = {s:i for i,s in enumerate(strings("tokens"))}
tok = Tokenizer(models.BPE(vocab, [tuple(x.split(" ", 1)) for x in strings("merges")]))
tok.pre_tokenizer = pre_tokenizers.Sequence([
    pre_tokenizers.Split(Regex(r"(?i:'s|'t|'re|'ve|'m|'ll|'d)|[^\r\n\p{L}\p{N}]?[\p{L}]+|\p{N}| ?[^\s\p{L}\p{N}]+[\r\n]*|\s*[\r\n]+|\s+(?!\S)|\s+"), behavior="isolated"),
    pre_tokenizers.ByteLevel(add_prefix_space=False, use_regex=False)])
tok.add_special_tokens(["<|im_start|>", "<|im_end|>"])
config = Qwen2Config(vocab_size=len(vocab), hidden_size=meta("embedding_length"),
    intermediate_size=meta("feed_forward_length"), num_hidden_layers=meta("block_count"),
    num_attention_heads=meta("attention.head_count"), num_key_value_heads=meta("attention.head_count_kv"),
    rms_norm_eps=meta("attention.layer_norm_rms_epsilon"), max_position_embeddings=32768,
    rope_parameters={"rope_type":"default","rope_theta":meta("rope.freq_base")},
    tie_word_embeddings=not any(t.name=="output.weight" for t in reader.tensors))
with torch.device("meta"):
    model = Qwen2ForCausalLM(config)
model.to(dtype=torch.bfloat16).to_empty(device="cuda")
model.model.rotary_emb = type(model.model.rotary_emb)(config=config).to("cuda")
params = dict(model.named_parameters())
mapping = dict(attn_q="self_attn.q_proj", attn_k="self_attn.k_proj", attn_v="self_attn.v_proj",
    attn_output="self_attn.o_proj", attn_norm="input_layernorm", ffn_norm="post_attention_layernorm",
    ffn_down="mlp.down_proj", ffn_gate="mlp.gate_proj", ffn_up="mlp.up_proj")
with torch.no_grad():
    for t in reader.tensors:
        if t.name.startswith("blk."):
            _, i, name, typ = t.name.split(".")
            dest = "model.layers."+i+"."+mapping[name]+"."+typ
        else:
            dest = {"token_embd.weight":"model.embed_tokens.weight","output_norm.weight":"model.norm.weight",
                    "output.weight":"lm_head.weight"}[t.name]
        target = params[dest]
        for start in range(0, target.shape[0], 512):
            block = gguf.dequantize(t.data[start:start+512], t.tensor_type)
            target[start:start+512].copy_(torch.from_numpy(block.copy()))
model.tie_weights()
model.requires_grad_(False)
class Adapter(torch.nn.Module):
    def __init__(self, base):
        super().__init__()
        self.base = base
        self.a = torch.nn.Parameter(torch.empty(8,base.in_features,device="cuda"))
        self.b = torch.nn.Parameter(torch.zeros(base.out_features,8,device="cuda"))
        torch.nn.init.kaiming_uniform_(self.a,a=5**.5)
    def forward(self,x):
        return self.base(x) + ((x.float() @ self.a.T) @ self.b.T).to(x.dtype)
layers = {}
for i in range(config.num_hidden_layers-8,config.num_hidden_layers):
    block = model.model.layers[i].self_attn
    for key,attr in (("v","v_proj"),("output","o_proj")):
        layer = Adapter(getattr(block,attr))
        setattr(block,attr,layer)
        layers[f"blk.{i}.attn_{key}.weight"]=layer

data = json.loads((root/"app/src/main/assets/photo_sentences.json").read_text("utf8"))
pairs = [(ru[0].upper()+ru[1:]+("?" if value[0].endswith(("？","?")) else "."),convert(value[0],"zh-cn"))
         for ru,value in data.items() if 8<len(ru)<80 and 3<len(value[0])<50]
rng.shuffle(pairs)
seen_ru,seen_zh=set(),set()
distinct=[]
for ru,zh in pairs:
    if ru in seen_ru or zh in seen_zh: continue
    seen_ru.add(ru); seen_zh.add(zh); distinct.append((ru,zh))
instruction = "中文译成俄语，俄文译成中文。忠实保留否定、人名、数字、时态和体。只输出译文。 /no_think"
def encode(pair,task):
    ru,zh=pair
    prompt,src,tgt = [(instruction,ru,zh),(instruction,zh,ru),
        ("你是俄语老师。先给出自然的俄语表达，再附中文意思。","我想说："+zh,ru+"\n"+zh)][task]
    head=tok.encode("<|im_start|>system\n"+prompt+"<|im_end|>\n<|im_start|>user\n"+src+"<|im_end|>\n<|im_start|>assistant\n").ids
    tail=tok.encode(tgt+"<|im_end|>").ids
    return head+tail, [-100]*len(head)+tail
def loss(batch):
    n=max(len(ids) for ids,_ in batch)
    x=torch.tensor([s+[151643]*(n-len(s)) for s,_ in batch],device="cuda")
    y=torch.tensor([s+[-100]*(n-len(s)) for _,s in batch],device="cuda")
    return model(input_ids=x,labels=y,use_cache=False).loss
@torch.no_grad()
def evaluate():
    values=[]
    for task in range(3):
        num=den=0
        for i in range(0,48,2):
            batch=[encode(p,task) for p in distinct[i:i+2]]
            count=sum(sum(l!=-100 for l in labels) for _,labels in batch)
            num+=loss(batch).item()*count; den+=count
        values.append(round(num/den,4))
    return values
before=evaluate()
print("base",before,flush=True)
opt=torch.optim.AdamW([p for p in model.parameters() if p.requires_grad],lr=.00045)
for i in range(192):
    batch=[encode(pair,(i+j)%3) for j,pair in enumerate(distinct[48+3*i:51+3*i])]
    opt.zero_grad()
    loss(batch).backward()
    torch.nn.utils.clip_grad_norm_([p for p in model.parameters() if p.requires_grad],1.)
    opt.step()
    if (i+1)%48==0: print("step",i+1,flush=True)
after=evaluate()
print("adapted",after,flush=True)
if sum(after)>=sum(before):
    raise RuntimeError("Validation failed")
writer=gguf.GGUFWriter(args.output,"qwen2")
writer.add_type("adapter");writer.add_string("adapter.type","lora");writer.add_float32("adapter.lora.alpha",8.)
for name,layer in layers.items():
    for suffix,weight in (("a",layer.a),("b",layer.b)):
        writer.add_tensor(name+".lora_"+suffix,weight.detach().half().cpu().numpy())
writer.write_header_to_file();writer.write_kv_data_to_file();writer.write_tensors_to_file();writer.close()
with args.base.open("rb") as stream:
    digest=hashlib.file_digest(stream,"sha256").hexdigest()
report=dict(base_sha256=digest,train_pairs=576,held_out_pairs=48,seed=1837,rank=8,steps=192,
    metrics=["ru_zh_token_nll","zh_ru_token_nll","teaching_token_nll"],before=before,after=after)
args.output.with_suffix(".metrics.json").write_text(json.dumps(report,indent=2)+"\n","utf8")

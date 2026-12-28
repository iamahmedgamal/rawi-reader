"""Private manifest and synthetic reference records for ARM JVM/JNI proof."""
import base64, hashlib, importlib, importlib.util, sys
from pathlib import Path
root,verifier,out=map(Path,sys.argv[1:]);out.mkdir()
spec=importlib.util.spec_from_file_location("v",verifier);v=importlib.util.module_from_spec(spec);spec.loader.exec_module(v)
m,_=v.verify_official(root)
ph=importlib.import_module("arz_frontend.phonemize");old=ph._run_espeak;records=[]
def wrap(payload,binary,env):
    ans=old(payload,binary,env);ins=[x for x in payload.splitlines() if x.strip()]
    if len(ins)==len(ans):records.extend(zip(ins,ans))
    return ans
ph._run_espeak=wrap
for text in v.TEXTS.values():v.row_for(m,text)
for line in (verifier.parent/"cairene-synthetic-corpus.tsv").read_text().splitlines():
    v.row_for(m,line.split("\t",1)[1])
records=list(dict.fromkeys(records));assert len(records)==373
data=root/"espeak-arz/build/espeak-ng-data";manifest=out/"data-manifest.tsv"
with manifest.open("x",encoding="utf-8") as f:
    for p in sorted(data.rglob("*")):
        if p.is_file():
            assert not p.is_symlink()
            f.write(hashlib.sha256(p.read_bytes()).hexdigest()+"\t"+str(p.relative_to(data))+"\n")
samples=out/"raw-samples.tsv"
with samples.open("x",encoding="utf-8") as f:
    for t,ipa in records:
        f.write("\t".join(base64.b64encode(s.encode()).decode() for s in (t,ipa))+"\n")
for p in (manifest,samples):
    print(p.name,p.stat().st_size,hashlib.sha256(p.read_bytes()).hexdigest())

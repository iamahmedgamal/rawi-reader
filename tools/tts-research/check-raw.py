import importlib.util, sys, subprocess, re, time
from pathlib import Path
deploy=Path(sys.argv[1]); verifier=Path(sys.argv[2]); probe=Path(sys.argv[3])
spec=importlib.util.spec_from_file_location("v",verifier)
v=importlib.util.module_from_spec(spec);spec.loader.exec_module(v)
m,meta=v.verify_official(deploy)
import arz_frontend.phonemize as ph
# import module explicitly; Python package may get it as function.
ph=importlib.import_module("arz_frontend.phonemize")
old=ph._run_espeak
records=[]
def wrap(payload,binary,env):
    out=old(payload,binary,env)
    ins=[x for x in payload.splitlines() if x.strip()]
    if len(ins)==len(out): records.extend(zip(ins,out))
    return out
ph._run_espeak=wrap
for t in v.TEXTS.values(): v.row_for(m,t)
for line in (verifier.parent/"cairene-synthetic-corpus.tsv").read_text().splitlines():
    v.row_for(m,line.split("\t",1)[1])
records=list(dict.fromkeys(records))
assert records
p=subprocess.run([str(probe),str(deploy/"espeak-arz/build")],input="\n".join(k for k,_ in records)+"\n",capture_output=True,text=True,check=True)
got=p.stdout.splitlines()
assert len(got)==len(records),(len(got),len(records))
exact=sum(a==b for a,(_,b) in zip(got,records))
norm=lambda x:re.sub(r"\s+"," ",x.strip())
normalized=sum(norm(a)==norm(b) for a,(_,b) in zip(got,records))
print("original normalized input records",len(records),"byte-exact",exact,"whitespace-exact",normalized)
for a,(k,b) in zip(got,records):
    if norm(a)!=norm(b): print("DIFF",repr(k),repr(a),repr(b))

assert exact==len(records), "Direct C API not byte-identical to CLI"

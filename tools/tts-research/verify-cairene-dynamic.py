#!/usr/bin/env python3
"""Private research-only exact upstream dynamic G2P (no model graph, synthesis or network at runtime)."""
from __future__ import annotations
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import sys
import time

REVISION = "608ae27657690b44f18559a44f68b743e7c5604e"
FRONTEND = "a42511df9eea08a664074c885db6a21f5db7319504b23d96e82bf79697749cf7"
SOURCE_SHA = "0baee615bec56eb62715a9760c86bdd6965d2ea4"
ARCHIVE_SHA = "d6d1c6444acd0263b2aebcebf87fe516e3a8708fed012af8607ecb8044e9030f"
DIZIONE_NPZ_SHA = "eb3fd519ff00e72d850928d2fccb968adc36134bca2f3bda09de7e794c2ed01b"
TEXTS = {
    "egy-neutral": "النهارده صحيت بدري وفتحت الشباك، لقيت الشارع هادي والجو حلو أوي.",
    "egy-question": "إنت نسيت الكتاب عندي ولا هتيجي تاخده بكرة؟ استنى شوية، أنا راجع دلوقتي!",
    "mixed": "عندي meeting بكرة الساعة 10، وعايز أراجع الـ presentation قبل ما أبعت الـ email.",
    "msa-challenge": "في صباح يوم جديد، استيقظ الطفل على صوت المطر المتساقط فوق نافذة غرفته.",
    "english-challenge": "The quiet library opens at eight, and a new chapter is waiting for us.",
}
ROOT = Path(__file__).resolve().parents[2]

def sha_file(path):
    h=hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(65536), b""): h.update(chunk)
    return h.hexdigest()

def git_blob(path):
    b=path.read_bytes()
    return hashlib.sha1(b"blob "+str(len(b)).encode()+b"\0"+b).hexdigest()

def verify_official(root):
    source=root/"code/tiny_voca/text.py"
    if git_blob(source)!=SOURCE_SHA:
        raise ValueError("Unexpected pinned text.py")
    if sha_file(root/"espeak-ng-arz.tar.gz")!=ARCHIVE_SHA or sha_file(root/"phonemizer/g2p.npz")!=DIZIONE_NPZ_SHA:
        raise ValueError("Unexpected pinned native archive or English G2P file")
    tree=json.loads((root/"source-manifest.json").read_text())
    required={"code/tiny_voca/text.py","espeak-ng-arz.tar.gz","phonemizer/g2p.npz"}
    found=set()
    for entry in tree:
        relative=Path(entry["path"])
        if relative.is_absolute() or ".." in relative.parts:
            raise ValueError("Unsafe path in source manifest")
        path=root/relative
        if path.stat().st_size!=entry["size"]:
            raise ValueError("Source length mismatch: "+entry["path"])
        if entry.get("lfs"):
            if sha_file(path)!=entry["lfs"]["oid"]: raise ValueError("Source SHA mismatch")
        elif git_blob(path)!=entry["oid"]:
            raise ValueError("Source blob mismatch: "+entry["path"])
        found.add(entry["path"])
    if not required<=found or len(found)<41: raise ValueError("Incomplete verified source manifest")
    # Full source-tree verification above precedes imports of upstream code.
    build=root/"espeak-arz/build"
    dictionary=build/"espeak-ng-data/arz_dict"
    binary=build/"src/espeak-ng"
    if not binary.is_file():
        binary=build/"src/espeak-ng/espeak-ng"
    if not dictionary.is_file() or not binary.is_file():
        raise ValueError("The actual compiled custom arz dictionary and executable are missing")
    os.environ["XDG_CACHE_HOME"]=str(root/"private-cache")
    os.environ["ARZ_ESPEAK_ROOT"]=str(build)
    os.environ["DIZIONE_DATA"]=str(root/"phonemizer")
    sys.path.insert(0,str(root/"code"))
    spec=importlib.util.spec_from_file_location("pinned_tiny_voca_text",source)
    if spec is None or spec.loader is None: raise ValueError("Cannot load pinned frontend")
    module=importlib.util.module_from_spec(spec)
    sys.modules[spec.name]=module
    spec.loader.exec_module(module)
    if module.frontend_fingerprint()!=FRONTEND:
        raise ValueError("Frontend identity mismatch")
    return module,{"source_files":len(found),"dictionary_sha256":sha_file(dictionary),
                   "dictionary_bytes":dictionary.stat().st_size,"binary_sha256":sha_file(binary),
                   "binary_bytes":binary.stat().st_size}

def row_for(module,text):
    start=time.perf_counter()
    try:
        p=module.phonemize(text)
    except (ValueError, module.NothingToPronounce) as e:
        return {"status":"unsupported","error_type":type(e).__name__}
    ids=list(map(int,p.ids));stress=list(map(int,p.stress));unknown=list(map(str,p.unknown))
    valid=(3<=len(ids)<=150 and len(stress)==len(ids) and ids[0]==1 and ids[-1]==2
           and stress[0]==0 and stress[-1]==0 and all(0<i<84 and i!=4 for i in ids)
           and not any(i in (1,2) for i in ids[1:-1]) and all(0<=s<=2 for s in stress))
    return {"status":"prepared" if valid and not unknown else "unsupported",
            "ids":ids,"stress":stress,"unknown":unknown,
            "optional":list(map(int,p.optional)),"g2p_ms":round((time.perf_counter()-start)*1000,3)}

def stable(row):
    return {k:v for k,v in row.items() if k!="g2p_ms"}

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--official-root",required=True,type=Path)
    parser.add_argument("--out",required=True,type=Path)
    args=parser.parse_args()
    if args.out.exists():
        raise ValueError("Use a new output path; never overwrite evidence")
    module,build=verify_official(args.official_root.resolve())
    runtime=module.frontend_runtime()
    fixture=ROOT/"app/src/androidTest/assets/tiny-voca-neural-golden.tsv"
    original={}
    for row in fixture.read_text(encoding="utf-8").splitlines():
        label,_,ids,stress,_,_=row.split("\t")
        if label in original:continue
        r=row_for(module,TEXTS[label])
        if (r["status"]!="prepared" or r["ids"]!=list(map(int,ids.split(","))) or
            r["stress"]!=list(map(int,stress.split(","))) or r["unknown"]):
            raise ValueError("Exact dynamic token/stress parity failed: "+label)
        second=row_for(module,TEXTS[label])
        if stable(r)!=stable(second): raise ValueError("Nondeterministic original: "+label)
        original[label]=r
        print("PASS original dynamic",label,len(r["ids"]),flush=True)
    if len(original)!=5:raise ValueError("Incomplete original goldens")
    from arz_frontend.lexicon import for_root
    lex=for_root(str(args.official_root.resolve()/"espeak-arz/build"))
    if lex.source!="tree":raise ValueError("Fresh exact lexicon cache unavailable; refusing stale fallback")
    build["lexicon_source"]=lex.source
    corpus=[]
    for line in (ROOT/"tools/tts-research/cairene-synthetic-corpus.tsv").read_text(encoding="utf-8").splitlines():
        label,t=line.split("\t",1)
        r=row_for(module,t);second=row_for(module,t)
        if stable(r)!=stable(second):raise ValueError("Nondeterministic synthetic corpus: "+label)
        corpus.append({"id":label,**r})
        print(r["status"],label,len(r.get("ids",[])),flush=True)
    if len(corpus)!=100 or len({r["id"] for r in corpus})!=100:raise ValueError("Incomplete synthetic corpus")
    result={"model_revision":REVISION,"frontend_identity":FRONTEND,"runtime":runtime,
            "build":build,"original":original,"corpus":corpus,
            "limitations":"Pure text frontend only. No speech model or audio. Prepared means token/stress contract, not complete language or audio quality; upstream may silently omit unsupported symbols/scripts."}
    with args.out.open("x",encoding="utf-8") as out:
        json.dump(result,out,ensure_ascii=False,indent=2);out.write("\n")
    print("PASS",len(original),"exact originals; deterministic synthetic",len(corpus),
          "prepared",sum(r["status"]=="prepared" for r in corpus),flush=True)

if __name__=="__main__":
    main()

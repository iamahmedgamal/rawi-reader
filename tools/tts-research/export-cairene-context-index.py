#!/usr/bin/env python3
"""Prepare an indexed private context resource from the exact pinned upstream Lexicon.
No generated resource, source dictionaries or model weights are published. No audio or G2P inference.
"""
from __future__ import annotations
import argparse
import base64
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import re
import struct
import sys
import time

ROOT=Path(__file__).resolve().parents[2]
MAGIC=b"RVCTX001"
HEADER=84
MAX_KEYS=1_000_000
MAX_FILE=128*1024*1024
MAX_KEY=256
MAX_READINGS=4096

def upstream_verifier():
    path=Path(__file__).with_name("verify-cairene-dynamic.py")
    spec=importlib.util.spec_from_file_location("verify_cairene_dynamic",path)
    if spec is None or spec.loader is None:raise ValueError("Missing pinned source verifier")
    module=importlib.util.module_from_spec(spec);sys.modules[spec.name]=module;spec.loader.exec_module(module)
    return module

def flag_value(key,sets):
    return sum(1<<i for i,s in enumerate(sets) if key in s)

def encode(s):
    return base64.b64encode(s.encode("utf-8",errors="strict")).decode("ascii")

def generate(root,out,metadata,samples,runtime_sha,cache_sha):
    v=upstream_verifier()
    started=time.perf_counter()
    official,_=v.verify_official(root)
    runtime=official.frontend_runtime()
    if runtime["phonemizer"]!=runtime_sha:raise ValueError("Actual source/dictionary runtime hash mismatch")
    from arz_frontend.lexicon import for_root,live_word_sets,_TAGS_VERSION
    build=root/"espeak-arz/build"
    lex=for_root(str(build))
    if lex.source!="tree":raise ValueError("Exact fresh-tree context cache unavailable")
    cache=root/"private-cache/arz_frontend"/f"{_TAGS_VERSION}-{lex._dump_key()}.tsv.gz"
    if v.sha_file(cache)!=cache_sha:raise ValueError("Verified context cache identity mismatch")
    kstem,tnoun,tverb=live_word_sets(str(build))
    sets=(lex.adjectives,lex.verbs,lex.ambiguous,lex.shadda_only,set(kstem),set(tnoun),set(tverb))
    keys=set(lex.tags)|set(lex.readings)
    for s in sets:keys.update(s)
    keys=sorted(keys,key=lambda s:s.encode("utf-8"))
    if not 1<=len(keys)<=MAX_KEYS:raise ValueError("Context key count outside bounds")
    keyset=set(keys)
    base=HEADER+(len(keys)+1)*4
    part=out.with_name(out.name+".part")
    if any(p.exists() for p in (out,part,metadata,samples)):
        raise ValueError("Use new private output paths; do not overwrite evidence")
    offsets=[];max_key=max_reading=0
    with part.open("xb") as f:
        f.write(struct.pack(">8s32s32sIQ",MAGIC,bytes.fromhex(runtime_sha),bytes.fromhex(cache_sha),len(keys),base))
        f.write(b"\0"*((len(keys)+1)*4))
        for key in keys:
            k=key.encode("utf-8");reading=lex.readings.get(key,"").encode("utf-8")
            raw_tag=lex.tags.get(key,0);flags=flag_value(key,sets)
            if not 1<=len(k)<=MAX_KEY or len(reading)>MAX_READINGS or not 0<=raw_tag<=8191:
                raise ValueError("Context entry outside bounds")
            max_key=max(max_key,len(k));max_reading=max(max_reading,len(reading))
            offsets.append(f.tell()-base)
            f.write(struct.pack(">HHBI",len(k),raw_tag,flags,len(reading)))
            f.write(k);f.write(reading)
            if f.tell()>MAX_FILE:raise ValueError("Context index exceeds file bound")
        offsets.append(f.tell()-base)
        f.seek(HEADER)
        for offset in offsets:f.write(struct.pack(">I",offset))
        f.flush();os.fsync(f.fileno())
    os.replace(part,out)

    # Test actual upstream lookups privately: deterministic broad samples, all shadda-only keys,
    # actual original synthetic corpus words, missing and prefixed-host fallback cases.
    probes=set(keys[::max(1,len(keys)//1024)])
    for s in sets:
        ordered=sorted(s)
        probes.update(ordered[::max(1,len(ordered)//64)])
    probes.update(lex.shadda_only)
    corpus=(ROOT/"tools/tts-research/cairene-synthetic-corpus.tsv").read_text(encoding="utf-8")
    for row in corpus.splitlines():
        _,text=row.split("\t",1);probes.update(re.findall(r"[ء-يٱ]+",text))
    prefixed=[]
    for key in sorted(probes):
        if len(key)>2 and lex.tags.get(key,0):
            for prefix in ("و","ف"):
                q=prefix+key
                if not lex.tags.get(q,0) and lex.tag(q)==lex.tags[key]:prefixed.append(q)
    probes.update(prefixed[:150])
    probes.update(("", "و", "فا", "وف", "__readvox_missing_synthetic__", "ووووو__missing__"))
    with samples.open("x",encoding="utf-8") as f:
        for key in sorted(probes):
            f.write("\t".join([encode(key),str(int(key in keyset)),str(lex.tags.get(key,0)),
                  str(lex.tag(key)),str(flag_value(key,sets)),encode(lex.readings.get(key,""))])+"\n")
    result={"format":"RVCTX001","index_records":len(keys),"index_size_bytes":out.stat().st_size,
        "index_sha256":v.sha_file(out),"source_runtime_sha256":runtime_sha,"source_cache_sha256":cache_sha,
        "raw_tag_keys":len(lex.tags),"reading_keys":len(lex.readings),
        "flags":dict(zip(("adjectives","verbs","ambiguous","shadda_only","k_stem","t_noun","t_verb"),map(len,sets))),
        "max_key_bytes":max_key,"max_reading_bytes":max_reading,"sample_count":len(probes),
        "sample_prefix_fallbacks":sum(lex.tag(k)!=lex.tags.get(k,0) for k in probes),
        "generation_ms":round((time.perf_counter()-started)*1000,3)}
    with metadata.open("x",encoding="utf-8") as f:json.dump(result,f,indent=2);f.write("\n")
    print(json.dumps(result,indent=2))

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--official-root",required=True,type=Path)
    p.add_argument("--out",required=True,type=Path)
    p.add_argument("--metadata",required=True,type=Path)
    p.add_argument("--private-samples",required=True,type=Path)
    p.add_argument("--runtime-sha",required=True)
    p.add_argument("--cache-sha",required=True)
    a=p.parse_args()
    if not all(re.fullmatch(r"[0-9a-f]{64}",x) for x in (a.runtime_sha,a.cache_sha)):p.error("Exact verified SHA256 values required")
    generate(a.official_root.resolve(),a.out,a.metadata,a.private_samples,a.runtime_sha,a.cache_sha)

if __name__=="__main__":main()

#!/usr/bin/env python3
# Run from an explicitly private research directory outside the repository; no model or audio fetch.
import concurrent.futures, hashlib, json, pathlib, urllib.request, time
root=pathlib.Path.cwd()
revision="608ae27657690b44f18559a44f68b743e7c5604e"
slug="oddadmix/tiny-voca-neural-egyptian-code-switching"
api=f"https://huggingface.co/api/models/{slug}/tree/{revision}?recursive=true&expand=false"
with urllib.request.urlopen(api,timeout=30) as f: items=json.load(f)
items=[p for p in items if p["type"]=="file" and (p["path"].startswith(("code/arz_frontend/","code/dizione/","phonemizer/")) or p["path"] in ("code/tiny_voca/text.py","espeak-ng-arz.tar.gz","LICENSE"))]
assert len(items)>40
base=f"https://huggingface.co/{slug}/resolve/{revision}/"
expected={"espeak-ng-arz.tar.gz":"d6d1c6444acd0263b2aebcebf87fe516e3a8708fed012af8607ecb8044e9030f","phonemizer/g2p.npz":"eb3fd519ff00e72d850928d2fccb968adc36134bca2f3bda09de7e794c2ed01b"}
def verify(p,body):
    assert len(body)==p["size"],p["path"]
    if p.get("lfs"): assert hashlib.sha256(body).hexdigest()==p["lfs"]["oid"]==expected[p["path"]],p["path"]
    else: assert hashlib.sha1(b"blob "+str(len(body)).encode()+b"\0"+body).hexdigest()==p["oid"],p["path"]
def download(p):
    dst=root/p["path"];dst.parent.mkdir(parents=True,exist_ok=True)
    if dst.is_file():
        b=dst.read_bytes()
        verify(p,b);return p["path"]
    for attempt in range(2):
        try:
            with urllib.request.urlopen(base+p["path"],timeout=60) as inp: b=inp.read()
            verify(p,b);dst.write_bytes(b);return p["path"]
        except Exception:
            if attempt:raise
            time.sleep(.5)
with concurrent.futures.ThreadPoolExecutor(max_workers=8) as ex:
    for name in ex.map(download,items): print("verified",name,flush=True)
(root/"source-manifest.json").write_text(json.dumps(items,indent=2)+"\n")
print("VERIFIED",len(items),"official pinned files",flush=True)

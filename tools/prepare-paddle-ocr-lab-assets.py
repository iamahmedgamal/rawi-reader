#!/usr/bin/env python3
"""Explicit local debug staging. No runtime network, no Git weights."""
import argparse
import hashlib
import json
from pathlib import Path
import urllib.request

ROOT = Path(__file__).resolve().parents[1]
BASE = "https://huggingface.co/PaddlePaddle/"
ASSETS = (
    ("rec.onnx", "arabic_PP-OCRv5_mobile_rec_onnx", "14aaedcd75825982689ecf5cd64ab33ee083215a", "inference.onnx", 7998947, "799113ebf267fbe742deb99eb36e8d42c9ddc5291ceacf92add41b4d52a59110"),
    ("det.onnx", "PP-OCRv5_mobile_det_onnx", "e6f4fa85f00e168c862bc462aebca69eef9b3d3d", "inference.onnx", 4826518, "a431985659dc921974177a95adcfbb90fd9e51989a5e04d70d0b75f597b6e61d"),
    ("rec.yml", "arabic_PP-OCRv5_mobile_rec_onnx", "14aaedcd75825982689ecf5cd64ab33ee083215a", "inference.yml", 6165, "21368419e6c016c31db55d316d59e11c128e1913e6e6fe10287084710043d3a6"),
)
def sha(b):
    return hashlib.sha256(b).hexdigest()
def fetch(repo, revision, name, size, expected):
    url=f"{BASE}{repo}/resolve/{revision}/{name}"
    with urllib.request.urlopen(url, timeout=60) as response:
        data=response.read(size+1)
    if len(data)!=size or sha(data)!=expected:
        raise RuntimeError(f"Pinned asset mismatch: {repo}/{name}")
    return data
def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--output", required=True, type=Path)
    args=parser.parse_args()
    out=args.output.resolve()
    if out.is_relative_to(ROOT):
        raise SystemExit("Choose an external asset root, never stage weights in this repo.")
    dest=out/"paddle-ocr-lab"
    if dest.exists() and any(dest.iterdir()):
        raise SystemExit("Use a fresh empty asset root.")
    try:
        import yaml
    except ImportError:
        raise SystemExit("PyYAML is needed for the pinned model character dictionary; install it in an isolated environment.")
    staged={name:fetch(repo,rev,remote,size,digest) for name,repo,rev,remote,size,digest in ASSETS}
    cfg=yaml.safe_load(staged.pop("rec.yml"))
    dictionary=["blank"]+cfg["PostProcess"]["character_dict"]+[" "]
    chars=json.dumps(dictionary,ensure_ascii=True).encode("utf-8")
    if len(dictionary)!=749 or sha(chars)!="14cd61f82060316d6a30cd51e5a2d430eb4e667b0fbf288157225250e9ed8c7a":
        raise RuntimeError("Pinned dictionary mismatch")
    staged["chars.json"]=chars
    # Notice is source provenance; assets are experimental, not a release.
    staged["NOTICE.txt"]=("Official PaddlePaddle PP-OCRv5 Apache-2.0 model assets.\n"
        "https://huggingface.co/PaddlePaddle/arabic_PP-OCRv5_mobile_rec_onnx revision 14aaedcd75825982689ecf5cd64ab33ee083215a\n"
        "https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx revision e6f4fa85f00e168c862bc462aebca69eef9b3d3d\n"
        "https://www.apache.org/licenses/LICENSE-2.0\n").encode()
    with urllib.request.urlopen("https://www.apache.org/licenses/LICENSE-2.0.txt",timeout=30) as response:
        license_text=response.read(20000)
    if b"Apache License" not in license_text or b"Version 2.0" not in license_text:
        raise RuntimeError("Unexpected license text")
    staged["LICENSE.txt"]=license_text
    dest.mkdir(parents=True,exist_ok=True)
    for name,data in staged.items():
        (dest/name).write_bytes(data)
        print(name, len(data), sha(data))
if __name__=="__main__":
    main()

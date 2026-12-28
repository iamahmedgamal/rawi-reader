#!/usr/bin/env python3
"""Research-only exact prepared packet exporter. No synthesis, downloads or user book inputs."""
from __future__ import annotations
import argparse
import hashlib
import importlib.util
import json
import os
from pathlib import Path
import struct
import sys

MAGIC = b"RVCPKT01"
MODEL = bytes.fromhex("f3099dc042bfb9c66d0f61802c23e11c0f601102c618a751deb3dee4e8716a64")
FRONTEND = bytes.fromhex("a42511df9eea08a664074c885db6a21f5db7319504b23d96e82bf79697749cf7")
MAX_TOKENS = 150
ROOT = Path(__file__).resolve().parents[2]
GOLDENS = {
    "egy-neutral": "النهارده صحيت بدري وفتحت الشباك، لقيت الشارع هادي والجو حلو أوي.",
    "egy-question": "إنت نسيت الكتاب عندي ولا هتيجي تاخده بكرة؟ استنى شوية، أنا راجع دلوقتي!",
    "mixed": "عندي meeting بكرة الساعة 10، وعايز أراجع الـ presentation قبل ما أبعت الـ email.",
    "msa-challenge": "في صباح يوم جديد، استيقظ الطفل على صوت المطر المتساقط فوق نافذة غرفته.",
    "english-challenge": "The quiet library opens at eight, and a new chapter is waiting for us.",
}

def make_packet(text, ids, flags, fingerprint, unknown):
    raw = text.encode("utf-8", errors="strict")
    if not text.strip() or len(raw) > 8192 or fingerprint != FRONTEND.hex() or unknown:
        raise ValueError("Unsupported source text/frontend")
    if not 3 <= len(ids) <= MAX_TOKENS or len(ids) != len(flags):
        raise ValueError("Unbounded token arrays")
    if ids[0] != 1 or ids[-1] != 2 or flags[0] or flags[-1]:
        raise ValueError("Invalid token boundaries")
    if any(not 0 < i < 84 or i == 4 for i in ids) or any(not 0 <= s <= 2 for s in flags):
        raise ValueError("Unknown token/stress")
    if any(i in (1, 2) for i in ids[1:-1]) or not any(i >= 5 for i in ids[1:-1]):
        raise ValueError("Interior boundaries or no content")
    body = (MAGIC + MODEL + FRONTEND + hashlib.sha256(raw).digest()
            + struct.pack(">H", len(ids)) + bytes(ids) + bytes(flags))
    return body + hashlib.sha256(body).digest()

def existing_goldens(out):
    seen = {}
    fixture = ROOT / "app/src/androidTest/assets/tiny-voca-neural-golden.tsv"
    for row in fixture.read_text(encoding="utf-8").splitlines():
        label, voice, ids, flags, _, _ = row.split("\t")
        packet = make_packet(GOLDENS[label], list(map(int, ids.split(","))),
                             list(map(int, flags.split(","))), FRONTEND.hex(), [])
        if label in seen and seen[label] != packet:
            raise ValueError("Voice changed frontend output")
        seen[label] = packet
    for label, packet in seen.items():
        (out / (label + ".cairene")).write_bytes(packet)
    assert len(seen) == 5
    return seen

def verified_frontend(official_root):
    """Call only an independently fetched and verified private official source checkout."""
    os.environ["ARZ_ESPEAK_ROOT"] = str(official_root / "espeak-arz/build")
    os.environ["DIZIONE_DATA"] = str(official_root / "phonemizer")
    sys.path.insert(0, str(official_root / "code"))
    spec = importlib.util.spec_from_file_location(
        "pinned_tiny_voca_text", official_root / "code/tiny_voca/text.py")
    if spec is None or spec.loader is None:
        raise ValueError("Official pinned text module missing")
    module = importlib.util.module_from_spec(spec)
    sys.modules[spec.name] = module
    spec.loader.exec_module(module)
    if module.frontend_fingerprint() != FRONTEND.hex():
        raise ValueError("Frontend fingerprint mismatch; do not substitute legacy G2P")
    return module

def official_export(out, official_root):
    module = verified_frontend(official_root)
    corpus = ROOT / "tools/tts-research/cairene-synthetic-corpus.tsv"
    records = []
    for row in corpus.read_text(encoding="utf-8").splitlines():
        label, text = row.split("\t", 1)
        if not label.replace("-", "").isalnum() or not label.isascii():
            raise ValueError("Invalid fixture label")
        p = module.phonemize(text)
        try:
            packet = make_packet(text, list(p.ids), list(p.stress),
                                 module.frontend_fingerprint(), list(p.unknown))
        except ValueError as e:
            records.append({"id": label, "status": "unsupported", "reason": str(e),
                            "unknown_count": len(p.unknown), "tokens": len(p.ids)})
            continue
        (out / (label + ".cairene")).write_bytes(packet)
        records.append({"id": label, "status": "prepared", "tokens": len(p.ids),
                        "packet_sha256": hashlib.sha256(packet).hexdigest()})
    (out / "manifest.json").write_text(json.dumps(records, indent=2) + "\n", encoding="utf-8")
    print(f"{len(records)} synthetic inputs; {sum(r['status']=='prepared' for r in records)} prepared")
    # A partial corpus is not silently treated as parity, even if unsupported rows are expected.
    if any(r["status"] != "prepared" for r in records):
        print("Unsupported inputs remain explicitly listed; no substitution.")

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    mode = ap.add_mutually_exclusive_group(required=True)
    mode.add_argument("--goldens", action="store_true")
    mode.add_argument("--official-root", type=Path)
    ap.add_argument("--out", type=Path, required=True)
    args = ap.parse_args()
    args.out.mkdir(parents=True, exist_ok=True)
    if args.goldens:
        existing_goldens(args.out)
        print("Prepared five exact synthetic fixtures; dynamic G2P not run")
    else:
        official_export(args.out, args.official_root.resolve())

if __name__ == "__main__":
    main()

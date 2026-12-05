#!/usr/bin/env python3
"""Measure how much a diacritiser helps the phonemiser.

Why phonemes and not marks: what reaches the ear is the phoneme string, and many
mark errors (hamza spelling, case endings at a stop) change no phoneme we emit.

Method: take text that already carries a reference vocalisation, strip the marks,
diacritise it with the model, then run the model's output AND the reference through
our own phonemiser and compare the two phoneme strings. The undiacritised path is
measured the same way, as the baseline.

Usage:
  python3 tests/diacritiser_measure.py --corpus tashkeela.txt --jar /tmp/g2k/repo.jar
Corpus: one vocalised sentence per line. Requires: pip install text2tashkeel
"""
import argparse, re, subprocess, sys, warnings
warnings.filterwarnings("ignore")
import text2tashkeel as T

MARKS = "\u064B\u064C\u064D\u064E\u064F\u0650\u0651\u0652"
def strip_marks(s): return "".join(c for c in s if c not in MARKS)

def phonemise(lines, jar):
    open("/tmp/_dm.txt", "w", encoding="utf8").write("\n".join(lines) + "\n")
    out = subprocess.run(["java", "-jar", jar, "/tmp/_dm.txt"],
                         capture_output=True, text=True).stdout.rstrip("\n")
    return [l for l in out.split("\n") if l.strip()]

def edit(a, b):
    prev = list(range(len(b) + 1))
    for i, ca in enumerate(a, 1):
        cur = [i]
        for j, cb in enumerate(b, 1):
            cur.append(min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (ca != cb)))
        prev = cur
    return prev[-1]

def score(ref, hyp):
    err = tot = 0
    for r, h in zip(ref, hyp):
        err += edit(r, h); tot += max(len(r), len(h))
    return 100.0 * err / max(1, tot), tot

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--corpus", required=True)
    ap.add_argument("--jar", required=True)
    ap.add_argument("--model", default="rawi-v3-int8")
    ap.add_argument("--limit", type=int, default=100)
    a = ap.parse_args()
    rows = [l.strip() for l in open(a.corpus, encoding="utf8") if l.strip()][:a.limit]
    diac = [T.diacritize(s, model=a.model) for s in rows]
    plain = [strip_marks(s) for s in rows]
    ref = phonemise(rows, a.jar)
    per_d, n = score(ref, phonemise(diac, a.jar))
    per_p, _ = score(ref, phonemise(plain, a.jar))
    print("sentences %d, phonemes %d" % (len(rows), n))
    print("with diacritisation  %.2f%%" % per_d)
    print("plain text           %.2f%%" % per_p)

if __name__ == "__main__":
    sys.exit(main())

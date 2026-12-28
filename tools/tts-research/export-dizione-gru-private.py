"""Convert only pinned official Dizione NumPy model to private raw Java test format."""
import hashlib, json, struct, sys
from pathlib import Path
import numpy as np
root,out=map(Path,sys.argv[1:])
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
assert sha(root/"g2p.npz")=="eb3fd519ff00e72d850928d2fccb968adc36134bca2f3bda09de7e794c2ed01b"
settings=json.loads((root/"g2p.json").read_text())
assert (settings["width"],settings["hidden"],settings["convs"],settings["layers"],settings["slots"],settings["parameters"])==(64,127,0,2,2,458682)
names=["slot","embed__weight"]
for layer in range(2):
    for suffix in ("","_reverse"):
        names += [f"gru__{name}_l{layer}{suffix}" for name in ("weight_ih","weight_hh","bias_ih","bias_hh")]
names += ["out__weight","out__bias"]
with np.load(root/"g2p.npz") as weights, out.open("xb") as f:
    assert set(weights.files)==set(names)
    f.write(b"RVDZG001")
    for w in names:
        a=weights[w];assert a.dtype==np.float32 and np.isfinite(a).all()
        f.write(a.astype(">f4").tobytes())
print(out.stat().st_size,sha(out))

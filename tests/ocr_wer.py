"""
Measures OCR quality on the synthetic samples: builds a phone-photo-quality version of the clean
pages, optionally corrects them with the app's own PageImage code, and reports word error rate
against the known text. Pure measurement tooling; it is not part of the app.

  python3 tests/ocr_wer.py degrade           # write /tmp/res/bad/pageNN.jpg
  python3 tests/ocr_wer.py measure <dir>     # word error rate for pages in <dir> (NN = 1..12)
"""
import subprocess, sys, re, unicodedata
import numpy as np
sys.path.insert(0,'/tmp/res')
from ocr_pages import pages
from PIL import Image, ImageFilter

def norm(t):
    t = unicodedata.normalize('NFKC', t)
    t = re.sub('[\u0640\u064B-\u0652\u0670]', '', t)
    t = t.replace('أ','ا').replace('إ','ا').replace('آ','ا').replace('ى','ي').replace('ة','ه')
    t = re.sub('[^\u0621-\u064A0-9A-Za-z ]', ' ', t)
    return [w for w in re.sub(r'\s+',' ',t).split(' ') if w]
def wer(ref, hyp):
    r, h = norm(ref), norm(hyp)
    d = list(range(len(h)+1))
    for i in range(1, len(r)+1):
        prev, d[0] = d[0], i
        for j in range(1, len(h)+1):
            cur = min(d[j]+1, d[j-1]+1, prev + (r[i-1] != h[j-1])); prev, d[j] = d[j], cur
    return d[len(h)], len(r)

def background(img, factor=4, radius=4, passes=3):
    small = img.resize((max(1, img.width//factor), max(1, img.height//factor)), Image.BILINEAR)
    for _ in range(passes):
        small = small.filter(ImageFilter.BoxBlur(radius))
    return small

def spread(img):
    s = np.asarray(background(img), dtype=np.float32)
    # how uneven is the paper? compare the darkest and brightest parts of the background
    lo, hi = np.percentile(s, 10), np.percentile(s, 90)
    return float(hi - lo)

def norm_light(img, target=200.0):
    small = background(img)
    a = np.asarray(img, dtype=np.float32); s = np.asarray(small, dtype=np.float32) + 1.0
    h, w = a.shape; sh, sw = s.shape
    ys = (np.arange(h) * sh / h).astype(int); ys2 = np.minimum(ys + 1, sh - 1)
    wy = ((np.arange(h) * sh / h) - ys)[:, None]
    xs = (np.arange(w) * sw / w).astype(int)
    bg = (s[ys][:, xs] * (1 - wy) + s[ys2][:, xs] * wy)
    return Image.fromarray(np.clip(a / bg * target, 0, 255).astype(np.uint8))

def body_wer(name, f, src, crop=0.88):
    te=tw=0
    for n in range(1,13):
        im = Image.open(src%n).convert("L")
        im = im.crop((0,0,im.width,int(im.height*crop)))
        img=f(im); img.save("/tmp/res/tmp/v.png")
        out=subprocess.run(["tesseract","/tmp/res/tmp/v.png","stdout","-l","ara","--tessdata-dir","/tmp/tessdata","--psm","3"],capture_output=True,text=True).stdout
        e,w=wer(" ".join(pages[n]),out); te+=e; tw+=w
    print("%-30s body WER %5.1f%% (%d/%d)"%(name,100.0*te/tw,te,tw),flush=True)


import sys
run = body_wer
mode = sys.argv[1] if len(sys.argv) > 1 else "measure"
if mode == "degrade":
    from PIL import Image, ImageFilter, ImageEnhance
    os.makedirs("/tmp/res/bad", exist_ok=True)
    for n in range(1, 13):
        img = Image.open("/tmp/book/page%02d.png" % n).convert("L")
        # a phone photo of a page: lower resolution, slight blur, uneven light, a skew
        img = img.resize((int(img.width*0.75), int(img.height*0.75)), Image.LANCZOS)
        img = img.rotate(2.2, resample=Image.BICUBIC, fillcolor=255)
        img = img.filter(ImageFilter.GaussianBlur(0.8))
        w, h = img.size
        # light gradient across the page plus a soft shadow in one corner
        px = img.load()
        for y in range(h):
            for x in range(0, w, 1):
                v = px[x, y]
                g = 1.0 - 0.35*(x/w) - 0.25*(y/h)
                px[x, y] = max(0, min(255, int(v*g + 25)))
        img = ImageEnhance.Contrast(img).enhance(0.9)
        img.save("/tmp/res/bad/page%02d.jpg" % n, quality=45)
    print("degraded 12 pages")
else:
    d = sys.argv[2]
    run("body", lambda im: im, d.rstrip("/") + "/page%02d.jpg")

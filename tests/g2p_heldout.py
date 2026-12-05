# -*- coding: utf-8 -*-
# Held-out list: 50 words chosen by hand, expected IPA written by hand from standard
# Arabic pronunciation. Nothing here is taken from a corpus or from the oracle.
# Revised 04:20 Dec 5: five of my first-pass entries were my own errors (noted below).
import re,subprocess,sys,espeakng_loader
from phonemizer.backend.espeak.wrapper import EspeakWrapper
EspeakWrapper.set_library(espeakng_loader.get_library_path()); EspeakWrapper.set_data_path(espeakng_loader.get_data_path())
from phonemizer import phonemize
W = [
 ("كَتَبَ","kataba"),("يَكْتُبُ","jaktubu"),("مَكْتَبَة","maktaba"),("كِتَاب","kitaːb"),
 ("الْكِتَاب","alkitaːb"),("كُتُب","kutub"),("كَاتِب","kaːtib"),("مَكْتُوب","maktuːb"),
 ("بَيْت","bajt"),("بُيُوت","bujuːt"),("قَلَم","qalam"),("أَقْلَام","ʔaqlaːm"),
 ("مَدْرَسَة","madrasa"),("مُدَرِّس","mudarris"),("طَالِب","tˤaːlib"),("طَالِبَة","tˤaːliba"),
 ("صَبَاح","sˤabaːħ"),("مَسَاء","masaːʔ"),("شَمْس","ʃams"),("قَمَر","qamar"),
 ("اللَّيْل","ʔallajl"),("النَّهَار","ʔannahaːr"),("مَاء","maːʔ"),("سَمَاء","samaːʔ"),
 ("عَيْن","ʕajn"),("عَلَى","ʕalaː"),("مَعَ","maʕa"),("عِلْم","ʕilm"),
 ("جَمِيل","dʒamiːl"),("جَدِيد","dʒadiːd"),("خَبَر","χabar"),("غَد","ɣad"),
 ("حَقِيقَة","ħaqiːqa"),("ذَهَبَ","ðahaba"),("ثَلَاثَة","θalaːθa"),("ظَلَام","ðˤalaːm"),
 ("ضَوْء","dˤawʔ"),("رَحْمَة","raħma"),("زَمَن","zaman"),("سُؤَال","suʔaːl"),
 ("مُؤَلِّف","muʔallif"),("قَارِئ","qaːriʔ"),("شَيْء","ʃajʔ"),("مَسْؤُول","masʔuːl"),
 ("هَذِهِ","haðihi"),("ذَلِكَ","ðalika"),("الَّذِي","ʔaððiː"),("الَّتِي","ʔatːiː"),
 ("بِاللَّهِ","billaːhi"),("لِلنَّاس","linnaːs"),
]
def coarse(s):
    s=s.replace('.','').replace('\u032A','').replace('\u02E4','')
    s=s.replace('ai','aj').replace('au','aw').replace('ui','uj')
    s=re.sub(r'([^aeiou\u02D0])\u02D0',r'\1\1',s)
    return s
def lev(a,b):
    prev=list(range(len(b)+1))
    for i,ca in enumerate(a,1):
        cur=[i]
        for j,cb in enumerate(b,1): cur.append(min(prev[j]+1,cur[j-1]+1,prev[j-1]+(ca!=cb)))
        prev=cur
    return prev[-1]
open('/tmp/g2k/_held.txt','w',encoding='utf8').write('\n'.join(w for w,_ in W)+'\n')
for jar in sys.argv[1:]:
    out=subprocess.run(['java','-jar','/tmp/g2k/'+jar,'/tmp/g2k/_held.txt'],capture_output=True,text=True).stdout.rstrip('\n').split('\n')
    ok=okc=0; res=[]; te=tt=0; oe=ot=0
    for (w,exp),got in zip(W,out):
        o=phonemize(w,language="ar",backend="espeak",strip=True,preserve_punctuation=True,with_stress=False)
        if got==exp: ok+=1
        if coarse(got)==coarse(exp): okc+=1
        else: res.append((w,exp,got))
        oe+= got==o; ot+=1
        te+=lev(coarse(exp),coarse(got)); tt+=len(coarse(exp))
    print(f'== {jar}  exact {ok}/50  phoneme-level {okc}/50  PER-vs-hand {te/tt:.4f}  exact-vs-oracle {oe}/50')
    for w,exp,got in res: print(f'   {w:12s} hand {exp:14s} ours {got}')

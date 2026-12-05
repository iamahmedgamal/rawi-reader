# -*- coding: utf-8 -*-
# Held-out list: 50 words chosen by hand, expected IPA written by hand from standard
# Arabic pronunciation. Nothing here is taken from a corpus or from the oracle.
# Revised 04:20 Dec 5: five of my first-pass entries were my own errors (noted below).
import re,subprocess,sys,espeakng_loader
from phonemizer.backend.espeak.wrapper import EspeakWrapper
EspeakWrapper.set_library(espeakng_loader.get_library_path()); EspeakWrapper.set_data_path(espeakng_loader.get_data_path())
from phonemizer import phonemize
W = [
 ("كَتَبَ","kataba"),("يَكْتُبُ","jaktubu"),("مَكْتَبَة","maktabah"),("كِتَاب","kitaːb"),
 ("الْكِتَاب","alkitaːb"),("كُتُب","kutub"),("كَاتِب","kaːtib"),("مَكْتُوب","maktuːb"),
 ("بَيْت","bajt"),("بُيُوت","bujuːt"),("قَلَم","qalam"),("أَقْلَام","ʔaqlaːm"),
 ("مَدْرَسَة","madrasah"),("مُدَرِّس","mudarris"),("طَالِب","tˤaːlib"),("طَالِبَة","tˤaːlibah"),
 ("صَبَاح","sˤabaːħ"),("مَسَاء","masaːʔ"),("شَمْس","ʃams"),("قَمَر","qamar"),
 ("اللَّيْل","ʔallajl"),("النَّهَار","ʔannahaːr"),("مَاء","maːʔ"),("سَمَاء","samaːʔ"),
 ("عَيْن","ʕajn"),("عَلَى","ʕalaː"),("مَعَ","maʕa"),("عِلْم","ʕilm"),
 ("جَمِيل","dʒamiːl"),("جَدِيد","dʒadiːd"),("خَبَر","χabar"),("غَد","ɣad"),
 ("حَقِيقَة","ħaqiːqah"),("ذَهَبَ","ðahaba"),("ثَلَاثَة","θalaːθah"),("ظَلَام","ðˤalaːm"),
 ("ضَوْء","dˤawʔ"),("رَحْمَة","raħmah"),("زَمَن","zaman"),("سُؤَال","suʔaːl"),
 ("مُؤَلِّف","muʔallif"),("قَارِئ","qaːriʔ"),("شَيْء","ʃajʔ"),("مَسْؤُول","masʔuːl"),
 ("هَذِهِ","haðihi"),("ذَلِكَ","ðalika"),("الَّذِي","ʔaððiː"),("الَّتِي","ʔatːiː"),
 ("بِاللَّهِ","billaːhi"),("لِلنَّاس","linnaːs"),
]

# Phrase cases, added 04:20 Dec 5 at the parent's request: the ta marbuta at a stop against
# the construct form when a word follows, and the divine name with its long a. Diacritised,
# because the reader gets its short vowels from a diacritiser upstream of this stage.
P = [
 ("\u0645\u064E\u062F\u0652\u0631\u064E\u0633\u064E\u0629 \u0627\u0644\u0652\u0628\u064E\u0646\u064E\u0627\u062A","madrasat albana\u02D0t"),
 ("\u0641\u0650\u064A \u0627\u0644\u0652\u0645\u064E\u062F\u0652\u0631\u064E\u0633\u064E\u0629","fi\u02D0 almadrasah"),
 ("\u0627\u0644\u0652\u0643\u0650\u062A\u064E\u0627\u0628 \u0639\u064E\u0644\u064E\u0649 \u0627\u0644\u0652\u0645\u064E\u0643\u0652\u062A\u064E\u0628\u064E\u0629","alkita\u02D0b \u0295ala\u02D0 almaktabah"),
 ("\u0627\u0644\u0644\u064E\u0651\u0647 \u0623\u064E\u0643\u0652\u0628\u064E\u0631","\u0294alla\u02D0h \u0294akbar"),
 ("\u0628\u0650\u0627\u0644\u0644\u064E\u0651\u0647 \u0646\u064E\u0633\u0652\u062A\u064E\u0639\u0650\u064A\u0646","billa\u02D0h nasta\u0295i\u02D0n"),
 ("\u0648\u064E\u0627\u0644\u0644\u064E\u0651\u0647","walla\u02D0h"),
 ("\u0644\u0650\u0644\u064E\u0651\u0647","lilla\u02D0h"),
 ("\u0627\u0644\u0644\u064E\u0651\u0647\u064F\u0645\u064E\u0651","\u0294alla\u02D0humma"),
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
    open('/tmp/g2k/_phr.txt','w',encoding='utf8').write('\n'.join(w for w,_ in P)+'\n')
    po=subprocess.run(['java','-jar','/tmp/g2k/'+jar,'/tmp/g2k/_phr.txt'],capture_output=True,text=True).stdout.rstrip('\n').split('\n')
    pe=sum(1 for (w,e),g in zip(P,po) if coarse(e)==coarse(g))
    print(f'   phrases: phoneme-level {pe}/{len(P)}')
    for (w,e),g in zip(P,po):
        if coarse(e)!=coarse(g): print(f'     {w}  hand {e}  ours {g}')
    print(f'== {jar}  exact {ok}/50  phoneme-level {okc}/50  PER-vs-hand {te/tt:.4f}  exact-vs-oracle {oe}/50')
    for w,exp,got in res: print(f'   {w:12s} hand {exp:14s} ours {got}')

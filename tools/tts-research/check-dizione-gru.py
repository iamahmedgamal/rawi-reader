"""Actual pinned Python vs JVM on authored words, no user data."""
import importlib.util, random, subprocess, sys, time
from pathlib import Path
root, verifier, classes, converted=map(Path,sys.argv[1:5])
spec=importlib.util.spec_from_file_location("v",verifier);v=importlib.util.module_from_spec(spec);spec.loader.exec_module(v)
v.verify_official(root)
from dizione.g2p import Model
m=Model(root/"phonemizer")
words=["hello","meeting","presentation","email","library","chapter","quizzical","cryptocurrency","supercalifragilistic","ReadVox","Cairene","Aardvark","Egyptian","Alexandria","Ahmed","Nile","Cairo","Göteborg","résumé","naïve","façade","café","l'anglais","can't","won't","'hello'","'","123","عربي","mixed42","Müller","Ångström","coöperate","Straße","a","e","x","Z","brrr","shh","queue","through","thought","tough","hiccough","O'Neill","McDonald","foobar","quorplin","zebralux","Android","Kotlin","filename","checksum","workflow","staging","microphone","phonemizer","streaming","widget","hyphen-ated","résumé42"]
r=random.Random(20261228)
for i in range(100):
    words.append("".join(r.choice("bcdfghjklmnpqrstvwxyz")+r.choice("aeiou")+r.choice(["","n","l","r","t"]) for _ in range(r.randrange(2,5))))
start=time.perf_counter(); expected=[" ".join(m.predict(w)) for w in words];pytime=time.perf_counter()-start
start=time.perf_counter(); p=subprocess.run(["java","-cp",str(classes),"com.iamahmedgamal.reader.DizioneGruPrivate",str(converted),sys.argv[5]],input="\n".join(words)+"\n",capture_output=True,text=True,check=True);jtime=time.perf_counter()-start
got=p.stdout.splitlines();assert len(got)==len(expected),(len(got),len(expected))
diff=[(w,a,b) for w,a,b in zip(words,expected,got) if a!=b]
print("words",len(words),"matches",len(words)-len(diff),"python_s",round(pytime,3),"jvm_s",round(jtime,3),"nonempty",sum(bool(a) for a in expected))
for item in diff:print("Mismatch authored",item)
assert not diff

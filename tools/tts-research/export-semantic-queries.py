"""Private actual pinned Lexicon query vectors; output must not be published."""
import base64, importlib.util, random, sys
from pathlib import Path
root,verifier,out=map(Path,sys.argv[1:])
spec=importlib.util.spec_from_file_location("v",verifier);v=importlib.util.module_from_spec(spec);spec.loader.exec_module(v)
m,meta=v.verify_official(root)
from arz_frontend.lexicon import for_root,spread,Feature
l=for_root(str(root/"espeak-arz/build"))
assert l.source=="tree"
rng=random.Random(20261228)
keys=sorted(l.readings)
keys=rng.sample(keys,1100)+["كتبت","فهمت","فكر","شد","مسخن","فتحت","نسيت","طلبت","قررت","سلم","سألت","وصلت","مش_موجود"]
wp=lambda x: "-" if x is None else base64.b64encode(x.encode()).decode()
counts={};non_null={}
with out.open("x",encoding="utf-8") as f:
    def row(op,key,a,b,c,expected):
        counts[op]=counts.get(op,0)+1
        if expected is not None:non_null[op]=non_null.get(op,0)+1
        f.write("\t".join([op,*map(wp,[key,a,b,c,expected])])+"\n")
    for key in keys:
        d=l.default_kind(key)
        row("default",key,None,None,None,None if d is None else "\t".join(d))
        row("bases",key,None,None,None,"\t".join(l.bases(key)))
        for kind in ("formI","passive"):
            row("classAlt",key,kind,None,None,l.class_alternative(key,kind))
        row("classBase",key,"#I",None,None,l.class_base(key,"#I"))
        rr=l.rows(key)
        base=rr[-1][0] if rr else None
        for tense,persons in [("perf",("3fs","2fs")),("imp",("fs","ms")),("impf",("1s","2fs","3ms"))]:
            row("form",key,tense,"+".join(persons),None,l.alternative_form(key,tense,persons))
            row("form",key,tense,"+".join(persons),base,l.alternative_form(key,tense,persons,base))
        for person,addr in [(None,"f"),("3fs",None),("2fs","f"),("3fs","m")]:
            row("alt",key,person,addr,None,l.alternative(key,person=person,addressee=addr))
            row("alt",key,person,addr,base,l.alternative(key,person=person,addressee=addr,base=base))
        for r,feats in rr:
            row("spread",r,None,None,None,spread(r))
            for raw in feats.split(","):
                ft=Feature(raw.strip())
                row("feature",raw.strip(),None,None,None,"\t".join([ft.lemma,ft.tense,ft.person,"+".join(ft.clitics),str(ft.wa).lower(),str(ft.neg).lower(),ft.with_person("3fs","f")]))
print("keys",len(keys),"queries",sum(counts.values()),"operations",counts,"nonnull",non_null)

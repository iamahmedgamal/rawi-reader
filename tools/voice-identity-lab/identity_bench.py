"""Public synthetic demo/preset identity screening. No model mutation, audio export or cloning."""
import argparse,hashlib,json,math,os,resource,time
from pathlib import Path
import numpy as np
from scipy.io import wavfile
from scipy.signal import resample_poly
import sherpa_onnx

ARCHIVE_SHA="82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427"
FILES={
"duration_predictor.int8.onnx":"c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db",
"text_encoder.int8.onnx":"c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff",
"tts.json":"42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09",
"unicode_indexer.bin":"8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30",
"vector_estimator.int8.onnx":"20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd",
"vocoder.int8.onnx":"e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152",
"voice.bin":"67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8"}
VERIFY_SHA="c4947caf150b8502fdd75bbe4089b971ab1ec42e90ee3ba547faca2cde44d9ee"
SAMPLES={"female-1.wav":"6391fffd5da29938ed59b6a3c1e057559b67d1914e9661e8e3f7329c261977d1","female-4.wav":"435302dd29b0416935362c5fc43ab9eeb9a7f0820d6604bf5b9538ead8a953e6","male-1.wav":"1faf12a2204065e957b586b92441f69f9d041a09fe78aa01904f2e6cd11c6717","male-4.wav":"7e3dcb1fdcbb50c3de16c226d3cd5cb223f8f1710ccaf9936cc78fc95210624c"}
UTTERANCES={
"ar":["في صباح هادئ، فتحت مريم النافذة، ثم بدأت القراءة.","وصل عمر إلى المكتبة، وحمل كتابه إلى النافذة المطلة على الحديقة."],
"en":["On a quiet morning, Mary opened the window and began to read.","Omar arrived at the library and carried his book to the window overlooking the garden."]}
def sha(p):
    with p.open("rb") as f:return hashlib.file_digest(f,"sha256").hexdigest()
def check(p,h):
    if sha(p)!=h:raise ValueError(f"checksum mismatch {p.name}")
def norm16(y,sr):
    if np.issubdtype(y.dtype,np.integer):y=y.astype(np.float32)/max(abs(np.iinfo(y.dtype).min),np.iinfo(y.dtype).max)
    else:y=y.astype(np.float32)
    if y.ndim>1:y=y.mean(axis=1)
    g=math.gcd(sr,16000)
    y=resample_poly(y,16000//g,sr//g).astype(np.float32)
    # only leading/trailing silence, not utterance-internal pauses; fixed common level relative cutoff
    frame=160; rms=np.sqrt(np.mean(y[:len(y)//frame*frame].reshape(-1,frame)**2,axis=1))
    good=np.flatnonzero(rms>max(float(rms.max())*.01,1e-5))
    if len(good): y=y[max(0,(good[0]-5)*frame):min(len(y),(good[-1]+6)*frame)]
    return y
def cosine(a,b):return float(np.dot(a,b))
def summary(xs):return {"mean":round(float(np.mean(xs)),6),"min":round(float(np.min(xs)),6),"max":round(float(np.max(xs)),6)}
def main():
    p=argparse.ArgumentParser();p.add_argument("--root",required=True,type=Path);p.add_argument("--result",required=True,type=Path);a=p.parse_args();root=a.root
    check(root/"supertonic3.tar.bz2",ARCHIVE_SHA);check(root/"eres2net.onnx",VERIFY_SHA)
    modeldir=root/"supertonic3"
    for f,h in FILES.items():check(modeldir/f,h)
    for f,h in SAMPLES.items():check(root/"samples"/f,h)
    m=lambda f:str(modeldir/f)
    sc=sherpa_onnx.OfflineTtsSupertonicModelConfig(m("duration_predictor.int8.onnx"),m("text_encoder.int8.onnx"),m("vector_estimator.int8.onnx"),m("vocoder.int8.onnx"),m("tts.json"),m("unicode_indexer.bin"),m("voice.bin"))
    engine=sherpa_onnx.OfflineTts(sherpa_onnx.OfflineTtsConfig(sherpa_onnx.OfflineTtsModelConfig(supertonic=sc,num_threads=1)))
    emb=sherpa_onnx.SpeakerEmbeddingExtractor(sherpa_onnx.SpeakerEmbeddingExtractorConfig(model=str(root/"eres2net.onnx"),num_threads=1))
    assert engine.num_speakers==10 and engine.sample_rate==44100
    def embedding(y,sr):
        y=norm16(y,sr)
        st=emb.create_stream()
        st.accept_waveform(16000,y)
        st.input_finished()
        if not emb.is_ready(st):raise RuntimeError("speaker model not ready")
        v=np.asarray(emb.compute(st),dtype=np.float64)
        assert v.size==emb.dim and np.isfinite(v).all() and np.linalg.norm(v)>0
        return v/np.linalg.norm(v)
    demo={}
    for f in SAMPLES:
        sr,y=wavfile.read(root/"samples"/f);demo[f]=embedding(y,sr)
    voices={}; rows=[]
    for sid in range(10):
        name=("F"+str(sid+1)) if sid<5 else ("M"+str(sid-4));speakers={}
        for lang,lines in UTTERANCES.items():
            speakers[lang]=[]
            for i,line in enumerate(lines):
                cfg=sherpa_onnx.GenerationConfig();cfg.sid=sid;cfg.speed=1.;cfg.num_steps=6;cfg.extra={"lang":lang}
                t=time.monotonic();audio=engine.generate(line,cfg);elapsed=time.monotonic()-t
                y=np.asarray(audio.samples,dtype=np.float32);assert len(y)>0 and np.isfinite(y).all() and audio.sample_rate==44100
                speakers[lang].append(embedding(y,audio.sample_rate))
                rows.append(dict(preset=name,language=lang,utterance=i,seconds=round(len(y)/audio.sample_rate,5),compute_seconds=round(elapsed,5),rtf=round(elapsed/(len(y)/audio.sample_rate),5),clipped=int(np.sum(np.abs(y)>=1)),peak=round(float(np.max(np.abs(y))),6)))
                print(name,lang,i,rows[-1]["rtf"],flush=True)
        voices[name]=speakers
    same=[];different=[];mapping={}
    for name,v in voices.items():
        same.extend(cosine(x,y) for x in v["ar"] for y in v["en"])
        for name2,z in voices.items():
            if name!=name2:different.extend(cosine(x,y) for x in v["ar"] for y in z["en"])
        mapping[name]={"same_ar_en":summary([cosine(x,y) for x in v["ar"] for y in v["en"]])}
        for g in ("female","male"):
            by_lang={}
            for lang,xs in v.items():
                by_lang[lang]=summary([cosine(x,demo[g+"-"+n+".wav"]) for x in xs for n in ("1","4")])
            mapping[name][g]=by_lang
    result={"purpose":"private speaker-embedding screen; not speaker identity, pronunciation, MOS, or release proof","archive_sha256":ARCHIVE_SHA,"speaker_verifier_sha256":VERIFY_SHA,"demo_source_revision":"608ae27657690b44f18559a44f68b743e7c5604e","demo_sample_sha256":SAMPLES,"embedding_dimension":emb.dim,"runtime":"sherpa-onnx 2.0.4 CPU 1 thread","peak_process_rss_mib":round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss/1024,1),"synthetic_sentences":UTTERANCES,"same_preset_ar_en":summary(same),"different_preset_ar_en":summary(different),"egyptian_demo_same_female":cosine(demo["female-1.wav"],demo["female-4.wav"]),"egyptian_demo_same_male":cosine(demo["male-1.wav"],demo["male-4.wav"]),"egyptian_demo_different":summary([cosine(demo["female-"+i+".wav"],demo["male-"+j+".wav"]) for i in ("1","4") for j in ("1","4")]),"per_preset":mapping,"synthesis":rows}
    a.result.write_text(json.dumps(result,ensure_ascii=False,indent=2));print("saved",a.result,flush=True)
if __name__=="__main__":main()

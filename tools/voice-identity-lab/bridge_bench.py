"""Bounded synthetic-only EGY → official preset voice-conversion screening, no audio export."""
import argparse, gc, hashlib, json, math, os, re, resource, time, unicodedata
from pathlib import Path
import numpy as np
from scipy.io import wavfile
from scipy.signal import resample_poly
import onnxruntime as ort
import sherpa_onnx as so
import identity_bench as pins

VC_SHA={"converter.onnx":"17c254cb33ca437f192d80e3bdc9cfdde39620aeb995a472345352e393955b64","ref_encoder.onnx":"2e8b8b34c880b6f5759b31e7a8ee4ac0a5eeeca2362ec5d1270c10793703ad02"}
ASR_SHA={"tiny-tokens.txt":"b34b360dbb493e781e479794586d661700670d65564001f23024971d1f2fa126","tiny-encoder.int8.onnx":"d24fb083ae3b1041fc24e97971d60e280c9342201fbb67b0ab428a8b4a51a434","tiny-decoder.int8.onnx":"d2fece8dd42771f1df975c6c0445770d0c292bf7547c2cae04a6c0cc57540925"}
EGY_TEXTS={"1":"أهلا بيك! الـ order بتاعك اتأكد، وهتوصلك رسالة على WhatsApp فيها الـ tracking number.","4":"صباح الخير يا جماعة، الجو النهارده حر شوية، والحرارة هتنزل بالليل مع شوية هوا خفيف."}
def memory_ok():
    try:
        mem=next(x.split()[1] for x in Path("/proc/meminfo").read_text().splitlines() if x.startswith("MemAvailable:"))
        if int(mem)<2_097_152:raise RuntimeError("stop for shared Android build memory budget")
    except FileNotFoundError:pass
def linear(y,sr,target=22050):
    if np.issubdtype(y.dtype,np.integer):y=y.astype(np.float32)/max(abs(np.iinfo(y.dtype).min),np.iinfo(y.dtype).max)
    if y.ndim>1:y=y.mean(axis=1)
    g=math.gcd(sr,target)
    return resample_poly(y,target//g,sr//g).astype(np.float32)
def spectrum(y):
    p=np.pad(y,(384,384),mode="reflect")
    frames=np.lib.stride_tricks.sliding_window_view(p,1024)[::256]
    window=np.hanning(1025)[:-1].astype(np.float32)
    spec=np.sqrt(np.abs(np.fft.rfft(frames*window,axis=1))**2+1e-6).astype(np.float32)
    return spec[None,:,:]
def dist(a,b):
    old=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        new=[i]
        for j,y in enumerate(b,1):new.append(min(new[-1]+1,old[j]+1,old[j-1]+(x!=y)))
        old=new
    return old[-1]
def normalized(s):
    s=''.join(c for c in unicodedata.normalize("NFKC",s.lower()) if not unicodedata.combining(c))
    s=s.translate(str.maketrans("أإآىةـ","ااايه "))
    return " ".join(re.findall(r"\w+",s))
def rates(a,b):
    a,b=normalized(a),normalized(b)
    ac,bc=a.replace(" ",""),b.replace(" ","")
    return {"wer":round(dist(a.split(),b.split())/max(1,len(a.split())),4),"cer":round(dist(ac,bc)/max(1,len(ac)),4)}
def stats(x,sr):
    return {"seconds":round(len(x)/sr,5),"peak":round(float(np.max(np.abs(x))),6),"rms":round(float(np.sqrt(np.mean(x*x))),6),"clipped":int(np.sum(np.abs(x)>=1))}
def main():
    p=argparse.ArgumentParser();p.add_argument("--root",required=True,type=Path);p.add_argument("--result",required=True,type=Path);p.add_argument("--skip-asr",action="store_true");p.add_argument("--focused",action="store_true",help="2 female EGY demos only, increased ASR token budget");a=p.parse_args();root=a.root
    vcdir=root/"conversion";modeldir=root/"supertonic3"
    for f,h in VC_SHA.items():pins.check(vcdir/f,h)
    for f,h in pins.FILES.items():pins.check(modeldir/f,h)
    pins.check(root/"eres2net.onnx",pins.VERIFY_SHA)
    for f,h in pins.SAMPLES.items():pins.check(root/"samples"/f,h)
    memory_ok()
    op=ort.SessionOptions();op.intra_op_num_threads=1;op.inter_op_num_threads=1
    op.execution_mode=ort.ExecutionMode.ORT_SEQUENTIAL
    ref=ort.InferenceSession(str(vcdir/"ref_encoder.onnx"),op,providers=["CPUExecutionProvider"])
    cv=ort.InferenceSession(str(vcdir/"converter.onnx"),op,providers=["CPUExecutionProvider"])
    m=lambda f:str(modeldir/f)
    sc=so.OfflineTtsSupertonicModelConfig(m("duration_predictor.int8.onnx"),m("text_encoder.int8.onnx"),m("vector_estimator.int8.onnx"),m("vocoder.int8.onnx"),m("tts.json"),m("unicode_indexer.bin"),m("voice.bin"))
    tts=so.OfflineTts(so.OfflineTtsConfig(so.OfflineTtsModelConfig(supertonic=sc,num_threads=1)))
    emb=so.SpeakerEmbeddingExtractor(so.SpeakerEmbeddingExtractorConfig(model=str(root/"eres2net.onnx"),num_threads=1))
    def speaker(y,sr):
        st=emb.create_stream();st.accept_waveform(16000,pins.norm16(y,sr));st.input_finished()
        assert emb.is_ready(st)
        v=np.asarray(emb.compute(st),np.float64);assert np.isfinite(v).all() and np.linalg.norm(v)>0
        return v/np.linalg.norm(v)
    def tone(y):return ref.run(None,{"spec":spectrum(y)})[0].reshape(1,256,1)
    targets={};controls={}
    for name,sid in ((("female",1),) if a.focused else (("female",1),("male",8))):
        target=[];target_tones=[]
        for lang in ("ar","en"):
            # Different reference from the control sentence (first reference, second control).
            for idx,txt in enumerate(pins.UTTERANCES[lang][:1] if a.focused else pins.UTTERANCES[lang]):
                cfg=so.GenerationConfig();cfg.sid=sid;cfg.speed=1.;cfg.num_steps=6;cfg.extra={"lang":lang}
                aud=tts.generate(txt,cfg);y=np.asarray(aud.samples,np.float32)
                assert len(y)>0 and np.isfinite(y).all() and aud.sample_rate==44100
                if idx==0:
                    target.append(speaker(y,44100));target_tones.append(tone(linear(y,44100)))
                elif name=="female": controls[lang]=(y,44100,txt)
        targets[name]=(target,np.mean(target_tones,axis=0).astype(np.float32))
    del tts;gc.collect()
    result={"decision":"research only; no release evidence or real-person clone","model_sha":VC_SHA,"source_demo_sha":pins.SAMPLES,"target_roles":{"female":"F2","male":"M4"},"target_reference":"two synthetic official preset references per role (AR + EN), averaged OpenVoice tone embedding; no reference WAV export","seed":0,"runtime":"ORT1.23.2 and sherpa2.0.4 CPU single thread","rows":[]}
    audio={}
    def measure(label,y,sr,name,lang,text):
        memory_ok()
        start= time.monotonic()
        src=linear(y,sr);spec=spectrum(src)
        original=speaker(src,22050)
        target_emb,tgt=targets[name]
        # Same source tone encoder, seeded standard Gaussian noise; graph applies tau=0.3.
        noise=np.random.default_rng(0).standard_normal((1,192,spec.shape[1]),dtype=np.float32)
        out=cv.run(None,{"spec":spec.transpose(0,2,1),"noise":noise,"src_se":tone(src),"tgt_se":tgt})[0].reshape(-1)
        elapsed=time.monotonic()-start
        assert np.isfinite(out).all() and np.max(np.abs(out))>0
        new=speaker(out,22050)
        p0=[float(original@v) for v in target_emb];p1=[float(new@v) for v in target_emb]
        row={"label":label,"language":lang,"target":name,"source":stats(src,22050),"converted":stats(out,22050),"conversion_seconds":round(elapsed,5),"rtf":round(elapsed/(len(src)/22050),5),"source_target_cos_ar_en":p0,"converted_target_cos_ar_en":p1,"duration_delta_ms":round((len(out)-len(src))/22050*1000,2)}
        result["rows"].append(row);audio[label]=(src,out,text,lang)
        print(label, "cos", [round(x,3) for x in p0], [round(x,3) for x in p1], "rtf", row["rtf"],flush=True)
        a.result.write_text(json.dumps(result,ensure_ascii=False,indent=2))
    for name in (("female",) if a.focused else ("female","male")):
        for n in ("1","4"):
            f=name+"-"+n;sr,y=wavfile.read(root/"samples"/(f+".wav"))
            measure(f,y,sr,name,"ar",EGY_TEXTS[n])
    for lang,(y,sr,text) in controls.items():measure("same-target-control-"+lang,y,sr,"female",lang,text)
    result["conversion_peak_rss_mib"]=round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss/1024,1)
    a.result.write_text(json.dumps(result,ensure_ascii=False,indent=2));del cv,ref,emb;gc.collect()
    if not a.skip_asr:
        asrdir=vcdir/"asr"
        for f,h in ASR_SHA.items():pins.check(asrdir/f,h)
        result["asr_sha"]={**ASR_SHA,"tiny-tokens.txt":pins.sha(asrdir/"tiny-tokens.txt")}
        result["asr_warning"]="Whisper Tiny provides noisy paired transcription only, not native quality or word-preservation proof. Arabic forced language, task transcribe; mixed Latin may be transliterated or omitted."
        result["asr_token_budget"]=16 if a.focused else 6
        for lang in (("ar",) if a.focused else ("ar","en")):
            memory_ok()
            recognizer=so.OfflineRecognizer.from_whisper(str(asrdir/"tiny-encoder.int8.onnx"),str(asrdir/"tiny-decoder.int8.onnx"),str(asrdir/"tiny-tokens.txt"),language=lang,task="transcribe",num_threads=1)
            def decode(y):
                st=recognizer.create_stream()
                if a.focused: st.set_option("max_tokens_per_second","16")
                st.accept_waveform(16000,pins.norm16(y,22050));recognizer.decode_stream(st);return st.result.text
            for label,(src,out,txt,l) in audio.items():
                if l!=lang:continue
                memory_ok()
                before=decode(src);after=decode(out)
                row=next(r for r in result["rows"] if r["label"]==label)
                row["asr"]={"before":before,"after":after,"expected_before":rates(txt,before),"expected_after":rates(txt,after),"paired_before_after":rates(before,after)}
                print(label,"paired",row["asr"]["paired_before_after"],flush=True)
                a.result.write_text(json.dumps(result,ensure_ascii=False,indent=2))
            del recognizer;gc.collect()
    result["peak_rss_mib"]=round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss/1024,1)
    a.result.write_text(json.dumps(result,ensure_ascii=False,indent=2))
    print("saved numeric result; no audio files",flush=True)
if __name__=="__main__":main()

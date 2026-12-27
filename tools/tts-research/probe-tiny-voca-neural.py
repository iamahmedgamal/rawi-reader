import os,sys,importlib.util,time,resource,wave,json,pathlib,hashlib
import numpy as np
import onnxruntime as ort
root=pathlib.Path.cwd(); os.environ['ARZ_ESPEAK_ROOT']=str(root/'espeak-arz/build');os.environ['DIZIONE_DATA']=str(root/'phonemizer')
sys.path.insert(0,str(root/'code'))
spec=importlib.util.spec_from_file_location('pinned_tiny_voca_text',root/'code/tiny_voca/text.py'); text=importlib.util.module_from_spec(spec);sys.modules[spec.name]=text;spec.loader.exec_module(text)
opts=ort.SessionOptions();opts.intra_op_num_threads=1;opts.inter_op_num_threads=1
start=time.perf_counter();sess=ort.InferenceSession(str(root/'model.onnx'),sess_options=opts,providers=['CPUExecutionProvider']);cold=time.perf_counter()-start
samples={
'egy-neutral':'النهارده صحيت بدري وفتحت الشباك، لقيت الشارع هادي والجو حلو أوي.',
'egy-question':'إنت نسيت الكتاب عندي ولا هتيجي تاخده بكرة؟ استنى شوية، أنا راجع دلوقتي!',
'mixed':'عندي meeting بكرة الساعة 10، وعايز أراجع الـ presentation قبل ما أبعت الـ email.',
'msa-challenge':'في صباح يوم جديد، استيقظ الطفل على صوت المطر المتساقط فوق نافذة غرفته.',
'english-challenge':'The quiet library opens at eight, and a new chapter is waiting for us.'}
out=root.parent/'audio-probe';out.mkdir(exist_ok=True)
results=[]
for label,sentence in samples.items():
 for voice in (0,1):
  t=time.perf_counter(); p=text.phonemize(sentence); prep=time.perf_counter()-t
  if len(p.ids)>150:raise ValueError('probe too long')
  x={'tokens':np.array([p.ids],np.int64),'stress':np.array([p.stress],np.int64),'voice':np.array([voice],np.int64),'speed':np.array([1.],np.float32)}
  t=time.perf_counter();audio,dur=sess.run(None,x);infer=time.perf_counter()-t
  a=audio.reshape(-1); assert np.isfinite(a).all() and a.size>0; peak=float(np.max(np.abs(a))); assert peak>0.001
  if peak>.99:a=a*(.99/peak)
  file=out/f'{label}-{["male","female"][voice]}.wav';pcm=(a*32767).astype('<i2')
  with wave.open(str(file),'wb') as f:f.setnchannels(1);f.setsampwidth(2);f.setframerate(24000);f.writeframes(pcm.tobytes())
  length=len(a)/24000
  record={'sample':label,'speaker':['arzcs_male','arzcs_female'][voice],'text':sentence,'tokens':len(p.ids),'unknown':list(p.unknown),'audio_sec':round(length,4),'g2p_sec':round(prep,4),'inference_sec':round(infer,4),'rtf_total':round((prep+infer)/length,5),'peak_before':round(peak,5),'duration_frames':int(dur.sum()),'sha256':hashlib.sha256(file.read_bytes()).hexdigest()}
  assert int(dur.sum())*256==len(a); results.append(record); print(json.dumps(record,ensure_ascii=False),flush=True)
meta={'model_revision':'608ae27657690b44f18559a44f68b743e7c5604e','model_sha256':hashlib.sha256((root/'model.onnx').read_bytes()).hexdigest(),'sample_rate':24000,'onnxruntime':ort.__version__,'providers':sess.get_providers(),'threads':1,'session_load_sec':round(cold,4),'max_rss_kib':resource.getrusage(resource.RUSAGE_SELF).ru_maxrss,'frontend_fingerprint':text.frontend_fingerprint(),'results':results}
(out/'measurements.json').write_text(json.dumps(meta,indent=2,ensure_ascii=False)+'\n'); print('SUMMARY',json.dumps({k:v for k,v in meta.items() if k!='results'}),flush=True)

"""Fail-closed evidence screening; requires independent native listening and ASR controls."""
import argparse, json, math, pathlib, re, unicodedata, wave
from runner import HERE, checked_rel, digest, inspect_wav, read_json

def tokens(text):
    s=unicodedata.normalize('NFKC',text).casefold().replace('ـ','')
    s=''.join(c for c in s if not unicodedata.combining(c))
    return re.findall(r'[^\W_]+',s,re.UNICODE)

def edits(a,b):
    row=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        new=[i]
        for j,y in enumerate(b,1):new.append(min(row[j]+1,new[-1]+1,row[j-1]+(x!=y)))
        row=new
    return row[-1]

def rate(a,b):
    aa,bb=tokens(a),tokens(b)
    if not aa:return None
    return edits(aa,bb)/len(aa)

def p95(values):
    return sorted(values)[math.ceil(.95*len(values))-1] if values else None

def screen(run_dir,observations,control_dir):
    prompts=read_json(HERE/'prompts.json');expected={x['id']:x for x in prompts}
    result=read_json(run_dir/'run.json');issues=list(result.get('issues',[]));metrics={}
    def req(ok,msg):
        if not ok:issues.append(msg)
    req(result.get('fixture_only') is False,'fixture cannot establish speech quality')
    req(result.get('offline_namespace_verified') is True,'network namespace not verified')
    candidate=result.get('candidate',{})
    req(bool(candidate.get('voice_rights_evidence')),'voice rights not documented')
    raw=result.get('samples',[]);byid={s['id']:s for s in raw}
    req(len(raw)==len(byid)==len(expected) and set(byid)==set(expected),'missing/duplicate/unexpected prompts')
    req(len({x.get('sha256') for x in raw})==len(raw),'duplicate wave output')
    req(bool(observations.get('listener_protocol')),'native/blind listener protocol missing')
    req(bool(observations.get('asr_revision')),'independent ASR revision missing')
    req(bool(observations.get('asr_runtime')),'independent ASR runtime missing')
    req(observations.get('same_narrator_blind_pass') is True,'shared narrator identity not independently established')
    obs=observations.get('samples',{});controls=observations.get('controls',{})
    for register in ('egy','msa','en'):
        control=controls.get(register,{})
        try:
            path=checked_rel(control_dir.resolve(),control['path'])
            wav=inspect_wav(path)
            control_ok=(wav['sha256']==control.get('sha256') and wav['screen_wave_ok']
                        and len(tokens(control['expected']))>=8 and bool(tokens(control['transcript']))
                        and bool(control.get('rights_evidence')) and bool(control.get('provenance'))
                        and rate(control['expected'],control['transcript'])<=.12)
        except (KeyError,ValueError,OSError,EOFError,TypeError,wave.Error):control_ok=False
        req(control_ok,register+' ASR control not calibrated or unverified')
        n=0;errors=0
        for id,p in expected.items():
            if p['register']!=register:continue
            v=byid.get(id,{});o=obs.get(id,{})
            if v.get('text')!=p['text'] or v.get('register')!=register or v.get('style')!=p['style']:
                req(False,id+' wrong target prompt');continue
            req(v.get('voice_id')==candidate.get('voice_id') and v.get('seed')==318,id+' voice/seed changed')
            wav_ok=False
            try:
                w=inspect_wav(run_dir/(id+'.wav'))
                wav_ok=w['sha256']==v.get('sha256')==o.get('sha256') and w['screen_wave_ok']
                req(wav_ok,id+' WAV evidence mismatch/silence')
            except (OSError,ValueError,EOFError,RuntimeError,wave.Error):req(False,id+' invalid WAV')
            req(o.get('native_listener_pass') is True,id+' native pronunciation/fluency not accepted')
            req(o.get('critical_facts_preserved') is True,id+' words/numbers/entities not accepted')
            if p['style']!='neutral':req(o.get('expressive_reading_pass') is True,id+' expression not accepted')
            if control_ok and wav_ok and o.get('sha256')==v.get('sha256') and isinstance(o.get('transcript'),str) and tokens(o['transcript']):
                a=tokens(p['text']);b=tokens(o['transcript']);n+=len(a);errors+=edits(a,b)
            else:req(False,id+' calibrated ASR transcript missing')
        total=sum(len(tokens(x['text'])) for x in prompts if x['register']==register)
        metrics[register]={'control_calibrated':control_ok,'screen_wer':errors/n if control_ok and n==total else None,'words':n}
        if control_ok and n==total:req(errors/n<=.12,register+' provisional ASR screen exceeds 12%')
    times=[s.get('rtf') for s in raw]
    progress=[s.get('first_wav_progress_s') for s in raw]
    valid=lambda a: bool(a) and all(isinstance(x,(int,float)) and not isinstance(x,bool) and math.isfinite(x) and x>=0 for x in a)
    metrics['desktop_rtf_p95']=p95(times) if valid(times) else None
    metrics['first_file_progress_p95_s']=p95(progress) if valid(progress) else None
    metrics['sampled_peak_tree_rss_bytes']=result.get('peak_sampled_tree_rss_bytes')
    metrics['sampled_peak_root_rss_bytes']=result.get('peak_sampled_root_rss_bytes')
    metrics['inventoried_asset_bytes']=result.get('asset_bytes')
    req(valid(times),'missing timing evidence');req(valid(progress),'missing WAV progress timing')
    req(isinstance(result.get('peak_sampled_tree_rss_bytes'),int) and result['peak_sampled_tree_rss_bytes']>0,'RSS measurement unknown')
    # Desktop teacher screening is not mobile acceptance. Leave actual device benchmarks as a separate required gate.
    return {'status':'HOLD' if issues else 'ELIGIBLE_FOR_MOBILE_REVIEW_ONLY','issues':issues,'metrics':metrics,
            'release_ready':False,'mobile_evidence':'NOT MEASURED'}

if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--run',type=pathlib.Path,required=True);p.add_argument('--observations',type=pathlib.Path,required=True)
    p.add_argument('--control-dir',type=pathlib.Path,required=True);a=p.parse_args()
    print(json.dumps(screen(a.run,read_json(a.observations),a.control_dir),ensure_ascii=False,indent=2))

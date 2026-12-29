"""Run a reviewed local TTS adapter in a new Linux network namespace. No inference model included."""
import argparse, hashlib, json, math, os, pathlib, platform, queue, shutil, struct, subprocess, sys, threading, time, wave
HERE = pathlib.Path(__file__).resolve().parent
MAX_WAV = 4 * 1024 * 1024
MAX_ASSETS = 3_000_000_000  # bounded desktop evaluation, not the mobile release budget

def digest(path):
    h = hashlib.sha256()
    with path.open('rb') as f:
        for chunk in iter(lambda:f.read(1024*1024), b''): h.update(chunk)
    return h.hexdigest()

def read_json(p): return json.loads(p.read_text(encoding='utf-8'))

def checked_rel(root, rel):
    p=pathlib.PurePosixPath(rel)
    if p.is_absolute() or not p.parts or '\\' in rel or '..' in p.parts:
        raise ValueError('invalid relative asset path')
    q=root.joinpath(*p.parts)
    if q.is_symlink() or not q.is_file() or root not in q.resolve().parents:
        raise ValueError('asset missing or escapes bundle')
    return q

def verify_manifest(root, m):
    for k in ('model','revision','voice_id','model_license','voice_rights_evidence','adapter'):
        if not isinstance(m.get(k),str) or not m[k].strip(): raise ValueError('missing manifest '+k)
    if m.get('authorized_synthetic_or_consented_voice') is not True: raise ValueError('voice authorization missing')
    if root.is_symlink() or not root.is_dir(): raise ValueError('invalid local model directory')
    root=root.resolve()
    total=0; actual={}
    for q in root.rglob('*'):
        if q.is_symlink(): raise ValueError('symlink in asset directory')
        if q.is_file():
            actual[q.relative_to(root).as_posix()]=q
            total+=q.stat().st_size
            if total>MAX_ASSETS: raise ValueError('asset budget exceeded')
    items=m.get('assets')
    if not isinstance(items,list): raise ValueError('missing asset list')
    declared={}
    for x in items:
        name=x['path']; q=checked_rel(root,name)
        if name in declared: raise ValueError('duplicate asset')
        if q.stat().st_size!=x.get('bytes') or digest(q)!=x.get('sha256'):
            raise ValueError('asset size/hash mismatch: '+name)
        declared[name]=q
    if set(declared)!=set(actual): raise ValueError('unlisted dependency or missing declared asset')
    if m['adapter'] not in declared or not m['adapter'].endswith('.py'): raise ValueError('adapter must be inventoried local Python')
    return {'bytes':total,'assets':len(actual),'adapter':str(declared[m['adapter']])}

def inspect_wav(p):
    if p.is_symlink() or not p.is_file() or p.stat().st_size>MAX_WAV: raise ValueError('missing/oversize/linked WAV')
    with wave.open(str(p),'rb') as w:
        if w.getnchannels()!=1 or w.getsampwidth()!=2 or w.getcomptype()!='NONE' or not 16000<=w.getframerate()<=48000:
            raise ValueError('requires mono PCM16 WAV 16–48kHz')
        frames=w.getnframes(); sr=w.getframerate()
        if not .30<=frames/sr<=30: raise ValueError('duration outside bounded sentence window')
        raw=w.readframes(frames)
        if len(raw)!=frames*2: raise ValueError('truncated WAV')
    n=frames; ss=nonzero=clip=0
    for (v,) in struct.iter_unpack('<h',raw):
        ss+=v*v
        nonzero+=abs(v)>64
        clip+=abs(v)>=32760
    return {'sha256':digest(p),'bytes':p.stat().st_size,'seconds':n/sr,'sample_rate':sr,
            'rms_dbfs':20*math.log10(max(1e-12, math.sqrt(ss/n)/32768)),
            'non_silent_fraction':nonzero/n,'clipped_fraction':clip/n,
            'screen_wave_ok':nonzero/n>=.05 and clip/n<=.001}

def process_rss(pid):
    try:
        line=next(l for l in pathlib.Path(f'/proc/{pid}/status').read_text().splitlines() if l.startswith('VmRSS:'))
        return int(line.split()[1])*1024
    except (OSError,ValueError,StopIteration):return None

def tree_rss(pid):
    """Linux /proc for adapter and its children only. Missing sampling means unknown, not zero."""
    seen=set(); stack=[pid]; total=0
    try:
        while stack:
            x=stack.pop()
            if x in seen:continue
            seen.add(x)
            status=pathlib.Path(f'/proc/{x}/status').read_text()
            line=next((l for l in status.splitlines() if l.startswith('VmRSS:')),None)
            if line is None:return None
            total+=int(line.split()[1])*1024
            for task in pathlib.Path(f'/proc/{x}/task').iterdir():
                children=(task/'children').read_text()
                stack.extend(map(int,children.split()))
        return total
    except (OSError,ValueError):return None

class RunError(RuntimeError): pass

class Adapter:
    def __init__(self, root, adapter, stderr, timeout):
        if platform.system()!='Linux' or not shutil.which('unshare'):raise RunError('no enforceable Linux network isolation; do not run')
        self.timeout=timeout; self.q=queue.Queue(); self.peak=0; self.root_peak=0; self.stop=threading.Event()
        # Keep only process execution essentials, not API keys or tokens.
        env={k:os.environ[k] for k in ('PATH','SYSTEMROOT','TMP','TEMP','LANG','LC_ALL','LD_LIBRARY_PATH') if k in os.environ}
        env.update(PYTHONUTF8='1',HF_HUB_OFFLINE='1',TRANSFORMERS_OFFLINE='1',OMP_NUM_THREADS='2',MKL_NUM_THREADS='2',TOKENIZERS_PARALLELISM='false')
        # Verify only loopback exists inside the fresh namespace, without making external requests.
        parent_ns=os.readlink('/proc/self/ns/net')
        wrapper="import os,sys,json; ns=os.readlink('/proc/self/ns/net'); n=[line.split(':',1)[0].strip() for line in open('/proc/net/dev') if ':' in line]; assert ns!=sys.argv[2] and all(x=='lo' for x in n), (ns,n); print(json.dumps({'network_namespace':ns,'interfaces':n}),flush=True); os.execv(sys.executable,[sys.executable,'-I',sys.argv[1]])"
        self.err=stderr.open('wb')
        self.p=subprocess.Popen(['unshare','-Urn','--',sys.executable,'-I','-c',wrapper,adapter,parent_ns],cwd=root,env=env,
            stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=self.err,text=True,encoding='utf-8',bufsize=1,start_new_session=True)
        def read():
            for line in self.p.stdout:self.q.put(line)
            self.q.put(None)
        def rss():
            while not self.stop.wait(.025):
                r=process_rss(self.p.pid)
                if r is not None:self.root_peak=max(self.root_peak,r)
                v=tree_rss(self.p.pid)
                if v is not None:self.peak=max(self.peak,v)
        self.reader=threading.Thread(target=read,daemon=True);self.reader.start()
        self.sampler=threading.Thread(target=rss,daemon=True);self.sampler.start()
        try:
            isolated=self.recv()
            if not str(isolated.get('network_namespace','')).startswith('net:[') or isolated['network_namespace']==parent_ns or set(isolated.get('interfaces',[]))-{'lo'}:raise RunError('network isolation not verified')
            self.network_namespace=isolated
            self.ready=self.recv()
            if self.ready.get('type')!='ready':raise RunError('adapter missing ready handshake')
        except Exception:
            self.close();raise
    def recv(self):
        try: line=self.q.get(timeout=self.timeout)
        except queue.Empty:raise RunError('adapter timed out')
        if line is None:raise RunError('adapter exited')
        if len(line)>200000:raise RunError('oversized adapter response')
        v=json.loads(line)
        if not isinstance(v,dict):raise RunError('invalid adapter response')
        return v
    def render(self, req, out):
        start=time.monotonic()
        self.p.stdin.write(json.dumps(req,ensure_ascii=False)+'\n');self.p.stdin.flush()
        first=None
        while True:
            elapsed=time.monotonic()-start
            if elapsed>self.timeout:raise RunError('sentence timeout')
            try:
                if first is None and out.is_file() and not out.is_symlink() and out.stat().st_size>44:first=elapsed
                line=self.q.get(timeout=.02)
            except queue.Empty:continue
            if line is None:raise RunError('adapter exited mid-sentence')
            if len(line)>200000:raise RunError('oversized adapter response')
            v=json.loads(line)
            if v.get('type')!='done' or v.get('id')!=req['id'] or v.get('voice_id')!=req['voice_id']:
                raise RunError('wrong adapter response/id/voice')
            duration=time.monotonic()-start
            if first is None and out.is_file() and not out.is_symlink() and out.stat().st_size>44:first=duration
            return duration,first
    def close(self):
        self.stop.set()
        if self.p.poll() is None:
            try:self.p.stdin.close();self.p.wait(timeout=1)
            except (OSError,subprocess.TimeoutExpired):
                import signal
                os.killpg(self.p.pid,signal.SIGKILL);self.p.wait(timeout=5)
        self.sampler.join(timeout=1)
        self.reader.join(timeout=1)
        self.p.stdin.close();self.p.stdout.close();self.err.close()

def run(root,manifest,out,timeout=30):
    if root.is_symlink():raise ValueError('linked bundle root is not allowed')
    root=root.resolve();out=out.resolve()
    if root==out or root in out.parents:raise ValueError('outputs cannot enter the model bundle')
    if out.exists():raise ValueError('fresh output directory required')
    asset_info=verify_manifest(root,manifest)
    out.mkdir(parents=True)
    prompts=read_json(HERE/'prompts.json')
    result={'schema':1,'candidate':{k:manifest[k] for k in ('model','revision','voice_id','model_license','voice_rights_evidence')},
            'asset_bytes':asset_info['bytes'],'assets':asset_info['assets'],'platform':platform.platform(),
            'offline_namespace_verified':False,'samples':[],'issues':[],'fixture_only':manifest.get('fixture_only') is True}
    start=time.monotonic();a=None
    try:
        a=Adapter(root,asset_info['adapter'],out/'adapter.stderr.log',timeout)
        result['offline_namespace_verified']=True
        result['network_isolation']=a.network_namespace
        result['cold_ready_s']=time.monotonic()-start
        if a.ready.get('voice_id')!=manifest['voice_id'] or a.ready.get('revision')!=manifest['revision']:
            raise RunError('adapter handshake does not match manifest')
        for item in prompts:
            if time.monotonic()-start >= 180: raise RunError("total runtime budget exhausted")
            a.timeout=max(.1,min(timeout,180-(time.monotonic()-start)))
            dest=out/(item['id']+'.wav')
            req={**item,'voice_id':manifest['voice_id'],'seed':318,'wav_path':str(dest)}
            t,first=a.render(req,dest)
            meta=inspect_wav(dest)
            result['samples'].append({**item,**meta,'voice_id':manifest['voice_id'],'seed':318,
                'wall_s':t,'rtf':t/meta['seconds'],'first_wav_progress_s':first})
    except (RunError,ValueError,OSError,RuntimeError,wave.Error,EOFError) as e:result['issues'].append(str(e))
    finally:
        if a:
            a.close()
            result['peak_sampled_tree_rss_bytes']=a.peak or None
            result['peak_sampled_root_rss_bytes']=a.root_peak or None
    try: verify_manifest(root,manifest)
    except (ValueError,OSError) as e:result['issues'].append('bundle changed during run: '+str(e))
    if len(result['samples'])!=len(prompts):result['issues'].append('sample set incomplete')
    if len({x['sha256'] for x in result['samples']})!=len(result['samples']):result['issues'].append('duplicate WAVs across distinct text')
    if any(not x['screen_wave_ok'] for x in result['samples']):result['issues'].append('silent or clipped output')
    result['status']='HOLD' if result['issues'] or result['fixture_only'] else 'AWAITING_INDEPENDENT_LISTENING_AND_DEVICE'
    (out/'run.json').write_text(json.dumps(result,ensure_ascii=False,indent=2),encoding='utf8')
    return result

if __name__=='__main__':
    p=argparse.ArgumentParser();p.add_argument('--model-dir',type=pathlib.Path,required=True);p.add_argument('--manifest',type=pathlib.Path,required=True)
    p.add_argument('--out',type=pathlib.Path,required=True);p.add_argument('--timeout',type=float,default=30)
    p.add_argument('--reviewed-local-adapter',action='store_true',required=True)
    a=p.parse_args()
    if not 1<=a.timeout<=60:raise SystemExit('timeout must be 1–60 seconds')
    r=run(a.model_dir,read_json(a.manifest),a.out,a.timeout)
    print(json.dumps({k:v for k,v in r.items() if k!='samples'},ensure_ascii=False,indent=2))

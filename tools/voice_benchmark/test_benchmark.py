import hashlib,json,pathlib,tempfile,unittest,wave
from runner import verify_manifest,inspect_wav,run,checked_rel,digest,HERE
from screen import screen,rate

# Coverage fixture only: outputs silence, never a voice/music sample.
ADAPTER="""import json,sys,wave,time
print(json.dumps({'type':'ready','voice_id':'fixture','revision':'fixture'}),flush=True)
for l in sys.stdin:
    r=json.loads(l)
    time.sleep(.04) # let the parent RSS sampler observe a real process
    with wave.open(r['wav_path'],'wb') as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(24000);w.writeframes(bytes(24000*2))
    print(json.dumps({'type':'done','id':r['id'],'voice_id':r['voice_id']}),flush=True)
"""
def manifest(root):
    p=root/'adapter.py'
    return {'model':'silence test fixture, not TTS','revision':'fixture','voice_id':'fixture','model_license':'original QA source',
        'voice_rights_evidence':'no human voice; silence only','authorized_synthetic_or_consented_voice':True,
        'adapter':'adapter.py','fixture_only':True,'assets':[{'path':'adapter.py','sha256':digest(p),'bytes':p.stat().st_size}]}

class TestRunner(unittest.TestCase):
    def setUp(self):
        self.tmp=tempfile.TemporaryDirectory()
        self.root=pathlib.Path(self.tmp.name)/'bundle';self.root.mkdir()
        (self.root/'adapter.py').write_text(ADAPTER)
        self.m=manifest(self.root)
    def tearDown(self):self.tmp.cleanup()
    def test_manifest(self):self.assertEqual(verify_manifest(self.root,self.m)['assets'],1)
    def test_unlisted(self):
        (self.root/'extra').write_text('fixture')
        with self.assertRaises(ValueError):verify_manifest(self.root,self.m)
    def test_hash(self):
        (self.root/'adapter.py').write_text('modified')
        with self.assertRaises(ValueError):verify_manifest(self.root,self.m)
    def test_voice_rights(self):
        self.m['authorized_synthetic_or_consented_voice']=False
        with self.assertRaises(ValueError):verify_manifest(self.root,self.m)
    def test_path_escape(self):
        with self.assertRaises(ValueError):checked_rel(self.root,'../outside')
    def test_symlink(self):
        (self.root/'link').symlink_to(self.root/'adapter.py')
        with self.assertRaises(ValueError):verify_manifest(self.root,self.m)
    def test_bad_wav(self):
        p=self.root/'bad.wav';p.write_bytes(b'not-a-wave')
        with self.assertRaises((wave.Error,EOFError)):inspect_wav(p)
    def test_rate_does_not_fold_dialect(self):
        self.assertEqual(rate('جيت بدري','جِيت بدري'),0)
        self.assertEqual(rate('جيت بدري','جاء مبكرا'),1)
    def test_original_prompt_set(self):
        p=json.loads((HERE/'prompts.json').read_text())
        self.assertEqual(len(p),18);self.assertEqual(len({x['id'] for x in p}),18)
        for l in ('egy','msa','en'):self.assertEqual(sum(x['register']==l for x in p),6)
    def test_actual_offline_child_wavs_never_qualify_as_voice(self):
        out=pathlib.Path(self.tmp.name)/'out'
        r=run(self.root,self.m,out,timeout=5)
        self.assertTrue(r['offline_namespace_verified'],r)
        self.assertEqual(len(r['samples']),18)
        self.assertTrue(all(not x['screen_wave_ok'] for x in r['samples']))
        self.assertIn('duplicate WAVs across distinct text',r['issues'])
        self.assertEqual(r['status'],'HOLD')
        self.assertTrue(r['peak_sampled_tree_rss_bytes'] is None or r['peak_sampled_tree_rss_bytes']>0)
        self.assertGreater(r['peak_sampled_root_rss_bytes'] or 0,0)
        verdict=screen(out,{},self.root)
        self.assertEqual(verdict['status'],'HOLD')
        self.assertFalse(verdict['release_ready'])
        self.assertIsNone(verdict['metrics']['egy']['screen_wer'])
    def test_timeout_never_creates_fake_success(self):
        p=self.root/'adapter.py'
        p.write_text("import sys,json,time\nprint(json.dumps({'type':'ready','voice_id':'fixture','revision':'fixture'}),flush=True)\nfor l in sys.stdin:time.sleep(60)\n")
        self.m=manifest(self.root)
        r=run(self.root,self.m,pathlib.Path(self.tmp.name)/'timeout',timeout=.5)
        self.assertTrue(r['offline_namespace_verified'])
        self.assertEqual(r['status'],'HOLD')
        self.assertIn('sentence timeout',r['issues'])
        self.assertEqual(r['samples'],[])
    def test_same_output_directory_rejected(self):
        with self.assertRaises(ValueError):run(self.root,self.m,self.root)
if __name__=='__main__':unittest.main()

# Offline three-register narrator evaluation

**Not a voice engine. No model or audio assets included.** This adds a reproducible
runner to the earlier evidence-only acceptance gate. It actually launches a reviewed local
adapter, verifies model files, collects PCM and timing, and rejects missing, duplicate, silent,
clipped, or corrupted evidence. A good screen is only eligible for mobile review, never release approval.

## Candidate admission

- Use a lawfully obtained model, exact revision, model license and explicitly authorized fixed
  synthetic voice or consented speaker. No real-user recordings, book text, tokens, gated bypass,
  paid service, or server inference. Review adapter source and installed dependencies.
- Put every model file, tokenizer/frontend, codec, adapter and directly shipped support asset in a
  dedicated local bundle. Manifest lists relative path, SHA-256 and exact bytes. Runner verifies
  every file and refuses extra files/symlinks before and after execution. Installed interpreter or
  runtime libraries outside this folder are NOT counted; include those in final Android package gate.
- Manifest JSON OUTSIDE bundle: model, revision, voice_id, model_license, voice_rights_evidence,
  adapter (relative Python filename), authorized_synthetic_or_consented_voice=true,
  assets=[{path, bytes, sha256}, ...]. Fixture must explicitly set fixture_only=true.
  Manifest is inventory, not automatic rights clearance.

## Adapter interface

Reviewed local Python adapter must emit one-line JSON ready message with type="ready", revision and
voice_id after loading model once. Read one JSON request per stdin line:

    {"id":"egy-01","register":"egy","style":"neutral","text":"...","voice_id":"fixed-voice","seed":318,"wav_path":"/generated/egy-01.wav"}

Write mono 16-bit PCM WAV, 16–48kHz, .30–30 seconds, then respond:

    {"type":"done","id":"egy-01","voice_id":"fixed-voice"}

Fixed prompts and voice/seed. If model lacks expressive control, do not speak style labels, use another
voice or fake affect; report unsupported and stop. Use actual register capabilities, not fictitious tags.

## Commands (repo root)

    python -m unittest discover -s tools/voice_benchmark -v
    python tools/voice_benchmark/runner.py --model-dir /approved/local/bundle --manifest /approved/manifest.json --out /approved/fresh/run --reviewed-local-adapter
    python tools/voice_benchmark/screen.py --run /approved/fresh/run --observations /approved/observations.json --control-dir /approved/controls

Runner refuses platforms without enforceable Linux namespace isolation; verifies different namespace ID,
no interface besides loopback, removes credential-like inherited environment variables, enables HF/
Transformers offline mode, limits CPU thread settings, times out each sentence, caps run at 180s.
Trusted reviewed adapter only: not a general filesystem sandbox for arbitrary code. No model download.
Test fixture writes silence only, intentionally rejected; no fixture output is voice evidence.

## Metrics and independent evidence

18 original semantically paired prompts: 6/register EGY/MSA/EN, Egyptian consonant challenges,
numbers, curiosity, suspense, tenderness. Cold ready time, per-request warm wall time, WAV duration,
RTF, SHA-256, RMS, nonsilent/clipped fraction, sampled Linux root-process RSS and process-tree RSS where /proc exposes descendants. Missing tree coverage is unknown, not root equivalence. RSS can miss peaks
and is not GPU VRAM/mobile memory. First WAV progress time is time beyond WAV header observed by
parent: NOT actual first audible playback. Desktop timing is not Android runtime.

Observations JSON comes from separate evaluator, not candidate:
- asr_revision, asr_runtime, listener_protocol, same_narrator_blind_pass.
- controls keyed by egy/msa/en, each contains path (within explicit control directory), sha256,
  expected text (at least 8 words), transcript from same independent ASR, provenance and rights_evidence.
  Use independently authorized speech controls; missing/bad controls suppress WER.
- samples keyed by prompt id, each exact WAV sha256, transcript from ASR, native_listener_pass,
  critical_facts_preserved, expressive_reading_pass for nonneutral styles. Keep native listening notes
  outside public source. These are external evidence, not MOS.
Arabic normalization strips combining marks and punctuation only; no dialect lexical or consonant
folding. Numbers spelled out, ASR representations may differ; native review required. Provisional
calibrated WER >12% means investigate/HOLD, not universal quality measure. Missing/mismatched WAV hashes,
missing independent listener, duplicates, silence, incomplete prompts, absent controls or timing/RSS
all HOLD. A common voice ID alone is not identity or naturalness evidence.

Final mobile gate separate: whole model+frontend+runtime package target <=120MB, midrange-device peak
RSS <=350MiB, warm p95 RTF <=.8 (goal .5), actual first audio <=1.5s, offline airplane mode, long-form
integrity, native listening. No desktop runner result implies release.

## Current actionable status

Audar Flash official Q4 (462,208,928 bytes) is public; official NeuCodec full encoder/decoder
(2,519,855,456 bytes) and INT8 decoder (312,292,102 bytes) are gated, latter needs pre-encoded reference
codes absent from official Audar release. Earlier permitted Jimmy read-only cache probes have not
returned directory listing, local access UNKNOWN. No gating bypass or new downloads/retesting failed
Supertonic/Pokka/TinyVoca. Next concrete action when authorized local cache becomes reachable:
verify pinned official Flash/codec hashes and synthetic reference authorization, write reviewed local
adapter, run exact 18-prompt suite in verified offline namespace. Do not start student training/app
integration until independently heard teacher passes all three registers and device/compute plan is set.
If lawful codec access cannot be established, halt; reader remains voice HOLD.

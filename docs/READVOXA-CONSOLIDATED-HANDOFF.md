# ReadVoxa consolidated handoff — release HOLD

Source checkpoint: a19b30a48de0230f46e7cde7de4f7bdfe3509883
(tree 2aff3e516bbf85e91f87332a9dee7f2ae567239f). It merges the reader UI
checkpoint 2ceba1947aaf5530053ecba35ddc95be546f5c1d and the independent
offline evaluation tooling 9a8b71fabc54bdb9645f66fa1c2c99dc01426e47,
both based on OCR-resume reliability 83fa8a89f262eff50f43affad433c10c1d596ce7.
No weights, private input, generated speech, signing key or production release are part of this
handoff. Do not merge/deploy just because the source exists.

## Evidence, distinguished from pending checks

- Earlier isolated Paddle OCR QA (f6eb9848): actual synthetic 14-page mixed PDF showed
  preservation of the original PDF and improved Arabic text recognition. This was not a guarantee
  of arbitrary book OCR quality, or a test of the new resume/UI changes.
- OCR-resume 83fa8a89: 117 focused JVM assertions passed on its sources; Android re-test pending.
- Reader P1 2ceba194: review safe drawing insets, no active-looking Play when narrator absent,
  one setup CTA, read-only previous/next, display and details retained. Bilingual copy check passed
  (313 keys each). The modified Compose EN/AR regression tests are **not yet executed**;
  desktop shell did not respond. No new APK or device claim.
- Voice benchmark 9a8b71: 12 Python harness tests passed; the 18 silence-only fixture files
  exercised rejection. Zero qualifying narrator samples, no Android voice performance evidence.

## Reproduce locally; lab package only

From a fresh clean checkout of this branch, with pre-existing verified dependencies and
JDK 17, Gradle 8.11.1, platform Android 36 and build-tools 35:

```sh
python3 tests/copy-check.py
python3 -m unittest discover -s tools/voice_benchmark -v
KOTLINC=/path/to/kotlinc/bin/kotlinc SUITES=libview,resume,readerposition,chapterflow,paddlephysical bash tests/run-jvm.sh
gradle --offline --no-daemon -PisolatedLab -Pnominify :app:compileDebugKotlin
gradle --offline --no-daemon -PisolatedLab -Pnominify :app:testDebugUnitTest --tests '*ReaderVoiceSetupCheck' --tests '*ReaderCompactLayoutCheck'
gradle --offline --no-daemon -PisolatedLab -Pnominify :app:assembleDebug
```

If offline dependencies or generated OCR assets are absent, stop and document precisely what is
missing; do not bypass hashes or silently substitute models. For the isolated Paddle experiment,
also use `-PpaddleOcrLab -PpaddleOcrAssets=/path/to/verified/local/assets` with the documented
hash-checked asset layout in app/build.gradle.kts. Do not copy the model weights into Git.
The APK package must be com.iamahmedgamal.reader.lab and debug-signed; never use the release/upload
key, uninstall or overwrite production data, or run any release workflow.

On a dedicated test AVD or Android device only: synthetic text import; check the review header
does not overlap system insets; missing narrator displays one setup action and no Play, and
text reading remains usable; cancel setup without downloading; verify Arabic RTL and English
LTR, 320dp/200% font and dark/AMOLED, system navigation and TalkBack. Then repeat mixed PDF,
text/blank/rotated pages, pause OCR mid-page, kill/relaunch and resume after chapter remap; verify
original PDF bytes remain intact. Use test-only files and offline conditions, no user books.

## Remaining blocking decision: the narrator

The product requirement is an expressive, natural, same fixed narrator in Egyptian Arabic,
MSA and English, free and offline on mid-range Android. Prior trials do not satisfy it. No
phone TTS/remote service/voice conversion shortcut qualifies. Current Audar Flash public Q4
462,208,928 bytes is not sufficient: the required NeuCodec full/INT8 decoder is gated, and
lawful local access plus synthetic reference codes are unverified. Do not bypass gating, fetch
private voices or train from undocumented material. The next step is to verify rights and exact
local assets, then run the documented 18-prompt protocol in an enforceable offline namespace
and independently screen native pronunciation, same narrator, style and resource use. See
tools/voice_benchmark/README.md for exact command, manifest, and independent listener/ASR rules.

No candidate that fails or lacks evidence proceeds to integration; desktop evidence is not a mobile
test. The hard Gradle release gate remains active. This is recoverable source for further work,
not a finished release.

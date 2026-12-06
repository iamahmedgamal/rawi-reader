# The diacritizer: sized, running, and the piece that unblocks three voices

Every good Arabic voice we have needs tashkeel'd input. Nabra, micro-voca and tiny-voca all say so in
their model cards; CLArTTS is the only one that takes plain text. So one phone-side diacritizer
unblocks all three at once, and this is its record.

## Choice: CATT, the ED model, ONNX

`abjadai/catt`, Apache-2.0 (https://github.com/abjadai/catt), release v2 publishes ONNX exports
(`ed_model_onnx.zip`, `eo_model_onnx.zip`) beside the torch checkpoints.

| | |
|---|---|
| Files | `encoder.onnx` 40.0 MB + `decoder.onnx` 53.0 MB = **93 MB** |
| Graph | encoder `src` int64 [batch, len] + `src_mask` -> [batch, len, 512]; decoder autoregressive `trg` + `enc_src` + masks -> [batch, len, 18] |
| Tokenizer | char level, 42 letters + 18 output tags, all in `tashkeel_tokenizer_onnx.py`. Pure Python, no tokenizer library, so it ports to Kotlin the same way `ArabicG2P` did. |
| Input | undiacritized MSA; output is fully diacritized with shaddah/fatha ordering normalised |

## Measured here (6 Dec, 1 vCPU, onnxruntime 1.23.2, CPU)

| input | time | output |
|---|---|---|
| «ثم جاء الصباح كما جاء غيره.» (5 words) | **0.17 s** | ثُمَّ جَاءَ الصَّبَاحُ كَمَا جَاءَ غَيْرُهُ |
| «وكان يجلس كل مساء على المقعد نفسه، ينتظر أن يمر به أحد فيسأله عن يومه.» (16 words) | **0.78 s** | وَكَانَ يَجْلِسُ كُلَّ مَسَاءٍ عَلَى الْمُقْعَدِ نَفْسِهِ يَنْتَظِرُ أَنْ يَمُرَّ بِهِ أَحَدٌ فَيَسْأَلُهُ عَنْ يَوْمِهِ |

Both outputs are identical to the tashkeel I had written by hand, word for word. A phone is slower
than this box per core, but 0.78 s for a 16-word sentence is the right order for a pre-render pipeline
that works one paragraph ahead of playback, not for a blocking call on the reading path.

## The whole chain, end to end

`chain.py` runs raw undiacritized text -> CATT -> Nabra-82M -> WAV. Output
`/downloads/nabra-chain.wav` (6.15 s) transcribes back word for word:
وكان يجلس كل مساء على المقعد نفسه ينتظر أن يمر به أحد فيسأله عن يومه.

So the text-to-audio chain is proven here on the host. What is not proven is any of it on Android.

## Alternatives, sized

| model | licence as written | ONNX size | notes |
|---|---|---|---|
| abjadai/catt ED (chosen) | Apache-2.0 (repo LICENSE) | 93 MB (enc 40 + dec 53) | char-level tokenizer, no library needed, measured above |
| abjadai/catt EO | Apache-2.0 | 68 MB | encoder-only variant, faster, slightly weaker |
| onnx-community/arabic-tashkeel-flan-t5-small-ONNX | card metadata `none` | int8 54 MB, fp16 108 MB | T5 seq2seq, needs a real tokenizer on the phone |
| onnx-community/Fine-Tashkeel-ONNX | card metadata `none` | int8 160 MB, bnb4 92 MB | too big for the gain |
| camel-tools calima-msa-r13 (MLE) | MIT-ish upstream, but a large data package | - | what Nabra's own script uses; not phone shaped |

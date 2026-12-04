# Tesseract.js Arabic OCR in the browser — measured

Measured 2026-12-04 in real Chrome (cloud browser, config-a), tesseract.js 5.1.1 from
cdn.jsdelivr.net, `ara` traineddata from the default tessdata host, image passed as a File
through an `<input type=file>`. Ground truth is the exact text rendered into each page
(`/tmp/mix/raw/pageNN.txt`); WER is word-level Levenshtein over normalized words.

| sample | settings | time | confidence | WER |
| --- | --- | --- | --- | --- |
| page01, clean render (1600x2200 PNG) | none | 2.1 s | 92 | 0.00 % |
| page02, degraded (blur 0.7, contrast 0.75, 0.8° rotate, JPEG q55, 8% speckle) | none | 2.0 s | 85 | 14.10 % raw / 2.56 % once one speckle-only garbage line is dropped |

For comparison, the on-device Tesseract numbers the app already had: clean 1.3 %, degraded 2.7 %.
So the browser path is on par with the app's engine. The failure mode on a dirty scan is a
low-information garbage line, not corrupted real text; the app's watermark/noise rules
(dictionary check, line confidence) are the same rules worth porting to the web page.

Method note: nothing is deployed, so the harness page was handed to the browser as a
self-contained `data:` URL and the image was uploaded through the page's file input.

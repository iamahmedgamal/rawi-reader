# Tesseract.js Arabic OCR in the browser — measured

Measured 2026-12-04 in real Chrome (cloud browser, config-a), tesseract.js 5.1.1 from
cdn.jsdelivr.net, `ara` traineddata from the default tessdata host, image passed as a File
through an `<input type=file>`. Ground truth is the exact text rendered into each page
(`/tmp/mix/raw/pageNN.txt`); WER is word-level Levenshtein over normalized words.

| sample | settings | time | confidence | WER |
| --- | --- | --- | --- | --- |
| page01, clean render (1600x2200 PNG) | none | 2.1 s | 92 | 0.00 % |
| page02, degraded (blur 0.7, contrast 0.75, 0.8° rotate, JPEG q55, 8% speckle) | none | 2.0 s | 85 | 14.10 % raw / 2.56 % with the cleanup rules |
| same page, run as a scanned PDF (PDF.js renders page 1 at scale 1.5, then OCR) | none | 1.6 s | 92 | 0.00 % |

The 2.56 % on the degraded page is two hamza/diacritic spellings ("شيئًا" for "شيئا", "يهدا" for
"يهدأ"), not misread words: no real word error. The garbage line the raw output carried
("لو ساس سوسس سس سي لل ل اه") is what the ported dictionary rule removes (see below).

The cleanup rules ported to `web/js/ocr-rules.js` are the app's: word noise floor 25, line
confidence 50 for lines of one or two words, page-number lines, and a dictionary rule for
punctuation-free lines of four or more words that the 12,000-word list (`web/data/ar-words.txt`,
derived from the app's ar_freq.txt) does not contain. In the real browser the dictionary run left
every real line intact and dropped exactly the garbage line.

For comparison, the on-device Tesseract numbers the app already had: clean 1.3 %, degraded 2.7 %.
So the browser path is on par with the app's engine. The failure mode on a dirty scan is a
low-information garbage line, not corrupted real text; the app's watermark/noise rules
(dictionary check, line confidence) are the same rules worth porting to the web page.

Method note: nothing is deployed, so the harness page was handed to the browser as a
self-contained `data:` URL and the image was uploaded through the page's file input.

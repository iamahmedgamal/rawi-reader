# Roadmap

## Phase 1 (current): foundation, self-tested before any build goes to the founder
Import (share / link / file), on-device OCR for scanned Arabic PDFs, chapters, resume at the exact sentence, background playback, sleep timer.

## Later (after the foundation is stable)
- **Live page view while listening** (founder idea, 2026-12-02 23:54): show the page being read with a marker on the current sentence/word. Works for scanned pages too: Tesseract returns word bounding boxes, so keep boxes per page from OCR and highlight the region of the sentence being spoken. Needs: store word boxes next to the OCR text, map sentence index to boxes, render the page bitmap with an overlay.
- Expressive voices (Audar Flash, SILMA) per docs/RESEARCH.md.
- Kokoro for English.
- Remote settings from the existing dashboard (see RemoteConfig).

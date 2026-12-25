# Third-party data
- Arabic word frequency list: hermitdave/FrequencyWords `ar_50k` (derived from OpenSubtitles), CC BY-SA 4.0. Used as a read-only lookup for OCR repair. Credit must appear in the app's About screen with a link to the licence. Changes to the list itself must stay under the same licence; the app code is not affected.

# Legacy online speech (disabled)
The older code contained an online speech path and paragraph audio cache. It is disabled in the current
Android client: imported text is never sent to a speech provider, and old remote audio is not selected.
No provider account or key is required. A user who explicitly selects an offline device voice uses the
Android engine, not a remote Rawi service. Verify the selected third-party engine on an actual device.

# Offline OCR models

Tesseract `eng.traineddata`: [tessdata_fast](https://github.com/tesseract-ocr/tessdata_fast), Apache License 2.0, source revision `87416418657359cb625c412a48b6e1d6d41c29bd`, SHA-256 `7d4322bd2a7749724879683fc3912cb542f19906c83bcc1a52132556427170b2` (4,113,088 bytes). It is acquired and hash-checked at build time, bundled into the APK, and used entirely on device; it never uploads a document. The existing Arabic asset remains unchanged (1,432,056 bytes, SHA-256 `e3206d3dc87fd50c24a0fb9f01838615911d25168f4e64415244b67d2bb3e729`). English and Arabic run as separate OCR passes when language evidence is uncertain, rather than loading the combined model that previously damaged Arabic scans. A weak English OCR result is marked approximate or unreadable instead of being called certain. Native synthetic and physical-device OCR quality testing still apply to this route.

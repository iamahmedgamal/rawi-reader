# ReadVoxa experimental Paddle OCR checkpoint — WIP, not a release

Base: afd60ef175e7ba3d44cd6a48d5ac4c61707b722d. This checkpoint includes the Reader progress/voice setup and PDF recovery improvements, the **opt-in experimental Paddle debug OCR** integration, and subsequent source-only retention/layout fixes.

## Verified evidence and current gate

- Existing Tesseract iterator ordering fixed: English synthetic scan 1.2% normalized WER, Egyptian 77.0%; confirmed white page does not count as failure. The Tesseract Arabic output is not acceptable.
- Official Apache-2.0 PP-OCRv5 Arabic mobile recognizer (7,998,947 bytes) and mobile detector (4,826,518 bytes), CPU-only, existing Android ONNX Runtime 1.22.0. Host synthetic normalized WER: EGY 3.28%, MSA 0%, English 0%, mixed two-column RTL 1.40%, rotated 90° recovered 3.28%, blank no lines. One-thread host unrotated page ~0.37–0.99 s; this is not a phone benchmark.
- Actual isolated ARM64 Android emulator: 12/12 physical pages committed, copied input byte-identical; raster EGY 1.64%, MSA 0%, English 0%, mixed RTL 0.70%, rotated EGY 1.64%, blank 0 boxes/no failure; 61/43/82/143/61 coarse word boxes. Initial reader preparing 3/12, then ready without restart and experimental source warning visible. APK verified same debug certificate and 16KB ZIP alignment; no public artifact.
- The same actual 12-page fixture exposed pre-existing text-layer data loss from repeated-edge + front-matter heuristics: page 1 missing and first sentence of pages 3/5/8 stripped; text boxes empty. The following source fixes preserve physical slots and trusted text, and restore PDFTextStripper.writeString default behavior plus segment boundaries. Standalone source compile and 10/10 focused pure checks passed. Latest exact integrated checkpoint built offline (40 tasks, success in 34s) and actual byte-identical 12-page retest passed: all 12 physical slots, text-layer pages 1/3/5/8/10 each 0% normalized WER and 25 actual word boxes (125 total), original raster metrics unchanged, both blank pages correct, and Reader initial 3/12 → ready Pages 1-8 without restart. The source SHA-256 remained 10962a0465801258db56e5e0c44aef8cbf7956a8525c01a05a0526ba7cf0ba80.
- Host stress: 2° skew was 70.49% WER and spanning-heading mixed columns 68%; measured bounded slope correction and heading-aware gutter ordering achieved 3.28% and 1.33% respectively. Low-resolution blur 3.28%, uneven light 4.92%, 180° recovered 3.28%. Source-only geometry implementation compiled standalone against cached Android/ORT types and 7/7 pure checks passed. Actual latest Android lab retest on a two-page PDF: 2° skew 3.28% WER/61 boxes, spanning-heading RTL mixed 1.33%/150 boxes, 2/2 completed, copied source byte-identical (SHA-256 b4bae5b6d737f1f8641fd3d5b765bb3aabf331e113452e10a45e954a44583d98), explicit approximate/source warning, Reader preparing→ready without restart. Never call this general OCR accuracy; these are small, original synthetic fixtures.
- No model binaries, APKs, keys, personal data, logs or real books are committed. The renderer preserves source and labels experimental OCR approximate; Tesseract fallback remains. Word geometry is coarse CTC time alignment, only emitted when logical word reconstruction agrees with text, and is not exact glyph highlighting. A real-device benchmark, broader pages (tables, complex layouts, damaged scans, mixed-language lines, varied fonts), pause/retry/restart, and complete content preservation gate are required.
- **Release remains HOLD**: no verified natural expressive same-person Egyptian/MSA/English narrator fitting the commercial/offline/mobile constraints. No paid API, no Actions, no deployment, no public APK or voice quality claim.

Latest verified code tree: bea80b4d9304ec485db62dbd156f5a36720193d2. Isolated debug APK SHA-256 6378eb777577abe83ef682613cd645b3597cb9def8c21f6a30403a7be86b4cb7, 91,921,468 bytes; ARM64-only, matching lab signature, 16KB ZIP alignment. APK not published. The checkpoint's repository pure regression passed 19/19 on the standalone JVM. This documentation update does not change verified code.

## Reproduce opt-in local debug only

1. In a separate environment, install PyYAML (for dictionary parsing only) if not already available. Do not use paid services.
2. Explicitly run `python tools/prepare-paddle-ocr-lab-assets.py --output <external-empty-asset-root>` to stage pinned official assets OUTSIDE the repository. It checks exact source hashes and dictionary hash before use. It downloads only official model/config assets (~12.83 MB) and license text.
3. Run locally with the established SDK/JDK/Gradle, not Actions:
   `gradle --offline --no-daemon -PisolatedLab -PpaddleOcrLab -PpaddleOcrAssets=<external-asset-root> -Parm64 -Pverify16kPackaging -Pnominify :app:assembleDebug`
4. `SUITES=paddlephysical bash tests/run-jvm.sh` runs the pure checkpoint regression. Keep existing local Android checks; never bypass the release gate.
5. The option is debug isolated only. Release retains `PADDLE_OCR_LAB=false`, no staged model assets and the existing blocked release policy. Do not merge or publish pending real-device and voice acceptance.

Official model sources:
- https://huggingface.co/PaddlePaddle/arabic_PP-OCRv5_mobile_rec_onnx revision 14aaedcd75825982689ecf5cd64ab33ee083215a, Apache-2.0.
- https://huggingface.co/PaddlePaddle/PP-OCRv5_mobile_det_onnx revision e6f4fa85f00e168c862bc462aebca69eef9b3d3d, Apache-2.0.
- PDFBox collector contract: https://github.com/TomRoush/PdfBox-Android/blob/v2.0.27.0/library/src/main/java/com/tom_roush/pdfbox/text/PDFTextStripper.java

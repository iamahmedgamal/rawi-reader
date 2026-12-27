# ReadVoxa — brand kit (provisional)
The open folio and voice pulse are a purpose-built vector, not a microphone or stock AI illustration. Approved display spelling: ReadVoxa. Logo explorations are not a trademark clearance. Never alter package IDs, signing, storage, or repository URLs as part of a provisional rename.
## Implementation
- App icon uses the copper tile; use adaptive foreground/background separately, not a baked-in rounded mask. Foreground fits the safe central 66dp. Monochrome mark for themed icon. Verify launcher masks.
- Paper, ink and copper in light mode; near-black, warm neutral surfaces and peach accent in dark/AMOLED. All semantic text pairs in tokens.json pass 4.5:1. Follow system option. Use color plus words/icons, never color alone.
- Noto Serif Display for editorial EN headings only. Noto Sans and Noto Sans Arabic for UI. Reading text user-selectable size, line spacing, font; use appropriate Naskh/Arabic shaping. App imports PDF/Word and handles scans; no claim of flawless voice/OCR.
- Keep library actions obvious: one import action, one resume item, compact document list; no duplicated action tiles. Reader centers text and persistent playback with speed, voice, 15-second seek, progress, sleep. Minimum 48dp targets, accessible labels, English digits, RTL mirror, not playback chronology. No fake progress, background animation, gradients or unnecessary cards. Motion respects reduced-motion.
- Concept board shows the direction, NOT a tested screenshot. Actual UI integration, device tests and voice acceptance remain separate. SVG master and outlined lockups are editable originals; fonts are Noto family, not bundled here. Store icon is a full-bleed 512px square (store-icon-512.png); launcher presentation is separate. Validate current Google Play requirements before publishing.

## Repository integration
The full editable kit and PNG assets are kept in the owner's design deliverable; the tracked
subset is text/vector source for reproducible builds: `readvoxa-tokens.json`, `store-icon.svg`,
`web/assets/readvoxa-*.svg`, and Android drawable/adaptive-icon XML. The 512px store PNG is an owner
asset for future Play use, not published or registered from this repository.

**Archived original asset pack:** [BRAND.md](BRAND.md) now indexes the byte-identical Brand Kit v2 SVG/PNG originals and prior synthetic UI captures, with [SHA-256 provenance](asset-manifest.json). The prior paragraph describes the earlier source-only checkpoint; the separate archive branch contains the complete graphics handoff without changing runtime resources.

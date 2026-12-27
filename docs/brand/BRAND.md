# ReadVoxa — identity and production asset handoff

**This preserves the original ReadVoxa Brand Kit v2, not a redesign.** Display name is ReadVoxa in Arabic and English, and the mark is the open folio with two printed lines on the left page and a voice pulse on the right. It connects document reading to narration without a microphone, mascot, synthetic gradients, or stock imagery. The warm paper-and-ink identity evokes a real editorial library. The mark geometry is fixed; it does not flip in RTL.

## The actual assets

![Original store icon](assets/store-icon-512.png)

- App/store icon: [full-bleed 512px PNG](assets/store-icon-512.png) and [source SVG](assets/store-icon.svg). No baked rounding for store upload. The rounded copper icon for web/preview is [SVG](assets/app-icon.svg), [512px PNG](assets/app-icon-512.png), [1024px PNG](assets/app-icon-1024.png). Do not use rounded web artwork as the full-bleed store icon.
- Android adaptive layers: [foreground](assets/adaptive-foreground.svg) and [background](assets/adaptive-background.svg) are original editable assets. Current production-source Android vectors live in `app/src/main/res/drawable/ic_launcher*xml` and adaptive wrappers in drawable-v26 and drawable-v33. Keep separate Android launcher safe geometry and themed monochrome icon; no manual clipping, new shadows, or recolor.
- Marks: [copper](assets/mark-copper.svg) on light paper, [ink](assets/mark-ink.svg) for monochrome print, [reverse](assets/mark-reverse.svg) on dark. Keep the original aspect ratio, padding and stroke weights.
- English lockups: [light PNG](assets/wordmark-en-light.png), [dark PNG](assets/wordmark-en-dark.png), [light outlined SVG](assets/wordmark-en-light-outlined.svg), [dark outlined SVG](assets/wordmark-en-dark-outlined.svg). Arabic-localized lockups keep the Latin ReadVoxa name LTR and the Egyptian-readable Arabic product descriptor: [light PNG](assets/wordmark-ar-light.png), [dark PNG](assets/wordmark-ar-dark.png), [light outlined SVG](assets/wordmark-ar-light-outlined.svg), [dark outlined SVG](assets/wordmark-ar-dark-outlined.svg). Text-editable SVGs with the same filenames minus `-outlined` are supplied for owners; use outlined masters in delivery if the original fonts are not installed. Do not redraw the wordmark with a similar font.
- Original 16/32px favicon PNGs; use the existing website SVGs in `web/assets/` for runtime.

Every supplied PNG and SVG is a byte-for-byte original file from the owner-delivered Brand Kit v2, not a generated recreation. The four authoritative SVG aliases in current repository sources are themselves byte-identical to their originals. See [asset manifest](asset-manifest.json) for SHA-256, exact size and origin. The original full board is [PNG](ReadVoxa-brand-board.png) and [SVG](ReadVoxa-brand-board.svg); it is explicitly a concept board, not a screenshot or a proof of voice readiness.

## Palette and hierarchy

| Role | Light | Dark | AMOLED |
|---|---|---|---|
| Base | #FAF6F0 | #171512 | #000000 |
| Surface | #FFFFFF | #211D19 | #13110F |
| Main ink | #241E1B | #F4EEE6 | #F4EEE6 |
| Secondary text | #645D55 | #C1B5A6 | #C1B5A6 |
| Accent | #963D24 | #EFAE88 | #EFAE88 |
| On accent | #FAF6F0 | #171512 | #171512 |

Runtime token authority is `app/src/main/java/com/iamahmedgamal/reader/ui/Palette.kt` and the existing [readvoxa-tokens.json](readvoxa-tokens.json). Original kit v2 token JSON differed only by the explicit `wordmarkDirection: ltr`; that rule applies here without changing runtime tokens. Accent is for real primary actions and precise progress, not full-screen panels or every card. Semantic contrast target >=4.5:1; pair color with a readable label. Do not invert or recolor user document pages. Follow-system mode maps to light/dark palette; AMOLED retains truly black background.

The concept's editorial English headings use Noto Serif Display, interface Noto Sans and Noto Sans Arabic. Font choice is design guidance only: this handoff does not bundle fonts or claim all current runtime screens use them. Reading text is legible and user-adjustable; avoid shrinking Arabic text to make a layout fit. One import action, one continue item, shelf rows separated by hairlines; reader gives the original page/text most of the height. Keep display controls accessible (48dp min), 4/8/12/16/24/32dp spacing, English digits, UI RTL/LTR and content's own direction. Motion follows a real interaction or actual played word; no decoration or fake activity. No play icon implying a usable narrator when it is missing.

## Prior actual synthetic UI references (not current-build QA)

The PNGs below are prior genuine Compose QA captures, made with synthetic book titles and states. The title/text fixtures can be found in `ScreenShots.kt` and `ReaderCompactLayoutCheck.kt`. They are not user books, production experience, current release photos, or evidence of audio quality. No private model or corpus is included.

| Prior light RTL shelf | Prior compact RTL reader, 320dp / font scale 200% / AMOLED |
|---|---|
| ![Synthetic shelf](screenshots/library-rtl-fixtures.png) | ![Synthetic compact reader](screenshots/reader-rtl-320-200-prior-qa.png) |

The prior reader capture intentionally predates the P1 unavailable-narrator UI change; its old Play-looking control is a known issue already addressed in source, pending Android re-test. The synthetic shelf time estimate is a fixture, not measured real audio. No screenshots in this package claim the final WIP APK or narrator works.

## Scope

This documentation branch adds graphics and manifest only. Production Android/web source resources, package identity, signing, version, workflows and release gate remain untouched. The release is still HOLD until the same natural expressive narrator passes Egyptian Arabic, MSA and English fully offline, including actual Android acceptance.

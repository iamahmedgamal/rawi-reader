# ReadVox reading typography and accessibility review

Base: `fb37c588d19ce62211f642c17312a75b03c27922`. Scope: source-only UI review; no OCR, playback, models, assets, packaging, or account changes.

- Library uses an intentional warm Material palette, localized RTL/English interface and 48dp icon actions. No redesign of its book covers or approved logo.
- Generated pages previously forced at least four rows even with insufficient height. At 300px visible height, 26px margins, 128px line height and 32.5px footer, only one full line fits. The new capacity calculation reserves margins and footer; zero rows switch to genuine scrollable/selectable text instead of clipping at a fake page.
- Selectable reading now respects saved line spacing, the same cap as sentence view, serif typography and paragraph content direction. Sentence fallback uses readable full-strength secondary ink instead of 55% opacity. Measured source-color contrast against the theme surfaces: light 2.42 → 6.48, dark 3.47 → 8.31, AMOLED 3.60 → 9.35. This is source-color arithmetic, not physical-display certification.
- Theme selection is a selectable group with one radio-role target per row, minimum 48dp, no independently clickable nested radio. Existing locale/theme persistence and playback actions unchanged.
- Actual pure Kotlin 2.2.21 TextSizeCheck passed all 35 assertions, six added for page capacity/system scale. The current cloud recovered without an Android SDK/ADB/Gradle/AVD; Compose compilation, TalkBack, real 320dp/landscape, 130–200% font and AR/EN visual matrix remain pending. No screenshots fabricated and no claim that natural Egyptian audio is solved. Previous OCR 31-check source unchanged.

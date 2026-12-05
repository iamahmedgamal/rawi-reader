# Collaborating on Rawi

For an outside contributor working with this project through GitHub. Short version: the code is one
lane's job now. Design, ideas and independent review are yours; the owner writes, builds and tests
everything that ships.

## The split, as it stands (2026-12-05, second revision)

**Dot's lane: design, ideas and independent review.** What the screens should look like and how a flow
should go, Arabic copy proposed as text, accessibility notes, and honest review of what is built. Dot
does not write code anywhere in the app, including the reader UI and the strings files, and does not run
builds.

**The owner's lane: the whole app.** Import, OCR, chaptering, the playback service, resume, background
playback, the sleep timer, the library and reader screens, every user-visible string in both languages,
the build, the signing and the releases.

This replaces the earlier two-lane split, where Dot owned the UI and the Arabic strings. That split is
gone because the two lanes were sending each other work faster than either could land it. One person
holding the whole app keeps the engine and the screen honest with each other.

**What that means in practice.** When a screen needs a fact the engine does not publish, the owner adds
the field to `PlayState` and uses it in the same change; there is nobody to request it from. When Dot
reviews a screen, the output is a written review: what is wrong, what it should be, and why. The owner
implements, tests and answers.

**Arabic copy rules live in `docs/ARABIC-COPY.md`.** No shadda in UI copy, helper text never below 15sp, Egyptian register, and no claim the build cannot back up. Read it before proposing or changing a string.

**No APK until the voice is settled.** Nobody but the owner builds, and the owner is not packaging
releases right now.

## What Dot can usefully review or propose

| Area | What a good review covers |
| --- | --- |
| Library screen | Book rows, the scan line and the scan-size warning, progress, empty state, sorting |
| Reading screen | Type scale, spacing, dark mode, the page view frame, what shows while a scan is still being read |
| Onboarding | First run: how to import, why the voice needs a download, why battery limits matter |
| Settings | Voice, rate, theme, OCR quality |
| Arabic copy | Wording and register (Egyptian colloquial, the way the app already speaks), proposed as text |
| Accessibility | Labels on icon buttons, focus order, RTL correctness, font scaling at 200 % |
| Docs | Setup, OCR numbers, the device checklist |

## How a proposal lands

1. Write it down: the screen or flow, what is wrong now, what it should be, and why it matters for
   someone reading a book in the dark with one hand.
2. Quote the current behaviour exactly, so the owner can find it. Screenshots help.
3. Copy proposals go in both languages, in the app's own register, and name the string key they replace.
4. One topic per proposal. Expect a reply on anything that changes reading behaviour.

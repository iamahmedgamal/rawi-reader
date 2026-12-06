# Arabic UI copy: rules that keep correct Arabic from looking broken

Read this before writing or changing a string. It exists because two sentences that were perfectly
correct Arabic looked broken in a render at review size, and a reader would have blamed the app.

## Typography

- **Arabic UI copy is unvocalized: no shadda, no harakat.** That is the normal convention for Arabic
  interface text, and it also removes a real defect: a shadda plus a following meem collapses into a single
  glyph at small sizes on several faces, so "تكمّل" renders as "تكل". Write "تكمل". Every Arabic string in
  this app is unvocalized for the same reason.
- **Helper text is 15sp, never below.** 14sp looked fine to the writer and illegible to the reviewer.
  Titles 22sp, body 16sp, helper 15sp.
- **Render and check in the face Android actually falls back to for Arabic** (Noto Naskh Arabic UI), not in
  a geometric face you happen to like. Check the render at native resolution, cropped, before believing it.
- Arabic-Indic digits (١٢٣) in Arabic copy, Latin digits in English copy.
- A title on screen is the book's name, not the file's name: drop the extension, drop a trailing site or
  domain the file came from, turn hyphens and underscores into spaces, collapse and trim. Cleaning that
  leaves nothing falls back to the raw name, and a long name ellipsizes - it is never hard-clipped.

## Register

- Egyptian colloquial, the way the existing screens speak: "لسه", "دلوقتي", "خلّي", "تقدر". Not MSA.
- A string that names a state must match the state exactly. If the page is not ready, say it is not ready
  yet; if the scan is gone, say the original page is not available and that the text still works.

## Claims

- No claim the build cannot back up. If the app cannot do it today, the string does not say it can.
- No provider names and no ranking of voices until a voice is ear-approved.
- Time estimates say "حوالي" and the moving counter does the reassuring, not the number.
- A count or a position on screen is derived from the live data at paint time. If it cannot be derived, show
  no number rather than a placeholder.

## Files

- Every key exists in `values/strings.xml` and `values-ar/strings.xml`, none empty. A quick check:
  compare the `name="..."` sets in both files before committing.

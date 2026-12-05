# Review: what is silent, and what feels dead

Written 2026-12-05 20:10 by reading the tree. **Nothing here was seen on a phone**; every item says how to
confirm it, and each is a finding about behaviour, not about missing features. Order is the order Ahmed
named the states, then motion.

## 1. Loading

- The library shows an indeterminate bar while it loads (`LibraryScreen.kt:86`, `:230`). It carries no words.
  A bar alone is the screen saying "something is happening" without saying what, and on a first open that is
  the only thing on the screen.
- Preparing a book has a determinate bar and no sentence (`MainActivity.kt:442`, fed by
  `preparingDone/preparingTotal`). The reader never says it is reading the pages, which is the one thing it
  is doing that a person would want to know about - it is the slowest thing the app does.
- Smallest change: one line of text above each bar, from the strings the app already has, saying what is
  being done. No new machinery.

## 2. Failure

- Import and voice failures have words and a route out (`errorMsg` dialog `MainActivity.kt:196`,
  `voice_engine_failed`, `no_voice`, `voice_not_arabic` with the settings button).
- **Not settled:** what a book says when page reading fails partway through - some pages read, one not. The
  strings I read cover the import path and the voice path; there is no sentence for "this page could not be
  read" that I found. Confirm by pulling a scanned book mid-scan on a phone and watching the row.
- **Not settled:** the update path's failure. `update_downloading` has a progress number; a failed download
  has whatever the dialog falls back to.

## 3. Losing your place

- A restart after a kill puts the reading back (`Restart.decide`, checked in the resume suite). That is the
  loud case and it is handled.
- The quiet case is the clamp: a saved position past the end of a shorter re-import opens somewhere else,
  silently (`Library` resume clamp). The reader moves the person and does not say it moved them.
- Smallest change: when the clamp actually fires, one line in the library row's place or a single notice,
  "فتحت من أول الكتاب لأن الموضع المحفوظ كان بعد آخر صفحة". One sentence, only when it happens.

## 4. A chapter ending

- `advanceChapter()` (`ReadingService.kt:633`) is reached from `SpeakStep.ChapterEnd` (`:518`, `:618`) and
  from the index running off the end (`:916`). It moves to the next chapter and speaks; nothing announces
  it. In a listening session that is the moment a person loses the thread: the voice changes subject with no
  seam.
- **Not settled:** what the last chapter does when it ends - whether it stops, loops, or advances into
  nothing. Read `advanceChapter` for the last index before claiming either way; this review did not settle
  it and the device checklist does not cover it.
- Smallest change: a short spoken seam at a chapter boundary only ("الفصل الثاني") and a spoken end at the
  last one, and nothing else. It is the one place a sound is the right signal, because the screen is off.

## 5. Motion

- **There is none.** `grep` over `app/src/main` for `animate`, `AnimatedVisibility`, `Crossfade`,
  `animateContentSize` and `Transition` returns nothing: every change is an instant swap - the sentence
  being read, the progress line, the chapter counter, the library grid appearing.
- Where it belongs, and only there: the reading position (the progress line moving rather than jumping), the
  chapter turning over (the seam above), playback starting and stopping (the play control and the row's
  state). A crossfade on the sentence swap would be decoration on a screen whose job is reading - Ahmed's
  own line - so the column stays instant.
- Smallest change: animate the progress line's value, and the play control's state. Nothing else.

## What this review did not read

The service's notification states, the tools screen, the update flow end to end, and every RTL edge case
(truncation, mixed Arabic/Latin rows, numbers inside Arabic text). Those are the next pass, and the device
checklist is where each one gets confirmed rather than guessed.

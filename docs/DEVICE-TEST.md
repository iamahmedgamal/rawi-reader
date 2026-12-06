# Five minutes on a real phone (Samsung Galaxy S26 Ultra, Android 17)

Nothing in this repo has run on a phone yet: the box that builds it has no device and no emulator, so
every reader feature below is compile-checked and logic-tested only. This page is the shortest path to
closing that gap. Nine items, about fifteen minutes, and each one says exactly what "pass" looks like. Written against
builds 0.1.12 to 0.1.15; the numbers in brackets name the build that added the thing being checked.

## The sitting for the covers build (four items, about five minutes)

These four cover what the last day changed: real covers, the time left on the card, the picker's names, and
the first-run screen. None of it has run on a phone.

1. **A real cover, and one that survives a wipe.**
   Import a PDF, wait for the library to settle, then close the app from the recents list and open it again.
   Pass: the book's cell shows page 1 of the book, not a coloured rectangle, and it is still there after the
   restart. Then Settings, Apps, Rawi, Storage, clear cache.
   Pass: the cover is still there, because covers live in the app's files, not its cache.

2. **A blank first page.**
   Import a book whose page 1 is empty (a title page with nothing on it).
   Pass: the cell shows the drawn cover with the title, not a white rectangle. A white cell is a fail: it
   reads as a cover that never loaded.

3. **Time left, but not too early.**
   Open a book and listen for about six minutes, then go back to the library.
   Pass: the card says «فاضل حوالي N دقيقة», and N is not absurd against the book's size. Before those six
   minutes, pass means the line is absent - a number from a guessed speed is the failure this replaced.

4. **The voice list.**
   Open the picker, tap «الكل», and look at an English voice on a phone that has one.
   Pass: the English voice is still in the list, its second line says «مش بيقرا الكتاب ده», and tapping it
   still selects it. Arabic voices read «العربية، مصر» and «فصحى», with a comma rather than brackets.

## The pile-two sitting (six items, about six minutes)

What the redesign changed, once it is in a build. Same rule as everywhere on this page: each item says what
"pass" looks like.

1. **The shelf.** Open the library with a few books in it.
   Pass: three columns of covers, each with its title on the cover and the title under it, and a state line
   under that - "لم تبدأ" for a book you have not opened, the page or the chapter for one you have. Nothing
   is a bare row of text.

2. **Adding a book.** Tap «أضف كتاب».
   Pass: one sheet with three rows - من ملف, من رابط, نص ملصوق - each with a line under it saying what it
   takes, and each row opening the right thing. No second screen, and nothing else on the sheet.

3. **Deleting.** Open a book's ⋮ on its row.
   Pass: delete is inside the menu, not a bin icon on the row. Deleting asks before it deletes, as before.

4. **The speed chip.** In the reader, tap the chip under the text.
   Pass: one chip showing the speed (١٫٠× for normal, Arabic digits), and tapping it opens a list of speeds
   with the current one marked. Choosing one changes the reading speed and closes the list. There is no row
   of eleven chips anywhere.

5. **The reading surface.** Open a book with no page image (an EPUB, or a PDF with real text).
   Pass: the sentence being read sits in the top third with the two sentences before it dimmed above it, the
   word being spoken is in the terracotta, and the lower part of the screen is empty. A scanned book still
   shows its own page.

7. **The chapter seam.** Let a chapter run to its end with the screen off.
   Pass: the voice says «الفصل ٢» once before the new chapter's first sentence, the spoken sentence after it
   is the chapter's first, the highlight and the saved position never show the seam as if it were text, and at
   the end of the book it says «خلصت الكتاب» and the shelf shows «خلصته» with «إعادة من البداية».

6. **The progress line.** In the reader, look at the top.
   Pass: a thin line above the chapter title that fills from the right as the reading advances. It is not
   down by the play button any more.

## The pile-one sitting for 0.1.25 (four items, about four minutes)

These four cover what changed after the review: the keep-awake lock, the sticky restart, the notification
refusal and the back arrow. Do them on the 0.1.25 build.

1. **Screen off for a long time.**
   Open a book, press play, lock the screen, and leave it for twenty minutes or more.
   Pass: it is still reading when you come back, at a sentence further on than where you left it, and the
   progress on the reading screen moved. The lock is now held for the whole session instead of being
   renewed sentence by sentence.

2. **A call in the middle of a sentence.**
   With the screen off, take a call or start a video in another app, let it play, then end it.
   Pass: the reading pauses at once, and carries on by itself at the same sentence when the other audio
   ends. It must not need a tap, and it must not restart the sentence from its first word.

3. **A kill while reading, and a kill while paused.**
   This one needs a cable and a terminal: `adb shell am kill com.iamahmedgamal.reader` while it reads with
   the screen off. If you have no terminal handy, skip it and note that it was skipped.
   Pass: it starts reading again by itself within a few seconds, at the sentence it was on, with the
   notification back. Then pause it, run the same command, and pass means nothing starts. If you run the
   command twice inside a minute while it reads, pass means it resumes the first time and stays stopped the
   second: that is the guard against a phone that kills it over and over.

4. **Notifications refused.**
   Settings, Apps, Rawi, Notifications, turn them off, then open a book.
   Pass: one line on the reading screen saying the stop button will not appear outside the app and that
   reading still works. The reading itself plays normally, and the line is Arabic, not English.

Also glance at the back arrow inside a book: in Arabic it points to the right, with the arrowhead on the
right side. That is the mirrored icon.

## The one sitting for 0.1.22 (do these six, in this order)

You already have 0.1.22 on the phone (versionCode 22). This list is what to check on that build, in one
sitting, about six minutes. Everything further down the page is the longer reference for when something
fails; you do not need it to run these.

Two fixes are **not** in this build and are not on this list: the speed control keeping its place, and the
sleep timer's short choices (one and five minutes). They are in the tree and come with the next build.

1. **No update prompt.**
   Tap the Rawi icon. Then press back and tap it again, twice more.
   Pass: no "update available" dialog on any of the three launches, and nothing downloads by itself.

2. **Reading with the screen off.**
   Open a book, press play, wait ten seconds, press Home, then lock the screen. Wait two minutes.
   Pass: it is still reading when you unlock, and the notification shows the chapter and the sentence
   with previous, play/pause, next and stop. If it went silent, check Settings, Apps, Rawi, Battery,
   Unrestricted, and note whether it was already set.

3. **Interruptions.**
   While it reads, pull the headphones out. Then start it again and take a call (or play something in
   another app).
   Pass: it pauses at once on the unplug, and pauses for the call and carries on by itself at the same
   sentence when the call ends.

4. **Stopping where it says.**
   Open the timer from the reading screen and choose the end-of-chapter option. Let the chapter finish.
   Pass: it stops at the first sentence of the next chapter, and the timer reads as off afterwards
   (open the timer again: nothing should still be armed).

5. **Coming back to the same place.**
   a. While it reads, press pause, put the phone down for a full minute, press play.
      Pass: it carries on inside the same sentence, near the word it stopped at, not at the start of the
      sentence and not near its end. (If it jumps to the last words of the sentence, say so: that tells us
      his phone's voice does not report its position, and the fix for it is already in the tree.)
   b. Settings, Apps, Rawi, Force stop. Open the app, open the same book, press play.
      Pass: the same sentence it was on.

6. **The page itself.**
   Open a 300 dpi scanned book with the page view on and swipe through ten pages quickly.
   Pass: no crash, no blank page, and the text is sharp enough to read.

What to send back: the item number and what happened instead, one line each. If all six pass, one line
saying so is enough. The thing I most want to know is item 5a, because it decides whether the next build
needs the position estimate at all.

## Before you start (One UI)

One UI puts sideloaded apps to sleep and takes the playback service down with them. Set Rawi to
unrestricted: Settings, Apps, Rawi, Battery, Unrestricted. The reader screen also shows a button that
opens the same battery setting until it is done, so this is not something to remember.

Android 17 allows background audio only from a visible app or a foreground service that is not a short
service; reading runs in a media-playback foreground service, so nothing extra is needed there. The
sleep timer is a plain timer inside that service, not a system alarm, so it needs no exact-alarm
permission.

## Install

The quickest way is the test build on the repo's releases page:
https://github.com/iamahmedgamal/rawi-reader/releases/tag/reader-0.1.15 (private repo, so open it signed in as the owner).
The file to install is `rawi-0.1.15-arm64.apk`, 24,898,205 bytes, versionCode 15.
The APK is signed with the throwaway test key, so it installs over earlier test builds but not over a Play
install. To build it yourself:

```
export JAVA_HOME=<jdk 17>; ANDROID_HOME=<sdk>
gradle :app:assembleRelease
adb install -r app/build/outputs/apk/release/*.apk
```

## 1. Import (share, link, file picker)

- Share a PDF to Rawi from Files or Drive. Expect: the book appears in the library and opens.
  A scanned PDF shows the preparing state, then starts reading when the first pages are done.
- Paste a link into the import field. Expect: article text is imported. A link that points straight at
  a `.pdf`, `.epub` or `.docx` is downloaded as a file instead of being read as a web page.
- Tap the picker and choose an `.epub`, a `.docx` and a `.pdf`. Expect: all three open with their
  chapter titles.

Pass = all three routes land a book that opens and reads.

## 2. The library, with nothing in it (0.1.13)

- Install fresh and open the app past the intro. Expect one screen: "ابدأ بأول كتاب", one line saying the
  library is empty, a wide "اختار ملف من الجهاز" button, "الصق لينك" and "الصق نص" under it, and the sentence
  about a photographed book needing its text prepared first. No settings row, no voice talk.
- Rotate to landscape and back. Expect nothing clipped and nothing stacked one letter per line.

Pass = the one thing to do is obvious, and the scan sentence is there before anything is imported.

## 3. The library, with books in it (0.1.13)

- Import three books of different kinds (a scan, an EPUB, pasted text). Expect the last one read at the top
  as a card: title, format, page position, a progress bar, the time it was last read, and one button.
- The rows under it show the format word, the position and a state word. A book imported before 0.1.13 shows
  no format word at all: that is correct, its type was never recorded.
- Press the card's button. Expect the book opens at the sentence it was left on, and the button reads
  "كمل من مكانك" once it has been started and "ابدأ القراءة" before that.
- At the bottom, all three add actions are visible without scrolling on a 6.1" phone.
- Delete a book. Expect one confirmation naming the book, and the row gone afterwards.

Pass = nothing on a row is a number the app cannot back up, and no engine id, file path or byte count
appears anywhere.

## 4. The Arabic voice (0.1.11, 0.1.12, 0.1.14)

- Open the voice list from the reading screen's voice line. Expect rows that read "فصحى" or "عربية (مصر)"
  with a quality word and, where the engine declares one, "صوت رجالي" or "صوت نسائي". No row may show
  anything like `ar-xa-x-arc-local`, in any state, including while the list is loading or after a failure.
- Press the speaker on a row. Expect that voice to say one short sentence before you choose it.
- Choose an English voice, then play an Arabic book. Expect a refusal in plain words with two buttons: one
  opens this picker, the other opens the phone's TTS settings. Sampling an English voice is still allowed.
- Put the phone in flight mode and open the list. Expect it to load, with nothing invented about a size.

Pass = Arabic speech from an Arabic voice, and no raw engine string anywhere on the way there.

## 5. Background playback with the screen off

- Start reading, press Home, lock the screen, wait two minutes. Expect: it keeps reading, and the
  notification shows chapter n of m and sentence k of j with previous, play/pause, next and stop.
  If One UI has put the app to sleep instead, item 0 above was not done.
- Pull the headphones out. Expect: it pauses at once.
- Take a call, or start audio in another app. Expect: it pauses, and when the call ends it carries on
  from the same sentence.

Pass = reading survives the screen going off, and the three interruptions behave.

## 6. Sleep timer

- Set two minutes. Expect: it stops within one sentence of the two minutes being up and the timer shows
  as off afterwards.
- Set "stop at end of chapter". Expect: the chapter finishes and it stops at the first sentence of the
  next one instead of reading on.

Pass = both modes stop where they say they will.

## 7. Resume on the same sentence

- While it is reading, force stop the app (Settings, Apps, Rawi, Force stop). Open it, press play.
  Expect: the same sentence.
- Reboot the phone, open the app, press play. Expect: the same sentence again.

Pass = the same sentence both times, not the start of the chapter.

## 8. A chapter that is still being prepared, while paused

- Import a big scanned book. Open it and press play, then press pause within the first few seconds.
  Expect: the preparing line stays on screen with the page counter under it, moving, even though nothing
  is being read. It must not disappear when you pause.
- Wait until the counter reaches the end of the first part, then press play.
  Expect: it starts reading that part without you touching anything else.
- Open the chapter list while it is still preparing. Expect: the finished parts listed, and one row at the
  end saying the next part is being read now, with the same counter. That row is not tappable.
- Leave the reader, go to the library. Expect: the book's own row shows the progress bar and the counter,
  not only the line at the top.

Pass = nothing on screen looks frozen at any point, and the numbers agree with each other.

## 9. The scan disappearing while a book is open

- Open a scanned book. Expect the page itself, with the marker on the word being read.
- Delete the scan: library, the book's row, "احذف النسخة", confirm. Open the book again.
  Expect our own text pages in place of the page image, and reading carrying on from the same sentence.
  Not a blank white area, and not a dialog to dismiss first.
- Do the same with a book imported before scans were kept. Same expectation.

Pass = the reading surface is always something to read, and the text still works after the scan is gone.

## 9b. The marker on a page with a replacement in it (0.1.20)

- Add a replacement (settings, the pencil icon) that rewrites a phrase into a different number of words, then
  open a scanned page containing that phrase and play it.
- Expect: on that sentence the marker covers the whole sentence rather than sitting on one word. On every
  other sentence it still follows the word being read.

Pass = the marker never sits on a word he is not hearing.

## 9c. A high-resolution scanned page opens (0.1.21)

- Open a 300 dpi A4 scan with the page view on, then swipe through ten pages.
- Expect: no crash, no blank page, and the text still sharp enough to read.

Pass = the app stays up on the heaviest page it is likely to meet.

## 10. The same actions under TalkBack, in Arabic

- Turn TalkBack on with the phone in Arabic. Walk the library: every icon button must announce something
  useful, including "paste text", which used to be a nameless icon.
- Open the voice list and focus a favourite star twice: it must say "add to favourites" then
  "remove from favourites", not the same word both times.
- Trigger an error (import a file that is not a book). Expect the dialog's button to say "تمام", not "OK".
- Empty the library. Expect a message that does not point at buttons that are not there.

Pass = no control announces nothing, no English word inside the Arabic screens, and focus order follows the
reading order in RTL.

## What to send back

For anything that fails: the item number, what you saw instead, and the sentence on screen when it went
wrong. A screenshot of the notification helps for item 3. If everything passes, one line saying so is
enough.

## The sitting for the redesign and the text size (three items, about five minutes)

These cover what the redesign series changed and the one setting that decides whether the app is usable
by someone who needs it. None of it has run on a phone.

1. **The phone's text size, at 200%.**
   Settings, Display, Font size, all the way up. Open a book with real text (EPUB, Word, or a PDF with a
   text layer) and read a page.
   Pass: the page's text is visibly larger, the column keeps its margins, no line is cut off at the page's
   foot, and the page number at the bottom is larger too. Then change the size back while the book is open
   and reopen it.
   Pass: the reading position comes back to the same sentence, not to the same page number - at a larger
   size the same sentence is on a later page, and the word the voice is on is marked on the page shown.

2. **A long title, cleaned.**
   Import a file whose name is a download name, like the one that started this: a book name, hyphens, and
   a site name before the extension.
   Pass: the bar and the shelf show the book's name with spaces («أيام مع الباشا»), not the file's name,
   and no `.pdf` or site name appears. A title too long for the bar ends in an ellipsis rather than being
   cut mid-letter. A name that is nothing but a site name shows as-is.

3. **The word marker.**
   Play a page of text and watch the line being read.
   Pass: a short rust-coloured rule sits under the word being spoken and moves with the voice. It is the
   position marker, not a divider: it is under one word, not across the column.

## The two states the screenshot set was missing (five minutes)

4. **A failed import.**
   Import a photo of a blank page, or a PDF with no text layer at all. Watch the library.
   Pass: the book either does not enter the shelf or sits there with a plain-Arabic reason under it, the
   app does not crash and does not sit on a spinner. The reason comes from ImportReason.kt, so the wording
   should name something he can act on: no readable text, a locked file, a format the app cannot open.
   A failure with no reason is a fail, and so is a reason that is a code or an English sentence.

5. **A phone whose TTS engine is broken or disabled.**
   How to make it happen on purpose: Settings > General management > Text-to-speech (or Settings >
   Accessibility > Text-to-speech output), then remove the Arabic voice data from the engine, or turn the
   engine off. Open a book and press play, then let it read a whole page.
   Pass: the book reads normally with the bundled voice, start to finish, and the screen says nothing at
   all about the phone. This is the case the fallback exists to survive, and a silent, complete reading is
   the correct result - not a message. A tester who expects a notice here is reporting a false bug.

6. **The notice, when the bundled voice itself cannot speak.**
   This one needs a build without the bundled voice asset (a debug build made without running
   tools/fetch-model.sh), or a sentence whose render fails. Open a book and press play.
   Pass: the phone's voice reads that sentence, and one line appears under the controls -
   «تعذر تشغيل الصوت المضمن، فيقرأ الآن بصوت الهاتف.» It appears once, cannot be tapped, cannot be
   dismissed, and no list of the phone's voices appears anywhere. A silent change of voice is a fail, and
   so is the phone's voice offered as a choice.

7. **The optional model row.**
   Open settings. The row is there with the size stated before any tap, and it is nowhere else in the app:
   not on first launch, not as a badge, not in the reading screen.
   Pass: tapping it starts a download that is allowed only on Wi-Fi; leaving the app or losing the network
   leaves the row saying the download did not finish, the book still reads, and nothing retries by itself.
   A retry only ever happens on another tap. A download that completes but does not verify must also end as
   "did not finish", never as installed.

8. **The update prompt.**
   This one cannot be reached by tapping: there is no update feed in the build, so the dialog exists in the
   code and nothing triggers it. Skip it on the phone. It is listed here so that whoever reads the list
   knows it was checked and found unreachable, rather than missed.

## Known limits that are not bugs

- A phone photo of a page is not a scan: the OCR reads clean scans at 0.00 % word error and hard phone
  photos at about 2.6 % in the harnesses, so expect a few wrong words on photographed pages.
- The online voice needs a network connection and has a daily free share; offline reading uses the
  bundled voice, with the phone's own voice only when the bundled one cannot speak (one line on the
  screen says so). The phone's voice list shows no download size, because Android's TTS API does not
  report one.
- Import and OCR run on the phone. The online voice is the one thing that leaves it: the sentence being
  read is sent to the Worker to fetch its audio. The system voice keeps everything on the device.

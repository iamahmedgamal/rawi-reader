# Five minutes on a real phone (Samsung Galaxy S26 Ultra, Android 17)

Nothing in this repo has run on a phone yet: the box that builds it has no device and no emulator, so
every reader feature below is compile-checked and logic-tested only. This page is the shortest path to
closing that gap. Five items, about five minutes, and each one says exactly what "pass" looks like.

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
https://github.com/iamahmedgamal/rawi-reader/releases/tag/reader-0.1.0-d1faf55 (private repo, so open it signed in as the owner).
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

## 2. Arabic voice

- Press play on an Arabic book. Expect: Arabic speech, not Latin letters spelled out.
- If the banner says there is no voice for this language, tap the settings button it offers, install an
  Arabic voice in the system Text-to-speech settings, come back and press play again.

Pass = Arabic speech, with the missing-voice path telling you what to do instead of failing silently.

## 3. Background playback with the screen off

- Start reading, press Home, lock the screen, wait two minutes. Expect: it keeps reading, and the
  notification shows chapter n of m and sentence k of j with previous, play/pause, next and stop.
  If One UI has put the app to sleep instead, item 0 above was not done.
- Pull the headphones out. Expect: it pauses at once.
- Take a call, or start audio in another app. Expect: it pauses, and when the call ends it carries on
  from the same sentence.

Pass = reading survives the screen going off, and the three interruptions behave.

## 4. Sleep timer

- Set two minutes. Expect: it stops within one sentence of the two minutes being up and the timer shows
  as off afterwards.
- Set "stop at end of chapter". Expect: the chapter finishes and it stops at the first sentence of the
  next one instead of reading on.

Pass = both modes stop where they say they will.

## 5. Resume on the same sentence

- While it is reading, force stop the app (Settings, Apps, Rawi, Force stop). Open it, press play.
  Expect: the same sentence.
- Reboot the phone, open the app, press play. Expect: the same sentence again.

Pass = the same sentence both times, not the start of the chapter.

## 6. A chapter that is still being prepared, while paused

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

## 7. The scan disappearing while the page view is open

- Open a scanned book with the page view on. Expect: the page image with the sentence highlighted.
- Delete the scan: library, the book's row, "delete the scan, keep the text", confirm. Reopen the book
  with the page view on.
  Expect: "the original page is not available, carry on from the text" and a "show text only" button,
  not a blank white area. Press the button: the panel closes and reading continues.
- Do the same with a book imported before scans were kept. Same expectation.

Pass = no blank panel at any point, and reading still works after the scan is gone.

## 8. The same actions under TalkBack, in Arabic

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

## Known limits that are not bugs

- A phone photo of a page is not a scan: the OCR reads clean scans at 0.00 % word error and hard phone
  photos at about 2.6 % in the harnesses, so expect a few wrong words on photographed pages.
- The online voice needs a network connection and has a daily free share; offline reading uses the
  system voice.
- Import and OCR run on the phone. The online voice is the one thing that leaves it: the sentence being
  read is sent to the Worker to fetch its audio. The system voice keeps everything on the device.

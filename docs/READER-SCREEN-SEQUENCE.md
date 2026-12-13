# The reading screen, moment by moment

What a person sees and hears, in order, from opening a book to the voice starting. Written as the
sequence of the screen, not as code. Every Arabic string here is the shipped one or a proposed one,
named by its resource key.

## 1. Library, nothing open yet
Title bar «مكتبتك», an import button, and the list. A book row carries its cover, its title, the
chapter count, and one status line. That status line is where pre-render reports itself:
`prerender_ready` = «جاهز للسمع من غير نت · ٣ من ١٢». No spinner on the row, no percentage, no toast.

Empty state: «مفيش كتب لسه» with two buttons, «استيراد ملف» and «لينك».

## 2. Import
The picker, the share intent and the pasted link all land on the same review screen, so the person
cannot tell which door they came through. While extracting, the screen shows the file name and
«بنجهز الكتاب…»; a scanned book adds the page counter from the existing copy.

The review screen shows: title, pages, chapters, and at most two notices, each one line, each with a
decision the person can make:
- scanned: «الكتاب ده صور، فهنقراه صفحة صفحة» (already shipped).
- machine-read: `import_machine_read` «نص الكتاب ده مقروء آليًا، ممكن تلاقي جمل مش مترتبة» with
  «اسمع زي ما هو» and «اختار ملف تاني».
Then one button: «ابدأ القراءة».

## 3. Opening the book
The page renders, the header shows the book title and the page, and the control row appears with
speed, size and the play button. Under it, the voice line states the voice that will read:
`voice_playing_online` «شاكر (مصري)، بيحتاج نت». Nothing plays until play is pressed.

## 4. Pressing play, network up, nothing rendered yet
The play button becomes pause immediately, so the press is acknowledged before anything is known about
the audio. The sentence being read is marked on the page in place; there is no spinner over the text
and no dialog. If the first audio has not arrived within about 1.5 seconds, a thin progress line
appears under the control row and nowhere else, and it disappears when the voice starts.

On success: the first words arrive, typically within a second and a half, and the marker moves with
them. The voice line stays as it was.

If all three tries fail: nothing modal. The same sentence is rendered by the bundled voice and starts
within a second or two, and the voice line changes to «بيقرا بصوت راوي، من غير نت». The person is
reading, not reading about a problem.

## 5. First run, no network at all
Play is pressed, the connectivity check answers in milliseconds, and the neural attempt is skipped
entirely. The bundled voice starts within about a second, and the voice line says «بيقرا بصوت راوي،
من غير نت» from the start. No card, no message, no wait.

This is the case that has to be right: a person on a metro with a new book hears the book, in a voice
we have labelled honestly, within a second or two.

## 6. When the bundled voice cannot speak
A debug build with no bundled model, or a sentence it fails on: the voice line becomes one sentence,
`voice_unavailable_now` «مفيش صوت متاح دلوقتي», with one text button beside it, «اقرأ بصوت الهاتف»
(`voice_use_phone`). The phone's own voice is never chosen for the person; it is only ever the result
of pressing that button.

## 7. While reading
The pre-render pass runs behind the reader, bounded to the current chapter and the next. Nothing about
it appears on the reading screen. The library row's `prerender_ready` line advances the next time the
library is seen. On a rate limit or a refusal the pass stops and resumes later on its own; the person
is never told, because nothing they asked for has failed.

## 8. Turning pages and changing chapters
The pass follows the chapter the reader is in: the window slides forward and the old chapter's audio
stays on disk until the cache budget or the storage floor evicts it, oldest first. A chapter already
rendered plays instantly, which is the whole point: on the metro the marker moves and the voice is the
one he chose.

## 9. When storage runs low
The pass stops at the floor and evicts nothing the reader is using. No dialog, no warning: the library
line simply stops advancing. The app never takes the last half gigabyte.

## 10. Screen off, app in the background
The existing foreground-service notification keeps the title and play/pause. Rendering continues while
the app is alive and stops when the process dies; the cursor is on disk, so the next open resumes.

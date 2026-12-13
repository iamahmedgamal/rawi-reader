# The library and the import, moment by moment

Same form as docs/READER-SCREEN-SEQUENCE.md: what a person sees, in order, not what the code does.
Part A and B describe the app as it is built today, read out of LibraryScreen.kt, LibraryView.kt,
LibraryTopBar.kt and MainActivity.kt. Part C is the one screen that does not exist yet, and the reason
this document was written.

## Part A - the library, as built

1. First open, no books. Centred title «ابدأ بأول كتاب», body «المكتبة فاضية. اختار ملف من الموبايل،
   أو الصق لينك أو نص.» (`lib_empty_title`, `lib_empty_body`). One button, «استيراد».
2. The shelf. Each book is a cell with its cover, its title, and exactly one line under it. That line
   is chosen by `LibraryView.cellOf`, in this priority: finished, then still being prepared, then a
   note about a place that had to move, then the page, then the chapter, then «لسه ما بدأتش».
   A book shows one line and never two, and never a made-up position.
3. A book being prepared from a scan shows a progress bar and «بيتجهز: %1$d من %2$d»
   (`lib_scanning_progress`). It updates while the OCR runs and disappears when the book is whole.
4. The top bar says «المكتبة» and carries one action in a release build: the settings gear. Tools,
   language and replacements stay in debug builds only.
5. Tapping a book opens it at the reader, at the place it was left. Nothing plays until play is pressed.
6. The row menu carries «حذف» with the sentence «تحذف "%1$s"؟ النص والصفحات ومكانك في الكتاب
   هيتمسحوا.» (`delete_ask`). It names everything that goes, not just the file.
7. New with pre-render: the one line under a book also states what is ready to listen offline,
   `prerender_ready` «جاهز للسمع من غير نت · ٣ من ١٢». It replaces nothing: a book with a page
   position shows its position, and the offline line appears on the book's own detail row, so the shelf
   never carries two competing facts.

## Part B - the four import doors, as built

The library's «استيراد» opens a sheet with three rows: «من ملف» / «ملف PDF أو EPUB أو وورد»,
«من رابط» / «صفحة أو مقال من النت», «نص ملصوق» / «الكلام اللي في الحافظة». A share from another app
is a fourth door that skips the sheet.

What happens on each, in the build as it stands:
- While it runs, the screen is busy and nothing else changes. There is no progress line and no cancel.
- On success the app opens the book in the reader immediately (`Reader.open(..., play = false)`,
  `screen = "reader"`). **There is no review screen.** The three doors and the share all land in the
  same place, but that place is the reading screen, not a review of what was imported.
- After the reader opens, up to two things may appear over it: the unreadable-pages dialog
  (`import_unreadable_pages`, with the four Arabic plural forms) when pages were dropped, and, in a
  build with no bundled voice and no Arabic voice on the phone, the voice sheet.
- On failure the person gets one dialog: «مقدرناش نستورد الملف: %1$s» (`import_failed`) where the
  reason is one of the plain sentences `import_reason_*` — «مفيش نت», «الملف مش مدعوم», «اللينك مش
  مقال», «مفيش نص مقروء في الملف», «الملف فاضي», «مقدرناش نفتح الملف», «الملف مقفول بكلمة سر»,
  «دي صيغة .doc القديمة، حولها لـ.docx», «حصلت مشكلة ومقدرناش نعرف سببها».
- A locked PDF is the one failure with a fix: the dialog asks for the password and retries in place,
  and a wrong password gets its own sentence rather than the same one twice.

## Part C - the import review screen, which does not exist yet

Everything that can go wrong with a book is currently discovered after the reader has opened it, in a
dialog over the text. That is the wrong moment: a person who has just opened a book wants to read, not
to answer questions about it. The review screen is the place where the file's condition is stated
before reading begins, once, in at most two lines.

Sequence to build:
1. After a successful extraction, and before the reader opens, one screen: cover, title, «%d صفحة ·
   %d فصل», and a preview of the first paragraph.
2. At most two notices, each one line, each with a decision:
   - scanned: «الكتاب ده صور، فهنقراه صفحة صفحة» - informational, no button (it is already prepared
     in the background).
   - pages dropped: the existing `import_unreadable_pages` sentence, informational.
   - machine-read: `import_machine_read` «نص الكتاب ده مقروء آليًا، ممكن تلاقي جمل مش مترتبة» with
     «اسمع زي ما هو» and «اختار ملف تاني».
   If there are three, show the two that change what the person will hear and fold the third into the
   book's detail row.
3. One primary button: «ابدأ القراءة». It opens the reader at the first sentence and does not play.
4. «اختار ملف تاني» returns to the sheet with the same file still selected, so the mistake is cheap.
5. Never a modal over the reading screen again: the unreadable-pages dialog and the machine-read notice
   move here, and the reader opens clean.

Until this screen exists, the device test's import steps (docs/DEVICE-TEST-IMPORT-AR.md, items 1-3)
must be read as "lands in the reader at the first page, with the unreadable-pages dialog if any",
because that is what the build does today. That document is written for the review screen on purpose:
it is the acceptance test for Part C, not a description of the current build.

# The approved concept images, and how to regenerate them

`gen.py` renders the six concept images that were approved on 2026-12-05: the reading screen and the
library in light and dark, and the import sheet in light and dark. It writes one HTML file per image and
they are screenshotted with headless Chrome at 390x844, twice scale:

    python3 docs/concepts/gen.py
    for t in reading-light reading-dark library-light library-dark sheet-light sheet-dark; do
      google-chrome --headless=new --disable-gpu --hide-scrollbars --force-device-scale-factor=2 \
        --window-size=390,844 --screenshot=$t.png file://$PWD/$t.html
    done

The colours in the script are the app's own: light #FAF6EF on #1F1B16 with #B4532A, dark #17130F on
#E9E1D6 with the #E8A07A tint. Arabic is shaped and laid out by Chrome with the system Noto faces, so what
the images show is what a real RTL layout does, not a drawing of one.

The two screens in the app that implement this are the reading screen (`ReaderScreen` in `MainActivity.kt`,
`TextPageSurface`/`PageRender`) and the library (`LibraryScreen.kt`). The shelf, the sheet and the speed
chip are in the tree; the sentence column in the top third is not.

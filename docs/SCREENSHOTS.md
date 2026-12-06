# Rendered frames: how to run them, and what they are

There is no emulator and no phone on the build box, so a screenshot used to mean a drawing. The frames
are now produced by `app/src/test/java/com/iamahmedgamal/reader/ScreenShots.kt`: Robolectric with
`GraphicsMode.NATIVE` renders the real composables at a stated device (`ar-rEG-w411dp-h891dp-xxhdpi`,
sdk 31) and Roborazzi writes the PNGs.

## Running them on this box

```
gradle --no-daemon --max-workers=1 -Pscreens=true \
  -Dorg.gradle.jvmargs="-Xmx700m -XX:MaxMetaspaceSize=320m" \
  :app:testDebugUnitTest --tests "*ScreenShots.settingsSheet*"
```

Frames land in `app/build/screenshots/`.

**The full class does not fit in this box.** 29 frames in one run OOM-kill the test JVM
(`Process 'Gradle Test Executor' finished with non-zero exit value 137`) even with the stated 640m heap:
the machine has 2 GB in total, and Gradle plus the Robolectric runtime plus one Compose tree is close to
the ceiling. Run the frames **by name in batches**, one or two tests at a time. A bigger machine can
raise the heap with `-PtestHeap=2g`.

The heap cap itself is in `app/build.gradle.kts` (`maxHeapSize`, default `640m`) because inheriting the
default got the process killed with no error that pointed at memory.

## What the frames are not

They are Robolectric renders at stated device qualifiers, not screenshots off a phone. Layout, RTL order,
type, colour and insets driven by the composition are the app's own. Hinting, OEM font substitution, the
gesture bar and anything driven by a real window inset are not in the frame: `navigationBarsPadding()`
renders as zero here, so an inset fix is code-verified until a device shows it.

## Current frames

`library-empty`, `library-books`, `library-books-dark`, `library-covers`, `library-add-sheet`,
`library-add-sheet-dark`, `library-topbar`, `library-topbar-dark`, `reader-bar`, `reader-bar-long`,
`reader-chips`, `reader-chips-200`, `reading-column`, `reading-column-long`, `reading-column-small`,
`reading-anchor-100`, `reading-anchor-200`, `title-fit-360-light`, `title-fit-360-dark`,
`title-fit-430-light`, `title-fit-430-dark`, `voice-picker`, `update-prompt-light`,
`update-prompt-dark`, `settings-sheet`, `settings-sheet-dark` (amoled).

A frame is evidence of the commit it was rendered from. Re-render before quoting one.

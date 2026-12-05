# Frames of the real screens, on the JVM: what was tried and what stopped it

There is no phone and no emulator on this box (no /dev/kvm, no vmx/svm, 2 GB of RAM, an SDK without
`emulator` or `system-images`). A screenshot of the real screen therefore has to be rendered on the JVM.
Two harnesses were tried on 2026-12-05 and neither produced a frame yet. This file keeps the code and the
exact failure of each, so the next attempt starts where this one stopped instead of from the beginning.

## What is here

- `ScreenShots.kt.txt` - the Roborazzi test: three frames of `LibraryScreen` (empty, with books, with books
  in dark), the app's own light and dark schemes, `@Config(sdk = [34], qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")`
  for an Arabic phone at normal font scale. Drop it at `app/src/test/java/com/iamahmedgamal/reader/ScreenShots.kt`.
- `build-changes.patch` - the build and manifest changes it needs, as a patch against commit `44bc5ea`.

## Paparazzi: blocked by the Kotlin version

- 2.0.0-alpha05.1 refuses to configure: "Dependency requires at least JVM runtime version 21", and the
  toolchain here is JDK 17.
- 1.3.5 configures but raises Kotlin to 2.0, and the build then fails with "Starting in Kotlin 2.0, the
  Compose Compiler Gradle plugin is required when compose is enabled". Adopting it means migrating the app
  to Kotlin 2.0 and the Compose compiler plugin - a build-system change, not a screenshot.

## Roborazzi: blocked by the time a frame takes on this box

Roborazzi 1.26.0 with Robolectric 4.14.1 configures and runs, and the tests reach Robolectric: the first
attempt failed only because `createComposeRule` needs an activity in the manifest, fixed by adding
`androidx.activity.ComponentActivity` (non-exported, no intent filter) to the app manifest - that is in the
patch. After that fix the run does not finish: `:app:testReleaseUnitTest` was killed at 100 s six times in a
row, with no frame and no test-results file written, including a run filtered to a single test method and a
run where the tests are skipped by an assumption. The cost is in Robolectric's own setup (loading the
`android-all-instrumented` jar for API 34) on 2 GB, not in the render.

## What works now (2026-12-06)

The JVM path does work on this box, one test per Gradle invocation:

```
gradle --no-daemon -Dorg.gradle.workers.max=1 \
  -Dorg.gradle.jvmargs="-Xmx1100m -XX:MaxMetaspaceSize=256m" \
  :app:testReleaseUnitTest --tests "com.iamahmedgamal.reader.ScreenShots.<test>" -Pscreens=true
```

About 36 seconds a frame, at `@Config(sdk = [31])` and `@GraphicsMode(NATIVE)`. The frames land in
`app/build/screenshots/`.

**Run one test per invocation.** All seven in one invocation dies with exit 137 (out of memory) after three
frames, and the Gradle output only says the test task failed. This is not a broken build: it is the memory
budget, and the next agent should not spend an hour on it.

Two things the harness cannot do, both found by printing numbers next to the picture rather than by reading
the code:

- `android.graphics.pdf.PdfRenderer` does not work under Robolectric: it returns nothing, so `Covers.render`
  gives `made=null`. A frame that needs a real page image has to be given one (`pdftoppm` on the same PDF is
  what the covers frame used, and the frame then proves the display path, not the renderer).
- `Bitmap.getPixels` needs `stride >= width`, and a wrong stride throws inside whatever `runCatching` wraps it,
  so the failure looks like "no cover" rather than a crash. Print the numbers.

**Revert the harness before a commit:** `git checkout app/build.gradle.kts app/src/main/AndroidManifest.xml &&
rm -rf app/src/test`.

#!/usr/bin/env bash
# The push trigger on work branches watches tests/**: this file is the cheapest path in that list, so a
# one-line change here is how the trigger is proved to fire without touching the app.
# Evidence that can come from a previous run is not evidence.
# Three greens tonight were artifacts rather than results: a render that lied about two words because
# of its face and size, a guard that kept passing because the failure had changed shape, and a jar from
# an earlier session reporting ALL PASS for code it never compiled. Hence: every jar is deleted before
# it is built, and every suite names its own file set here rather than in anyone's memory.
#
# Runs the JVM harnesses that need no Android, with the exact file set each one needs.
# A full run is about two minutes on the build box: eleven suites, each compiled from source. To run a
# subset, name the labels: SUITES=phaseone,speakrules ./tests/run-jvm.sh
# The file sets live here because guessing them costs a compile per guess, and a suite nobody can
# rebuild is a suite that rots. Suites that need Android (SessionCheck, ImportCheck, TestMain) are
# listed at the bottom with what they are missing, so the gap is visible rather than forgotten.
set -u
cd "$(dirname "$0")/.."

KOTLINC=${KOTLINC:-/tmp/kotlinc/bin/kotlinc}
if [ -n "${JAVA_HOME:-}" ]; then PATH="$JAVA_HOME/bin:$PATH"; fi
OUT=${OUT:-/tmp/jvm-suites}
mkdir -p "$OUT"
SRC=app/src/main/java/com/iamahmedgamal/reader

fails=0

# The Arabic copy rules are a check, not a note (docs/ARABIC-COPY.md).
if command -v python3 >/dev/null; then
  if ! python3 tests/copy-check.py | tail -1 | grep -q "ALL PASS"; then
    echo "copy: FAILED (run python3 tests/copy-check.py)"; fails=$((fails+1))
  else
    echo "copy: ALL PASS"
  fi
else
  echo "copy: SKIPPED, no python3"
fi

JSOUP=$(find "${HOME}/.gradle" -name "jsoup-*.jar" 2>/dev/null | head -1)
# PdfWords.kt needs the PDF library on the classpath too, or the suite cannot compile at all
PDFBOX=$(find "${HOME}/.gradle" -name "*pdfbox*.jar" 2>/dev/null | head -1)

run() { # run <suite class> <label> <files...>
  local cls=$1 label=$2; shift 2
  # SUITES=phaseone,speakrules runs just those; the default runs everything
  case ",${SUITES:-all}," in *,all,*|*,"$label",*) ;; *) return;; esac
  local jar="$OUT/$label.jar"
  # a stale jar from an earlier run will happily print ALL PASS for a suite that no longer compiles,
  # which is how a green line can be a lie: always build into a fresh file
  rm -f "$jar"
  local cpflag=()
  # every suite gets the two libraries the sources need to compile at all (PdfWords.kt needs PDFBox, the
  # HTML path needs jsoup); a suite that adds its own CP adds to these rather than replacing them
  local libs="${CP:-}${CP:+:}$JSOUP${PDFBOX:+:$PDFBOX}"
  [ -n "$libs" ] && cpflag=(-cp "$libs")
  if ! bash "$KOTLINC" "${cpflag[@]}" "$@" -include-runtime -d "$jar" > "$OUT/$label.log" 2>&1; then
    echo "BUILD FAILED $label (see $OUT/$label.log)"; fails=$((fails+1)); return
  fi
  local last
  last=$(java -Dfile.encoding=UTF-8 -cp "$jar${libs:+:$libs}" "$cls" 2>&1 | tail -1)
  echo "$label: $last"
  # a check written by another lane prints its own summary line ("12 checks, 0 failed")
  case "$last" in ALL\ PASS*|*"0 failed"*) ;; *) fails=$((fails+1));; esac
}

run UiCheckKt ui \
  "$SRC/PagePane.kt" "$SRC/PageRender.kt" "$SRC/ui/ReadingWindow.kt" tests/UiCheck.kt

run ReaderChapterPositionCheckKt readerposition \
  "$SRC/ui/ReaderChapterPosition.kt" tests/ReaderChapterPositionCheck.kt

run LibraryViewCheckKt libview \
  "$SRC/ui/LibraryView.kt" "$SRC/data/Library.kt" "$SRC/data/Doc.kt" tests/LibraryViewCheck.kt

run PageMarksKt pagemarks \
  "$SRC/extract/PageText.kt" "$SRC/extract/PageFlow.kt" "$SRC/extract/ArabicFix.kt" "$SRC/extract/Text.kt" "$SRC/data/Doc.kt" tests/PageMarks.kt

run BookBandsKt bookbands \
  "$SRC/extract/PageText.kt" "$SRC/extract/PageFlow.kt" "$SRC/extract/ArabicFix.kt" "$SRC/extract/Text.kt" "$SRC/data/Doc.kt" tests/BookBands.kt

run FurnitureCheckKt furniture \
  "$SRC/extract/PageFlow.kt" "$SRC/extract/ArabicFix.kt" "$SRC/extract/Text.kt" "$SRC/data/Doc.kt" tests/FurnitureCheck.kt

run SleepTimerCheckKt sleeptimer \
  "$SRC/player/SleepTimer.kt" tests/SleepTimerCheck.kt

run WordFitCheckKt wordfit \
  "$SRC/ui/WordFit.kt" tests/WordFitCheck.kt

run BidiCheckKt bidi \
  "$SRC/ui/Titles.kt" "$SRC/ui/LangTag.kt" tests/BidiCheck.kt

run NotificationTextCheckKt notiftext \
  "$SRC/player/NotificationText.kt" tests/NotificationTextCheck.kt

run VoiceLabelCheckKt voicelabel \
  "$SRC/player/VoiceLabel.kt" tests/VoiceLabelCheck.kt

run TinyVocaCheckKt tinyvoca \
  "$SRC/player/BundledVoice.kt" "$SRC/player/TinyVoca.kt" "$SRC/voice/ArabicG2P.kt" "$SRC/voice/ArabicStress.kt" tests/TinyVocaCheck.kt

run ImportReasonCheck importreason \
  "$SRC/extract/ImportReason.kt" "$SRC/extract/ImportException.kt" tests/ImportReasonCheck.kt

run ImportLimitsCheckKt importlimits \
  "$SRC/extract/ImportReason.kt" "$SRC/extract/ImportException.kt" "$SRC/extract/ImportLimits.kt" tests/ImportLimitsCheck.kt

run NumberWordsCheckKt numberwords \
  "$SRC/extract/NumberWords.kt" "$SRC/extract/Text.kt" "$SRC/data/Doc.kt" tests/NumberWordsCheck.kt

# The reader's text size and leading: pure arithmetic, so it runs here without a phone. The buttons must
# stop at the ends of the range, and what is stored must already be inside it.
run com.iamahmedgamal.reader.TextSizeCheck textsize \
  "$SRC/ui/TextSize.kt" tests/TextSizeCheck.kt

# Search inside a book: the fold that makes a voweled word match a plain one, the floor under a query,
# and the chapter and sentence a hit points at.
run SearchBookCheckKt searchbook \
  "$SRC/extract/SearchBook.kt" "$SRC/extract/Text.kt" "$SRC/data/Doc.kt" tests/SearchBookCheck.kt

# PdfTools is the one file in the app that speaks the PDF library directly (merge, split, unlock,
# compress), and it had a suite nobody ran: PdfToolsCheck was in the tree, in no run line, and written
# against a jar this machine did not have. It runs now, against Apache PDFBox 2.0.27 in tests/lib, the
# version tom_roush's Android port mirrors. The port itself cannot run on a JVM (android.util.Log).
PDFLIB="tests/lib/pdfbox-2.0.27.jar:tests/lib/fontbox-2.0.27.jar:tests/lib/commons-logging-1.2.jar"
if [ -f tests/lib/pdfbox-2.0.27.jar ]; then
  CP="$PDFLIB" run PdfToolsCheckKt pdftools \
    "$SRC/tools/PdfTools.kt" "$SRC/tools/TextTools.kt" "$SRC/extract/NumberWords.kt" \
    "$SRC/extract/ArabicFix.kt" "$SRC/extract/Text.kt" "$SRC/data/Doc.kt" \
    tests/PdfJvmAliases.kt tests/PdfToolsCheck.kt
else
  echo "pdftools: SKIPPED, tests/lib jars missing (run tools/fetch-test-jars.sh)"
fi

run ArabicFixCheckKt arabicfix \
  "$SRC/extract/ArabicFix.kt" "$SRC/extract/Text.kt" "$SRC/data/Doc.kt" tests/ArabicFixCheck.kt

run ArabicTextPrepCheckKt textprep \
  "$SRC/voice/ArabicTextPrep.kt" tests/ArabicTextPrepCheck.kt

run DiacritizerCheckKt diacritizer \
  $SRC/player/Diacritizer.kt tests/DiacritizerCheck.kt
run CattCheckKt catt \
  $SRC/voice/CattTokenizer.kt $SRC/voice/CattChunker.kt $SRC/voice/CattArchive.kt tests/CattCheck.kt
run VoiceFallbackCheckKt voicefallback \
  $SRC/player/VoiceFallback.kt tests/VoiceFallbackCheck.kt

# The offline promise: render once, store, replay from disk with no network. Pure by construction.
run com.iamahmedgamal.reader.player.VoiceChoiceCheckKt voicechoice \
  "$SRC/player/VoiceChoice.kt" tests/VoiceChoiceCheck.kt
run com.iamahmedgamal.reader.player.NeuralCacheCheckKt neuralcache \
  "$SRC/player/NeuralCache.kt" "$SRC/player/AudioCache.kt" "$SRC/player/AudioFiles.kt" tests/NeuralCacheCheck.kt
run VowelGuessCheckKt vowels \
  $SRC/voice/ArabicVowelGuess.kt $SRC/voice/ArabicG2P.kt $SRC/voice/LexiconReader.kt tests/VowelGuessCheck.kt
run VoiceGuardCheckKt voiceguard \
  "$SRC/player/VoiceGuard.kt" tests/VoiceGuardCheck.kt

run ThemeChoiceCheckKt themechoice \
  "$SRC/ui/ThemeChoice.kt" tests/ThemeChoiceCheck.kt

run PiperCheckKt piper \
  "$SRC/player/BundledVoice.kt" "$SRC/player/PiperVoice.kt" "$SRC/voice/ArabicG2P.kt" tests/PiperCheck.kt

run WordTimingCheckKt wordtiming \
  "$SRC/player/WordTimings.kt" "$SRC/player/WordHighlight.kt" "$SRC/extract/PageAlign.kt" \
  "$SRC/voice/ArabicG2P.kt" \
  "$SRC/extract/Json.kt" tests/WordTimingCheck.kt

run SpeechRouteCheckKt route \
  "$SRC/player/SpeechRoute.kt" "$SRC/extract/NumberWords.kt" "$SRC/extract/Text.kt" \
  "$SRC/data/Doc.kt" tests/SpeechRouteCheck.kt

if [ -n "$JSOUP" ]; then
  p1=$(ls "$SRC"/extract/*.kt | grep -v -E '(^|/)Ocr\.kt$|OcrService\.kt$|Importer\.kt$|PdfWords\.kt$|OcrRepair\.kt$')
  run PhaseOneCheckKt phaseone $p1 \
    "$SRC/data/Doc.kt" "$SRC/data/Library.kt" "$SRC/data/ReplacementRules.kt" \
    "$SRC/player/Position.kt" "$SRC/player/SleepTimer.kt" "$SRC/player/PlaybackPlan.kt" \
    "$SRC/player/SpeakRules.kt" "$SRC/player/Resume.kt" tests/Known.kt tests/PhaseOneCheck.kt
else
  echo "phaseone: SKIPPED, jsoup jar not found in ~/.gradle"; fails=$((fails+1))
fi

run VoiceCastCheckKt voicecast \
  "$SRC/player/VoiceCast.kt" "$SRC/extract/DialogueCues.kt" tests/VoiceCastCheck.kt

run WordHighlightCheckKt wordhighlight \
  "$SRC/player/WordHighlight.kt" "$SRC/player/WordTimings.kt" "$SRC/extract/PageAlign.kt" \
  "$SRC/extract/Json.kt" "$SRC/voice/ArabicG2P.kt" tests/WordHighlightCheck.kt

run GeneratedAudioFilesCheckKt generatedaudio \
  "$SRC/player/GeneratedAudioFiles.kt" "$SRC/player/AudioFiles.kt" tests/GeneratedAudioFilesCheck.kt

run ClipResumeCheckKt clipresume \
  "$SRC/player/ClipResume.kt" "$SRC/player/WordTimings.kt" "$SRC/extract/Json.kt" "$SRC/voice/ArabicG2P.kt" tests/ClipResumeCheck.kt

run LocalNarrationWatchCheckKt localnarrationwatch \
  "$SRC/player/LocalNarrationWatch.kt" tests/LocalNarrationWatchCheck.kt

run SpeakRulesCheckKt speakrules \
  "$SRC/player/SpeakRules.kt" "$SRC/player/Resume.kt" "$SRC/player/VoicePrivacy.kt" tests/SpeakRulesCheck.kt

run ResumeCheckKt resume \
  "$SRC/player/Resume.kt" "$SRC/player/VoicePick.kt" "$SRC/player/UtteranceWatch.kt" "$SRC/player/Restart.kt" "$SRC/player/SpeedChoice.kt" tests/ResumeCheck.kt

run ToolsCheckKt tools \
  "$SRC/tools/TextTools.kt" "$SRC/extract/NumberWords.kt" "$SRC/extract/Text.kt" \
  "$SRC/data/Doc.kt" "$SRC/data/Sizes.kt" "$SRC/data/ReplacementRules.kt" tests/ToolsCheck.kt

run SessionCheckKt session \
  "$SRC/data/Doc.kt" "$SRC/extract/Paragraphs.kt" "$SRC/extract/Text.kt" \
  "$SRC/extract/PageFlow.kt" "$SRC/extract/ArabicFix.kt" "$SRC/player/PlaybackPlan.kt" \
  "$SRC/player/Position.kt" "$SRC/player/SleepTimer.kt" tests/Known.kt tests/SessionCheck.kt

# SessionCheck has a whole-book pass that only runs when it is handed a fixture directory, and a check
# nobody passes an argument to is a check that never runs. This is the real-book end-to-end: 5 chapters,
# 100 sentences, 28 paragraphs, one play per sentence, one fetch per paragraph, resume on the same sentence.
case ",${SUITES:-all}," in
  *,all,*|*,session,*)
    if [ -f "$OUT/session.jar" ] && [ -d tests/fixtures/big/raw ]; then
      if java -Dfile.encoding=UTF-8 -cp "$OUT/session.jar${JSOUP:+:$JSOUP}${PDFBOX:+:$PDFBOX}" \
           SessionCheckKt tests/fixtures/big 2>&1 | tail -1 | grep -q "ALL PASS"; then
        echo "session-book: ALL PASS"
      else
        echo "session-book: FAILED (whole-book pass)"; fails=$((fails+1))
      fi
    fi ;;
esac

run ChapteringCheckKt chaptering \
  "$SRC/data/Doc.kt" "$SRC/extract/Text.kt" "$SRC/extract/Chaptering.kt" \
  "$SRC/extract/ChapterPages.kt" tests/ChapteringCheck.kt

if [ -n "$JSOUP" ]; then
  imp=$(ls "$SRC"/extract/*.kt | grep -v -E '(^|/)Ocr\.kt$|OcrService\.kt$|Importer\.kt$|PdfWords\.kt$|OcrRepair\.kt$')
  CP="$JSOUP" run ImportCheckKt import $imp "$SRC/data/Doc.kt" "$SRC/data/ReplacementRules.kt" tests/ImportCheck.kt
else
  echo "import: SKIPPED, jsoup jar not found in ~/.gradle"; fails=$((fails+1))
fi

# TestMain needs the widest set: the extract readers, the audio cache and the network policy classes.
# The list is explicit on purpose: a glob drags in Android files and the failure then looks like a
# missing class rather than a wrong file set.
if [ -n "$JSOUP" ]; then
  tm=$(ls "$SRC"/extract/*.kt | grep -v -E '(^|/)Ocr\.kt$|OcrService\.kt$|Importer\.kt$|PdfWords\.kt$|OcrRepair\.kt$')
  run TestMainKt main $tm \
    "$SRC/data/Doc.kt" "$SRC/data/ReplacementRules.kt" \
    "$SRC/player/AudioCache.kt" "$SRC/player/AudioFiles.kt" "$SRC/player/CachedAudio.kt" \
    "$SRC/player/ClipSession.kt" "$SRC/player/ClipFetcher.kt" "$SRC/player/Position.kt" \
    "$SRC/player/PlaybackPlan.kt" "$SRC/player/SleepTimer.kt" "$SRC/player/Resume.kt" \
    "$SRC/player/VoicePick.kt" "$SRC/player/WordHighlight.kt" "$SRC/player/WordTimings.kt" \
    "$SRC/player/Utterance.kt" "$SRC/player/ProviderPolicy.kt" "$SRC/player/ProxyClient.kt" \
    "$SRC/player/ProxyThrottle.kt" "$SRC/player/HttpTransport.kt" "$SRC/player/SpeechEngine.kt" \
    "$SRC/voice/ArabicG2P.kt" tests/Known.kt tests/TestMain.kt
else
  echo "main: SKIPPED, jsoup jar not found in ~/.gradle"; fails=$((fails+1))
fi

# Android's org.json is available at runtime. The JVM recovery suite uses the test-only jar fetched
# by tools/fetch-test-jars.sh, so it can exercise the exact atomic storage and OCR checkpoint logic.
if [ -f tests/lib/json-20240303.jar ]; then
  CP="tests/lib/json-20240303.jar" run RawiRecoveryCheckKt recovery \
    "$SRC/data/BookFiles.kt" "$SRC/data/OcrCheckpoint.kt" "$SRC/data/Doc.kt" \
    "$SRC/extract/OcrLanguage.kt" "$SRC/extract/PageText.kt" "$SRC/extract/PageFlow.kt" "$SRC/extract/Text.kt" \
    "$SRC/extract/ArabicFix.kt" "$SRC/extract/PageAlign.kt" "$SRC/extract/LineOrder.kt" tests/RawiRecoveryCheck.kt
else
  case ",${SUITES:-all}," in *,all,*|*,recovery,*) echo "recovery: FAILED, tests/lib JSON jar missing (run tools/fetch-test-jars.sh)"; fails=$((fails+1));; esac
fi

run PendingPdfImportCheckKt pendingpdf \
  "$SRC/extract/PendingPdfImport.kt" tests/PendingPdfImportCheck.kt

run PageCheckKt pagecheck \
  "$SRC/pager/PageLayout.kt" "$SRC/pager/GeneratedPageCursor.kt" "$SRC/extract/PageAlign.kt" "$SRC/extract/Text.kt" \
  "$SRC/data/Doc.kt" "$SRC/extract/Json.kt" "$SRC/extract/PageTrim.kt" "$SRC/player/WordHighlight.kt" \
  "$SRC/player/WordTimings.kt" "$SRC/voice/ArabicG2P.kt" tests/PageCheck.kt

run ChapterFlowCheckKt chapterflow \
  "$SRC/data/Doc.kt" "$SRC/extract/PageFlow.kt" "$SRC/extract/Paragraphs.kt" \
  "$SRC/extract/Text.kt" "$SRC/extract/Chaptering.kt" "$SRC/extract/ArabicFix.kt" \
  tests/Known.kt tests/ChapterFlowCheck.kt

run PaddlePhysicalLayoutCheckKt paddlephysical \
  "$SRC/extract/PageText.kt" "$SRC/extract/PageFlow.kt" "$SRC/extract/Text.kt" \
  "$SRC/extract/ArabicFix.kt" "$SRC/extract/LineOrder.kt" "$SRC/extract/PaddleLayout.kt" \
  "$SRC/extract/OcrLanguage.kt" "$SRC/extract/PageAlign.kt" tests/PaddlePhysicalLayoutCheck.kt

echo
if [ "$fails" -eq 0 ]; then echo "ALL SUITES PASS"; else echo "$fails SUITE(S) FAILED"; fi

# Not runnable here yet, and why:
# Nothing is left unrun. TestMain needed only its exact file set, the jsoup jar from the Gradle cache
# and the two pure splits (ReplacementRules, ImportException); it never needed the Tesseract engine.
# SessionCheck needs none of the audio classes: it walks import -> paragraphs -> plan -> sleep -> resume,
# so the file set above is the whole of what it uses. It only looked unbuildable because a broad file set
# dragged the audio classes in.
# ImportCheck runs now: the replacement rules and ImportException were split out of their Android
# files, and jsoup comes from the Gradle cache. That is the shape of the work left for the other two.
# To bring them in, split the Android-facing halves behind small interfaces so the pure part compiles
# on the JVM; that is a real refactor, not a flag.
exit "$fails"

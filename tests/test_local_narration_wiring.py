"""Source-wiring regression guard. Pure JVM watchdog tests cover the state transitions separately."""
from pathlib import Path
import unittest

ROOT = Path(__file__).resolve().parents[1]
SRC = ROOT / "app/src/main/java/com/iamahmedgamal/reader"
SERVICE = (SRC / "player/ReadingService.kt").read_text()
ACTIVITY = (SRC / "MainActivity.kt").read_text()

def section(src, first, next_marker):
    return src.split(first, 1)[1].split(next_marker, 1)[0]

class LocalNarrationWiring(unittest.TestCase):
    def test_failure_survives_pause_publish(self):
        mark = section(SERVICE, "private fun markNeedsNetwork", "private fun backoffMs")
        self.assertLess(mark.index("voiceNeedsNetwork = true"), mark.index("pauseNow()"))
        pause = section(SERVICE, "private fun pauseNow()", "private fun stopAll")
        self.assertIn("publish()", pause)
        state = section(SERVICE, "private fun publishState()", "private fun publish()")
        self.assertIn("voiceNeedsNetwork = Reader.state.value.voiceNeedsNetwork", state)
        self.assertIn("voiceNeedsNetworkReason = Reader.state.value.voiceNeedsNetworkReason", state)

    def test_timeout_uses_safe_same_sentence_pause(self):
        render = section(SERVICE, "private fun speakOnDevice", "private fun writeTimings")
        self.assertIn("localRenderWatch.timeout(ticket)", render)
        self.assertIn('markNeedsNetwork("local-timeout")', render)
        self.assertIn("LocalNarrationWatch.RENDER_TIMEOUT_MS", render)
        self.assertLess(render.index("localRenderWatch.finish(ticket)"), render.index("playLocalWav"))
        self.assertIn("if (!accepted || !isCurrent()) return@post", render)
        self.assertNotIn("advanceChapter()", render)

    def test_initialization_timeout_releases_loading(self):
        load = section(SERVICE, "private fun loadLocalEngine()", "private fun probeArabicVoice")
        self.assertIn("LocalNarrationWatch.LOAD_TIMEOUT_MS", load)
        deadline = section(load, "val deadline = Runnable", "main.postDelayed")
        self.assertIn("engineInitDone = true", deadline)
        self.assertIn('markNeedsNetwork("local-timeout")', deadline)
        self.assertIn("version != engineGeneration || !accepted", load)

    def test_retry_and_new_document_clear_failure(self):
        retry = section(SERVICE, "private fun retryNeural()", "private fun markNeedsNetwork")
        self.assertIn("voiceNeedsNetwork = false", retry)
        self.assertIn("loadLocalEngine()", retry)
        opening = section(SERVICE, "private fun openDoc", "store.lastDocId = id")
        self.assertIn("voiceNeedsNetwork = false", opening)
        play = section(SERVICE, "private fun playNow()", "private fun openLast")
        self.assertIn("voiceNeedsNetwork = false", play)

    def test_localized_timeout_and_private_text(self):
        self.assertIn('st.voiceNeedsNetworkReason == "local-timeout" -> R.string.voice_local_timeout_body', ACTIVITY)
        for folder in ("values", "values-ar"):
            self.assertIn('name="voice_local_timeout_body"', (ROOT / f"app/src/main/res/{folder}/strings.xml").read_text())

if __name__ == "__main__":
    unittest.main()

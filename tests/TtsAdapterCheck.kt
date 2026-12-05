import com.iamahmedgamal.reader.player.TtsAdapter
import com.iamahmedgamal.reader.player.TtsBackend
import com.iamahmedgamal.reader.player.TtsProgress
import com.iamahmedgamal.reader.player.TtsQueue
import java.io.File
import java.util.Locale

private class FakeEngine : TtsBackend<String> {
    val calls = mutableListOf<Any>()
    override val defaultEngine = "fake"
    override val voices = setOf("arabic")
    override var voice: String? = null
    private lateinit var progress: TtsProgress

    override fun configureMediaSpeech() { calls.add("media") }
    override fun setSpeechRate(rate: Float) { calls.add(rate) }
    override fun setLanguage(locale: Locale): Int { calls.add(locale); return 2 }
    override fun selectVoice(voice: String) { this.voice = voice }
    override fun setProgressListener(listener: TtsProgress) { progress = listener }
    override fun synthesizeToFile(text: String, file: File, id: String): Boolean {
        calls.add(listOf(text, file, id))
        return false
    }

    override fun speak(text: String, queue: TtsQueue, id: String) {
        calls.add(listOf(text, queue, id))
        progress.onStart(id)
        progress.onRangeStart(id, 0, text.length, 7)
        if (queue == TtsQueue.ADD) progress.onError(id) else progress.onDone(id)
    }

    override fun stop() { calls.add("stop") }
    override fun shutdown() { calls.add("shutdown") }
}

fun main() {
    val fake = FakeEngine()
    val adapter = TtsAdapter(fake)
    val locale = Locale("ar")
    val events = mutableListOf<List<Any>>()
    val probe = File("voice-probe.wav")
    adapter.configureMediaSpeech()
    adapter.setSpeechRate(0.85f)
    check(adapter.setLanguage(locale) == 2)
    check(adapter.defaultEngine == "fake" && adapter.voices == setOf("arabic"))
    adapter.selectVoice("arabic")
    check(adapter.voice == "arabic")
    check(!adapter.synthesizeToFile("اختبار", probe, "probe"))
    adapter.setProgressListener(object : TtsProgress {
        override fun onStart(id: String) { events.add(listOf("start", id)) }
        override fun onDone(id: String) { events.add(listOf("done", id)) }
        override fun onRangeStart(id: String, start: Int, end: Int, frame: Int) {
            events.add(listOf("range", id, start, end, frame))
        }
        override fun onError(id: String) { events.add(listOf("error", id)) }
    })
    adapter.speak("أول", TtsQueue.FLUSH, "9:2")
    adapter.speak("تاني", TtsQueue.ADD, "9:3")
    adapter.stop()
    adapter.shutdown()
    check(fake.calls == listOf(
        "media", 0.85f, locale, listOf("اختبار", probe, "probe"),
        listOf("أول", TtsQueue.FLUSH, "9:2"), listOf("تاني", TtsQueue.ADD, "9:3"), "stop", "shutdown",
    ))
    check(events == listOf(
        listOf("start", "9:2"), listOf("range", "9:2", 0, 3, 7), listOf("done", "9:2"),
        listOf("start", "9:3"), listOf("range", "9:3", 0, 4, 7), listOf("error", "9:3"),
    ))
    println("PASS fake engine preserves speech commands, status and callbacks through the adapter")

    val source = File("app/src/main").also { check(it.isDirectory) }
    val backend = Regex("""\b(?:TextToSpeech|UtteranceProgressListener|AndroidTtsBackend|TtsBackend)\b""")
    val remote = Regex("""\bClipFetcher\s*\(|\bProxyClient\s*\.\s*enqueue\b""")
    val allowed = setOf(
        "java/com/iamahmedgamal/reader/player/AndroidTts.kt",
        "java/com/iamahmedgamal/reader/player/TtsAdapter.kt",
    )
    val bypasses = source.walkTopDown().filter { it.isFile && it.extension in setOf("kt", "java") }
        .filter { it.relativeTo(source).invariantSeparatorsPath !in allowed }
        .flatMap { file ->
            file.readLines().mapIndexedNotNull { index, line ->
                val directRemote = file.relativeTo(source).invariantSeparatorsPath !=
                    "java/com/iamahmedgamal/reader/player/ClipFetcher.kt" && remote.containsMatchIn(line)
                if (backend.containsMatchIn(line) || directRemote) "${file.path}:${index + 1}" else null
            }.asSequence()
        }.toList()
    check(bypasses.isEmpty()) { "TTS adapter bypasses: ${bypasses.joinToString()}" }
    println("PASS production sources cannot reach the platform engine or backend outside the adapter")
    println("ALL PASS")
}

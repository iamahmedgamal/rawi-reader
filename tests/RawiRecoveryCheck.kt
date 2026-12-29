import com.iamahmedgamal.reader.data.*
import com.iamahmedgamal.reader.extract.*
import org.json.JSONObject
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicBoolean

private var count = 0
private fun ck(name: String, outcome: Boolean) {
    check(outcome) { name }
    count++
    println("PASS $name")
}
private fun word(text: String, conf: Float) = PageAlign.Word(text, 1, 1, 10, 10, conf)
fun main() {
    val temp = Files.createTempDirectory("rawi-recovery-").toFile()
    try {
        val f = File(temp, "book.json")
        val placeholder = Chapter("placeholder", "", 1)
        val book = JSONObject().put("title", "Test book").put("chapters", OcrCheckpoint.chapters(listOf(placeholder)))
        BookFiles.write(f, book.toString())
        // Exact initial-import crash state: visible metadata, durable blank chapters,
        // a private source, but no persisted preference flag.
        val oldMeta = OcrCheckpoint.metadata(JSONObject().put("k", "pdf"), book, 123)
        ck("old visible placeholder had no durable queue index before the first OCR batch", !OcrCheckpoint.hasPendingMarker(oldMeta))
        val scan = File(temp, "initial.pdf").apply { writeText("synthetic private source marker") }
        val initFile = File(temp, "initial.json")
        val metaFile = File(temp, "initial.meta")
        val initial = OcrCheckpoint.initial("Initial scan", listOf(placeholder), 20)
        BookFiles.write(initFile, initial.toString())
        BookFiles.write(metaFile, OcrCheckpoint.metadata(JSONObject().put("k", "pdf"), initial, 123).toString())
        val initialRecovered = JSONObject(initFile.readText())
        ck("first visible OCR metadata alone identifies the queue without preferences",
            OcrCheckpoint.hasPendingMarker(JSONObject(metaFile.readText())))
        ck("initial durable recovery resumes page zero without changing chapters",
            OcrCheckpoint.recover(initialRecovered, scan.isFile) == OcrCheckpoint.QueueRecovery(OcrCheckpoint.QueueState.PENDING, 0) &&
                initialRecovered.getJSONArray("chapters").length() == 1)
        OcrCheckpoint.append(initialRecovered, 0, 8, 20, listOf(Chapter("Read part", "Preserved words.", 1)), 0, 0)
        BookFiles.write(initFile, initialRecovered.toString())
        val afterCrash = JSONObject(initFile.readText())
        ck("stale queue index never restarts the already committed batch",
            OcrCheckpoint.recover(afterCrash, scan.isFile) == OcrCheckpoint.QueueRecovery(OcrCheckpoint.QueueState.PENDING, 8))
        scan.delete()
        ck("missing private PDF is stopped at durable cursor; text remains",
            OcrCheckpoint.recover(afterCrash, scan.isFile) == OcrCheckpoint.QueueRecovery(OcrCheckpoint.QueueState.SOURCE_MISSING, 8) &&
                afterCrash.getJSONArray("chapters").getJSONObject(0).getString("x") == "Preserved words.")
        OcrCheckpoint.append(afterCrash, 8, 20, 20, listOf(Chapter("End", "Final words.", 9)), 0, 0)
        BookFiles.write(initFile, afterCrash.toString())
        ck("completed durable book never restarts OCR even if original PDF is gone",
            OcrCheckpoint.recover(JSONObject(initFile.readText()), false) == OcrCheckpoint.QueueRecovery(OcrCheckpoint.QueueState.COMPLETE, 20))
        ck("reconciled completed metadata removes pending marker, preserves timestamp",
            OcrCheckpoint.metadata(JSONObject(metaFile.readText()), JSONObject(initFile.readText()), 999).let {
                !OcrCheckpoint.hasPendingMarker(it) && it.getLong("at") == 123L && it.getInt("n") == 2
            })
        val corruptBase = OcrCheckpoint.initial("Synthetic damaged data", listOf(placeholder), 20)
        val damaged = listOf(
            "chapters object" to JSONObject(corruptBase.toString()).put("chapters", JSONObject()),
            "chapters null" to JSONObject(corruptBase.toString()).put("chapters", JSONObject.NULL),
            "chapter entry" to JSONObject(corruptBase.toString()).put("chapters", org.json.JSONArray().put("not an object")),
            "missing chapter text" to JSONObject(corruptBase.toString()).put("chapters", org.json.JSONArray().put(JSONObject().put("t", "ok"))),
            "fractional cursor" to JSONObject(corruptBase.toString()).put("ocr_done", 0.5),
            "invalid unreadable" to JSONObject(corruptBase.toString()).put("ocr_bad", -1),
            "invalid total" to JSONObject(corruptBase.toString()).put("ocr_total", 0),
        )
        for ((name, candidate) in damaged) {
            val raw = candidate.toString()
            ck("malformed $name stays stopped and unchanged", OcrCheckpoint.recover(candidate, true).state == OcrCheckpoint.QueueState.INVALID && candidate.toString() == raw)
        }
        val first = Chapter("First", "A first paragraph.", 3)
        OcrCheckpoint.append(book, 0, 8, 20, listOf(first), 1, 0)
        BookFiles.write(f, book.toString())
        val recovered = JSONObject(f.readText()) // preference still said page 0 when the process died
        ck("cursor is recovered with chapters, ahead of stale legacy preference", OcrCheckpoint.cursor(recovered, 0, 0) == OcrCheckpoint.Cursor(8, 1))
        ck("first commit replaces placeholder and preserves true start page", recovered.getJSONArray("chapters").length() == 1 && recovered.getJSONArray("chapters").getJSONObject(0).getInt("p") == 3)
        val before = recovered.toString()
        ck("duplicate batch rejected without rewriting the book", runCatching { OcrCheckpoint.append(recovered, 0, 8, 20, listOf(first), 1, 0) }.isFailure && before == recovered.toString())
        OcrCheckpoint.append(recovered, 8, 16, 20, listOf(Chapter("Second", "Text", 9)), 2, 0)
        BookFiles.write(f, recovered.toString())
        val second = JSONObject(f.readText())
        ck("two batches retain two chapters and cumulative unreadable count", second.getJSONArray("chapters").length() == 2 && OcrCheckpoint.cursor(second, 8, 0) == OcrCheckpoint.Cursor(16, 3))
        val meta = JSONObject().put("title", "Old title").put("at", 123L).put("k", "pdf").put("future", "preserved")
        val updated = OcrCheckpoint.metadata(meta, second, 999)
        ck("metadata retains kind, creation date and unknown fields", updated.getString("k") == "pdf" && updated.getLong("at") == 123L && updated.getString("future") == "preserved")
        ck("metadata is derived from the committed cursor", updated.getInt("u") == 3 && updated.getInt("pg") == 20 && updated.getInt("n") == 2)
        OcrCheckpoint.append(second, 16, 20, 20, listOf(Chapter("End", "Final words.", 17)), 0, 0)
        ck("final cursor survives process death even before the pending flag is removed", OcrCheckpoint.cursor(second, 16, 3).next == 20)
        val legacy = JSONObject().put("title", "Old").put("chapters", OcrCheckpoint.chapters(listOf(first)))
        OcrCheckpoint.append(legacy, 8, 12, 12, listOf(Chapter("New", "words", 9)), 1, 2)
        ck("legacy in-progress books migrate from their existing cursor", OcrCheckpoint.cursor(legacy, 8, 2) == OcrCheckpoint.Cursor(12, 3) && legacy.getJSONArray("chapters").length() == 2)
        val bad = File(temp,"directory").apply { mkdir() }
        ck("failed publish preserves existing destination", runCatching { BookFiles.write(bad, "not a dir") }.isFailure && bad.isDirectory)
        val left = "a".repeat(400000)
        val right = "b".repeat(400000)
        BookFiles.write(f, left)
        val complete = AtomicBoolean(true)
        val reader = Thread { repeat(120) { val text = f.readText(); if (text != left && text != right) complete.set(false) } }
        reader.start()
        repeat(8) { BookFiles.write(f, if (it % 2 == 0) right else left) }
        reader.join()
        ck("reader never observes torn JSON bytes during replacement", complete.get())
    } finally { temp.deleteRecursively() }
    val ar = OcrLanguage.Language.ARABIC
    val en = OcrLanguage.Language.ENGLISH
    val arClear = OcrLanguage.evidence(listOf(word("هذا", 96f),word("الكتاب", 94f),word("العربي", 95f),word("مقروء", 96f)),ar)
    val enNoise = OcrLanguage.evidence(listOf(word("Gall", 44f),word("Il", 32f)),en)
    ck("existing Arabic route beats an English hallucination", OcrLanguage.choose(arClear,enNoise) == ar)
    val enClear = OcrLanguage.evidence(listOf(word("The", 96f),word("English", 94f),word("reading", 95f),word("chapter", 92f),word("continues", 96f)),en)
    val arNoise = OcrLanguage.evidence(listOf(word("لل", 43f),word("س", 32f)),ar)
    ck("clear English scan chooses the dedicated English engine", OcrLanguage.choose(arNoise,enClear) == en && OcrLanguage.confident(enClear))
    ck("English OCR needs its own confidence guard", OcrLanguage.englishQuality(enNoise) == PageText.Quality.NOT_TEXT && OcrLanguage.englishQuality(enClear) == PageText.Quality.NORMAL)
    val english = "The English book should remain readable."
    val guarded = PageText.guardPages(listOf(PageText.Page(english, englishOcrQuality=OcrLanguage.englishQuality(enClear))), emptySet())
    ck("English OCR passes only with evidence, not Arabic dictionary score", guarded.unreadable==0 && guarded.pages.single()==english)
    ck("bad English OCR remains unreadable", PageText.guardPages(listOf(PageText.Page(english, englishOcrQuality=OcrLanguage.englishQuality(enNoise))),emptySet()).unreadable==1)
    // Both writing directions use the same valid source-page gutter, in their respective reading order.
    val lines = listOf(LineOrder.Line(10,20,10,70),LineOrder.Line(30,40,10,70),LineOrder.Line(10,20,130,190),LineOrder.Line(30,40,130,190))
    ck("Arabic columns read right first", LineOrder.order(lines,200,true).toList()==listOf(2,3,0,1))
    ck("English columns read left first", LineOrder.order(lines,200,false).toList()==listOf(0,1,2,3))
    println("ALL PASS ($count checks)")
}

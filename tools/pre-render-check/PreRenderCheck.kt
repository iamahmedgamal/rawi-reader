import com.iamahmedgamal.reader.extract.*
import com.iamahmedgamal.reader.player.EdgeTts
import com.iamahmedgamal.reader.player.NeuralSynth
import com.iamahmedgamal.reader.player.PreRender
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.text.PDFTextStripper
import java.io.File

fun main(args: Array<String>) {
    val pdf = args.getOrNull(0) ?: "/tmp/books/wiki-naguib.pdf"
    val d = PDDocument.load(File(pdf))
    val stripper = PDFTextStripper().apply { sortByPosition = true }
    val text = stripper.getText(d); d.close()
    val paras = Text.sentences(ArabicFix.fix(Text.clean(text))).take(40)
    println("book=$pdf paragraphs=${paras.size} firstLen=${paras.first().length} chars=${paras.sumOf { it.length }}")
    println("estimated audio per book: ${"%.1f".format(paras.sumOf { it.length } / 104_000.0)} h, ${"%.0f".format(paras.sumOf { it.length } / 104_000.0 * 21.6)} MB at 21.6 MB/h")

    // 1) refusal at paragraph 7, then resume: the cursor must not skip the paragraph that failed
    var bytes = 0L
    val have = HashSet<Int>()
    val r1 = PreRender.run(paras.size, 0, paras.size, { it in have }, { i ->
        if (i == 7) false else { have.add(i); bytes += 50_000; true }
    }, { bytes }, budgetBytes = 1_000_000_000)
    println("pass1 stop=${r1.stop} rendered=${r1.rendered} cursor=${r1.cursor} bytes=${r1.bytesAdded}")
    val r2 = PreRender.run(paras.size, r1.cursor, paras.size, { it in have }, { i -> have.add(i); bytes += 50_000; true }, { bytes }, budgetBytes = 1_000_000_000, maxParagraphs = 5)
    println("pass2 from=${r1.cursor} stop=${r2.stop} rendered=${r2.rendered} cursor=${r2.cursor} (must be 13) skipped=${r2.skipped}")

    // 2) budget: 200 KB at 55 KB a paragraph stops before spending it
    var b2 = 0L
    val r3 = PreRender.run(paras.size, 0, paras.size, { false }, { b2 += 50_000; true }, { b2 }, budgetBytes = 200_000)
    println("budget stop=${r3.stop} rendered=${r3.rendered} bytes=${r3.bytesAdded} cursor=${r3.cursor}")

    // 3) a pass over a book whose audio is already there costs nothing
    val r4 = PreRender.run(paras.size, 0, paras.size, { true }, { error("render must not be called") }, { bytes }, budgetBytes = 1_000_000_000)
    println("all-cached stop=${r4.stop} rendered=${r4.rendered} skipped=${r4.skipped}")

    // 4) the real renderer over five real paragraphs of this book
    val tts = EdgeTts()
    var real = 0L
    val realHave = HashSet<Int>()
    val t0 = System.currentTimeMillis()
    val r5 = PreRender.run(paras.size, 0, paras.size, { it in realHave }, { i ->
        when (val r = tts.synthesize(paras[i], EdgeTts.VOICE_SHAKIR)) {
            is NeuralSynth.Ok -> { realHave.add(i); real += r.mp3.size; true }
            is NeuralSynth.Failed -> false
        }
    }, { real }, budgetBytes = 1_000_000_000, maxParagraphs = 5)
    println("real stop=${r5.stop} rendered=${r5.rendered} cursor=${r5.cursor} bytes=${r5.bytesAdded} in ${System.currentTimeMillis()-t0}ms")
    println("bytes per paragraph real=${if (r5.rendered>0) r5.bytesAdded/r5.rendered else 0}")
    System.exit(0)
}

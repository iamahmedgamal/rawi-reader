import com.iamahmedgamal.reader.voice.CattChunker
import com.iamahmedgamal.reader.voice.CattTokenizer

/**
 * The two pieces of the optional harakat model that can be checked without Android and without the
 * model itself: the tokenizer the graphs were trained with, and the cutter that keeps a page inside
 * the encoder's positional table. The graphs themselves are checked on a host against the same
 * ONNX files the phone gets, where the Kotlin output matched the reference implementation exactly.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

private fun tagOf(word: String): String =
    CattTokenizer.pairs(CattTokenizer.toBuckwalter(word)).getOrNull(1)?.second ?: ""

private fun rebuild(pairs: List<Pair<String, String>>): String {
    val sb = StringBuilder()
    for ((letter, tag) in pairs) {
        if (letter == "<BOS>" || letter == "<EOS>") continue
        sb.append(letter)
        when (tag) {
            "<NT>" -> {}
            "<SF>" -> sb.append("~a")
            "<SD>" -> sb.append("~u")
            "<SK>" -> sb.append("~i")
            "<SFF>" -> sb.append("~F")
            "<SDD>" -> sb.append("~N")
            "<SKK>" -> sb.append("~K")
            else -> sb.append(tag)
        }
    }
    return CattTokenizer.toArabic(sb.toString())
}

fun main() {
    // the alphabet is the graph's, not ours: a wrong size would shift every id
    ck("input alphabet is 41 symbols", CattTokenizer.LETTERS.size == 41, CattTokenizer.LETTERS.size.toString())
    ck("tag set is 18", CattTokenizer.TASHKEEL.size == 18, CattTokenizer.TASHKEEL.size.toString())
    ck("pad is 0 for both ends", CattTokenizer.PAD_LETTER == 0L && CattTokenizer.TASHKEEL_PAD == 0L)

    // the model's own normalisation
    ck("tatweel is stripped", CattTokenizer.clean("\u0643\u0640\u0640\u0627\u0646") == "\u0643\u0627\u0646",
        CattTokenizer.clean("\u0643\u0640\u0640\u0627\u0646"))
    ck("wasla reads as alef", CattTokenizer.clean("\u0671\u0644\u0644\u0647") == "\u0627\u0644\u0644\u0647")
    ck("digits and punctuation become spaces",
        CattTokenizer.clean("\u0643\u0627\u0646 \u0661\u0662 \u0641\u0649") == "\u0643\u0627\u0646 \u0641\u0649",
        CattTokenizer.clean("\u0643\u0627\u0646 \u0661\u0662 \u0641\u0649"))
    ck("runs of space collapse and the ends are trimmed",
        CattTokenizer.clean("  \u0643\u0627\u0646   \u0641\u0649  ") == "\u0643\u0627\u0646 \u0641\u0649")

    // one id per letter, boundaries included
    val ids = CattTokenizer.inputIds("\u0643\u0627\u0646")
    ck("ids start at BOS and end at EOS",
        ids.first() == CattTokenizer.BOS && ids.last() == CattTokenizer.EOS, ids.joinToString(","))
    ck("three letters are three ids plus the two ends", ids.size == 5, ids.size.toString())

    // a letter carries one tag, so a shadda has to be recognised however the book printed it
    val shaddaFirst = "\u0645\u064e\u0651"   // miim, fatha, shadda
    val shaddaLast = "\u0645\u0651\u064e"    // miim, shadda, fatha
    ck("shadda before its haraka is one tag", tagOf(shaddaFirst) == "<SF>", tagOf(shaddaFirst))
    ck("shadda after its haraka is the same tag", tagOf(shaddaLast) == "<SF>", tagOf(shaddaLast))
    ck("a bare shadda is its own tag",
        tagOf("\u0645\u0651") == "~", tagOf("\u0645\u0651"))

    // a fully diacritized word survives the round trip letter for letter
    val word = "\u0643\u0650\u062a\u064e\u0627\u0628\u064c"
    ck("a diacritized word round-trips", rebuild(CattTokenizer.pairs(CattTokenizer.toBuckwalter(word))) == word,
        rebuild(CattTokenizer.pairs(CattTokenizer.toBuckwalter(word))))

    // the lam-alef ligature is two letters in this alphabet; the reference implementation throws on it
    val lig = CattTokenizer.toBuckwalter("\ufefb")
    ck("a lam-alef ligature becomes two letters", lig == "lA", lig)
    ck("and is encodable", CattTokenizer.encodable("\ufefb"))

    // the cutter: pieces join back to the page, no piece is over the hard limit, no word is cut
    val page = buildString {
        repeat(12) { append("\u0643\u0627\u0646 \u0627\u0644\u0631\u062c\u0644 \u064a\u0642\u0631\u0623 \u0643\u062a\u0627\u0628\u0647 \u0641\u064a \u0627\u0644\u0645\u0633\u0627\u0621\u060c \u062b\u0645 \u064a\u0646\u0627\u0645. ") }
    }
    val pieces = CattChunker.chunks(page)
    ck("pieces join back to the page", pieces.joinToString("") == page, pieces.size.toString())
    ck("no piece is over the hard limit", pieces.all { it.length <= CattChunker.HARD },
        CattChunker.longest(page).toString())
    ck("the page is actually cut", pieces.size > 1, pieces.size.toString())
    val cutsClean = pieces.dropLast(1).all { p ->
        val last = p.last()
        " \n\t.!?\u061f\u060c\u061b:\u2026\u00bb\u00ab\"'()[]".indexOf(last) >= 0
    }
    ck("every cut lands on a boundary, never inside a word", cutsClean)

    // a word longer than the limit cannot be kept whole; the cutter still terminates and stays bounded
    val wall = "\u0643".repeat(500)
    val wallPieces = CattChunker.chunks(wall)
    ck("an unbreakable run is still cut", wallPieces.joinToString("") == wall && wallPieces.all { it.length <= CattChunker.HARD },
        wallPieces.size.toString())

    ck("empty text is no pieces", CattChunker.chunks("").isEmpty())
    ck("short text is one piece", CattChunker.chunks("\u0643\u0627\u0646").size == 1)

    // the archive: two graphs out of the zip the download lands, and nothing left behind when it fails
    val tmp = java.io.File(System.getProperty("java.io.tmpdir"), "catt-archive-check")
    tmp.deleteRecursively(); tmp.mkdirs()
    val big = ByteArray((com.iamahmedgamal.reader.voice.CattArchive.MIN_BYTES + 10).toInt()) { 7 }
    fun zipOf(name: String, entries: Map<String, ByteArray>): java.io.File {
        val f = java.io.File(tmp, name)
        java.util.zip.ZipOutputStream(f.outputStream()).use { z ->
            for ((n, b) in entries) { z.putNextEntry(java.util.zip.ZipEntry(n)); z.write(b); z.closeEntry() }
        }
        return f
    }
    val good = zipOf("good.zip", mapOf("ed_model/encoder.onnx" to big, "ed_model/decoder.onnx" to big))
    val dirA = java.io.File(tmp, "a")
    val got = com.iamahmedgamal.reader.voice.CattArchive.extract(good, dirA)
    ck("both graphs come out of the archive",
        got != null && got.first.length() == big.size.toLong(), got?.first?.length().toString())
    ck("and are found again without reopening the archive",
        com.iamahmedgamal.reader.voice.CattArchive.present(dirA) != null)
    ck("extracting twice gives the same two files",
        com.iamahmedgamal.reader.voice.CattArchive.extract(good, dirA)?.first?.length() == big.size.toLong())

    val half = zipOf("half.zip", mapOf("ed_model/encoder.onnx" to big))
    val dirB = java.io.File(tmp, "b")
    ck("an archive missing the decoder is no model",
        com.iamahmedgamal.reader.voice.CattArchive.extract(half, dirB) == null)
    ck("and leaves nothing that looks like one",
        com.iamahmedgamal.reader.voice.CattArchive.present(dirB) == null)

    val dirC = java.io.File(tmp, "c"); dirC.mkdirs()
    java.io.File(dirC, "encoder.onnx").writeBytes(ByteArray(10))
    java.io.File(dirC, "decoder.onnx").writeBytes(ByteArray(10))
    ck("a tiny file is not a graph", com.iamahmedgamal.reader.voice.CattArchive.present(dirC) == null)
    ck("no archive at all is no model",
        com.iamahmedgamal.reader.voice.CattArchive.extract(java.io.File(tmp, "nope.zip"), java.io.File(tmp, "d")) == null)
    tmp.deleteRecursively()

    if (failed > 0) { println("FAILED $failed"); kotlin.system.exitProcess(1) }
    println("ALL PASS")
}

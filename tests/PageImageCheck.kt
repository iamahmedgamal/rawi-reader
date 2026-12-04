import com.iamahmedgamal.reader.extract.PageImage
import java.io.File

/**
 * Runs the real page-correction code on real page images, and checks the rules it rests on.
 *
 *   java -jar pic.jar --test                 unit checks
 *   java -jar pic.jar in.pgm out.pgm         correct one page (PGM P5, 8-bit grey)
 *
 * The corrected pages then go through Tesseract and are compared with the known text; the numbers
 * are in docs/OCR-FIXTURES.md.
 */
var bad = 0
fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ }
}

fun readPgm(f: File): Triple<IntArray, Int, Int> {
    val bytes = f.readBytes()
    var i = 0
    fun token(): String {
        while (i < bytes.size && bytes[i].toInt().toChar().isWhitespace()) i++
        val sb = StringBuilder()
        while (i < bytes.size && !bytes[i].toInt().toChar().isWhitespace()) { sb.append(bytes[i].toInt().toChar()); i++ }
        return sb.toString()
    }
    require(token() == "P5") { "not a P5 pgm" }
    val w = token().toInt(); val h = token().toInt(); val max = token().toInt()
    require(max == 255) { "only 8-bit pgm" }
    i++ // single whitespace after the header
    val px = IntArray(w * h)
    for (k in 0 until w * h) {
        val v = bytes[i + k].toInt() and 0xFF
        px[k] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }
    return Triple(px, w, h)
}

fun writePgm(f: File, px: IntArray, w: Int, h: Int) {
    val header = "P5\n$w $h\n255\n".toByteArray()
    val out = ByteArray(header.size + w * h)
    System.arraycopy(header, 0, out, 0, header.size)
    for (k in 0 until w * h) out[header.size + k] = (px[k] and 0xFF).toByte()
    f.writeBytes(out)
}

fun main(args: Array<String>) {
    if (args.isEmpty() || args[0] == "--test") {
        // a flat page needs nothing: the step must leave it alone
        val w = 200; val h = 300
        val flat = IntArray(w * h) { 0xFF shl 24 or (235 shl 16) or (235 shl 8) or 235 }
        PageImage.normalizeInPlace(flat, w, h)
        check("flat page untouched", flat.all { (it and 0xFF) == 235 })
        check("blur keeps a constant", PageImage.boxBlur(IntArray(64) { 240 }, 8, 8, 4).all { it == 240 })
        check("spread of a constant is zero", PageImage.spread(IntArray(64) { 200 }) == 0)

        // a page lit from one side: dark on the left, bright on the right, with dark ink on top
        val lit = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val paper = 90 + 150 * x / w
            val ink = (x in 80..120 && y in 100..104)
            val v = if (ink) paper / 4 else paper
            lit[y * w + x] = (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        val bg = PageImage.boxBlur(
            IntArray(w * h) { lit[it] and 0xFF }, w, h, 4)
        check("uneven page is detected", PageImage.spread(bg) >= PageImage.SPREAD_LIMIT, "spread=${PageImage.spread(bg)}")
        val unevenFixed = PageImage.normalizeInPlace(lit, w, h)
        check("uneven page reported as corrected", unevenFixed)
        val fixed = lit
        fun paperAt(x: Int, y: Int) = fixed[y * w + x] and 0xFF
        val left = paperAt(5, 20); val right = paperAt(w - 6, 20); val mid = paperAt(w / 2, 250)
        check("lit page comes out even", Math.abs(left - right) <= 20 && Math.abs(left - mid) <= 20, "left=$left mid=$mid right=$right")
        check("ink stays darker than paper", paperAt(100, 102) < left - 40, "ink=${paperAt(100, 102)} paper=$left")
        check("output is grey", fixed.all { val r = (it shr 16) and 0xFF; val g = (it shr 8) and 0xFF; val b = it and 0xFF; r == g && g == b })

        println(if (bad == 0) "ALL PASS" else "$bad FAILED")
        if (bad > 0) kotlin.system.exitProcess(1)
        return
    }
    val (px, w, h) = readPgm(File(args[0]))
    PageImage.normalizeInPlace(px, w, h)
    writePgm(File(args[1]), px, w, h)
    println("corrected ${File(args[0]).name} ${w}x$h")
}

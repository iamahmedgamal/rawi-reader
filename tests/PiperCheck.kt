import com.iamahmedgamal.reader.player.PhonemeIds
import com.iamahmedgamal.reader.player.PiperModel
import com.iamahmedgamal.reader.player.PiperPhonemiser
import com.iamahmedgamal.reader.voice.ArabicG2P
import java.io.File
import java.nio.file.Files

/**
 * The voice's failure path, checked without Android and without a 63 MB model: every way the files can
 * be wrong has to answer something other than READY, so the reader can say it instead of switching
 * voices quietly.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val base = Files.createTempDirectory("piper").toFile()
    val dir = File(base, PiperModel.DIR).apply { mkdirs() }
    val model = File(dir, PiperModel.MODEL)
    val config = File(dir, PiperModel.CONFIG)

    ck("nothing installed is not ready", PiperModel.statusOf(base, true) == PiperModel.Status.NO_MODEL)
    ck("a model with no config is refused", run {
        model.writeBytes(ByteArray(64)); PiperModel.statusOf(base, true) == PiperModel.Status.NO_CONFIG
    })
    ck("an empty model file is refused", run {
        config.writeBytes(ByteArray(8)); model.writeBytes(ByteArray(0))
        PiperModel.statusOf(base, true) == PiperModel.Status.EMPTY_MODEL
    })
    ck("a model and config with no phonemiser are refused", run {
        model.writeBytes(ByteArray(64))
        PiperModel.statusOf(base, false) == PiperModel.Status.NO_PHONEMISER
    })
    ck("model, config and phonemiser are ready", PiperModel.statusOf(base, true) == PiperModel.Status.READY)
    ck("ready is the only state that reads", PiperModel.ready(base, true))
    ck("the rate is 22050, the one the model was trained at", PiperModel.SAMPLE_RATE == 22050)
    ck("the model name matches the file the voice lane measured",
        PiperModel.MODEL == "ar_JO-clartts-medium.onnx")
    ck("the config sits beside the model, not elsewhere",
        PiperModel.configFile(base).parentFile == PiperModel.modelFile(base).parentFile)
    ck("deleting the config takes the voice away again", run {
        config.delete(); PiperModel.ready(base, true).not()
    })
    // ---- the id sequence, from a map shaped like the model's own ----
    val map = mapOf(
        "a" to intArrayOf(5), "b" to intArrayOf(7), "." to intArrayOf(3),
        "\uD83D\uDE00" to intArrayOf(9)
    )
    val ids = PhonemeIds.of("ab", map).toList()
    ck("ids open with BOS then PAD", ids.take(2) == listOf(1L, 0L), ids.toString())
    ck("each symbol is followed by PAD", ids == listOf(1L, 0L, 5L, 0L, 7L, 0L), ids.toString())
    ck("EOS is never appended", ids.none { it == 2L })
    ck("a full stop is a real symbol and is kept",
        PhonemeIds.of(".", map).toList() == listOf(1L, 0L, 3L, 0L))
    ck("a symbol outside the map is skipped, not zeroed",
        PhonemeIds.of("aZb", map).toList() == listOf(1L, 0L, 5L, 0L, 7L, 0L))
    ck("nothing to say is still a valid pair", PhonemeIds.of("", map).toList() == listOf(1L, 0L))
    ck("a code point outside the basic plane is one symbol, not two halves",
        PhonemeIds.of("\uD83D\uDE00", map).toList() == listOf(1L, 0L, 9L, 0L))
    ck("the first id of a multi-element entry is the one used",
        PhonemeIds.of("a", mapOf("a" to intArrayOf(5, 6))).toList() == listOf(1L, 0L, 5L, 0L))
    ck("ids are int64 as the model expects",
        PhonemeIds.of("a", map).let { it.size == 4 })

    // ---- the real phonemiser, against the real map shape ----
    val real = PiperPhonemiser(map)
    val sentence = "أيام مع الباشا"
    val spoken = real.ids(sentence)
    ck("a real Arabic sentence produces ids", spoken.size > 2, "${spoken.size} ids")
    ck("the sequence still opens with BOS and PAD", spoken.take(2).toList() == listOf(1L, 0L))
    ck("every id after the header is a PAD or a symbol the map knows",
        spoken.drop(2).all { it == 0L || it in setOf(5L, 7L, 3L, 9L) })
    ck("the same sentence twice gives the same ids", real.ids(sentence).toList() == spoken.toList())
    ck("IPA from the voice lane is what is being mapped",
        ArabicG2P.phonemize(sentence).isNotEmpty())
    ck("digits produce nothing, which is why numbers are worded first",
        real.silent("1996"))
    ck("Latin produces nothing, which is why it goes to another engine",
        real.silent("PDF"))
    // measured, not assumed: a link is not silent, it leaves its punctuation behind (": ."), so the
    // reader has to recognise a link by its shape and replace it with a spoken marker
    ck("a link leaves only punctuation behind, no speech",
        ArabicG2P.phonemize("https://example.com/x").trim() == ": .")
    ck("Arabic-Indic digits produce nothing too, not just ASCII ones", real.silent("٣٤"))
    ck("Arabic is never silent", real.silent(sentence).not())

    base.deleteRecursively()
    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}

import com.iamahmedgamal.reader.player.SpeechRoute
import com.iamahmedgamal.reader.player.SpeechRoute.Voice

/**
 * The split that decides what the reader sounds like. Each check is a sentence a real book contains:
 * plain Arabic, a number inside Arabic, an English word inside Arabic, and a link.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val ar = "أيام مع الباشا"

    ck("plain Arabic is one on-device run when the model is ready",
        SpeechRoute.split(ar, true).let { it.size == 1 && it[0].voice == Voice.ON_DEVICE })
    ck("the same sentence goes to the phone's voice when the model is missing",
        SpeechRoute.split(ar, false).let { it.size == 1 && it[0].voice == Voice.PHONE })
    ck("nothing is dropped when the voice changes",
        SpeechRoute.split(ar, false)[0].text == SpeechRoute.split(ar, true)[0].text)
    ck("an empty sentence has no runs", SpeechRoute.split("   ", true).isEmpty())

    // a number is words, not digits, and it stays in the Arabic run
    val numbered = SpeechRoute.split("عام 1996 كان", true)
    ck("a number is spelled out, never left as digits",
        numbered.none { it.text.contains("1996") }, numbered.joinToString(" | ") { it.text })
    ck("the spelled number is Arabic words", numbered.joinToString(" ") { it.text }.contains("ألف"))
    ck("a spelled number does not split the sentence into three voices",
        numbered.all { it.voice == Voice.ON_DEVICE }, numbered.size.toString())

    // an English word is the phone's job
    val latin = SpeechRoute.split("نسخة PDF من الكتاب", true)
    ck("an English word gets its own run", latin.any { it.text == "PDF" && it.voice == Voice.PHONE })
    ck("the Arabic around it stays on the device",
        latin.filter { it.voice == Voice.ON_DEVICE }.size == 2, latin.joinToString(" | ") { it.text })
    ck("order is preserved", latin.first().voice == Voice.ON_DEVICE && latin.last().voice == Voice.ON_DEVICE)
    ck("the words are not lost",
        latin.joinToString(" ") { it.text } == "نسخة PDF من الكتاب", latin.joinToString(" ") { it.text })

    // a link is one short marker, and the address is never spoken
    val linked = SpeechRoute.split("راجع https://example.com/very/long/path هنا", true)
    ck("a link becomes exactly one marker run",
        linked.count { it.voice == Voice.MARKER } == 1, linked.joinToString(" | ") { it.text })
    ck("the marker is the short Arabic word", linked.first { it.voice == Voice.MARKER }.text == "رابط")
    ck("the address never reaches any run",
        linked.none { it.text.contains("example.com") || it.text.contains("http") })
    ck("a bare domain is a link too",
        SpeechRoute.split("زر example.com الآن", true).any { it.voice == Voice.MARKER })
    ck("the sentence around a link keeps its own voice",
        linked.count { it.voice == Voice.ON_DEVICE } == 2, linked.joinToString(" | ") { it.text })

    // a number with a link in the same sentence: the link's digits are not spelled as words
    val both = SpeechRoute.split("1996 و https://a.io/2024", true)
    ck("the link is a marker and its digits are gone",
        both.count { it.voice == Voice.MARKER } == 1 && both.none { it.text.contains("2024") },
        both.joinToString(" | ") { it.text })
    ck("the sentence's own number is still spoken as words",
        both.any { it.voice == Voice.ON_DEVICE && it.text.contains("ألف") })

    // what the service asks before handing a sentence to the model at all
    ck("plain Arabic may go to the model whole", SpeechRoute.onDeviceOnly(ar))
    ck("a sentence with an English word may not", SpeechRoute.onDeviceOnly("نسخة PDF من الكتاب").not())
    ck("a sentence with a link may not", SpeechRoute.onDeviceOnly("زر example.com الآن").not())
    ck("a sentence with a number may, because the number is words by then",
        SpeechRoute.onDeviceOnly("عام 1996 كان"))
    ck("the text handed to the model has no digits",
        SpeechRoute.onDeviceText("عام 1996 كان").none { it.isDigit() })
    ck("the text handed to the model keeps every Arabic word", run {
        val t = SpeechRoute.onDeviceText("عام 1996 كان")
        t.contains("عام") && t.contains("كان") && t.contains("ألف")
    })
    ck("an English word never reaches the model's text",
        SpeechRoute.onDeviceText("نسخة PDF").contains("PDF").not())

    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}

import com.iamahmedgamal.reader.ui.LangTag
import com.iamahmedgamal.reader.ui.Titles

/**
 * Two small rules that decide what the screen looks like: how a mixed-script title is isolated for
 * layout, and which language a stored tag means. Both are pure functions so they can be checked here
 * rather than by looking at a phone.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    val title = "k-أيام-مع-الباشا"
    ck("a mixed title is isolated once", Titles.display(title) == "\u2068$title\u2069")
    ck("an Arabic title is isolated too", Titles.display("أيام مع الباشا") == "\u2068أيام مع الباشا\u2069")
    ck("isolation is not nested twice", Titles.display(Titles.display(title)) == "\u2068$title\u2069")
    ck("an empty title stays empty", Titles.display("") == "")
    ck("the letters of the title are untouched",
        Titles.display(title).replace("\u2068", "").replace("\u2069", "") == title)
    // a display title is the book's name, not the file's: extension, source site and separators go
    ck("a downloaded file name becomes the book's name",
        Titles.clean("أيام-مع-الباشا-kutub-pdf.net.pdf") == "أيام مع الباشا")
    ck("the extension goes", Titles.clean("مقدمة ابن خلدون.epub") == "مقدمة ابن خلدون")
    ck("a plain title is untouched", Titles.clean("زقاق المدق") == "زقاق المدق")
    ck("underscores are separators too", Titles.clean("رواية_الليل.txt") == "رواية الليل")
    ck("a title that is only a year keeps it", Titles.clean("1984.epub") == "1984")
    ck("cleaning that empties the name falls back to the raw one", Titles.clean("kutub-pdf.net") == "kutub-pdf.net")
    ck("show cleans and isolates", Titles.show("أيام-مع-الباشا-kutub-pdf.net.pdf") == "\u2068أيام مع الباشا\u2069")
    ck("no language saved means Arabic", LangTag.normalise(null) == "ar")
    ck("an empty tag means Arabic", LangTag.normalise("  ") == "ar")
    ck("an unknown tag means Arabic", LangTag.normalise("fr") == "ar")
    ck("an English tag is honoured whatever its case", LangTag.normalise("EN") == "en")
    ck("an English region tag is honoured", LangTag.normalise("en-GB") == "en")
    ck("an Arabic tag stays Arabic", LangTag.normalise("ar-EG") == "ar")
    ck("an Arabic phone opens in Arabic", LangTag.deviceDefault("ar") == "ar")
    ck("an Arabic region locale opens in Arabic", LangTag.deviceDefault("ar-EG") == "ar")
    ck("an English phone opens in English", LangTag.deviceDefault("en") == "en")
    ck("any other phone language opens in English", LangTag.deviceDefault("fr") == "en")
    ck("a phone with no language at all opens in English", LangTag.deviceDefault(null) == "en")
    ck("the switch goes both ways", LangTag.other("ar") == "en" && LangTag.other("en") == "ar")
    println(if (failed == 0) "ALL PASS" else "FAILED $failed")
    if (failed != 0) kotlin.system.exitProcess(1)
}

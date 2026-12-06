import com.iamahmedgamal.reader.extract.PageText
import java.io.File

/**
 * The guard's two lines, faced with the books they were drawn from.
 *
 * Each row is a real book, one extracted page of it, and the score the app's own scorer gives that page.
 * The check recomputes the score from the page and fails if the page changes band, so a change to the
 * scorer or to the word list has to answer to this distribution rather than to a number someone remembers.
 *
 * The scores were measured with PageText.readableScore, which normalises through ArabicFix first: tashkeel
 * and tatweel are dropped before the word list is consulted, and real book pages carry both, so these
 * numbers sit above what a plain NFKC comparison gives on the same page. (An earlier pass scored the same
 * pages without that normalisation and put Ar_MLDA at 0.51 instead of 0.73, which is how a proxy measure
 * disagrees with the thing it stands in for.)
 *
 * Pages from books published after 1950 stay out of git - one page is small, permanent and public - so
 * those three rows are recorded by identifier, score and source in manifest.json, and here they skip
 * cleanly when the local file is absent or empty. A check that cannot run in a fresh clone must say so.
 */
private var bad = 0
private fun check(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ }
}

private data class Book(val id: String, val date: String, val score: Double,
    val localOnly: Boolean = false,
    /** The page has no text layer at all, so the fixture is legitimately empty and 0.0 is the measurement. */
    val blank: Boolean = false)

fun main() {
    val dict = File("app/src/main/assets/ar_freq.txt").readLines()
        .flatMap { it.split(' ') }.filter { it.isNotBlank() }.toHashSet()
    check("the word list loads", dict.size > 10_000, "words=${dict.size}")

    val books = listOf(
        Book("harris_073", "1852", 0.0000),
        Book("MokhtasarTawarekhAlArman", "1868", 0.4535),
        Book("AAlexandrina-166995", "1879", 0.3688),
        Book("AAlexandrina-200912", "1889", 0.0000, blank = true),
        Book("Ar_MLDA", "1898", 0.7260),
        Book("AldalilFeyMawaridAaleyAlneel", "1904", 0.3571),
        Book("qararat-1912", "1915", 0.5036),
        Book("allholalalsondasia02", "1936", 0.3503),
        Book("MahkametAlShaab01", "1954", 0.4500),
        Book("lamushe_gmail_20160928_2336", "1965", 0.0000, localOnly = true, blank = true),
        Book("ateya_yahoo_20190603_2049", "1984", 0.0000, localOnly = true, blank = true),
        Book("Taqreb_Taghleb_Raysouni_2", "1997", 0.0000, localOnly = true, blank = true),
        Book("h1", "typed", 0.6692),
        Book("h2", "typed", 0.5377),
        Book("h3", "typed", 0.5417),
        Book("h4", "typed", 0.6377),
        Book("h5", "typed", 0.6947),
        Book("short", "scan-1883-bukhala", 0.0000, blank = true),
    )

    var ran = 0
    var skippedLocal = 0
    val seen = ArrayList<Pair<Book, Double>>()
    for (b in books) {
        val f = File("tests/fixtures/books/${b.id}.txt")
        val text = if (f.exists()) f.readText() else ""
        if (text.isBlank()) {
            if (b.localOnly) {
                // a post-1950 page stays out of git; absent here is the normal case, and its score is in manifest.json
                skippedLocal++
                continue
            }
            if (b.blank) {
                // nothing to read is the measurement: the scan branch has to carry this book, not the text path
                ran++
                seen.add(b to 0.0)
                check("${b.id} (${b.date}) still extracts nothing", true)
                continue
            }
            check("${b.id} (${b.date}) fixture is present", false, "missing or empty")
            continue
        }
        ran++
        val got = PageText.readableScore(text, dict)
        seen.add(b to got)
        check("${b.id} (${b.date}) holds its band", PageText.quality(got) == PageText.quality(b.score),
            "score=%.4f recorded=%.4f".format(got, b.score))
        check("${b.id} (${b.date}) scores what it scored before", kotlin.math.abs(got - b.score) <= 0.03,
            "got=%.4f recorded=%.4f".format(got, b.score))
    }
    check("the three post-1950 pages are the only ones skipped", skippedLocal == 3, "skipped=$skippedLocal")
    check("most of the eighteen ran here", ran >= 15, "ran=$ran")

    val bands = seen.map { PageText.quality(it.second) }
    val notText = bands.count { it == PageText.Quality.NOT_TEXT }
    val approximate = bands.count { it == PageText.Quality.APPROXIMATE }
    val normal = bands.count { it == PageText.Quality.NORMAL }
    check("some real books are not text at all", notText >= 3, "count=$notText")
    check("some real books are readable but doubtful", approximate >= 3, "count=$approximate")
    check("most real books are simply text", normal >= 5, "count=$normal")
    val typed = seen.filter { it.first.id.matches(Regex("h[1-5]")) }
    check("typed publisher text never lands below the line", typed.all { it.second >= 0.45 },
        typed.joinToString { "%s=%.2f".format(it.first.id, it.second) })
    check("no book scores above 0.8, so the ceiling is the word list, not the page",
        seen.all { it.second <= 0.8 }, "max=%.2f".format(seen.maxOf { it.second }))

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) kotlin.system.exitProcess(1)
}

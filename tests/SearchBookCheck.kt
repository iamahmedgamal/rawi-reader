/*
 * Search inside a book: the fold, the floor, and where a hit points.
 * Run: SUITES=searchbook bash tests/run-jvm.sh
 */
import com.iamahmedgamal.reader.extract.SearchBook

private var checks = 0
private var failures = 0
private fun ck(name: String, ok: Boolean, extra: String = "") {
    checks++
    if (ok) println("PASS $name $extra") else { println("FAIL $name $extra"); failures++ }
}

fun main() {
    // the fold: the same word, spelled the ways a file may spell it
    ck("harakat are not part of the word", SearchBook.fold("مَدِينَة") == SearchBook.fold("مدينة"))
    ck("shadda and sukun are dropped", SearchBook.fold("شدّة") == "شده")
    ck("tatweel is dropped", SearchBook.fold("مـــدينة") == SearchBook.fold("مدينة"))
    ck("alef with hamza folds to alef", SearchBook.fold("أحمد") == SearchBook.fold("احمد"))
    ck("alef with hamza below folds", SearchBook.fold("إسلام") == SearchBook.fold("اسلام"))
    ck("alef with madda folds", SearchBook.fold("آمن") == SearchBook.fold("امن"))
    ck("teh marbuta folds to heh", SearchBook.fold("مدينة") == SearchBook.fold("مدينه"))
    ck("alef maqsura folds to yeh", SearchBook.fold("مصطفى") == SearchBook.fold("مصطفي"))
    ck("runs of space become one", SearchBook.fold("ا   ب") == "ا ب")

    // the floor: one letter is not a question
    ck("one letter finds nothing", SearchBook.find(listOf("مدينة كبيرة"), "م").isEmpty())
    ck("two letters are a question", SearchBook.find(listOf("مدينة كبيرة"), "مد").isNotEmpty())
    ck("a blank query finds nothing", SearchBook.find(listOf("مدينة كبيرة"), "   ").isEmpty())

    // where a hit points: the chapter and the sentence, not a character offset
    val book = listOf(
        "الجملة الأولى هنا. ثم مدينة كبيرة في البعيد.",
        "لا شيء يخصنا في هذا الفصل.",
        "وفي الآخر، المدينة نفسها.",
    )
    val hits = SearchBook.find(book, "مدينه")
    ck("every chapter is searched, not just the first", hits.map { it.chapter }.distinct().size == 2,
        "chapters=${hits.map { it.chapter }}")
    ck("the first hit is in the chapter that has it", hits.first().chapter == 0)
    ck("the hit carries the sentence it matched", hits.first().text.contains("مدينة"))
    ck("the sentence index is the sentence's, not the chapter's", hits.first().sentence == 1,
        "sentence=${hits.first().sentence}")

    // the index the service will land on: it builds its sentences with the same Text.sentences, so the
    // number a hit carries is the number loadChapter expects
    val chapter = "أول جملة. ثاني جملة فيها مدينة. ثالث جملة."
    val one = SearchBook.find(listOf(chapter), "مدينة").single()
    ck("the sentence index is the position in Text.sentences",
        com.iamahmedgamal.reader.extract.Text.sentences(chapter)[one.sentence].contains("مدينة"))

    // the limit is a limit
    val many = listOf((1..200).joinToString(" ") { "مدينة $it." })
    ck("the limit is respected", SearchBook.find(many, "مدينة", limit = 5).size == 5)

    // a query that only exists with a different spelling still finds it
    ck("query with harakat finds plain text", SearchBook.find(listOf("ثم مدينة كبيرة."), "مَدِينَة").isNotEmpty())
    ck("query plain finds voweled text", SearchBook.find(listOf("ثم مَدِينَة كبيرة."), "مدينة").isNotEmpty())

    println(if (failures == 0) "ALL PASS" else "$failures FAILED")
    if (failures > 0) kotlin.system.exitProcess(1)
}

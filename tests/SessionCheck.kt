// One listening session walked end to end through the real pure pieces, so wiring bugs surface
// without a phone: import text -> paragraphs -> playback plan/prefetch -> sleep timer -> kill and
// resume on the same sentence. No Android, no device.

import com.iamahmedgamal.reader.data.Chapter
import com.iamahmedgamal.reader.data.Doc
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.extract.Text
import com.iamahmedgamal.reader.player.PlaybackPlan
import com.iamahmedgamal.reader.player.Position
import com.iamahmedgamal.reader.player.PositionCodec
import com.iamahmedgamal.reader.player.SleepTimer

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

val CH1 = """
الجار أغلق الباب بهدوء وعاد إلى كرسيه. وتذكر وعدا قديما كان قد نسيه وابتسم لنفسه وقال إن الغد يحمل الجديد.
الصياد وضع الكتاب على الطاولة أمامه وابتسم. وسمع صوتا خافتا قادما من الغرفة المجاورة ثم نام ولم يستيقظ إلا على صوت الديك.
الشيخ كتب سطرا في دفتره ثم مسحه بيده. ورأى ظلا يمر خلف النافذة المفتوحة وعندها فهم ما كان يدور من حوله.
""".trim()

val CH2 = """
الطفل أخرج من جيبه ورقة قديمة وقرأها مرتين. وشعر أن النهار قد طال أكثر من المعتاد لكنه لم يقل شيئا وأكمل طريقه.
الحارس رفع عينيه إلى السماء ثم أطرق طويلا. ولاحظ أن الشاي قد برد منذ زمن وكتب في آخر الصفحة ما حدث بالتفصيل.
""".trim()

fun main() {
    val doc = Doc("b1", "كتاب تجريبي", listOf(Chapter("الفصل الأول", CH1), Chapter("الفصل الثاني", CH2)))
    val paras = doc.chapters.mapIndexed { i, c -> Paragraphs.split(i, c.text) }
    ck("every chapter produced paragraphs", paras.all { it.isNotEmpty() }, paras.map { it.size }.toString())

    // ---- session 1: cold start, prefetch, cache hits ----
    var present = HashSet<String>()
    var fetched = 0
    var plays = 0
    val ch0 = paras[0]
    val sentences = Text.sentences(doc.chapters[0].text)
    ck("chapter 0 has sentences", sentences.isNotEmpty(), "${sentences.size}")

    for (si in sentences.indices) {
        val plan = PlaybackPlan.plan(ch0, present, si)
        val para = Paragraphs.paraOf(ch0, si)
        ck("plan points at the paragraph of sentence $si", plan.current == para?.id)
        // the service's behaviour: the first step is what plays, PREFETCH steps are downloaded
        for (step in plan.steps) {
            if (step.action == PlaybackPlan.Action.FETCH_THEN_PLAY || step.action == PlaybackPlan.Action.PREFETCH) {
                if (step.paraId !in present) { present.add(step.paraId); fetched++ }
            }
        }
        if (plan.readyToPlay) plays++ else fetched++ // the current paragraph got fetched this round
        if (!plan.readyToPlay) present.add(plan.current!!)
    }
    ck("prefetch filled the window ahead", present.size >= ch0.size, "${present.size} of ${ch0.size}")
    ck("a warm cache plays without fetching", PlaybackPlan.plan(ch0, present, 0).readyToPlay)
    ck("nothing prefetched from the next chapter", present.none { it in paras[1].map { p -> p.id } })
    ck("no paragraph was fetched twice", fetched <= ch0.size + 1, "fetched=$fetched plays=$plays")

    // ---- session 2: sleep timer, minutes mode (a spoken sentence is ~15 s) ----
    val sleep = SleepTimer()
    var clock = 1_000_000L
    sleep.setMinutes(2, clock)
    val allSentences = doc.chapters.map { Text.sentences(it.text) }
    var stoppedAt: Pair<Int, Int>? = null
    var stops = 0
    loop@ for (ci in allSentences.indices) for (si in allSentences[ci].indices) {
        if (sleep.shouldStopBefore(ci, clock)) { stoppedAt = ci to si; stops++; break@loop }
        clock += 15_000
    }
    ck("minutes timer stops the session", stoppedAt != null, "at $stoppedAt")
    ck("minutes timer stops once", stops == 1 && !sleep.shouldStopBefore(0, clock + 1000))
    ck("timer is off after firing", !sleep.active)
    val elapsed = clock - 1_000_000L
    ck("stopped at the first sentence after two minutes", elapsed >= 120_000 && elapsed < 135_000, "elapsed=${elapsed / 1000}s")

    // ---- session 3: end-of-chapter mode crosses exactly one boundary ----
    val eoc = SleepTimer()
    eoc.setEndOfChapter(0)
    var crossed = false
    for (si in allSentences[0].indices) if (eoc.shouldStopBefore(0, clock)) crossed = true
    ck("end-of-chapter does not stop inside the chapter", !crossed)
    ck("end-of-chapter stops on the first sentence of the next", eoc.shouldStopBefore(1, clock))
    ck("end-of-chapter stops once", !eoc.shouldStopBefore(1, clock + 1000))

    // ---- session 4: kill and resume on the same sentence ----
    val saved = Position(chapter = 0, sentence = sentences.size - 1, charOffset = 3, wordIndex = 2,
        lengthRead = 120, lengthChars = 400, language = "ar")
    val back = PositionCodec.decode(PositionCodec.encode(saved))
    ck("resume restores the exact sentence", back.chapter == saved.chapter && back.sentence == saved.sentence, back.toString())
    ck("resume restores the word inside the sentence", back.charOffset == 3 && back.wordIndex == 2)
    val resumePlan = PlaybackPlan.plan(ch0, present, back.sentence)
    ck("resume plans the paragraph of that sentence", resumePlan.current == Paragraphs.paraOf(ch0, back.sentence)?.id)
    ck("resume from a warm cache is instant", resumePlan.readyToPlay)

    // ---- session 5: nothing lost between text and paragraphs ----
    fun words(s: String) = s.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val joined = paras.map { ps -> ps.joinToString(" ") { it.text } }.joinToString(" ")
    val lost = words(doc.chapters.joinToString(" ") { it.text }).size - words(joined).size
    ck("no word lost from chapter text to paragraphs", lost <= 0, "lost=$lost")

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
}

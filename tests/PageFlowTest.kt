import com.iamahmedgamal.reader.extract.PageFlow
import com.iamahmedgamal.reader.extract.Text

/**
 * The rules that turn scanned page text into something a voice can read.
 * Every case here is a defect seen on a real phone screen, reproduced with synthetic Arabic.
 */
var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

fun main() {
    // ---- a period that OCR left standing on its own
    ck("spaced period dropped", PageFlow.cleanOcr("يشبك يديه أمام .") == "يشبك يديه أمام", PageFlow.cleanOcr("يشبك يديه أمام ."))
    ck("lone question mark rejoins its word", PageFlow.cleanOcr("قال أين ذهبت ؟ ثم جلس") == "قال أين ذهبت؟ ثم جلس", PageFlow.cleanOcr("قال أين ذهبت ؟ ثم جلس"))
    ck("bare period line dropped", PageFlow.cleanOcr("قال إنه ذهب\n.\nوعاد") == "قال إنه ذهب وعاد", PageFlow.cleanOcr("قال إنه ذهب\n.\nوعاد"))
    ck("no space before comma", PageFlow.cleanOcr("قال ، ثم ذهب") == "قال، ثم ذهب", PageFlow.cleanOcr("قال ، ثم ذهب"))
    ck("attached period kept", PageFlow.cleanOcr("قال إنه ذهب. وعاد") == "قال إنه ذهب. وعاد")

    // ---- Latin the English model invented inside an Arabic page
    ck("latin word dropped", PageFlow.cleanOcr("قال Gall إنه ذهب إلى البيت") == "قال إنه ذهب إلى البيت", PageFlow.cleanOcr("قال Gall إنه ذهب إلى البيت"))
    ck("latin inside word stripped", PageFlow.cleanOcr("وGall الكتاب على الطاولة") == "و الكتاب على الطاولة", PageFlow.cleanOcr("وGall الكتاب على الطاولة"))
    ck("digits kept", PageFlow.cleanOcr("سنة 1990 كان الجو باردا") == "سنة 1990 كان الجو باردا", PageFlow.cleanOcr("سنة 1990 كان الجو باردا"))
    ck("latin page untouched", PageFlow.cleanOcr("hello world 42") == "hello world 42", PageFlow.cleanOcr("hello world 42"))
    ck("symbols dropped", PageFlow.cleanOcr("قال ** ثم ذهب إلى البيت") == "قال ثم ذهب إلى البيت", PageFlow.cleanOcr("قال ** ثم ذهب إلى البيت"))
    ck("page number dropped", PageFlow.cleanOcr("صفحة ١٢\nقال إنه ذهب إلى البيت") == "قال إنه ذهب إلى البيت")

    // ---- watermarks and running footers
    ck("t.me footer is furniture", PageFlow.isWatermarkLine("t.me/AdamLibrary ©"))
    ck("copyright is furniture", PageFlow.isWatermarkLine("© جميع الحقوق محفوظة"))
    ck("handle is furniture", PageFlow.isWatermarkLine("@AdamLibrary"))
    ck("prose with a link is not furniture", !PageFlow.isWatermarkLine("وقد ذكر المؤلف في هذا الموضع من الكتاب أن الرابط بين الأمرين واضح ولا يحتاج شرحا https://x.co"))
    ck("short prose line is not furniture", !PageFlow.isWatermarkLine("قال له صاحبه إن الصبر مفتاح كل شيء"))

    val clean = listOf(
        "جلس الرجل على الكرسي\nينظر إلى النافذة\nقال إنه سيقرأ",
        "ثم أمسك الكتاب\nبيديه وبدأ\nيقلب صفحاته",
        "وكانت الريح تضرب الباب\nكل حين فيرفع عينيه\nثم يعود إلى السطر",
        "قال له صاحبه\nإن الصبر مفتاح\nكل شيء",
    )
    val marked = clean.map { "$it\nt.me/AdamLibrary ©" }
    val dropped = PageFlow.dropWatermarks(marked)
    ck("footer removed from every page", dropped.none { it.contains("t.me") || it.contains("AdamLibrary") })
    ck("body kept when footer removed", dropped[0].contains("جلس الرجل") && dropped[3].contains("كل شيء"))

    // the same garbled watermark, read a little differently on each page, as OCR does
    val garbled = listOf(
        "جلس الرجل على الكرسي\nينظر إلى النافذة\nلا نالا اننا نان نان نا نان نانا.نا",
        "ثم أمسك الكتاب\nبيديه وبدأ يقلب\nلا لآلا نان اننا نان نا نان نانا.نا",
        "وكانت الريح تضرب الباب\nكل حين فيرفع عينيه\nلآ لآلا اننا نان نان نا نان نانا.نا",
        "قال له صاحبه\nإن الصبر مفتاح كل شيء\nلا لآلا نانا نا نان نان نا نان نانا.نا",
    )
    val g = PageFlow.dropWatermarks(garbled)
    ck("garbled watermark removed", g.none { it.contains("نانا") }, g.joinToString(" | "))
    ck("garbled page keeps its prose", g.all { it.contains("ال") })

    // a line that repeats on two pages only is content, not furniture
    val twice = listOf("قال إن هذا الكتاب\nيستحق أن يقرأ مرتين", "ثم أغلق الكتاب\nووضعه على الطاولة", "قال إن هذا الكتاب\nيستحق أن يقرأ مرتين", "ونام بعد ذلك\nعلى الكرسي")
    ck("two-page repeat kept", PageFlow.dropWatermarks(twice).count { it.contains("يستحق") } == 2)

    // ---- a sentence that runs over the bottom of a page
    val joined = PageFlow.joinPages(listOf("ثم أمسك الكتاب بيديه وبدأ", "يقلب صفحاته ببطء قبل أن يرفع رأسه"))
    ck("page break does not split the sentence", joined == "ثم أمسك الكتاب بيديه وبدأ يقلب صفحاته ببطء قبل أن يرفع رأسه", joined)
    ck("finished sentence starts a new line", PageFlow.joinPages(listOf("قال إنه ذهب.", "وعاد بعد ساعة")) == "قال إنه ذهب.\nوعاد بعد ساعة")
    ck("heading starts a new line", PageFlow.joinPages(listOf("الفصل الثاني", "كان الجو باردا في ذلك اليوم")).startsWith("الفصل الثاني\n"))
    ck("blank page ignored", PageFlow.joinPages(listOf("قال إنه ذهب.", "", "وعاد")) == "قال إنه ذهب.\nوعاد")

    // ---- a sentence cut at the chapter boundary is carried into the next chapter
    val long = "جلس الرجل على الكرسي القديم ينظر إلى النافذة ثم أمسك الكتاب بيديه وبدأ يقلب صفحاته ببطء قبل أن يرفع رأسه ويقول إن هذا الكتاب يستحق أن يقرأ مرتين مرة للعبرة ومرة للغة"
    val (head, tail) = PageFlow.splitTrailing("$long. وكانت الريح تضرب الباب كل حين فيرفع عينيه عن السطر")
    ck("tail carried", tail == "وكانت الريح تضرب الباب كل حين فيرفع عينيه عن السطر", tail)
    ck("head keeps the finished sentences", head.endsWith("ومرة للغة."), head.takeLast(20))
    val (h2, t2) = PageFlow.splitTrailing("قال إنه ذهب. وبدأ")
    ck("short batch not split", t2 == "" && h2 == "قال إنه ذهب. وبدأ")
    ck("no punctuation means nothing to carry", PageFlow.splitTrailing("قال إنه ذهب ولم يعد").second == "")

    // ---- what actually reaches the voice: no punctuation-only sentence survives
    val finalText = PageFlow.joinPages(PageFlow.dropWatermarks(marked).map { PageFlow.cleanOcr(it) })
    val sentences = Text.sentences(finalText)
    ck("no punctuation-only sentence", sentences.none { s -> s.none { it.isLetterOrDigit() } }, sentences.toString())
    ck("no watermark in the spoken text", sentences.none { it.contains("t.me") || it.contains("AdamLibrary") })
    ck("sentence count sane", sentences.size in 1..6, "${sentences.size}")

    // ---- reading starts at the first page that holds prose
    val cover = "رواية تجريبية للاختبار"
    // a real book page holds a few hundred letters; the front-matter rule only skips pages far below that
    val prose = "بدأ الرجل يومه مبكرا وجلس أمام النافذة ينظر إلى الشارع الخالي وهو يفكر في ما سيقوله لصاحبه حين يأتي بعد قليل من الوقت. " +
        "وكان الضوء يتسلل من بين الستائر فيملأ الغرفة على مهل، ثم رن الهاتف مرة واحدة فلم يرد وتابع نظره إلى الطريق. " +
        "وفي المساء قرأ صفحتين ثم أغلق الكتاب ونام."
    ck("cover page skipped", PageFlow.dropFrontMatter(listOf(cover, prose)).first() == prose)
    ck("prose first page untouched", PageFlow.dropFrontMatter(listOf(prose, prose)).size == 2)
    ck("two front matter pages skipped", PageFlow.dropFrontMatter(listOf(cover, cover, prose)).first() == prose)
    ck("all-short book keeps its pages", PageFlow.dropFrontMatter(listOf(cover, cover)).size == 2)
    ck("blank page skipped", PageFlow.dropFrontMatter(listOf("", prose)).first() == prose)

    // ---- a scanned table of contents is front matter, not chapter one
    val contents = listOf(
        "المقدمة ٧",
        "الفصل الأول: البداية ١٥",
        "الفصل الثاني: الطريق ٣٢",
        "الفصل الثالث: العودة ٤٨",
        "الفصل الرابع: النهاية ٦١",
        "خاتمة ٧٩",
    ).joinToString("\n")
    ck("contents page recognised", PageFlow.looksLikeContents(contents))
    ck("prose is not contents", !PageFlow.looksLikeContents(prose))
    ck("a page of numbers is not contents", !PageFlow.looksLikeContents(
        "في سنة ١٩٩٠ كان الجو باردا جدا\nثم في سنة ١٩٩١ جاء المطر مبكرا\nوفي سنة ١٩٩٢ تأخر الحصاد\n" +
            "ثم في سنة ١٩٩٣ عاد الناس إلى الحقول\nوفي سنة ١٩٩٤ تحسن الحال كثيرا\nثم في سنة ١٩٩٥ رحل عن القرية\n" +
            "وفي سنة ١٩٩٦ كتب أول صفحة\nثم في سنة ١٩٩٧ أغلق الدفتر"))
    ck("contents skipped before chapter one", PageFlow.dropFrontMatter(listOf(cover, contents, prose)).first() == prose)

    // ---- a repeated footnote is content, a repeated header is furniture (dictionary rescue)
    val dict = Known.words
    val footPages = (1..5).map { i ->
        "هامش ثابت في أعلى كل صفحة من صفحات هذا الكتاب\n" +
            "بدأ الرجل يومه مبكرا في اليوم رقم $i وجلس أمام النافذة ينظر إلى الشارع وهو يفكر في أمره\n" +
            "وكان الضوء يتسلل من بين الستائر فيملأ الغرفة على مهل ثم رن الهاتف مرة واحدة فلم يرد له $i\n" +
            "وفي المساء قرأ صفحتين من الكتاب ثم أغلق دفتره ونام نوما هادئا حتى الصباح رقم $i\n" +
            "هامش: ملاحظة المؤلف عن هذا الموضع من الكتاب"
    }
    val rescued = PageFlow.dropWatermarks(footPages, dict)
    ck("repeated footnote rescued by dictionary", rescued.all { it.contains("ملاحظة المؤلف") }, rescued[0])
    ck("repeated header never rescued", rescued.none { it.contains("أعلى كل صفحة") })

    // a garbled footer full of one repeated dictionary fragment stays dropped even with the dictionary on
    val junkPages = (1..5).map { i ->
        "بدأ الرجل يومه مبكرا في اليوم رقم $i وجلس أمام النافذة ينظر إلى الشارع وهو يفكر في أمره\n" +
            "وكان الضوء يتسلل من بين الستائر فيملأ الغرفة على مهل ثم رن الهاتف مرة واحدة فلم يرد له $i\n" +
            "لا نانا نا نان نان نا نان نانا.نا"
    }
    val junkKept = PageFlow.dropWatermarks(junkPages, dict)
    ck("junk footer not rescued by dictionary", junkKept.none { it.contains("نان") }, junkKept[0])

    println(if (failed == 0) "ALL PASS" else "$failed FAILED")
    if (failed > 0) kotlin.system.exitProcess(1)
}

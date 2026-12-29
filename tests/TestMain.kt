import com.iamahmedgamal.reader.player.Bookmark
import com.iamahmedgamal.reader.player.BookmarkCodec
import com.iamahmedgamal.reader.data.ReplacementRules
import com.iamahmedgamal.reader.extract.ChapterPages
import com.iamahmedgamal.reader.extract.Json
import com.iamahmedgamal.reader.extract.LangSplit
import com.iamahmedgamal.reader.extract.NumberWords
import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.PageBoxes
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.extract.SpokenText
import com.iamahmedgamal.reader.extract.Text
import com.iamahmedgamal.reader.player.AudioCache
import com.iamahmedgamal.reader.player.AudioFiles
import com.iamahmedgamal.reader.player.PlaybackPlan
import com.iamahmedgamal.reader.player.PositionCodec
import com.iamahmedgamal.reader.player.Position
import com.iamahmedgamal.reader.player.ProviderPolicy
import com.iamahmedgamal.reader.player.ProxyClient
import com.iamahmedgamal.reader.player.ProxyThrottle
import com.iamahmedgamal.reader.player.Transport
import com.iamahmedgamal.reader.player.WordTimings

var failed = 0
fun ck(name: String, cond: Boolean, extra: String = "") {
    if (cond) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

class FakeT(var get: String?, var post: String?) : Transport {
    val urls = ArrayList<String>()
    val posts = ArrayList<String>()
    override fun get(url: String): String? { urls.add(url); return get }
    override fun post(url: String, body: String): String? { posts.add(body); return post }
}

fun main() {
    // ---- cache keys and the Worker parity vector
    val settings = AudioCache.settings(1f, 0f, "", "ar", "inworld-tts-2")
    ck("settings format", settings == "rate=1.00;pitch=0.00;style=;lang=ar;model=inworld-tts-2", settings)
    val key = AudioCache.key("ar-1", settings, "نص عربي بسيط")
    ck("worker parity vector", key == "23467cc6879bc708f2f89e8cb5bdf13e412b475a2e06c129c571fe0d3f9f17a4", key)
    ck("key 64 hex", key.length == 64 && key.all { it in "0123456789abcdef" })
    ck("normalization", AudioCache.normalize("نص  عربي\nبسيط") == "نص عربي بسيط")
    ck("punctuation", AudioCache.normalize("قال، ثم؟") == "قال, ثم?")
    ck("harakat dropped", AudioCache.normalize("كَتَبَ") == "كتب")
    ck("lang changes key", AudioCache.key("v", AudioCache.settings(1f, 0f, "", "ar", "m"), "t") !=
        AudioCache.key("v", AudioCache.settings(1f, 0f, "", "arz", "m"), "t"))
    ck("ext per provider", AudioCache.extFor("inworld") == "ogg" && AudioCache.extFor(null) == "mp3")
    ck("ogg path", AudioFiles.path("ab12", "ogg") == "audio/ab/ab12.ogg")
    ck("timings path", AudioFiles.timingsPath("ab12") == "audio/ab/ab12.timings.json")
    ck("partial path", AudioFiles.partialPath("ab12", "ogg") == "audio/ab/ab12.ogg.part")

    // ---- eviction
    val sizes = listOf("a" to 600L, "b" to 600L, "c" to 600L)
    ck("evicts oldest", AudioFiles.evict(sizes, 1200, emptySet()) == listOf("a"))
    ck("keeps current chapter", AudioFiles.evict(sizes, 600, setOf("a")) == listOf("b", "c"))
    ck("nothing to evict", AudioFiles.evict(sizes, 5000, emptySet()).isEmpty())
    ck("usable size", AudioFiles.usable(2000) && !AudioFiles.usable(500))

    // ---- paragraphs
    val text = Text.sentences((1..12).joinToString(" ") { "هذه جملة رقم $it في هذا النص الطويل." }).joinToString(" ")
    val paras = Paragraphs.split(3, text)
    ck("paragraphs exist", paras.isNotEmpty(), "(${paras.size})")
    ck("paragraph ids", paras.map { it.id } == paras.indices.map { "3:$it" })
    ck("paragraph sizes", paras.all { it.text.length <= Paragraphs.TARGET_MAX + 60 }, paras.map { it.text.length }.toString())
    ck("sentences covered once", paras.sumOf { it.sentenceCount } == Text.sentences(text).size)
    ck("text made of sentences", paras.all { p ->
        val mine = Text.sentences(text).subList(p.sentenceStart, p.sentenceStart + p.sentenceCount).joinToString(" ")
        p.text == mine
    })
    ck("paraOf", Paragraphs.paraOf(paras, 0)?.sentenceStart == 0)
    ck("empty chapter", Paragraphs.split(0, "   ").isEmpty())

    // ---- page alignment and boxes
    val words = listOf(
        PageAlign.Word("هذه", 10, 20, 60, 40),
        PageAlign.Word("جملة", 70, 20, 120, 40),
        PageAlign.Word("رقم", 130, 20, 170, 40),
        PageAlign.Word("٤", 180, 20, 200, 40),
        PageAlign.Word("في", 10, 50, 40, 70),
        PageAlign.Word("هذا", 50, 50, 90, 70),
    )
    val boxes = PageAlign.boxesForSentence("هذه جملة رقم ٤ في هذا", words)
    ck("align covers all", boxes == listOf(0, 1, 2, 3, 4, 5), "$boxes")
    ck("align skips noise", PageAlign.boxesForSentence("جملة رقم", words) == listOf(1, 2))
    ck("align harakat tolerant", PageAlign.boxesForSentence("هَذِهِ جُمْلَة", words) == listOf(0, 1))
    ck("align none", PageAlign.boxesForSentence("كلام مختلف تماما", words).isEmpty())
    val round = PageBoxes.decode(PageBoxes.encode(words))
    ck("boxes roundtrip", round == words, "$round")
    ck("boxes tolerate junk", PageBoxes.decode("bad line\n1,2,3,4\tكلمة\n").size == 1)
    ck("boxes empty", PageBoxes.decode("").isEmpty())

    // ---- chapter pages
    ck("range scanned", ChapterPages.range(0, 20, true) == 1..8)
    ck("range last", ChapterPages.range(2, 20, true) == 17..20)
    ck("range text book", ChapterPages.range(0, 20, false) == null)
    ck("chapter of page", ChapterPages.chapterOf(9, 20, true) == 1 && ChapterPages.chapterOf(0, 20, true) == -1)
    ck("page in chapter", ChapterPages.pageInChapter(0, 0, 10, 20) == 1)

    // ---- provider policy
    val online = ProviderPolicy.State(ProviderPolicy.Kind.ONLINE_CACHED, true)
    val onDev = ProviderPolicy.State(ProviderPolicy.Kind.ON_DEVICE, true)
    val sys = ProviderPolicy.State(ProviderPolicy.Kind.UNAVAILABLE, true)
    fun cond(net: Boolean = true, hit: Boolean = false, onlineOk: Boolean = true, metered: Boolean = false, meteredOk: Boolean = false) =
        ProviderPolicy.Conditions(networkOk = net, cacheHit = hit, onlineAllowed = onlineOk, meteredNetwork = metered, onlineOnMeteredOk = meteredOk)
    val ar = LangSplit.Lang.AR
    ck("cache hit offline", ProviderPolicy.choose(ar, listOf(online, onDev, sys), cond(net = false, hit = true)).let {
        it.kind == ProviderPolicy.Kind.ONLINE_CACHED && !it.needsNetwork && it.reason == ProviderPolicy.Reason.CACHE_HIT })
    ck("online primary", ProviderPolicy.choose(ar, listOf(online, onDev, sys), cond()).let {
        it.kind == ProviderPolicy.Kind.ONLINE_CACHED && it.needsNetwork })
    ck("no network -> on-device", ProviderPolicy.choose(ar, listOf(online, onDev, sys), cond(net = false)).let {
        it.kind == ProviderPolicy.Kind.ON_DEVICE && it.reason == ProviderPolicy.Reason.ON_DEVICE_FALLBACK })
    ck("not allowed -> on-device", ProviderPolicy.choose(ar, listOf(online, onDev, sys), cond(onlineOk = false)).kind == ProviderPolicy.Kind.ON_DEVICE)
    ck("metered blocked", ProviderPolicy.choose(ar, listOf(online, onDev, sys), cond(metered = true)).kind == ProviderPolicy.Kind.ON_DEVICE)
    ck("metered allowed", ProviderPolicy.choose(ar, listOf(online, onDev, sys), cond(metered = true, meteredOk = true)).kind == ProviderPolicy.Kind.ONLINE_CACHED)
    ck("online not ready", ProviderPolicy.choose(ar, listOf(ProviderPolicy.State(ProviderPolicy.Kind.ONLINE_CACHED, false), onDev, sys), cond()).kind == ProviderPolicy.Kind.ON_DEVICE)
    ck("nothing ready -> system", ProviderPolicy.choose(ar, listOf(ProviderPolicy.State(ProviderPolicy.Kind.ONLINE_CACHED, false), ProviderPolicy.State(ProviderPolicy.Kind.ON_DEVICE, false), sys), cond(net = false)).kind == ProviderPolicy.Kind.UNAVAILABLE)
    ck("on-device cannot read", ProviderPolicy.choose(ar, listOf(online, ProviderPolicy.State(ProviderPolicy.Kind.ON_DEVICE, true, covers = false), sys), cond(net = false)).let {
        it.kind == ProviderPolicy.Kind.UNAVAILABLE && it.reason == ProviderPolicy.Reason.ON_DEVICE_CANNOT_READ })
    ck("cooldown blocks retry", !ProviderPolicy.retryOnline(1_000L, 30_000L))
    ck("cooldown passes", ProviderPolicy.retryOnline(1_000L, 70_000L))
    ck("no failure retries", ProviderPolicy.retryOnline(null, 0L))

    // ---- playback plan
    val plan = PlaybackPlan.plan(paras, emptySet(), 0)
    ck("plan fetches current first", plan.mustFetchFirst == paras[0].id && !plan.readyToPlay)
    ck("plan prefetch window", plan.prefetch.size == minOf(3, paras.size - 1), "${plan.prefetch.size} of ${paras.size}")
    val hit = PlaybackPlan.plan(paras, setOf(paras[0].id), 0)
    ck("plan plays cached", hit.readyToPlay && hit.steps.first().action == PlaybackPlan.Action.PLAY_CACHED)
    ck("window for 90s", PlaybackPlan.windowFor(90) == 4)
    ck("empty plan", PlaybackPlan.plan(emptyList(), emptySet(), 0).current == null)

    // ---- throttle
    ck("ms spacing", ProxyThrottle.spacingMs(ProxyThrottle.Provider.MICROSOFT) == 1200L)
    ck("gemini spacing", ProxyThrottle.spacingMs(ProxyThrottle.Provider.GEMINI) == 20_000L)
    ck("backoff ladder", (1..4).map { ProxyThrottle.backoffMs(it) } == listOf(1000L, 2000L, 4000L, 8000L))
    ck("backoff ends", ProxyThrottle.backoffMs(5) == null)
    ck("switch after three", ProxyThrottle.switchProviderAfter(3) && !ProxyThrottle.switchProviderAfter(2))
    ck("cache healthy 80", ProxyThrottle.cacheHealthy(80, 20) && !ProxyThrottle.cacheHealthy(79, 21))

    // ---- position and bookmarks
    val pos = Position(2, 5, 1, 0, 100, 1000, language = "ar")
    ck("position roundtrip", PositionCodec.decode(PositionCodec.encode(pos)) == pos, PositionCodec.encode(pos))
    ck("v1 position decodes", PositionCodec.decode("3:7") == Position(3, 7))
    val bms = listOf(Bookmark(1, 2, "بداية"), Bookmark(3, 4))
    ck("bookmarks roundtrip", BookmarkCodec.decode(BookmarkCodec.encode(bms)) == bms)

    // ---- worker client
    val t = FakeT("""{"book":"b","page":1,"paragraphs":[{"id":"1:0","key":"k","ext":"ogg","present":true}]}""", null)
    ck("manifest parsed", ProxyClient.manifest(t, "https://w/", "b", 1) == listOf(ProxyClient.ParaStatus("1:0", true)))
    ck("manifest url", t.urls[0] == "https://w/manifest?book=b&page=1", t.urls[0])
    val t2 = FakeT(null, """{"results":[{"id":"1:0","key":"kk","ext":"ogg","status":"generated"}]}""")
    val res = ProxyClient.enqueue(t2, "https://w", "b", 1, "Youssef", settings, listOf("1:0" to "نص"), "inworld")
    ck("enqueue parsed", res == listOf(ProxyClient.EnqueueResult("1:0", "generated", "kk", "ogg")), "$res")
    ck("provider in body", t2.posts[0].contains("\"provider\":\"inworld\""))
    ck("escaped body", ProxyClient.enqueueBody("b", 0, "v", "s", listOf("i" to "قال \"لي\"")).contains("\\\""))
    ck("timings url", ProxyClient.timingsUrl("https://w/", "Youssef", "kk") == "https://w/timings?voice=Youssef&key=kk")
    ck("json escape", Json.escape("a\"b\nc") == "a\\\"b\\nc", Json.escape("a\"b\nc"))
    ck("json parse", Json.parse("""{"a":[1,true,"x"]}""")?.obj()?.get("a")?.arr()?.size == 3)

    // ---- word timings
    val wt = WordTimings.parse("""{"words":["نص","عربي"],"starts":[0,210],"ends":[200,480]}""")
    ck("timings parse", wt?.size == 2 && wt[1].startMs == 210)
    ck("timings index", wt != null && WordTimings.indexAt(wt, 250) == 1 && WordTimings.indexAt(wt, 0) == 0)
    ck("timings garbage", WordTimings.parse("<html>") == null)

    // ---- text pipeline
    ck("numbers spelled", NumberWords.shouldSpell("صفحة 12") && !NumberWords.shouldSpell("plain english text"))
    ck("number words", NumberWords.apply("عندي 3 كتب").contains("ثلاثة"), NumberWords.apply("عندي 3 كتب"))
    ck("egyptian numbers", NumberWords.apply("عندي 2 كتب", egyNumbers = true).contains("اتنين"))
    val rules = listOf(Regex("\\bمحمد\\b") to "مَحَمَّد")
    ck("replacements pure", ReplacementRules.apply(rules, "محمد هنا") == "مَحَمَّد هنا")
    ck("spoken pipeline", SpokenText.finalize("جملة 5", rules, null, dialect = com.iamahmedgamal.reader.extract.PronDict.Dialect.MSA, egyNumbers = false).contains("خمسة"))
    val runs = LangSplit.runs("hello مرحبا")
    ck("lang split", runs.map { it.lang }.contains(LangSplit.Lang.AR), "$runs")
    ck("sentences", Text.sentences("جملة أولى. جملة ثانية!").size == 2)

    // ---- cached audio: which clip belongs to a sentence, and how it plays
    val chapText = ("جملة أولى قصيرة. جملة ثانية أطول قليلا لتملأ الفقرة كلها. جملة ثالثة. جملة رابعة. ").repeat(5)
    val cparas = com.iamahmedgamal.reader.extract.Paragraphs.split(0, chapText)
    ck("paragraphs split", paras.isNotEmpty(), "${cparas.size}")
    val voice = "ar-1"
    val set = com.iamahmedgamal.reader.player.AudioCache.settings(1f, 0f, "", "ar", "inworld-tts-2")
    val ca = com.iamahmedgamal.reader.player.CachedAudio
    val k1 = com.iamahmedgamal.reader.player.AudioCache.key(voice, set, cparas[0].text)
    ck("no clip when nothing cached", ca.clipFor(cparas, 0, voice, set, { false }) == null)
    ck("no clip without a voice", ca.clipFor(cparas, 0, "", set, { true }) == null)
    val c1 = ca.clipFor(cparas, 0, voice, set, { it.endsWith("$k1.ogg") })
    ck("clip found by key", c1 != null && c1.key == k1 && c1.ext == "ogg", "$c1")
    ck("clip timings beside audio", c1 != null && c1.timingsPath.endsWith("$k1.timings.json"), "${c1?.timingsPath}")
    if (cparas.size > 1) {
        val k2 = com.iamahmedgamal.reader.player.AudioCache.key(voice, set, cparas[1].text)
        val c2 = ca.clipFor(cparas, cparas[1].sentenceStart, voice, set, { it.endsWith("$k2.mp3") })
        ck("second paragraph uses its own key", c2 != null && c2.key == k2 && c2.ext == "mp3", "$c2")
    }

    class FakeSpeaker : com.iamahmedgamal.reader.player.ClipSession.Speaker {
        val said = ArrayList<String>()
        var stops = 0
        override fun speak(text: String): Boolean { said.add(text); return true }
        override fun stop() { stops++ }
    }
    class FakePlayer : com.iamahmedgamal.reader.player.ClipSession.ClipPlayer {
        var ok = true
        var posMs = 0
        var played: String? = null
        var stops = 0
        override fun play(path: String): Boolean { played = path; return ok }
        override fun stop() { stops++ }
        override fun positionMs(): Int = posMs
    }
    val wt2 = listOf(
        com.iamahmedgamal.reader.player.WordTimings.Word("نص", 0, 200),
        com.iamahmedgamal.reader.player.WordTimings.Word("عربي", 210, 480),
    )
    val sp = FakeSpeaker(); val pl = FakePlayer()
    val wordHits = ArrayList<Int>(); var finished = 0
    val cs = com.iamahmedgamal.reader.player.ClipSession(sp, pl, { wt2 }, { wordHits.add(it) }, { finished++ })
    val took = cs.start("نص عربي", c1)
    ck("clip takes over from the voice", took && cs.usingClip && sp.said.isEmpty() && pl.played == c1?.path)
    pl.posMs = 250
    cs.tick()
    ck("word follows the clip position", cs.wordIndex == 1 && wordHits.contains(1), "${wordHits}")
    cs.clipDone(); cs.clipDone()
    ck("finish reported once", finished == 1 && !cs.usingClip, "$finished")

    val sp2 = FakeSpeaker(); val pl2 = FakePlayer().also { it.ok = false }
    var f2 = 0
    val cs2 = com.iamahmedgamal.reader.player.ClipSession(sp2, pl2, { wt2 }, {}, { f2++ })
    val took2 = cs2.start("نص", c1)
    ck("failed clip falls back to the voice", !took2 && !cs2.usingClip && sp2.said.size == 1)
    cs2.clipDone()
    ck("no finish when no clip played", f2 == 0)

    val cs3 = com.iamahmedgamal.reader.player.ClipSession(FakeSpeaker(), FakePlayer(), { null })
    val took3 = cs3.start("نص", c1)
    ck("clip without timings still plays", took3 && cs3.usingClip && cs3.tick() == -1)

    val sp4 = FakeSpeaker(); val pl4 = FakePlayer()
    var f4 = 0
    val cs4 = com.iamahmedgamal.reader.player.ClipSession(sp4, pl4, { wt2 }, {}, { f4++ })
    cs4.start("نص", c1)
    cs4.stop()
    ck("stop silences both paths", pl4.stops == 1 && sp4.stops == 1 && f4 == 0)

    // ---- fetching paragraph audio from the worker
    class FakeTransport(private val enqueue: String?, private val audio: ByteArray?, private val timings: String?) :
        com.iamahmedgamal.reader.player.Transport {
        var posts = 0
        var gets = ArrayList<String>()
        override fun get(url: String): String? { gets.add(url); return timings }
        override fun post(url: String, body: String): String? { posts++; return enqueue }
        override fun getBytes(url: String): ByteArray? = audio
    }
    val fs = HashMap<String, ByteArray>()
    fun fwrite(path: String, bytes: ByteArray) { fs[path] = bytes }
    fun frename(from: String, to: String) { fs.remove(from)?.let { fs[to] = it } }
    fun fexists(path: String) = fs.containsKey(path)
    val AF = com.iamahmedgamal.reader.player.AudioFiles
    ck("two paragraphs to fetch", cparas.size >= 2, "${cparas.size}")
    val key0 = com.iamahmedgamal.reader.player.AudioCache.key(voice, set, cparas[0].text)
    val okBody = """{"results":[{"id":"${cparas[0].id}","key":"$key0","ext":"ogg","status":"generated"}]}"""
    val ft1 = FakeTransport(okBody, ByteArray(4096) { 1 }, """{"words":["نص"],"starts":[0],"ends":[100]}""")
    val cf1 = com.iamahmedgamal.reader.player.ClipFetcher("https://w", voice, set, ft1, ::fwrite, ::frename, ::fexists)
    val r1 = cf1.fetch("b", 1, listOf(cparas[0]))
    ck("fetch stores the audio", r1.size == 1 && r1[0].stored && r1[0].reason == "generated", "$r1")
    ck("fetch wrote the final file", fexists(AF.path(key0, "ogg")))
    ck("fetch wrote timings", fexists(AF.timingsPath(key0)))
    ck("fetch left no partial file", !fexists(AF.partialPath(key0, "ogg")))
    ck("fetch asked the worker once", ft1.posts == 1, "${ft1.posts}")

    val ft2 = FakeTransport(null, null, null)
    val cf2 = com.iamahmedgamal.reader.player.ClipFetcher("https://w", voice, set, ft2, ::fwrite, ::frename, ::fexists)
    val r2 = cf2.fetch("b", 1, listOf(cparas[0]))
    ck("cached paragraph is not fetched", r2[0].stored && r2[0].reason == "cached" && ft2.posts == 0, "$r2")

    val ft3 = FakeTransport(null, null, null)
    val cf3 = com.iamahmedgamal.reader.player.ClipFetcher("https://w", voice, set, ft3, ::fwrite, ::frename, ::fexists)
    val r3 = cf3.fetch("b", 1, listOf(cparas[1]))
    ck("unreachable worker stores nothing", !r3[0].stored && r3[0].reason == "worker unreachable", "$r3")

    val ft4 = FakeTransport("""{"results":[{"id":"${cparas[1].id}","key":"k","ext":"ogg","status":"capped"}]}""", ByteArray(4096), null)
    val cf4 = com.iamahmedgamal.reader.player.ClipFetcher("https://w", voice, set, ft4, ::fwrite, ::frename, ::fexists)
    val r4 = cf4.fetch("b", 1, listOf(cparas[1]))
    ck("refused paragraph stores nothing", !r4[0].stored && r4[0].reason == "capped", "$r4")

    fs.clear() // fresh device again, so this paragraph is missing rather than cached
    val ft5 = FakeTransport(okBody, ByteArray(10), null)
    val cf5 = com.iamahmedgamal.reader.player.ClipFetcher("https://w", voice, set, ft5, ::fwrite, ::frename, ::fexists)
    val r5 = cf5.fetch("b", 1, listOf(cparas[0]))
    ck("tiny download is rejected", !r5[0].stored && r5[0].reason == "download failed", "$r5")

    val many = (0 until 8).map { cparas[0].copy(id = "x$it") }
    val ft6 = FakeTransport("""{"results":[]}""", ByteArray(4096), null)
    val cf6 = com.iamahmedgamal.reader.player.ClipFetcher("https://w", voice, set, ft6, ::fwrite, ::frename, ::fexists)
    ck("at most five paragraphs per fetch", cf6.fetch("b", 1, many).size == 5)

    // ---- chapter to page mapping (drives the page view)
    val cp = com.iamahmedgamal.reader.extract.ChapterPages
    ck("page range ch0", cp.range(0, 20, true) == 1..8, "${cp.range(0, 20, true)}")
    ck("page range last", cp.range(2, 20, true) == 17..20, "${cp.range(2, 20, true)}")
    ck("page range text book", cp.range(0, 20, false) == null)
    ck("chapter of page", cp.chapterOf(9, 20, true) == 1 && cp.chapterOf(0, 20, true) == -1)
    ck("page in chapter start", cp.pageInChapter(0, 0, 40, 20) == 1, "${cp.pageInChapter(0, 0, 40, 20)}")
    ck("page in chapter end", cp.pageInChapter(0, 39, 40, 20) == 8, "${cp.pageInChapter(0, 39, 40, 20)}")
    ck("page in chapter clamps", cp.pageInChapter(2, 0, 40, 20) == 17, "${cp.pageInChapter(2, 0, 40, 20)}")

    // ---- OCR scoring
    val qPlain = com.iamahmedgamal.reader.extract.OcrScore.quality("كان الرجل يجلس في البيت الطريق")
    val qHarakat = com.iamahmedgamal.reader.extract.OcrScore.quality("كَانَ الرَّجُلُ يَجْلِسُ فِي البَيْتِ الطَّرِيقُ")
    ck("harakat do not lower score", kotlin.math.abs(qPlain.dictHit - qHarakat.dictHit) < 0.01,
        "${qPlain.dictHit} vs ${qHarakat.dictHit}")
    ck("garbage scores low", com.iamahmedgamal.reader.extract.OcrScore.quality("بتبسش نشسيب تبشس نيبشست").dictHit < 0.2)
    fun q(d: Double) = com.iamahmedgamal.reader.extract.OcrScore.Quality(1.0, 1.0, d)
    ck("betterThan needs a margin", com.iamahmedgamal.reader.extract.OcrScore.betterThan(q(0.9), q(0.7)) &&
        !com.iamahmedgamal.reader.extract.OcrScore.betterThan(q(0.71), q(0.70)))

    // ---- page word highlight
    val pageWords = listOf(
        com.iamahmedgamal.reader.extract.PageAlign.Word("جملة", 10, 10, 50, 30),
        com.iamahmedgamal.reader.extract.PageAlign.Word("أولى", 60, 10, 100, 30),
        com.iamahmedgamal.reader.extract.PageAlign.Word("ثانية", 10, 40, 50, 60),
    )
    val pa = com.iamahmedgamal.reader.extract.PageAlign
    ck("box for word", pa.boxForWord("جملة أولى ثانية", 1, pageWords) == 1, "${pa.boxForWord("جملة أولى ثانية", 1, pageWords)}")
    ck("box for word missing", pa.boxForWord("كلمة غريبة", 0, pageWords) == null)
    ck("box for word out of range", pa.boxForWord("جملة", 5, pageWords) == null)
    ck("box for word from", pa.boxForWord("جملة أولى", 0, pageWords, from = 1) == null)
    val wh = com.iamahmedgamal.reader.player.WordHighlight
    ck("word index start", wh.indexAt("نص عربي بسيط", 0) == 0)
    ck("word index second", wh.indexAt("نص عربي بسيط", 4) == 1, "${wh.indexAt("نص عربي بسيط", 4)}")
    ck("word index before first", wh.indexAt("  نص", 0) == -1)
    ck("word index end", wh.indexAt("نص عربي", 8) == 1)
    ck("pick word", wh.pick("جملة أولى ثانية", pageWords, 1).singleOrNull()?.text == "أولى")
    ck("pick sentence fallback", wh.pick("جملة أولى ثانية", pageWords, -1).size == 3, "${wh.pick("جملة أولى ثانية", pageWords, -1).size}")
    // an index past the end of the sentence is not a reason to drop the marker: the design holds the
    // nearest earlier box so the marker stays on the page while the voice finishes the sentence. The old
    // expectation (the whole sentence lit) contradicted that and had never run, because this suite could
    // not compile since the box was reset.
    ck("pick unknown word holds the nearest earlier box",
        wh.pick("جملة أولى ثانية", pageWords, 9).singleOrNull()?.text == "ثانية",
        "${wh.pick("جملة أولى ثانية", pageWords, 9).map { it.text }}")
    ck("pick empty page", wh.pick("جملة", emptyList(), 0).isEmpty())
    ck("pick timings ms", wh.indexAtMs(wt, 250) == 1 && wh.indexAtMs(null, 250) == -1)
    // locate: a sentence not on its mapped page is found on the page before (the carried sentence)
    val prevWords = listOf(PageAlign.Word("كلمة", 10, 20, 60, 40), PageAlign.Word("سابقة", 70, 20, 130, 40), PageAlign.Word("هنا", 140, 20, 180, 40))
    ck("locate on the mapped page", wh.locate("جملة أولى ثانية", -1, 3) { p -> if (p == 3) pageWords else prevWords }.first == 3)
    ck("locate falls to the page before", wh.locate("كلمة سابقة هنا", -1, 3) { p -> if (p == 2) prevWords else pageWords } == (2 to prevWords))
    ck("locate stays when nowhere", wh.locate("كلام غير موجود", -1, 3) { p -> if (p == 2) prevWords else pageWords } == (3 to emptyList<PageAlign.Word>()))
    ck("locate never below page 1", wh.locate("كلام غير موجود", -1, 1) { emptyList<PageAlign.Word>() }.first == 1)

    println(if (failed == 0) "ALL PASS" else "FAILURES: $failed")
    if (failed > 0) kotlin.system.exitProcess(1)
}

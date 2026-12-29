import com.iamahmedgamal.reader.extract.LangSplit
import com.iamahmedgamal.reader.extract.Paragraphs
import com.iamahmedgamal.reader.player.AudioCache
import com.iamahmedgamal.reader.player.AudioFiles
import com.iamahmedgamal.reader.player.ClipFetcher
import com.iamahmedgamal.reader.player.LangSplit2
import com.iamahmedgamal.reader.player.ProviderPolicy
import com.iamahmedgamal.reader.player.ProviderPolicy.State
import com.iamahmedgamal.reader.player.ProviderPolicy.Kind
import com.iamahmedgamal.reader.player.ProviderPolicy.Conditions
import com.iamahmedgamal.reader.player.ProviderPolicy.Reason
import com.iamahmedgamal.reader.player.ProxyClient
import com.iamahmedgamal.reader.player.ProxyThrottle
import com.iamahmedgamal.reader.player.ProxyThrottle.Provider
import com.iamahmedgamal.reader.player.SpeechEngine
import com.iamahmedgamal.reader.player.Transport
import com.iamahmedgamal.reader.player.VoiceMap

var bad = 0
fun ck(name: String, c: Boolean, extra: String = "") { if (c) println("PASS $name $extra") else { println("FAIL $name $extra"); bad++ } }

class Fake(val post: String?, val bytes: ByteArray?) : Transport {
    var posts = 0
    var lastBody = ""
    override fun get(url: String): String? = null
    override fun post(url: String, body: String): String? { posts++; lastBody = body; return post }
    override fun getBytes(url: String): ByteArray? = bytes
}

fun main() {
    val min = 60_000L
    val T = ProxyThrottle
    val P = ProviderPolicy

    // ---- daily budgets
    ck("gemini daily cap is 10", T.dailyRequestCap(Provider.GEMINI) == 10)
    ck("microsoft has no request cap", T.dailyRequestCap(Provider.MICROSOFT) == null)
    ck("zerogpu cap is 300 gpu seconds", T.dailyGpuSecondsCap(Provider.ZEROGPU) == 300)
    ck("zerogpu has no spacing", T.spacingMs(Provider.ZEROGPU) == 0L)
    ck("existing spacing unchanged", T.spacingMs(Provider.MICROSOFT) == 1200L && T.spacingMs(Provider.GEMINI) == 20_000L)
    val cairo = 2 * 3_600_000L // UTC+2
    val d1 = T.dayKey(1_000_000_000_000L, cairo)
    ck("same local day, same key", T.dayKey(1_000_000_000_000L + 1000, cairo) == d1)
    ck("day key rolls at local midnight", T.dayKey(86_400_000L - cairo - 1, cairo) + 1 == T.dayKey(86_400_000L - cairo, cairo))
    ck("day key before epoch is floored", T.dayKey(-1L, 0L) == -1L)
    ck("used today keeps same-day count", T.usedToday(5L, 7, 5L) == 7)
    ck("used today forgets yesterday", T.usedToday(4L, 7, 5L) == 0)
    ck("used today with nothing stored", T.usedToday(null, 7, 5L) == 0)
    ck("used today never negative", T.usedToday(5L, -3, 5L) == 0)
    ck("can spend under the cap", T.canSpend(10, 9, 1))
    ck("cannot spend over the cap", !T.canSpend(10, 10, 1))
    ck("exactly at the cap is allowed", T.canSpend(300, 270, 30))
    ck("null cap is uncapped", T.canSpend(null, 1_000_000, 50))
    ck("negative cost is refused", !T.canSpend(10, 0, -1))
    val order = listOf(Provider.MICROSOFT, Provider.GEMINI, Provider.ZEROGPU)
    ck("next provider skips spent ones", T.nextProvider(order, setOf(Provider.MICROSOFT)) == Provider.GEMINI)
    ck("next provider keeps order", T.nextProvider(order, emptySet()) == Provider.MICROSOFT)
    ck("all spent gives null", T.nextProvider(order, order.toSet()) == null)

    // ---- cooldown ladder
    ck("no failures, no cooldown", P.cooldownMs(0) == 0L)
    ck("cooldown ladder 1,2,4,8", listOf(1, 2, 3, 4).map { P.cooldownMs(it) } == listOf(1 * min, 2 * min, 4 * min, 8 * min))
    ck("cooldown caps at 15 minutes", P.cooldownMs(5) == 15 * min && P.cooldownMs(50) == 15 * min)
    ck("retry with no failure", P.retryOnlineAfter(0, null, 0))
    ck("retry blocked inside cooldown", !P.retryOnlineAfter(2, 1000, 1000 + 2 * min - 1))
    ck("retry allowed after cooldown", P.retryOnlineAfter(2, 1000, 1000 + 2 * min))
    ck("old retryOnline unchanged", P.retryOnline(null, 5) && !P.retryOnline(0, 59_999) && P.retryOnline(0, 60_000))

    // ---- quota in the policy
    val ar = LangSplit.Lang.AR
    val online = State(Kind.ONLINE_CACHED, true)
    val onDev = State(Kind.ON_DEVICE, true)
    val sys = State(Kind.UNAVAILABLE, true)
    val spent = P.choose(ar, listOf(online, onDev, sys), Conditions(networkOk = true, cacheHit = false, onlineAllowed = true, onlineQuotaExhausted = true))
    ck("spent quota goes on-device", spent.kind == Kind.ON_DEVICE && !spent.needsNetwork)
    val spentNoDev = P.choose(ar, listOf(online, sys), Conditions(networkOk = true, cacheHit = false, onlineAllowed = true, onlineQuotaExhausted = true))
    ck("spent quota names itself when system speaks", spentNoDev.kind == Kind.UNAVAILABLE && spentNoDev.reason == Reason.QUOTA_EXHAUSTED)
    val hit = P.choose(ar, listOf(online, onDev, sys), Conditions(networkOk = false, cacheHit = true, onlineAllowed = true, onlineQuotaExhausted = true))
    ck("cache hit beats a spent quota", hit.kind == Kind.ONLINE_CACHED && hit.reason == Reason.CACHE_HIT)
    val noNet = P.choose(ar, listOf(online, sys), Conditions(networkOk = false, cacheHit = false, onlineAllowed = true, onlineQuotaExhausted = true))
    ck("no network is reported before quota", noNet.reason == Reason.NO_NETWORK)

    // ---- engine coverage
    val eng = object : SpeechEngine {
        override val id = "t"
        override val voices: VoiceMap get() = throw UnsupportedOperationException()
        override val queueAhead = false
        override fun covers(lang: LangSplit2) = lang == LangSplit2.AR
    }
    ck("engine covers arabic", P.engineCoversLang(eng, LangSplit.Lang.AR))
    ck("engine does not cover latin here", !P.engineCoversLang(eng, LangSplit.Lang.LATIN))
    ck("nobody but system reads OTHER", !P.engineCoversLang(eng, LangSplit.Lang.OTHER))
    ck("no engine covers nothing", !P.engineCoversLang(null, LangSplit.Lang.AR))

    // ---- fetchAhead
    val fs = HashMap<String, ByteArray>()
    fun w(p: String, b: ByteArray) { fs[p] = b }
    fun r(a: String, b: String) { fs[b] = fs.remove(a) ?: ByteArray(0) }
    fun ex(p: String) = fs[p]?.let { AudioFiles.usable(it.size.toLong()) } == true
    val voice = "ar-1"; val set = AudioCache.settings(1f, 0f, "", "ar", "m")
    val paras = (0 until 12).map { Paragraphs.Para("p$it", "فقرة رقم $it", it, 1) }
    val dead = Fake(null, null)
    val got = ClipFetcher("https://w", voice, set, dead, ::w, ::r, ::ex).fetchAhead("b", 1, paras)
    ck("dead worker is asked once, not once per batch", dead.posts == 1 && got.size == 5, "posts=${dead.posts} n=${got.size}")
    val limited = Fake("""{"results":[{"id":"p0","status":"rate limited"}]}""", null)
    val got2 = ClipFetcher("https://w", voice, set, limited, ::w, ::r, ::ex).fetchAhead("b", 1, paras)
    ck("rate limited stops the run", limited.posts == 1 && got2.none { it.stored }, "posts=${limited.posts}")
    val capped = Fake("""{"results":[]}""", null)
    val got3 = ClipFetcher("https://w", voice, set, capped, ::w, ::r, ::ex).fetchAhead("b", 1, paras)
    ck("ordinary misses keep going through batches", capped.posts == 3 && got3.size == 12, "posts=${capped.posts} n=${got3.size}")
    val got4 = ClipFetcher("https://w", voice, set, capped, ::w, ::r, ::ex).fetchAhead("b", 1, paras, maxParas = 7)
    ck("maxParas limits the run", got4.size == 7)
    ck("blocked reasons", ClipFetcher.isBlocked("worker unreachable") && ClipFetcher.isBlocked("rate limited") &&
        ClipFetcher.isBlocked("quota spent") && ClipFetcher.isBlocked("HTTP 429"))
    ck("capped and failed downloads are not blocks", !ClipFetcher.isBlocked("capped") && !ClipFetcher.isBlocked("download failed") && !ClipFetcher.isBlocked("generated") && !ClipFetcher.isBlocked("cached") && ClipFetcher.isBlocked("throttled"))
    ck("empty input", ClipFetcher("https://w", voice, set, dead, ::w, ::r, ::ex).fetchAhead("b", 1, emptyList()).isEmpty())

    // ---- source choice as the service asks it (sourceFor)
    val lat = LangSplit.Lang.LATIN
    fun src(lang: LangSplit.Lang = ar, conf: Boolean = true, e: SpeechEngine? = null, hit: Boolean = false, off: Boolean = false, spent: Boolean = false) =
        P.sourceFor(lang, conf, e, hit, off, spent)
    ck("configured online is primary", src().let { it.kind == Kind.ONLINE_CACHED && it.needsNetwork && it.reason == Reason.ONLINE_PRIMARY })
    ck("not configured goes to system when no engine", src(conf = false).kind == Kind.UNAVAILABLE)
    ck("not configured uses the engine for arabic", src(conf = false, e = eng).let { it.kind == Kind.ON_DEVICE && it.reason == Reason.ON_DEVICE_FALLBACK })
    ck("engine that cannot read latin leaves it to system", src(lang = lat, conf = false, e = eng).let { it.kind == Kind.UNAVAILABLE && it.reason == Reason.ON_DEVICE_CANNOT_READ })
    ck("backing off names itself", src(off = true).let { it.kind == Kind.UNAVAILABLE && it.reason == Reason.ONLINE_BACKING_OFF })
    ck("backing off uses the engine when there is one", src(off = true, e = eng).kind == Kind.ON_DEVICE)
    ck("spent share names itself", src(spent = true).reason == Reason.QUOTA_EXHAUSTED)
    ck("cache hit wins over backoff and quota", src(hit = true, off = true, spent = true).reason == Reason.CACHE_HIT)
    ck("backoff is reported before quota", src(off = true, spent = true).reason == Reason.ONLINE_BACKING_OFF)
    ck("prefetch only when the decision needs network", src().needsNetwork && !src(off = true).needsNetwork && !src(conf = false).needsNetwork)

    // ---- client id on the wire
    val plain = ProxyClient.enqueueBody("b", 1, "v", "s", listOf("p0" to "x"))
    ck("no client id, no field (old body unchanged)", !plain.contains("client"))
    val withId = ProxyClient.enqueueBody("b", 1, "v", "s", listOf("p0" to "x"), "inworld", "abc12345")
    ck("client id is sent", withId.contains(""""client":"abc12345""""), withId)
    ck("client id sits before settings, valid json shape", withId.indexOf("\"client\"") < withId.indexOf("\"settings\"") && withId.startsWith("{") && withId.endsWith("}"))
    ck("user_capped counts as blocked", ClipFetcher.isBlocked("user_capped"))
    ck("global capped still does not", !ClipFetcher.isBlocked("capped"))
    val seen = Fake("""{"results":[]}""", null)
    ClipFetcher("https://w", voice, set, seen, ::w, ::r, ::ex, clientId = "abc12345").fetch("b", 1, paras.take(1))
    ck("fetcher passes its client id to the worker", seen.lastBody.contains("abc12345"))

    println(if (bad == 0) "ALL PASS" else "$bad FAILED")
    if (bad > 0) System.exit(1)
}

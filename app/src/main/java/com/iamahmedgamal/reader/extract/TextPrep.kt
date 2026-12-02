package com.iamahmedgamal.reader.extract

/**
 * Prepares Arabic text for an expressive TTS engine: splits into short segments, tags each as
 * Egyptian (EGY) or standard (MSA) and gives a pause length. Ported from the voice track's Python prototype.
 * Not wired into playback yet: it waits for the engine decision.
 */
object TextPrep {
    enum class Dialect { MSA, EGY }
    data class Segment(val text: String, val dialect: Dialect, val speech: Boolean, val pauseMs: Int)

    private val tashkeel = Regex("[\\u064B-\\u0652\\u0670\\u0640]")
    private val latNoise = Regex("[A-Za-z]{1,3}(?=\\s|$)")
    private const val L = "\\u0621-\\u064A"
    private val egyPrefix = Regex("^[هح](?:ي|ت|ن|أ|ا)[$L]{2,}$")
    private val egyB = Regex("^ب(?:ي|ت|ن|أ)[$L]{2,}$")
    private val egyNeg = Regex("^م[$L]+ش$")
    private val egy = ("مش ده دي دا دول إيه ايه ازاي إزاي فين ليه امتى إمتى دلوقتي دلوقت عايز عايزة عاوز عاوزة " +
        "عارف عارفة إنتم انتم إحنا احنا خالص بقى بقا أوي اوي قوي كده كدة برضه برضو ياض يابني " +
        "العيال طب طيب يلا ماشي حاجة حاجه بتاع بتاعت مفيش فيه معاه معاها معاهم عشان علشان لسه لسة " +
        "جامد تعالى تعالوا اسمعوا اسمع بص بصي خلاص قوم قومي").split(" ").toSet()
    private val msa = ("لم لن إنّ إن أن الذي التي الذين اللذان سوف لقد قد هل كي حيث إذ إذا لكن غير سوى لدى منذ " +
        "عند بينما حينما وقد فقد").split(" ").toSet()
    private val keep = Regex("[^\\w\\u0600-\\u06FF؟]")
    private val sentSplit = Regex("(?<=[.!؟…])\\s+")
    private val quoted = Regex("(«[^»]*»|\"[^\"]*\"|“[^”]*”)")

    private fun norm(w: String) = tashkeel.replace(keep.replace(w, ""), "")

    private fun score(text: String): Pair<Int, Int> {
        var e = 0; var m = 0
        for (raw in text.split(Regex("\\s+"))) {
            val w = norm(raw); if (w.isEmpty()) continue
            if (w in egy || egyNeg.matches(w) || egyB.matches(w) || egyPrefix.matches(w)) e++
            if (w in msa) m++
        }
        return e to m
    }

    fun clean(raw: String): String {
        var t = raw.replace("\u200f", "").replace("\u200e", "").replace("\u00a0", " ")
        if (Text.arabicRatio(t) > 0.5) t = latNoise.replace(t, "")
        t = t.replace(Regex("\\s+"), " ")
        t = t.replace(Regex("\\s+([،,.؛:!؟?])"), "$1")
        t = t.replace(',', '،').replace('?', '؟')
        t = t.replace(Regex("([!؟.])\\1{2,}"), "…")
        t = t.replace(Regex("[؟!]{2,}")) { it.value.take(1) }
        return t.trim()
    }

    /** Long inputs make F5-style models drop words, so cut at commas to about maxWords. */
    fun chunk(s: String, maxWords: Int = 14): List<String> {
        val w = s.split(" ").filter { it.isNotEmpty() }
        if (w.size <= maxWords) return listOf(s)
        val out = ArrayList<String>(); var cur = ArrayList<String>()
        for (tok in w) {
            cur.add(tok)
            if (cur.size >= maxWords * 0.6 && (tok.endsWith("،") || tok.endsWith("؛") || cur.size >= maxWords)) {
                out.add(cur.joinToString(" ")); cur = ArrayList()
            }
        }
        if (cur.isNotEmpty()) {
            if (out.isNotEmpty() && cur.size < 4) out[out.size - 1] = out.last() + " " + cur.joinToString(" ")
            else out.add(cur.joinToString(" "))
        }
        return out
    }

    fun pauseFor(s: String): Int = when (s.trimEnd().lastOrNull()) {
        '.' -> 450; '!' -> 400; '؟' -> 450; '…' -> 650; '،' -> 220; '؛' -> 300; ':' -> 250; else -> 300
    }

    /** Quoted or after-colon speech goes EGY when it has Egyptian markers (or no MSA ones); narration stays MSA unless clearly Egyptian. */
    fun route(text: String, speechDefaultEgy: Boolean = true): List<Segment> {
        val segs = ArrayList<Segment>()
        for (sent in clean(text).split(sentSplit).map { it.trim() }.filter { it.isNotEmpty() }) {
            val pieces = ArrayList<Pair<String, Boolean>>()
            var pos = 0
            val parts = ArrayList<String>()
            for (mt in quoted.findAll(sent)) {
                if (mt.range.first > pos) parts.add(sent.substring(pos, mt.range.first))
                parts.add(mt.value); pos = mt.range.last + 1
            }
            if (pos < sent.length) parts.add(sent.substring(pos))
            for (p in parts) {
                if (p.isBlank()) continue
                if (p[0] == '«' || p[0] == '"' || p[0] == '“') pieces.add(p.trim('«', '»', '"', '“', '”', ' ') to true)
                else if (": " in p) {
                    val i = p.indexOf(": ")
                    pieces.add((p.substring(0, i).trim() + "،") to false)
                    pieces.add(p.substring(i + 2).trim() to true)
                } else pieces.add(p.trim() to false)
            }
            for ((t, speech) in pieces) {
                if (t.isEmpty()) continue
                val (e, m) = score(t)
                val d = if (speech) { if (e >= 1 || (m == 0 && speechDefaultEgy)) Dialect.EGY else Dialect.MSA }
                else { if (e >= 2 && e > m) Dialect.EGY else Dialect.MSA }
                for (c in chunk(t)) segs.add(Segment(c, d, speech, pauseFor(c)))
            }
        }
        return segs
    }
}

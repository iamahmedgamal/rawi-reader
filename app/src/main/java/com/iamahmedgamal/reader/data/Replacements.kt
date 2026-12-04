package com.iamahmedgamal.reader.data

import android.content.Context
import java.io.File

/**
 * User replacement dictionary: one rule per line, "written=>spoken". Applied just before a sentence is spoken
 * (the page still shows the original). Fixes names, tashkeel and odd spellings. Whole-word match.
 * Plain text file so it can be edited, backed up and later synced from the remote config.
 */
object Replacements {
    @Volatile private var cached: List<Pair<Regex, String>>? = null
    private fun file(ctx: Context) = File(ctx.filesDir, "replacements.txt")

    fun load(ctx: Context): String = file(ctx).takeIf { it.exists() }?.readText().orEmpty()

    fun save(ctx: Context, text: String) { file(ctx).writeText(text); cached = null }

    private fun rules(ctx: Context): List<Pair<Regex, String>> = cached ?: load(ctx).lines().mapNotNull { l ->
        val i = l.indexOf("=>"); if (i <= 0 || l.startsWith("#")) return@mapNotNull null
        val from = l.substring(0, i).trim(); val to = l.substring(i + 2).trim()
        if (from.isEmpty()) null else Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(from) + "(?![\\p{L}\\p{M}])") to to
    }.also { cached = it }

    fun apply(ctx: Context, s: String): String = applyRules(rules(ctx), s)

    /** The active rules, for callers that apply them off the main thread. */
    fun activeRules(ctx: Context): List<Pair<Regex, String>> = rules(ctx)

    /** Pure core: the same substitution without touching the filesystem. */
    fun applyRules(rules: List<Pair<Regex, String>>, s: String): String {
        var out = s
        for ((re, to) in rules) out = re.replace(out, java.util.regex.Matcher.quoteReplacement(to))
        return out
    }
}

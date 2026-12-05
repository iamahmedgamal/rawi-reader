package com.iamahmedgamal.reader.data

/**
 * The pure half of the user replacement dictionary: "written=>spoken" lines, whole-word, applied to a
 * sentence just before it is spoken. Split out of [Replacements] so the parsing and the substitution
 * compile and test without Android, which is what keeps the spoken text identical between the phone and
 * the JVM harnesses.
 */
object ReplacementRules {
    fun parse(text: String): List<Pair<Regex, String>> = text.lines().mapNotNull { l ->
        val i = l.indexOf("=>")
        if (i <= 0 || l.startsWith("#")) return@mapNotNull null
        val from = l.substring(0, i).trim()
        val to = l.substring(i + 2).trim()
        if (from.isEmpty()) null
        else Regex("(?<![\\p{L}\\p{M}])" + Regex.escape(from) + "(?![\\p{L}\\p{M}])") to to
    }

    fun apply(rules: List<Pair<Regex, String>>, s: String): String {
        var out = s
        for ((re, to) in rules) out = re.replace(out, java.util.regex.Matcher.quoteReplacement(to))
        return out
    }
}

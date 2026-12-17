package com.rawi.reader.importer

/**
 * Turns a downloaded file's name into the title a person should see in their library.
 *
 * Files arrive named for the download site, not for the book:
 * "أيام-مع-الباشا-kutub-pdf.net-6d43ade3-4ec22d88.pdf". The library showed all of that. The title is
 * the book's name with the site, the download id and the separators taken out.
 *
 * The work is done from the right: a download id, then the site's domain, then — only when the rest
 * of the name has no other Latin words — the domain's first half ("kutub" in "kutub-pdf.net"). That
 * last rule is what keeps a hyphenated English title ("The-Hobbit-1lib.sk") from being eaten.
 */
object BookTitle {

    private val tlds = "com|net|org|info|io|me|tv|co|sk|xyz|top|club|site|online|link|download|pdf|app"
    private val domainToken =
        Regex("^(?:www\\.)?[A-Za-z0-9-]+\\.(?:$tlds)$", RegexOption.IGNORE_CASE)
    private val downloadId = Regex("^(?:[0-9a-fA-F]{8,}|\\d{6,})$")
    private val latinWord = Regex("^[A-Za-z][A-Za-z0-9]*$")
    private val arabicLetter = Regex("[\\u0600-\\u06FF]")

    fun clean(fileName: String): String {
        var name = fileName.substringAfterLast('/').substringBeforeLast('.').trim()
        if (name.isEmpty()) return ""
        val tokens = name.split(Regex("[-_\\s]+")).filter { it.isNotBlank() }.toMutableList()

        // From the right: download ids and the site's domain.
        var removedDomain = false
        while (tokens.isNotEmpty()) {
            val last = tokens.last()
            if (downloadId.matches(last)) {
                tokens.removeAt(tokens.lastIndex)
            } else if (domainToken.matches(last)) {
                removedDomain = true
                tokens.removeAt(tokens.lastIndex)
            } else {
                break
            }
        }
        // A name that was nothing but a site ("kutub-pdf.net-6d43ade3") has no title left.
        if (removedDomain && tokens.size == 1 && latinWord.matches(tokens[0])) tokens.clear()

        // "kutub-pdf.net" arrives as two tokens; the first half is Latin and means nothing on its
        // own. Drop it only when the rest of the name is Arabic — a hyphenated English title must
        // keep every word it has.
        if (tokens.size > 1) {
            val last = tokens.last()
            val restArabic = tokens.dropLast(1).any { arabicLetter.containsMatchIn(it) }
            val restHasLatinWord = tokens.dropLast(1).any { latinWord.matches(it) }
            if (latinWord.matches(last) && restArabic && !restHasLatinWord) {
                tokens.removeAt(tokens.lastIndex)
            }
        }

        return tokens.joinToString(" ").trim(' ', '-', '_', '.', '،', ',')
    }
}

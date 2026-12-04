package com.iamahmedgamal.reader.extract

/**
 * What to do with text that arrived through the share sheet: it is either a link to an article
 * (browsers and social apps share "headline + link") or text to read as it is. Pure, so the rule is tested.
 */
object ShareText {
    sealed class Route {
        data class Link(val url: String) : Route()
        data class Plain(val text: String) : Route()
    }

    private val urlRx = Regex("https?://[^\\s<>\"]+", RegexOption.IGNORE_CASE)
    private val trackingKey = Regex("^(utm_[a-z]+|fbclid|gclid|igshid|mc_cid|mc_eid|ref_src|si)$", RegexOption.IGNORE_CASE)

    /** Strips sentence punctuation stuck to the end of a link, and tracking query parameters. */
    fun cleanUrl(raw: String): String {
        var u = raw.trim().trimEnd('.', ',', ';', ':', '!', '?', '،', '؛', '؟', '"', '\'', '»', '…')
        // a closing bracket belongs to the link only when it opened inside it
        while (u.endsWith(")") && u.count { it == ')' } > u.count { it == '(' }) u = u.dropLast(1)
        val q = u.indexOf('?')
        if (q < 0) return u
        val hash = u.indexOf('#', q).let { if (it < 0) u.length else it }
        val kept = u.substring(q + 1, hash).split('&').filter { it.isNotEmpty() && !trackingKey.matches(it.substringBefore('=')) }
        return u.substring(0, q) + (if (kept.isEmpty()) "" else "?" + kept.joinToString("&")) + u.substring(hash)
    }

    /**
     * A link with at most a headline around it is an article. Prose that merely mentions a link is
     * text: reading it as the text the user shared is what they meant.
     */
    fun route(text: String, maxHeadline: Int = 200): Route {
        val m = urlRx.find(text) ?: return Route.Plain(text)
        val url = cleanUrl(m.value)
        val rest = text.replace(m.value, " ").trim()
        val otherLinks = urlRx.findAll(text).count() > 1
        return if (url.length > 8 && rest.length < maxHeadline && !otherLinks) Route.Link(url) else Route.Plain(text)
    }
}

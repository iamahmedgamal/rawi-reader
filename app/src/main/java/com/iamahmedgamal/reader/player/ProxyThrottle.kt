package com.iamahmedgamal.reader.player

/**
 * The caching spec's pacing rules, as plain arithmetic so they are testable and identical everywhere.
 *
 * Two separate things live here: how often the Worker may call a provider (spacing, and the 429
 * backoff ladder before switching), and whether the cache is doing its job (hit rate).
 */
object ProxyThrottle {

    enum class Provider { MICROSOFT, GEMINI, INWORLD }

    /** Minimum gap between two requests to the same provider, from the spec. */
    fun spacingMs(provider: Provider): Long = when (provider) {
        Provider.MICROSOFT -> 1200L
        Provider.GEMINI -> 20_000L          // 3 requests per minute
        Provider.INWORLD -> 0L              // no published spacing; 2 concurrent requests is the limit
    }

    /** Wait before retry number [attempt] (1-based); null once the provider should be abandoned. */
    fun backoffMs(attempt: Int): Long? = when (attempt) {
        1 -> 1000L
        2 -> 2000L
        3 -> 4000L
        4 -> 8000L
        else -> null
    }

    /** The spec switches provider after three attempts on one. */
    fun switchProviderAfter(attempts: Int): Boolean = attempts >= 3

    /** The spec's target: at least 80% of paragraphs served from cache. */
    fun cacheHealthy(hits: Int, misses: Int): Boolean {
        val total = hits + misses
        if (total <= 0) return true
        return hits * 100 >= total * 80
    }
}

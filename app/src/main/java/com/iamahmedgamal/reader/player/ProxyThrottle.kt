package com.iamahmedgamal.reader.player

/**
 * The caching spec's pacing rules, as plain arithmetic so they are testable and identical everywhere.
 *
 * Two separate things live here: how often the Worker may call a provider (spacing, and the 429
 * backoff ladder before switching), and whether the cache is doing its job (hit rate).
 */
object ProxyThrottle {

    enum class Provider { MICROSOFT, GEMINI, INWORLD, ZEROGPU }

    /** Minimum gap between two requests to the same provider, from the spec. */
    fun spacingMs(provider: Provider): Long = when (provider) {
        Provider.MICROSOFT -> 1200L
        Provider.GEMINI -> 20_000L          // 3 requests per minute
        Provider.INWORLD -> 0L              // no published spacing; 2 concurrent requests is the limit
        Provider.ZEROGPU -> 0L              // limited by the daily GPU-seconds budget, not by spacing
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

    // ---- free-tier daily budgets ------------------------------------------------------------
    // Free quotas are per day, not per minute. Measured/documented limits the spec relies on:
    // Gemini TTS about 10 requests a day; Hugging Face ZeroGPU about 5 GPU-minutes a day per user.

    /** Daily request cap for providers counted in requests; null means not counted that way. */
    fun dailyRequestCap(provider: Provider): Int? = when (provider) {
        Provider.GEMINI -> 10
        else -> null
    }

    /** Daily GPU-seconds cap for providers counted in compute time; null means not counted that way. */
    fun dailyGpuSecondsCap(provider: Provider): Int? = when (provider) {
        Provider.ZEROGPU -> 300
        else -> null
    }

    /** Whole days since the epoch in the user's time zone, so the quota rolls over at local midnight. */
    fun dayKey(nowMs: Long, tzOffsetMs: Long): Long = Math.floorDiv(nowMs + tzOffsetMs, 86_400_000L)

    /** Usage counter that forgets yesterday: returns today's used amount given what was stored. */
    fun usedToday(storedDayKey: Long?, storedUsed: Int, todayKey: Long): Int =
        if (storedDayKey == todayKey) storedUsed.coerceAtLeast(0) else 0

    /** True when [cost] more units still fit under [cap]. A null cap means uncapped. */
    fun canSpend(cap: Int?, used: Int, cost: Int): Boolean =
        cap == null || (cost >= 0 && used >= 0 && used + cost <= cap)

    /**
     * First provider in [order] that is not [exhausted]; null when every one is spent, which is the
     * signal to fall back to the on-device voice instead of retrying a spent quota.
     */
    fun nextProvider(order: List<Provider>, exhausted: Set<Provider>): Provider? =
        order.firstOrNull { it !in exhausted }
}

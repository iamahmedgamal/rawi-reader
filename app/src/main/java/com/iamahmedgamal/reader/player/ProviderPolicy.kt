package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.LangSplit

/**
 * Which voice reads a sentence, and why. Pure so the rules are testable without a device.
 *
 * Order: a cached paragraph plays even offline (no network, no cost); otherwise the online voice if
 * it is allowed, ready and reachable; otherwise the on-device engine; system TTS last. The [Reason]
 * is what the service logs and what the settings screen explains, so it must name the first thing
 * that blocked the better option rather than just the winner.
 */
object ProviderPolicy {

    enum class Kind { ONLINE_CACHED, ON_DEVICE, SYSTEM }

    /** What each provider looks like right now. */
    data class State(
        val kind: Kind,
        /** Set up by the user: online endpoint reachable/configured, model downloaded, engine present. */
        val ready: Boolean,
        /** Languages this provider reads well; the online voice is assumed to cover what it is asked for. */
        val covers: Boolean = true,
    )

    data class Conditions(
        val networkOk: Boolean,
        val cacheHit: Boolean,
        val onlineAllowed: Boolean,
        val onDeviceAllowed: Boolean = true,
        /** Mobile data: online voices may be restricted to Wi-Fi by the user. */
        val meteredNetwork: Boolean = false,
        val onlineOnMeteredOk: Boolean = false,
    )

    enum class Reason {
        CACHE_HIT, ONLINE_PRIMARY, ONLINE_NOT_ALLOWED, NO_NETWORK, METERED_BLOCKED,
        ONLINE_NOT_READY, ON_DEVICE_FALLBACK, ON_DEVICE_CANNOT_READ, SYSTEM_LAST_RESORT,
    }

    data class Decision(val kind: Kind, val needsNetwork: Boolean, val reason: Reason)

    /**
     * Pick the provider for one sentence. [states] carries what the app knows about each provider;
     * a provider missing from the list is treated as not ready.
     */
    fun choose(lang: LangSplit.Lang, states: List<State>, c: Conditions): Decision {
        fun state(k: Kind) = states.firstOrNull { it.kind == k }

        // 1. on disk: playable with no network and no spend, whatever else is true
        if (c.cacheHit && state(Kind.ONLINE_CACHED)?.ready != false) {
            return Decision(Kind.ONLINE_CACHED, needsNetwork = false, reason = Reason.CACHE_HIT)
        }

        // 2. online, if the user allows it and it can actually be reached
        val online = state(Kind.ONLINE_CACHED)
        val onlineBlocker = when {
            !c.onlineAllowed -> Reason.ONLINE_NOT_ALLOWED
            !c.networkOk -> Reason.NO_NETWORK
            c.meteredNetwork && !c.onlineOnMeteredOk -> Reason.METERED_BLOCKED
            online?.ready != true -> Reason.ONLINE_NOT_READY
            else -> null
        }
        if (onlineBlocker == null) {
            return Decision(Kind.ONLINE_CACHED, needsNetwork = true, reason = Reason.ONLINE_PRIMARY)
        }

        // 3. on-device, when it is present and reads this language
        val onDevice = state(Kind.ON_DEVICE)
        if (c.onDeviceAllowed && onDevice?.ready == true) {
            return if (onDevice.covers) {
                Decision(Kind.ON_DEVICE, needsNetwork = false, reason = Reason.ON_DEVICE_FALLBACK)
            } else {
                Decision(Kind.SYSTEM, needsNetwork = false, reason = Reason.ON_DEVICE_CANNOT_READ)
            }
        }

        // 4. system TTS: always there, and the reason keeps the first blocker for the log
        return Decision(Kind.SYSTEM, needsNetwork = false, reason = onlineBlocker)
    }

    /**
     * After a failed online attempt, stay off the network for a while: a dead endpoint must not turn
     * every sentence into a timeout. [lastFailureAtMs] null means no failure yet.
     */
    fun retryOnline(lastFailureAtMs: Long?, nowMs: Long, cooldownMs: Long = 60_000L): Boolean {
        if (lastFailureAtMs == null) return true
        return nowMs - lastFailureAtMs >= cooldownMs
    }
}

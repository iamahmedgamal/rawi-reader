package com.iamahmedgamal.reader.player

import java.io.File

/** What a neural render produced, in the only shape the cache cares about. */
sealed class NeuralSynth {
    class Ok(
        val mp3: ByteArray,
        val timings: List<WordTimings.Word> = emptyList(),
    ) : NeuralSynth()

    /**
     * [blocked] means stop asking for now. [kind] says what to do about it: "rate" backs off and tries
     * again later, "refused" means the endpoint will not talk to this app at all for a while, anything
     * else is a one-off. [retryAfterSeconds] is the endpoint's own answer when it gives one.
     */
    class Failed(
        val reason: String,
        val blocked: Boolean,
        val kind: String = "other",
        val retryAfterSeconds: Long? = null,
    ) : NeuralSynth()
}

/**
 * Renders paragraphs to mp3 on the device and keeps them, so the second reading of a page never asks
 * the network for anything. Pure on purpose: the disk is a [File], the render is a lambda, and the pause
 * between requests is injected, so the whole "generate, store, replay from the cache, stop when refused"
 * sequence is exercised by a JVM test with no phone and no network.
 *
 * A render is written under ".part" and renamed only when it is complete, so a killed render can never
 * leave a half file that playback would treat as audio. When word timings are returned by the neural
 * engine, they are stored beside the mp3 for live word-by-word highlighting.
 */
class NeuralCache(
    private val root: File,
    private val synth: (String) -> NeuralSynth,
    private val pause: (Long) -> Unit = { Thread.sleep(it) },
    private val gapMs: Long = 350,
) {
    data class Item(
        val paraId: String,
        val key: String,
        val stored: Boolean,
        val reason: String,
        val kind: String = "",
    )

    data class Outcome(
        val items: List<Item>,
        val blocked: Boolean,
        val blockKind: String = "",
        val retryAfterSeconds: Long? = null,
    ) {
        val stored: Int get() = items.count { it.stored }
        val cached: Int get() = items.count { it.reason == "cached" }
    }

    /** [paras] is (paragraph id, text) in reading order. Stops at the first refusal. */
    fun fill(paras: List<Pair<String, String>>, voice: String, settings: String): Outcome {
        val items = ArrayList<Item>(paras.size)
        var blocked = false
        var blockKind = ""
        var retryAfter: Long? = null
        for ((index, para) in paras.withIndex()) {
            val (id, text) = para
            val key = AudioCache.key(voice, settings, text)
            val target = File(root, AudioFiles.path(key, "mp3"))
            if (target.isFile && AudioFiles.usable(target.length())) {
                items.add(Item(id, key, true, "cached"))
                continue
            }
            if (index > 0 && gapMs > 0) runCatching { pause(gapMs) }
            when (val r = synth(text)) {
                is NeuralSynth.Ok -> {
                    val partial = File(root, AudioFiles.partialPath(key, "mp3"))
                    partial.parentFile?.mkdirs()
                    partial.writeBytes(r.mp3)
                    val renamed = partial.renameTo(target)
                    if (renamed && r.timings.isNotEmpty()) {
                        runCatching {
                            val tf = File(root, AudioFiles.timingsPath(key))
                            tf.parentFile?.mkdirs()
                            tf.writeText(WordTimings.toJson(r.timings))
                        }
                    }
                    items.add(
                        if (renamed) Item(id, key, true, "generated")
                        else Item(id, key, false, "could not store")
                    )
                }
                is NeuralSynth.Failed -> {
                    items.add(Item(id, key, false, r.reason, r.kind))
                    if (r.blocked) {
                        blocked = true
                        blockKind = r.kind
                        retryAfter = r.retryAfterSeconds
                        break
                    }
                }
            }
        }
        return Outcome(items, blocked, blockKind, retryAfter)
    }
}

package com.iamahmedgamal.reader.player

import java.io.File
import java.nio.file.Files

/**
 * The offline promise, tested without a phone and without a network.
 *
 * What a person is promised is: the first reading of a page fetches the voice once, and every reading
 * after that works with no connection at all. That is a property of [NeuralCache] - generate, store,
 * then serve from disk - so it is checked here by rendering with a fake synth and then filling the same
 * paragraphs again with a synth that fails if it is ever called.
 */
fun main() {
    var pass = 0
    var fail = 0
    fun check(name: String, ok: Boolean) {
        if (ok) pass++ else { fail++; println("FAIL: $name") }
    }

    val root = Files.createTempDirectory("neural-cache").toFile()
    val paras = listOf(
        "p1" to "قال بيدبا إن العاقل لا يعدل بالإخوان شيئا.",
        "p2" to "وكان في ذلك المكان شجرة كثيرة الأغصان ملتفة الورق.",
        "p3" to "فلما بلغوا أشدهم أسرفوا في مال أبيهم.",
    )
    val voice = "ar-EG-ShakirNeural"
    val settings = AudioCache.settings(1f, 0f, "", "ar", "edge-$voice")

    // 1. the first pass renders every paragraph and leaves a real file for each
    val firstCalls = ArrayList<String>()
    val first = NeuralCache(root, { t -> firstCalls.add(t); NeuralSynth.Ok(ByteArray(4096) { 7 }) }, { }, 0)
        .fill(paras, voice, settings)
    check("first pass asks the voice for all three", firstCalls.size == 3)
    check("first pass stores all three", first.stored == 3)
    check("first pass reports nothing blocked", !first.blocked)
    check("no .part file survives a finished render", root.walkTopDown().none { it.name.endsWith(".part") })
    for ((id, text) in paras) {
        val f = File(root, AudioFiles.path(AudioCache.key(voice, settings, text), "mp3"))
        check("stored file exists for $id", f.isFile && f.length() == 4096L)
    }

    // 2. the second pass must not touch the network at all
    var secondCalls = 0
    val second = NeuralCache(
        root,
        { secondCalls++; NeuralSynth.Failed("the network must not be asked again", true) },
        { }, 0,
    ).fill(paras, voice, settings)
    check("second pass asks the voice for nothing", secondCalls == 0)
    check("second pass serves all three from disk", second.cached == 3 && second.stored == 3)
    check("second pass is not blocked", !second.blocked)

    // 3. a refusal stops the run: one request, not one per paragraph
    val blockedRoot = Files.createTempDirectory("neural-blocked").toFile()
    var blockedCalls = 0
    val blocked = NeuralCache(
        blockedRoot,
        { blockedCalls++; NeuralSynth.Failed("http 429", true) },
        { }, 0,
    ).fill(paras, voice, settings)
    check("a refusal costs one request only", blockedCalls == 1)
    check("a refusal is reported as blocked", blocked.blocked)
    check("a refusal stores nothing", blocked.stored == 0)
    check("a refusal leaves no file behind", blockedRoot.walkTopDown().none { it.isFile })

    // 4. a failure that is not a refusal keeps going: one bad paragraph must not stop the page
    var softCalls = 0
    val soft = NeuralCache(
        Files.createTempDirectory("neural-soft").toFile(),
        { softCalls++; if (softCalls == 2) NeuralSynth.Failed("timed out", false) else NeuralSynth.Ok(ByteArray(2048)) },
        { }, 0,
    ).fill(paras, voice, settings)
    check("a soft failure does not stop the page", softCalls == 3 && soft.stored == 2 && !soft.blocked)

    // 5. two voices never share a file
    var otherCalls = 0
    val other = NeuralCache(root, { otherCalls++; NeuralSynth.Ok(ByteArray(2048)) }, { }, 0)
        .fill(paras.take(1), "ar-SA-HamedNeural", AudioCache.settings(1f, 0f, "", "ar", "edge-ar-SA-HamedNeural"))
    check("another voice renders its own copy", otherCalls == 1 && other.stored == 1)

    // 6. the gap between requests is honoured, and not before the first one
    val gaps = ArrayList<Long>()
    NeuralCache(
        Files.createTempDirectory("neural-gap").toFile(),
        { NeuralSynth.Ok(ByteArray(2048)) },
        { gaps.add(it) }, 350,
    ).fill(paras, voice, settings)
    check("a gap follows the first request and not precedes it", gaps.size == 2 && gaps.all { it == 350L })

    root.deleteRecursively()
    blockedRoot.deleteRecursively()
    println(if (fail == 0) "ALL PASS ($pass checks)" else "$fail FAILED, $pass passed")
    if (fail != 0) kotlin.system.exitProcess(1)
}

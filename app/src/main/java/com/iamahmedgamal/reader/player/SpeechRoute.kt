package com.iamahmedgamal.reader.player

import com.iamahmedgamal.reader.extract.NumberWords

/**
 * Which voice says which part of a sentence.
 *
 * The sentence arrives already analysed: tashkeel, the waqf rule and the pauses run on the whole
 * sentence first, and only then is it cut into runs for synthesis. Splitting first would hand the waqf
 * layer a fragment and stop it on a consonant mid-sentence.
 *
 * Three kinds of run:
 *  - Arabic: the on-device voice when its model is ready, the phone's voice when it is not.
 *  - A number is never spoken by the model. It is written out as Arabic words first, so it is part of
 *    the Arabic run around it and sounds like the sentence, not like a reading of digits.
 *  - Latin words, and a link: the phone's English voice. A link is not read out at all; it becomes one
 *    short Arabic marker, because a full URL in the middle of a paragraph is unlistenable.
 */
object SpeechRoute {
    enum class Voice { ON_DEVICE, PHONE, MARKER }

    data class Run(val text: String, val voice: Voice)

    /** The one word a link becomes. Short on purpose. */
    const val LINK_MARKER = "رابط"

    private val urlRx = Regex(
        """(?:https?://|www\.)\S+|\b[\p{L}\p{N}_-]+(?:\.[\p{L}\p{N}_-]+)*\.(?:com|net|org|io|eg|info|dev|me|co|app|ai)(?:/\S*)?\b""",
        RegexOption.IGNORE_CASE
    )
    private val latinRx = Regex("""[A-Za-z][A-Za-z'’\-]*""")

    private const val LINK = '\u0001'

    /**
     * Runs in the order they are spoken. [onDeviceReady] is the engine's own answer, so a missing model
     * never changes the plan silently: it only changes which voice reads the Arabic.
     */
    fun split(sentence: String, onDeviceReady: Boolean): List<Run> {
        if (sentence.isBlank()) return emptyList()
        // links first, so a link's digits are not spelled out as part of the sentence
        val linked = urlRx.replace(sentence) { LINK.toString() }
        val worded = NumberWords.apply(linked)

        val out = ArrayList<Run>()
        val cur = StringBuilder()
        var kind = Kind.NONE
        fun flush() {
            if (cur.isEmpty()) return
            val text = cur.toString().trim()
            if (text.isNotEmpty()) out.add(Run(text, voiceFor(kind, onDeviceReady)))
            cur.setLength(0)
        }
        var i = 0
        while (i < worded.length) {
            val c = worded[i]
            val k = when {
                c == LINK -> Kind.LINK
                latinRx.matches(c.toString()) -> Kind.LATIN
                else -> Kind.ARABIC
            }
            if (k != kind) { flush(); kind = k }
            if (k == Kind.LINK) {
                cur.append(LINK_MARKER)
                i++
                // a link is one run of its own, never merged with the words beside it
                flush(); kind = Kind.NONE
                continue
            }
            cur.append(c)
            i++
        }
        flush()
        return out
    }

    /**
     * True when this text can be read by the on-device voice alone. Anything else (a Latin word, a link)
     * means the sentence is not handed to the model whole: the model would say nothing for those parts,
     * and silence inside a sentence is the failure this app exists to avoid.
     */
    fun onDeviceOnly(text: String): Boolean =
        split(text, onDeviceReady = true).let { runs -> runs.isNotEmpty() && runs.all { it.voice == Voice.ON_DEVICE } }

    /** The text the on-device voice should be given, with numbers already written as words. */
    fun onDeviceText(text: String): String =
        split(text, onDeviceReady = true).filter { it.voice == Voice.ON_DEVICE }.joinToString(" ") { it.text }

    private enum class Kind { NONE, ARABIC, LATIN, LINK }

    private fun voiceFor(kind: Kind, onDeviceReady: Boolean): Voice = when (kind) {
        Kind.LINK -> Voice.MARKER
        Kind.LATIN -> Voice.PHONE
        Kind.ARABIC -> if (onDeviceReady) Voice.ON_DEVICE else Voice.PHONE
        Kind.NONE -> Voice.PHONE
    }
}

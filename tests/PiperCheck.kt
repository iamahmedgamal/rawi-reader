import com.iamahmedgamal.reader.player.PiperVoice

/**
 * The id path, checked against the library that made the sample he would hear.
 *
 * The oracle below is piper's own output for one sentence: the phoneme list its espeak bridge
 * produced for «ثم جاء الصباح كما جاء غيره.» and the ids it then fed the model. Our code has to build
 * exactly those ids from the same phonemes, or the model is asked a question it never saw.
 *
 * Not checked here: the ONNX call itself (no session on this JVM harness) and how it sounds.
 */

var failed = 0
fun ck(name: String, ok: Boolean, detail: String = "") {
    if (!ok) { failed++; println("FAIL $name ${if (detail.isEmpty()) "" else "($detail)"}") }
}

val map = mapOf(
    "_" to 0,
    "^" to 1,
    "$" to 2,
    " " to 3,
    "!" to 4,
    "'" to 5,
    "(" to 6,
    ")" to 7,
    "," to 8,
    "-" to 9,
    "." to 10,
    ":" to 11,
    ";" to 12,
    "?" to 13,
    "a" to 14,
    "b" to 15,
    "c" to 16,
    "d" to 17,
    "e" to 18,
    "f" to 19,
    "h" to 20,
    "i" to 21,
    "j" to 22,
    "k" to 23,
    "l" to 24,
    "m" to 25,
    "n" to 26,
    "o" to 27,
    "p" to 28,
    "q" to 29,
    "r" to 30,
    "s" to 31,
    "t" to 32,
    "u" to 33,
    "v" to 34,
    "w" to 35,
    "x" to 36,
    "y" to 37,
    "z" to 38,
    "æ" to 39,
    "ç" to 40,
    "ð" to 41,
    "ø" to 42,
    "ħ" to 43,
    "ŋ" to 44,
    "œ" to 45,
    "ǀ" to 46,
    "ǁ" to 47,
    "ǂ" to 48,
    "ǃ" to 49,
    "ɐ" to 50,
    "ɑ" to 51,
    "ɒ" to 52,
    "ɓ" to 53,
    "ɔ" to 54,
    "ɕ" to 55,
    "ɖ" to 56,
    "ɗ" to 57,
    "ɘ" to 58,
    "ə" to 59,
    "ɚ" to 60,
    "ɛ" to 61,
    "ɜ" to 62,
    "ɞ" to 63,
    "ɟ" to 64,
    "ɠ" to 65,
    "ɡ" to 66,
    "ɢ" to 67,
    "ɣ" to 68,
    "ɤ" to 69,
    "ɥ" to 70,
    "ɦ" to 71,
    "ɧ" to 72,
    "ɨ" to 73,
    "ɪ" to 74,
    "ɫ" to 75,
    "ɬ" to 76,
    "ɭ" to 77,
    "ɮ" to 78,
    "ɯ" to 79,
    "ɰ" to 80,
    "ɱ" to 81,
    "ɲ" to 82,
    "ɳ" to 83,
    "ɴ" to 84,
    "ɵ" to 85,
    "ɶ" to 86,
    "ɸ" to 87,
    "ɹ" to 88,
    "ɺ" to 89,
    "ɻ" to 90,
    "ɽ" to 91,
    "ɾ" to 92,
    "ʀ" to 93,
    "ʁ" to 94,
    "ʂ" to 95,
    "ʃ" to 96,
    "ʄ" to 97,
    "ʈ" to 98,
    "ʉ" to 99,
    "ʊ" to 100,
    "ʋ" to 101,
    "ʌ" to 102,
    "ʍ" to 103,
    "ʎ" to 104,
    "ʏ" to 105,
    "ʐ" to 106,
    "ʑ" to 107,
    "ʒ" to 108,
    "ʔ" to 109,
    "ʕ" to 110,
    "ʘ" to 111,
    "ʙ" to 112,
    "ʛ" to 113,
    "ʜ" to 114,
    "ʝ" to 115,
    "ʟ" to 116,
    "ʡ" to 117,
    "ʢ" to 118,
    "ʲ" to 119,
    "ˈ" to 120,
    "ˌ" to 121,
    "ː" to 122,
    "ˑ" to 123,
    "˞" to 124,
    "β" to 125,
    "θ" to 126,
    "χ" to 127,
    "ᵻ" to 128,
    "ⱱ" to 129,
    "0" to 130,
    "1" to 131,
    "2" to 132,
    "3" to 133,
    "4" to 134,
    "5" to 135,
    "6" to 136,
    "7" to 137,
    "8" to 138,
    "9" to 139,
    "̧" to 140,
    "̃" to 141,
    "̪" to 142,
    "̯" to 143,
    "̩" to 144,
    "ʰ" to 145,
    "ˤ" to 146,
    "ε" to 147,
    "↓" to 148,
    "#" to 149,
    "\"" to 150,
    "↑" to 151,
    "̺" to 152,
    "̻" to 153,
    "g" to 154,
    "ʦ" to 155,
    "X" to 156,
    "̝" to 157,
    "̊" to 158,
    "ɝ" to 159,
    "ʷ" to 160,
    "aɪ" to 161,
    "aʊ" to 162,
    "ɔɪ" to 163,
    "eɪ" to 164,
    "oʊ" to 165
)

fun voice(runner: PiperVoice.Runner) = PiperVoice(map, 22050, 0.5f, 1.0f, 0.333f, runner)

fun main() {
    val quiet = object : PiperVoice.Runner {
        override fun infer(ids: LongArray, scales: FloatArray) = FloatArray(0)
    }

    // ---- ids: the library's phonemes must give the library's ids
    val phonemes = "θˈumma dʒˈaːʔa ʔas̪s̪ːˈa.baːħˌu kamˌaː dʒˈaːʔa ɣaˈirahˌu."
    val oracle = intArrayOf(
        1, 0, 126, 0, 120, 0, 33, 0, 25, 0, 25, 0, 14, 0, 3, 0, 17, 0, 108, 0, 120, 0, 14, 0, 122, 0,
        109, 0, 14, 0, 3, 0, 109, 0, 14, 0, 31, 0, 142, 0, 31, 0, 142, 0, 122, 0, 120, 0, 14, 0, 10, 0,
        15, 0, 14, 0, 122, 0, 43, 0, 121, 0, 33, 0, 3, 0, 23, 0, 14, 0, 25, 0, 121, 0, 14, 0, 122, 0,
        3, 0, 17, 0, 108, 0, 120, 0, 14, 0, 122, 0, 109, 0, 14, 0, 3, 0, 68, 0, 14, 0, 120, 0, 21, 0,
        30, 0, 14, 0, 20, 0, 121, 0, 33, 0, 10, 0, 2
    )
    val got = voice(quiet).idsForPhonemes(phonemes)
    ck("ids match the library", got.contentEquals(oracle.map { it.toLong() }.toLongArray()),
        "got ${got.size} ids, want ${oracle.size}")
    ck("first two are BOS then PAD", got.size > 1 && got[0] == 1L && got[1] == 0L)
    ck("last is EOS", got.isNotEmpty() && got[got.size - 1] == 2L)

    // ---- unknown phonemes are dropped, not guessed
    ck("an unknown phoneme adds nothing",
        voice(quiet).idsForPhonemes("m\u0001m").contentEquals(voice(quiet).idsForPhonemes("mm")))
    ck("empty input is still a framed utterance",
        voice(quiet).idsForPhonemes("").contentEquals(longArrayOf(1, 0, 2)))
    ck("a map with no BOS says nothing",
        PiperVoice(mapOf("_" to 0), 22050, 0.5f, 1f, 0.333f, quiet).idsForPhonemes("m").isEmpty())

    // ---- samples: peak scaling, silence, clipping, and too-few ids
    val ramp = voice(object : PiperVoice.Runner {
        override fun infer(ids: LongArray, scales: FloatArray) = floatArrayOf(0f, 0.25f, -0.5f, 0.5f)
    }).pcmForIds(longArrayOf(1, 0, 2))
    ck("peak reaches full scale", ramp.size == 4 && ramp[3] == 32767.toShort(), ramp.joinToString(","))
    ck("shape kept and scaled by the peak", ramp[0] == 0.toShort() && ramp[1] == 16383.toShort() &&
        ramp[2] == (-32767).toShort(), ramp.joinToString(","))
    ck("silence is not audio", voice(object : PiperVoice.Runner {
        override fun infer(ids: LongArray, scales: FloatArray) = FloatArray(64)
    }).pcmForIds(longArrayOf(1, 0, 2)).isEmpty())
    ck("too few ids never reach the model", voice(object : PiperVoice.Runner {
        override fun infer(ids: LongArray, scales: FloatArray) = FloatArray(4) { 1f }
    }).pcmForIds(longArrayOf(1)).isEmpty())

    // ---- the scales reach the model as the config says, in piper's order
    var seen: FloatArray? = null
    PiperVoice(map, 22050, 0.5f, 1.0f, 0.333f, object : PiperVoice.Runner {
        override fun infer(ids: LongArray, scales: FloatArray): FloatArray {
            seen = scales
            return FloatArray(2) { 1f }
        }
    }).pcmForIds(longArrayOf(1, 0, 2))
    ck("scales are noise, length, noise_w",
        seen != null && seen!!.contentEquals(floatArrayOf(0.5f, 1.0f, 0.333f)))

    // ---- Arabic text reaches the phonemiser and comes out framed
    val textIds = voice(quiet).ids("الغد بحر خضم.")
    ck("arabic text produces a framed utterance", textIds.size > 10 &&
        textIds[0] == 1L && textIds[textIds.size - 1] == 2L, "${textIds.size} ids")

    println(if (failed == 0) "ALL PASS piper, 0 failed" else "piper $failed FAILED")
}

package com.iamahmedgamal.reader.player

/**
 * The ids Piper takes, built from the model's own phoneme_id_map. The map is never embedded here: it
 * lives in the .onnx.json that ships beside the model, so a different model is a different map and no
 * id is ever guessed.
 *
 * The interleaving is the part that fails silently: a wrong id sequence is not an error, it is garbage
 * audio. Per the model owner's contract, ids is BOS, PAD, then for each code point that is in the map
 * its first id followed by PAD. EOS is never appended. Code points, not bytes or chars: a mark outside
 * the basic plane would otherwise be split into two symbols that are not in the map.
 */
object PhonemeIds {
    const val BOS = 1L
    const val PAD = 0L
    const val EOS = 2L // defined for the record; never appended

    fun of(ipa: String, map: Map<String, IntArray>): LongArray {
        val out = ArrayList<Long>(ipa.length * 2 + 2)
        out.add(BOS)
        out.add(PAD)
        var i = 0
        while (i < ipa.length) {
            val cp = ipa.codePointAt(i)
            i += Character.charCount(cp)
            val ids = map[String(Character.toChars(cp))] ?: continue
            if (ids.isEmpty()) continue
            out.add(ids[0].toLong())
            out.add(PAD)
        }
        return out.toLongArray()
    }
}

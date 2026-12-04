package com.iamahmedgamal.reader.player

/**
 * Position and bookmarks schema (v2), Speech Central-style, own implementation. Pure codec so the
 * stored form is testable and backward compatible: v1 strings were "chapter:sentence" and still decode.
 *
 * Stored fields: chapter + sentence + char offset into the sentence, progress counters
 * (lengthRead of lengthCharacters), a stable currentChapterId, the import-time detected language,
 * and a wordIndex reserved for word-level highlight once the engine reports word timings.
 */
data class Position(
    val chapter: Int,
    val sentence: Int,
    val charOffset: Int = 0,
    val wordIndex: Int = 0,
    val lengthRead: Long = 0,
    val lengthChars: Long = 0,
    val chapterId: String = "",
    val language: String = "",
) {
    val fraction: Double get() = if (lengthChars <= 0) 0.0 else lengthRead.toDouble() / lengthChars
}

object PositionCodec {
    /** "2:ch:sent:char:word:read:total:lang" — chapterId is derived, not stored (titles can change). */
    fun encode(p: Position): String =
        "2:${p.chapter}:${p.sentence}:${p.charOffset}:${p.wordIndex}:${p.lengthRead}:${p.lengthChars}:${p.language}"

    fun decode(s: String): Position {
        val parts = s.split(":")
        return if (parts[0] == "2" && parts.size >= 8) {
            Position(
                chapter = parts[1].toIntOrNull() ?: 0,
                sentence = parts[2].toIntOrNull() ?: 0,
                charOffset = parts[3].toIntOrNull() ?: 0,
                wordIndex = parts[4].toIntOrNull() ?: 0,
                lengthRead = parts[5].toLongOrNull() ?: 0,
                lengthChars = parts[6].toLongOrNull() ?: 0,
                language = parts.drop(7).joinToString(":"),
            )
        } else {
            // v1: "chapter:sentence"
            Position(parts.getOrNull(0)?.toIntOrNull() ?: 0, parts.getOrNull(1)?.toIntOrNull() ?: 0)
        }
    }
}

/** A bookmark inside one chapter of one book. */
data class Bookmark(val chapter: Int, val sentence: Int, val label: String = "")

object BookmarkCodec {
    fun encode(list: List<Bookmark>): String =
        list.joinToString("|") { "${it.chapter}:${it.sentence}:${it.label.replace("|", " ").replace(":", "،")}" }

    fun decode(s: String): List<Bookmark> =
        if (s.isBlank()) emptyList()
        else s.split("|").mapNotNull { part ->
            val p = part.split(":")
            val c = p.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            Bookmark(c, p.getOrNull(1)?.toIntOrNull() ?: 0, p.drop(2).joinToString(":"))
        }
}

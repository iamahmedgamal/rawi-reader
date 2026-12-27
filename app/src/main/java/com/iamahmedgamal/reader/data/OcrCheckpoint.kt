package com.iamahmedgamal.reader.data

import org.json.JSONArray
import org.json.JSONObject

/** OCR's durable cursor lives in the same atomic document as its chapters, never in a second write. */
internal object OcrCheckpoint {
    data class Cursor(val next: Int, val unreadable: Int)

    fun cursor(book: JSONObject, legacyNext: Int, legacyUnreadable: Int): Cursor = Cursor(
        book.optInt("ocr_done", legacyNext).coerceAtLeast(0),
        book.optInt("ocr_bad", legacyUnreadable).coerceAtLeast(0),
    )

    fun chapters(values: List<Chapter>): JSONArray = JSONArray().also { a ->
        values.forEach { c -> a.put(JSONObject().put("t", c.title).put("x", c.text).put("p", c.pageStart)) }
    }

    /** The initial pending state must be committed before a PDF is exposed in the library. */
    fun initial(title: String, placeholders: List<Chapter>, total: Int): JSONObject {
        require(total > 0)
        return JSONObject().put("title", title).put("chapters", chapters(placeholders))
            .put("ocr_done", 0).put("ocr_bad", 0).put("ocr_total", total)
    }

    /** The small metadata marker is a durable queue index, not the durable cursor. */
    fun hasPendingMarker(meta: JSONObject): Boolean = meta.optInt("ocr_pending", -1) >= 0

    enum class QueueState { PENDING, COMPLETE, SOURCE_MISSING, INVALID }
    data class QueueRecovery(val state: QueueState, val next: Int)

    fun recover(book: JSONObject, sourcePresent: Boolean): QueueRecovery {
        // A marker is only an index. Reject damaged document shapes rather than letting optInt
        // round a fractional cursor or queuing a document the renderer cannot actually read.
        fun integer(key: String): Int? = when (val value = book.opt(key)) {
            is Int -> value
            is Long -> value.takeIf { it in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong() }?.toInt()
            else -> null
        }
        val total = integer("ocr_total") ?: -1
        val next = integer("ocr_done") ?: -1
        val bad = integer("ocr_bad") ?: -1
        val values = book.optJSONArray("chapters")
        if (total <= 0 || next !in 0..total || bad !in 0..next || values == null || book.opt("title") !is String ||
            (0 until values.length()).any { i -> values.optJSONObject(i)?.let { c ->
                c.opt("t") !is String || c.opt("x") !is String
            } != false }) return QueueRecovery(QueueState.INVALID, 0)
        return QueueRecovery(when {
            next == total -> QueueState.COMPLETE
            !sourcePresent -> QueueState.SOURCE_MISSING
            else -> QueueState.PENDING
        }, next)
    }

    /** Only a complete batch advances the cursor. Retrying after a crash cannot append it twice. */
    fun append(book: JSONObject, start: Int, end: Int, total: Int, more: List<Chapter>, bad: Int, legacyUnreadable: Int): Cursor {
        require(start >= 0 && end > start && end <= total)
        require(bad in 0..(end - start))
        val before = cursor(book, start, legacyUnreadable)
        require(before.next == start) { "OCR batch is not the next uncommitted batch" }
        val existing = if (start == 0) JSONArray() else book.getJSONArray("chapters")
        val extra = chapters(more)
        for (i in 0 until extra.length()) existing.put(extra.getJSONObject(i))
        val after = Cursor(end, (if (start == 0) 0 else before.unreadable) + bad)
        book.put("chapters", existing).put("ocr_done", after.next).put("ocr_bad", after.unreadable).put("ocr_total", total)
        return after
    }

    /** Metadata is updated in place, preserving kind, unreadable/page count and future keys. */
    fun metadata(previous: JSONObject, book: JSONObject, now: Long): JSONObject = previous
        .put("title", book.getString("title"))
        .put("n", book.getJSONArray("chapters").length())
        .put("at", previous.optLong("at", now))
        .also { m ->
            if (book.has("ocr_bad")) m.put("u", book.getInt("ocr_bad"))
            if (book.has("ocr_total")) {
                m.put("pg", book.getInt("ocr_total"))
                val recovery = recover(book, true)
                if (recovery.state == QueueState.PENDING) m.put("ocr_pending", recovery.next)
                else m.remove("ocr_pending")
            }
        }
}

package com.iamahmedgamal.reader.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import com.iamahmedgamal.reader.extract.PageAlign
import com.iamahmedgamal.reader.extract.PageBoxes

class Store(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "docs").also { it.mkdirs() }
    private val prefs = ctx.getSharedPreferences("progress", Context.MODE_PRIVATE)
    // OCR, the reader service and activities each create a Store; an instance lock would not protect
    // them from one another. Atomic replacement also keeps concurrent readers off partial JSON.
    private companion object { val writeLock = Any() }

    fun add(title: String, chapters: List<Chapter>, id: String = UUID.randomUUID().toString().take(12)): Doc {
        val doc = Doc(id, title, chapters)
        val arr = JSONArray()
        chapters.forEach { arr.put(JSONObject().put("t", it.title).put("x", it.text).put("p", it.pageStart)) }
        BookFiles.write(File(dir, "$id.json"), JSONObject().put("title", title).put("chapters", arr).toString())
        BookFiles.write(File(dir, "$id.meta"),
            JSONObject().put("title", title).put("n", chapters.size).put("at", System.currentTimeMillis()).toString()
        )
        // a book just imported has not been listened to: it opens at its first sentence, whatever a
        // leftover position with the same id would say
        saveProgress(id, 0, 0)
        return doc
    }

    /** A visible scanned book already carries its durable OCR cursor/queue index. */
    fun addOcr(title: String, chapters: List<Chapter>, id: String, pages: Int): Doc = synchronized(writeLock) {
        val doc = Doc(id, title, chapters)
        val book = OcrCheckpoint.initial(title, chapters, pages)
        BookFiles.write(File(dir, "$id.json"), book.toString())
        val meta = OcrCheckpoint.metadata(JSONObject().put("k", "pdf"), book, System.currentTimeMillis())
        // Publishing metadata exposes the book. It must already have the durable pending marker.
        BookFiles.write(File(dir, "$id.meta"), meta.toString())
        saveProgress(id, 0, 0)
        setOcrNext(id, 0) // cache/legacy mirror; startup recovery no longer depends on this write
        doc
    }

    /** Scanned books: chapters start empty and are filled by OCR in the background. */
    /** Replace every chapter's text, keeping the chapter list's titles and page starts as they are. */
    fun replaceChapterTexts(id: String, texts: List<String>) = synchronized(writeLock) {
        runCatching {
            val f = File(dir, "$id.json")
            val j = JSONObject(f.readText())
            val arr = j.getJSONArray("chapters")
            for (i in 0 until minOf(arr.length(), texts.size)) arr.getJSONObject(i).put("x", texts[i])
            BookFiles.write(f, j.toString())
        }.getOrThrow()
    }

    fun updateChapter(id: String, idx: Int, text: String) = synchronized(writeLock) {
        val f = File(dir, "$id.json")
        val j = JSONObject(f.readText())
        j.getJSONArray("chapters").getJSONObject(idx).put("x", text)
        BookFiles.write(f, j.toString())
    }

    /** How many pages of this book the text path could not read, and how many pages it has. */
    fun setUnreadable(id: String, unreadable: Int, pages: Int) = synchronized(writeLock) {
        runCatching {
            val f = File(dir, "$id.meta")
            val j = JSONObject(f.readText())
            BookFiles.write(f, j.put("u", unreadable).put("pg", pages).toString())
        }.getOrThrow()
    }

    fun unreadable(id: String): Pair<Int, Int>? = runCatching {
        val j = JSONObject(File(dir, "$id.meta").readText())
        if (j.has("u")) j.optInt("u") to j.optInt("pg") else null
    }.getOrNull()

    /**
     * The book's text exactly as it was extracted, before any normalisation, so the tashkeel switch can
     * re-derive chapters from it instead of pretending to restore marks that were already stripped.
     */
    fun rawText(id: String): String? = runCatching { File(dir, "$id.raw.txt").takeIf { it.isFile }?.readText() }.getOrNull()
    fun saveRawText(id: String, text: String) { runCatching { File(dir, "$id.raw.txt").writeText(text) } }

    /**
     * The raw text of each chapter, in chapter order, when the extractor could give it one for one.
     * Re-deriving a chapter from its own raw text keeps the chapter list the book arrived with; an
     * EPUB re-chapterized from the whole text would lose the spine that gave it those chapters.
     */
    fun rawChapters(id: String): List<String>? = runCatching {
        val f = File(dir, "$id.rawch.json")
        if (!f.isFile) null else {
            val a = JSONArray(f.readText())
            (0 until a.length()).map { a.getString(it) }
        }
    }.getOrNull()

    fun saveRawChapters(id: String, texts: List<String>) = runCatching {
        val a = JSONArray()
        texts.forEach { a.put(it) }
        File(dir, "$id.rawch.json").writeText(a.toString())
    }.let { }

    /** True when this book arrived vocalised and keeps its tashkeel. */
    fun keepTashkeel(id: String): Boolean = prefs.getBoolean("tk_$id", false)
    fun setKeepTashkeel(id: String, v: Boolean) {
        prefs.edit().apply { if (v) putBoolean("tk_$id", true) else remove("tk_$id") }.apply()
    }
    /** True when this book's text came out of a recogniser rather than a text layer. */
    fun machineRead(id: String): Boolean = prefs.getBoolean("mr_$id", false)
    fun setMachineRead(id: String, v: Boolean) {
        prefs.edit().apply { if (v) putBoolean("mr_$id", true) else remove("mr_$id") }.apply()
    }
    /** True once this book has been through the review screen. Older books never were. */
    fun reviewed(id: String): Boolean = prefs.getBoolean("rv_$id", false)
    fun markReviewed(id: String) { prefs.edit().putBoolean("rv_$id", true).apply() }
    /** True once the reader was told and chose to keep the book as it is: the line is shown once. */
    fun machineReadKept(id: String): Boolean = prefs.getBoolean("mrk_$id", false)
    fun markMachineReadKept(id: String) { prefs.edit().putBoolean("mrk_$id", true).apply() }

    fun ocrNext(id: String): Int? = prefs.getInt("ocr_$id", -1).takeIf { it >= 0 }
    fun setOcrNext(id: String, page: Int?) {
        prefs.edit().apply { if (page == null) { remove("ocr_$id"); remove("op_$id") } else putInt("ocr_$id", page) }.apply()
    }
    fun ocrPaused(id: String): Boolean = prefs.getBoolean("op_$id", false)
    fun setOcrPaused(id: String, paused: Boolean) { prefs.edit().apply { if (paused) putBoolean("op_$id", true) else remove("op_$id") }.apply() }
    fun pendingOcr(): List<String> = synchronized(writeLock) {
        val legacy = prefs.all.keys.filter { it.startsWith("ocr_") }.map { it.removePrefix("ocr_") }
        // Read only small metadata files to find durable queue entries; open full JSON only for
        // marked books. A process death may lose the asynchronous preference mirror.
        val marked = (dir.listFiles { f -> f.extension == "meta" } ?: emptyArray()).mapNotNull { f ->
            runCatching { f.nameWithoutExtension.takeIf { OcrCheckpoint.hasPendingMarker(JSONObject(f.readText())) } }.getOrNull()
        }
        for (id in marked) {
            val book = runCatching { JSONObject(File(dir, "$id.json").readText()) }.getOrNull()
            val recovery = book?.let { OcrCheckpoint.recover(it, sourcePdf(id).isFile) }
                ?: OcrCheckpoint.QueueRecovery(OcrCheckpoint.QueueState.INVALID, ocrNext(id) ?: 0)
            when (recovery.state) {
                OcrCheckpoint.QueueState.PENDING -> {
                    if (ocrNext(id) != recovery.next) setOcrNext(id, recovery.next)
                }
                OcrCheckpoint.QueueState.COMPLETE -> {
                    // Last batch was committed before a crash; do not restart OCR or require a PDF.
                    runCatching { syncOcrMetadata(id, checkNotNull(book)) }
                    setOcrNext(id, null)
                    clearOcrNote(id)
                }
                OcrCheckpoint.QueueState.SOURCE_MISSING, OcrCheckpoint.QueueState.INVALID -> {
                    // Keep readable text and record exactly where import stopped, never spin on a missing source.
                    setOcrNote(id, recovery.next + 1)
                    setOcrNext(id, null)
                }
            }
        }
        (legacy + marked).distinct().filter { File(dir, "$it.json").exists() && ocrNext(it) != null && !ocrPaused(it) }
    }

    fun sourcePdf(id: String) = File(ctx.filesDir, "src").also { it.mkdirs() }.let { File(it, "$id.pdf") }

    /** Where a book's cover lives: the app's own files, not the cache, so it survives a storage squeeze. */
    fun coverFile(id: String) = File(ctx.filesDir, "covers").also { it.mkdirs() }.let { File(it, "$id.jpg") }

    /** A scan that could not be rendered into a cover: not retried on every launch, and no reason given. */
    fun coverFailed(id: String): Boolean = prefs.getBoolean("cf_$id", false)
    fun markCoverFailed(id: String) { prefs.edit().putBoolean("cf_$id", true).apply() }

    /** The cover to show for this book, or null while it has none and the drawn one stands in. */
    fun coverOf(id: String): String? = coverFile(id).takeIf { it.isFile }?.absolutePath

    fun list(): List<DocMeta> = (dir.listFiles { f -> f.extension == "meta" } ?: emptyArray()).mapNotNull {
        runCatching {
            val j = JSONObject(it.readText())
            val id = it.nameWithoutExtension
            // a book still being read from a scan has its chapter list replaced as the OCR lands, so its
            // count is read from the list itself, never from the number written at import time; a book
            // that is finished cannot change, and its stored count was written from that same list
            val n = if (ocrNext(id) != null) chapterCountInDoc(id) else j.getInt("n")
            DocMeta(id, j.getString("title"), n, j.getLong("at"), j.optString("k", ""))
        }.getOrNull()
    }.sortedByDescending { it.createdAt }

    /** The file type, recorded once at import so the library can say what a book is without guessing. */
    fun setKind(id: String, kind: String) = synchronized(writeLock) {
        runCatching {
            val f = File(dir, "$id.meta")
            val j = JSONObject(f.readText())
            j.put("k", kind)
            BookFiles.write(f, j.toString())
        }.getOrThrow()
    }

    /**
     * The sleep timer outlives the process. A deadline in wall-clock millis (0 when none), and the chapter
     * to stop after for the end-of-chapter mode (-1 when that mode is off).
     */
    var timerEndAt: Long
        get() = prefs.getLong("timer_end", 0L)
        set(v) { prefs.edit().apply { if (v > 0) putLong("timer_end", v) else remove("timer_end") }.apply() }
    var timerEndChapter: Int
        get() = prefs.getInt("timer_ch", -1)
        set(v) { prefs.edit().apply { if (v >= 0) putInt("timer_ch", v) else remove("timer_ch") }.apply() }

    /** The versionCode he told to leave him alone about; 0 when he has not dismissed one. */
    var skippedUpdate: Int
        get() = prefs.getInt("skip_update", 0)
        set(v) { prefs.edit().putInt("skip_update", v).apply() }

    /** The page the reading last reached, 0 when this book has no page number (EPUB, Word, pasted text). */
    fun savedPage(id: String): Int = prefs.getInt("pg_$id", 0)
    fun savePage(id: String, page: Int) { if (page > 0) prefs.edit().putInt("pg_$id", page).apply() }

    /** The real chapter count of a book, straight from its document. 0 when it cannot be read. */
    fun chapterCountInDoc(id: String): Int =
        runCatching { JSONObject(File(dir, "$id.json").readText()).getJSONArray("chapters").length() }.getOrDefault(0)

    /** Word boxes for one page, written at import and read by the page view. */
    fun saveBoxes(id: String, page: Int, words: List<PageAlign.Word>) {
        runCatching {
            val f = File(File(File(dir, "boxes").apply { mkdirs() }, id).apply { mkdirs() }, "$page.txt")
            f.writeText(PageBoxes.encode(words))
        }
    }

    fun boxes(id: String, page: Int): List<PageAlign.Word> = runCatching {
        PageBoxes.decode(File(File(File(dir, "boxes"), id), "$page.txt").readText())
    }.getOrDefault(emptyList())

    /** Cheap metadata check for generated audio workers; does not reopen the full book. */
    fun exists(id: String): Boolean = File(dir, "$id.meta").isFile && File(dir, "$id.json").isFile
    fun deleteGeneratedAudio(id: String) = com.iamahmedgamal.reader.player.GeneratedAudioFiles.deleteBook(ctx.cacheDir, id)

    fun load(id: String): Doc? = runCatching {
        val j = JSONObject(File(dir, "$id.json").readText())
        val a = j.getJSONArray("chapters")
        Doc(id, j.getString("title"), (0 until a.length()).map {
            Chapter(a.getJSONObject(it).getString("t"), a.getJSONObject(it).getString("x"), a.getJSONObject(it).optInt("p", 0))
        })
    }.getOrNull()

    /** Cursor and chapter list are recovered together, including a crash before SharedPreferences was updated. */
    internal fun ocrCursor(id: String): OcrCheckpoint.Cursor = synchronized(writeLock) {
        val j = JSONObject(File(dir, "$id.json").readText())
        OcrCheckpoint.cursor(j, ocrNext(id) ?: 0, unreadable(id)?.first ?: 0)
    }

    /** Publish one complete batch, then mirror derived metadata and the legacy pending flag. */
    internal fun commitOcrBatch(id: String, start: Int, end: Int, total: Int, more: List<Chapter>, bad: Int) = synchronized(writeLock) {
        val f = File(dir, "$id.json")
        val j = JSONObject(f.readText())
        OcrCheckpoint.append(j, start, end, total, more, bad, unreadable(id)?.first ?: 0)
        BookFiles.write(f, j.toString())
        syncOcrMetadata(id, j)
        setOcrNext(id, if (end == total) null else end)
        clearOcrNote(id)
    }

    /** Last batch may already be on disk even when the legacy pending flag survived a process death. */
    internal fun reconcileOcr(id: String, total: Int): Int = synchronized(writeLock) {
        val j = JSONObject(File(dir, "$id.json").readText())
        val next = OcrCheckpoint.cursor(j, ocrNext(id) ?: 0, unreadable(id)?.first ?: 0).next.coerceIn(0, total)
        if (j.has("ocr_done")) syncOcrMetadata(id, j)
        setOcrNext(id, if (next == total) null else next)
        if (next == total) clearOcrNote(id)
        next
    }

    private fun syncOcrMetadata(id: String, book: JSONObject) {
        val f = File(dir, "$id.meta")
        val previous = JSONObject(f.readText())
        BookFiles.write(f, OcrCheckpoint.metadata(previous, book, System.currentTimeMillis()).toString())
    }

    private fun writeChapters(id: String, chapters: List<Chapter>) {
        val f = File(dir, "$id.json")
        val j = JSONObject(f.readText()).put("chapters", OcrCheckpoint.chapters(chapters))
        BookFiles.write(f, j.toString())
        syncOcrMetadata(id, j)
    }

    /** One page's cleaned OCR text, kept so the chapters can be rebuilt without reading the scan again. */
    fun savePageText(id: String, page: Int, text: String) = synchronized(writeLock) {
        // Failure must stop the current batch rather than silently mark a page complete.
        val d = File(File(dir, "pages"), id)
        BookFiles.write(File(d, "$page.txt"), text)
    }

    /** The exact saved OCR/text-layer page, never an inferred matching sentence from another page. */
    fun readPageText(id: String, page: Int): String? = synchronized(writeLock) {
        if (page <= 0) return@synchronized null
        val file = File(File(File(dir, "pages"), id), "$page.txt")
        runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
    }

    private fun numberedPages(id: String): List<Pair<Int, String>> {
        val files = File(File(dir, "pages"), id).listFiles() ?: return emptyList()
        return files.mapNotNull { f ->
            val page = f.nameWithoutExtension.toIntOrNull()?.takeIf { it > 0 }
            if (page == null || f.extension != "txt") null else page to runCatching { f.readText() }.getOrDefault("")
        }.sortedBy { it.first }
    }

    fun hasPageTexts(id: String): Boolean = File(File(dir, "pages"), id).listFiles()?.any { it.name.endsWith(".txt") } == true

    /**
     * Rebuilds the chapter list from the page texts already saved, so a chaptering fix applies to a book
     * that was OCR'd before the fix without reading the scan again. Returns the chapter count, 0 when the
     * book has no saved pages.
     */
    fun rebuildChaptersFromPages(id: String): Int = synchronized(writeLock) {
        val numbered = numberedPages(id)
        if (numbered.isEmpty()) return@synchronized 0
        val offset = numbered.first().first - 1
        val byNumber = numbered.toMap()
        val pages = (numbered.first().first..numbered.last().first).map { byNumber[it].orEmpty() }
        val splits = com.iamahmedgamal.reader.extract.Chaptering.of(
            pages, com.iamahmedgamal.reader.extract.Ocr.PAGES_PER_CHAPTER
        ) { a, b -> ctx.getString(com.iamahmedgamal.reader.R.string.pages_range, a + offset, b + offset) }
        if (splits.isEmpty()) return@synchronized 0
        writeChapters(id, splits.map { Chapter(it.title, it.text.trim().ifBlank { "." }, it.pageStart + offset) })
        splits.size
    }

    /** Size of the scan kept for this book, in bytes; 0 when there is none. */
    fun scanBytes(id: String): Long = sourcePdf(id).let { if (it.isFile) it.length() else 0L }

    /** A source is still needed whenever page extraction was incomplete or uncertain. */
    fun extractionUncertain(id: String): Boolean {
        if (ocrNext(id) != null || ocrNote(id) != null || (unreadable(id)?.first ?: 0) > 0) return true
        val doc = load(id) ?: return true
        return doc.chapters.any { chapter -> chapter.text.lineSequence().any { com.iamahmedgamal.reader.extract.PageText.isMark(it) } }
    }

    /** "Delete the scan, keep the text": drops the PDF only, the chapters and word boxes stay. */
    fun dropScan(id: String): Boolean = synchronized(writeLock) {
        if (extractionUncertain(id)) false else runCatching { sourcePdf(id).delete() }.getOrDefault(false)
    }

    /**
     * Whether the over-80 MB scan warning was already shown for this book. It is shown once, not on every
     * visit to the library, and the delete button stays on the row afterwards so the choice is still there.
     */
    fun scanWarned(id: String): Boolean = prefs.getBoolean("sw_$id", false)
    fun markScanWarned(id: String) { prefs.edit().putBoolean("sw_$id", true).apply() }

    /** Why a saved place had to move, kept until the book is opened again: a screen cannot say what it does not know. */
    fun clampNote(id: String): String? = prefs.getString("cn_$id", null)
    fun setClampNote(id: String, note: String?) {
        prefs.edit().apply { if (note.isNullOrBlank()) remove("cn_$id") else putString("cn_$id", note) }.apply()
    }

    /** The page reading stopped at, kept so the screen can say which page and offer to carry on from it. */
    fun ocrNote(id: String): Int? = prefs.getInt("on_$id", -1).takeIf { it > 0 } ?: if (ocrPaused(id)) ocrNext(id)?.plus(1) else null
    fun setOcrNote(id: String, page: Int) { prefs.edit().putInt("on_$id", page).apply() }
    fun clearOcrNote(id: String) { prefs.edit().remove("on_$id").apply() }

    /** The book has been read to its end. Separate from the position, so reopening does not rewind it. */
    fun finished(id: String): Boolean = prefs.getBoolean("fin_$id", false)
    fun setFinished(id: String, done: Boolean) { prefs.edit().putBoolean("fin_$id", done).apply() }

    /**
     * The book's measured pace: the words he actually heard and the time they took. Only ever added to, and
     * only from a sentence that finished on its own, so a skip or a pause does not become a speed.
     */
    fun addListening(id: String, words: Int, ms: Long) {
        if (words <= 0 || ms <= 0L) return
        prefs.edit()
            .putInt("lw_$id", prefs.getInt("lw_$id", 0) + words)
            .putLong("lm_$id", prefs.getLong("lm_$id", 0L) + ms)
            .apply()
    }

    fun listenedWords(id: String): Int = prefs.getInt("lw_$id", 0)
    fun listenedMs(id: String): Long = prefs.getLong("lm_$id", 0L)

    fun delete(id: String) = synchronized(writeLock) {
        File(dir, "$id.json").delete(); File(dir, "$id.meta").delete(); File(dir, "$id.raw.txt").delete()
        File(dir, "$id.rawch.json").delete()
        File(File(dir, "pages"), id).deleteRecursively()
        File(File(dir, "boxes"), id).deleteRecursively()
        coverFile(id).delete()
        prefs.edit().apply {
            listOf("p", "ocr", "o", "f", "sw", "lw", "lm", "cf", "tk", "mr", "rv", "mrk", "pg", "cn", "on", "op", "fin").forEach { remove("${it}_$id") }
            if (lastDocId == id) { remove("last"); putBoolean("was_playing", false) }
        }.apply()
        val sourceDeleted = sourcePdf(id).delete()
        runCatching { deleteGeneratedAudio(id) }
        sourceDeleted
    }

    fun progress(id: String): Progress {
        val s = prefs.getString("p_$id", null) ?: return Progress(0, 0)
        val p = s.split(":")
        return Progress(p.getOrNull(0)?.toIntOrNull() ?: 0, p.getOrNull(1)?.toIntOrNull() ?: 0)
    }

    /** [char] is how far into the sentence the voice had got, so a resume does not repeat its first words. */
    fun saveProgress(id: String, chapter: Int, sentence: Int, char: Int = 0) {
        prefs.edit().putString("p_$id", "$chapter:$sentence:${char.coerceAtLeast(0)}").apply()
    }

    /** The character offset inside the saved sentence, 0 when the position was saved before it was kept. */
    fun savedChar(id: String): Int =
        prefs.getString("p_$id", null)?.split(":")?.getOrNull(2)?.toIntOrNull()?.coerceAtLeast(0) ?: 0

    var lastDocId: String?
        get() = prefs.getString("last", null)
        set(v) { prefs.edit().putString("last", v).apply() }

    /**
     * Whether the reading was playing when the process last went away. Written when playback starts and
     * when he pauses or stops, so a restart after a kill can tell "it was reading" from "he had stopped".
     */
    var wasPlaying: Boolean
        get() = prefs.getBoolean("was_playing", false)
        set(v) { prefs.edit().putBoolean("was_playing", v).apply() }

    /** When the service last resumed itself after a kill; the guard against a restart loop on a killer OEM. */
    var lastAutoResumeAt: Long
        get() = prefs.getLong("auto_resume_at", 0L)
        set(v) { prefs.edit().putLong("auto_resume_at", v).apply() }

    /** When the book was last opened; the library lists the most recent first. */
    fun openedAt(id: String): Long = prefs.getLong("o_$id", 0L)
    fun touch(id: String) { prefs.edit().putLong("o_$id", System.currentTimeMillis()).apply() }

    fun folder(id: String): String = prefs.getString("f_$id", "") ?: ""
    fun setFolder(id: String, name: String) { prefs.edit().apply { if (name.isBlank()) remove("f_$id") else putString("f_$id", name.trim()) }.apply() }

    /** Whether the first-run screen has been read and dismissed; it is shown once, on the first launch. */
    var seenIntro: Boolean
        get() = prefs.getBoolean("seen_intro", false)
        set(v) { prefs.edit().putBoolean("seen_intro", v).apply() }

    /** 0 follows the phone, 1 light, 2 dark, 3 pure black (saves battery on OLED). */
    var theme: Int
        get() = prefs.getInt("theme", 0)
        set(v) { prefs.edit().putInt("theme", v).apply() }

    var voice: String?
        get() = prefs.getString("voice", null)
        set(v) { prefs.edit().apply { if (v == null) remove("voice") else putString("voice", v) }.apply() }
    /** The neural voice the reading uses: "auto" (MSA/EGY/EN smart narrator) or a specific Edge voice id. */
    var neuralVoice: String
        get() = prefs.getString("neural_voice", com.iamahmedgamal.reader.player.CharacterCast.Voices.AUTO)
            ?: com.iamahmedgamal.reader.player.CharacterCast.Voices.AUTO
        set(v) { prefs.edit().putString("neural_voice", v).apply() }

    /** Whether reading goes through ReadVox's natural neural voices. On by default. */
    var neuralOn: Boolean
        get() = com.iamahmedgamal.reader.player.VoicePrivacy.ONLINE_BOOK_SPEECH && prefs.getBoolean("neural_on", true)
        set(v) { prefs.edit().putBoolean("neural_on", v && com.iamahmedgamal.reader.player.VoicePrivacy.ONLINE_BOOK_SPEECH).apply() }

    /** Whether the on-demand KemeTone Egyptian Arabic voice is preferred when installed. */
    var useKemeTone: Boolean
        get() = prefs.getBoolean("use_kemetone", true)
        set(v) { prefs.edit().putBoolean("use_kemetone", v).apply() }

    /** Whether novels and dialogues assign a consistent distinct neural voice to each named character. */
    var multiCharacterCast: Boolean
        get() = prefs.getBoolean("multi_char_cast", true)
        set(v) { prefs.edit().putBoolean("multi_char_cast", v).apply() }

    /** Whether expressive prosody (questions, exclamations, whispers, storytelling rhythm) is active. */
    var expressiveMode: Boolean
        get() = prefs.getBoolean("expressive_mode", true)
        set(v) { prefs.edit().putBoolean("expressive_mode", v).apply() }

    /**
     * Whether the person pressed the button that reads with the phone's own voice. Off by default: that
     * voice is the one he rejected, so the app never reaches for it on its own.
     */
    var phoneVoiceChosen: Boolean
        get() = com.iamahmedgamal.reader.player.VoiceChoice.phoneFallbackAllowed(
            com.iamahmedgamal.reader.BuildConfig.DEVICE_TTS, prefs.getBoolean("phone_voice_chosen", false))
        set(v) { prefs.edit().putBoolean("phone_voice_chosen",
            com.iamahmedgamal.reader.player.VoiceChoice.phoneFallbackAllowed(com.iamahmedgamal.reader.BuildConfig.DEVICE_TTS, v)).apply() }

    var favVoices: Set<String>
        get() = prefs.getStringSet("fav_voices", emptySet()) ?: emptySet()
        set(v) { prefs.edit().putStringSet("fav_voices", HashSet(v)).apply() }

    var rate: Float
        get() = prefs.getFloat("rate", 1f)
        set(v) { prefs.edit().putFloat("rate", v).apply() }
}

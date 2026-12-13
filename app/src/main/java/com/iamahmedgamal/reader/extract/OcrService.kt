package com.iamahmedgamal.reader.extract

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.pdf.PdfRenderer
import android.os.IBinder
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.iamahmedgamal.reader.R
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.player.Reader
import kotlin.concurrent.thread

/** Reads scanned PDFs page by page in the background, 8 pages per chapter, saving after every chapter. */
class OcrService : Service() {
    @Volatile private var running = false
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("ocr", getString(R.string.app_name), NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(this, 2, note(0, 0), if (android.os.Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        if (!running) {
            running = true
            wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reader:ocr")
            wake?.acquire(8 * 60 * 60 * 1000L)
            thread(name = "ocr") { try { work() } finally { running = false; wake?.release(); stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() } }
        }
        return START_STICKY
    }

    private fun note(done: Int, total: Int): Notification =
        NotificationCompat.Builder(this, "ocr").setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(if (total > 0) String.format(java.util.Locale.US, getString(R.string.ocr_progress), done, total) else getString(R.string.importing))
            .setProgress(total, done, total == 0).setOngoing(true).setOnlyAlertOnce(true).build()

    private fun work() {
        val store = Store(this)
        // dictionary for the watermark rule's real-words rescue; keyed the way PageFlow keys line words
        val knownWords = OcrRepair.dictionary(this).keys.mapTo(HashSet()) { PageFlow.key(it) }
        // the guard's word list is the plain one: the watermark rule keys words differently, the score does not
        val dict = OcrRepair.dictionary(this).keys
        Ocr.Engine(this).use { engine ->
            for (id in store.pendingOcr()) {
                runningIds = runningIds + id
                if (isCancelled(id)) { runningIds = runningIds - id; dropBook(store, id); continue }
                var stopped = false
                val pdf = store.sourcePdf(id)
                if (!pdf.exists()) { store.setOcrNext(id, null); continue }
                val layer = try { com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(this); com.tom_roush.pdfbox.pdmodel.PDDocument.load(pdf) } catch (e: Throwable) { null }
                val stripper = com.tom_roush.pdfbox.text.PDFTextStripper().apply { sortByPosition = true }
                ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                    PdfRenderer(fd).use { r ->
                        val total = r.pageCount
                        var next = store.ocrNext(id) ?: 0
                        var anyText = false
                        var unreadable = 0
                        var lastChapter = -1
                        while (next < total) {
                            // checked before a page, never after the last one: a cancel that arrives with
                            // the book already complete is a late one and completes the import instead
                            if (isCancelled(id)) { stopped = true; break }
                            val end = minOf(next + Ocr.PAGES_PER_CHAPTER, total)
                            val raw = ArrayList<String>()
                            for (p in next until end) {
                                // per-page decision: use the PDF's own text where the page has it, OCR only where it does not
                                val own = try { layer?.let { stripper.startPage = p + 1; stripper.endPage = p + 1; stripper.getText(it) } } catch (e: Throwable) { null }
                                if (own != null && !Ocr.looksScanned(own, 1)) {
                                    raw.add(ArabicFix.fix(Text.clean(own)))
                                    store.saveBoxes(id, p + 1, emptyList()) // a text page has no boxes to highlight
                                } else {
                                    // one page that cannot be read must not take the whole book down with it:
                                    // keep what is already read, stop at this page, and say which page it was
                                    val pr = try { engine.pageAndWords(r, p) } catch (e: Throwable) {
                                        store.setOcrNote(id, p + 1)
                                        store.setOcrNext(id, p)
                                        getSystemService(NotificationManager::class.java).cancel(2)
                                        return@use
                                    }
                                    raw.add(pr.text)
                                    store.saveBoxes(id, p + 1, pr.words) // for the page view
                                }
                                Ocr.progress.value = OcrProgress(id, p + 1, total)
                                getSystemService(NotificationManager::class.java).notify(2, note(p + 1, total))
                            }
                            // drop the watermark and running footer first; the front-matter check needs
                            // the page's own line structure, which cleaning joins into one flow, so it
                            // runs before cleaning, and only on the first batch
                            var pages = Ocr.dropRepeatedEdges(raw, knownWords)
                            var pageShift = 0
                            if (next == 0) {
                                // the dropped front matter still occupies pages: its count is kept so every
                                // page number after it stays the real one
                                pageShift = PageFlow.frontMatterOffset(pages)
                                pages = PageFlow.dropFrontMatter(pages)
                                // the placeholder blocks the import created give way to the real chapters
                                store.clearChapters(id)
                            }
                            val cleaned = pages.map { Ocr.clean(it) }
                            cleaned.forEachIndexed { i, t -> store.savePageText(id, next + pageShift + i + 1, t) }
                            if (cleaned.any { it.isNotBlank() }) anyText = true
                            // real chapters where the scan has headings (الفصل/الباب/الجزء), fixed blocks where it
                            // has none; every chapter keeps its first page so the page view still finds its way
                            // the guard sees one page at a time, so a page it cannot read keeps its line in the
                            // text and never reaches the voice; both import paths count it through the same call
                            val guarded = PageText.guardPages(cleaned.map { PageText.Page(it) }, dict, next + pageShift + 1)
                            unreadable += guarded.unreadable
                            val splits = Chaptering.of(guarded.pages, Ocr.PAGES_PER_CHAPTER) { a, b ->
                                getString(R.string.pages_range, next + pageShift + a, next + pageShift + b)
                            }
                            store.appendChapters(id, splits.map {
                                com.iamahmedgamal.reader.data.Chapter(it.title, it.text.trim().ifBlank { "." }, it.pageStart + next + pageShift)
                            })
                            lastChapter = store.load(id)?.chapters?.lastIndex ?: -1
                            next = end
                            store.setOcrNext(id, if (next >= total) null else next)
                        }
                        store.setUnreadable(id, unreadable, total)
                        if (!anyText && (store.ocrNext(id) ?: 0) == 0 && total > 0 && store.load(id)?.chapters?.all { it.text.trim().let { t -> t.isEmpty() || t == "." } } == true) store.updateChapter(id, 0, getString(R.string.ocr_no_text))
                    }
                }
                try { layer?.close() } catch (e: Throwable) {}
                runningIds = runningIds - id
                if (stopped) { dropBook(store, id); continue }
                // the source PDF stays: the page view reads it, and deleting it here took the page view
                // away from every scanned book the moment its OCR finished. Store.delete still removes it
                // with the book itself.
            }
        }
        Ocr.progress.value = OcrProgress()
    }

    companion object {
        /**
         * Books the reader cancelled while their pass was running. Per book, not per service: the person
         * pressed cancel on the import in front of them, and stopping the queue would silently cancel a
         * book they are not looking at.
         */
        private val cancelled = java.util.Collections.synchronizedSet(HashSet<String>())

        /** The books this pass is working on right now. A cancel for anything else is a late one. */
        @Volatile private var runningIds: Set<String> = emptySet()

        fun start(ctx: android.content.Context) =
            androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, OcrService::class.java))

        /**
         * Stop one book's pass. A cancel that lands after that book's last page has been written does
         * nothing: finished work is not discarded. The mark is dropped as soon as its cleanup runs, so
         * importing the same file again later in the session is not cancelled before it starts.
         */
        fun cancel(id: String) {
            if (id in runningIds) cancelled.add(id)
        }

        private fun isCancelled(id: String) = id in cancelled
        private fun clearCancel(id: String) { cancelled.remove(id) }
    }

    /**
     * Cancel: the book, its private copy and any chapters already written go, and the shelf is left as it
     * was. Nothing here touches another book's work.
     */
    private fun dropBook(store: Store, id: String) {
        runCatching { store.sourcePdf(id).delete() }
        runCatching { store.delete(id) }
        runCatching { store.setOcrNext(id, null) }
        clearCancel(id)
        Ocr.progress.value = OcrProgress()
    }
}

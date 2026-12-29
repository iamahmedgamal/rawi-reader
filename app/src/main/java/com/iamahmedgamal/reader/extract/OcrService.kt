package com.iamahmedgamal.reader.extract

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.iamahmedgamal.reader.R
import com.iamahmedgamal.reader.data.Chapter
import com.iamahmedgamal.reader.data.Store
import kotlin.concurrent.thread

/** Resumable on-device OCR. A document's batch cursor and chapters commit as one whole file. */
class OcrService : Service() {
    private val main = Handler(Looper.getMainLooper())
    // Start/finish are both handled on the service's main thread. A second import arriving while
    // OCR is busy requests another scan of the queue rather than being lost at stopSelf().
    private var running = false
    private var requested = false
    @Volatile private var shuttingDown = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("ocr", getString(com.iamahmedgamal.reader.AppIdentity.labelResource), NotificationManager.IMPORTANCE_LOW))
        ServiceCompat.startForeground(this, 2, note(0, 0), if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0)
        requested = true
        if (!running) launchWorker()
        return START_STICKY
    }

    private fun launchWorker() {
        requested = false
        running = true
        val wake = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "reader:ocr")
        wake.acquire(6 * 60 * 60 * 1000L)
        thread(name = "ocr") {
            try { work() }
            catch (e: Exception) {
                // A model that could not initialize is a stopped import, not an unhandled service crash.
                val store = Store(this)
                store.pendingOcr().forEach { id -> store.setOcrNote(id, (store.ocrNext(id) ?: 0) + 1) }
            } finally {
                if (wake.isHeld) wake.release()
                Ocr.progress.value = OcrProgress()
                main.post {
                    running = false
                    if (requested && !shuttingDown) launchWorker() else {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
        }
    }

    // Android 15 imposes a time budget on dataSync foreground services. Finish the current native
    // call without committing a partial batch; a later foreground resume starts from the durable cursor.
    override fun onTimeout(startId: Int, fgsType: Int) {
        shuttingDown = true
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        shuttingDown = true
        super.onDestroy()
    }

    private fun note(done: Int, total: Int): Notification =
        NotificationCompat.Builder(this, "ocr").setSmallIcon(R.drawable.ic_readvoxa_notification)
            .setContentTitle(getString(com.iamahmedgamal.reader.AppIdentity.labelResource))
            .setContentText(if (total > 0) String.format(java.util.Locale.US, getString(R.string.ocr_progress), done, total) else getString(R.string.importing))
            .setProgress(total, done, total == 0).setOngoing(true).setOnlyAlertOnce(true).build()

    private fun work() {
        val store = Store(this)
        val dict = OcrRepair.dictionary(this).keys
        val knownWords = dict.mapTo(HashSet()) { PageFlow.key(it) }
        PaddlePageOcr.openIfEnabled(this).use { paddle ->
        Ocr.Engine(this, OcrLanguage.Language.ARABIC).use { arabic ->
            Ocr.Engine(this, OcrLanguage.Language.ENGLISH).use { english ->
                for (id in store.pendingOcr()) {
                    if (shuttingDown) break
                    val claimed = synchronized(queueLock) {
                        store.ocrNext(id) != null && !store.ocrPaused(id) && processing.add(id)
                    }
                    if (!claimed) continue
                    try {
                        if (!isCancelled(id)) readBook(store, id, dict, knownWords, arabic, english, paddle)
                    } catch (e: Exception) {
                        // Do not move the cursor past pages that have not been committed; the next
                        // attempt redoes at most one eight-page batch instead of permanently losing it.
                        if (!isCancelled(id)) store.setOcrNote(id, (store.ocrNext(id) ?: 0) + 1)
                    } finally {
                        synchronized(queueLock) {
                            if (cancelled.remove(id) && store.ocrNext(id) != null) store.delete(id)
                            processing.remove(id)
                        }
                        Ocr.progress.value = OcrProgress()
                    }
                }
            }
        }
    }

    }

    private data class RawPage(val text: String, val layer: Boolean = false, val english: PageText.Quality? = null, val blank: Boolean = false, val arabic: PageText.Quality? = null, val external: Boolean = false)

    private fun readBook(store: Store, id: String, dict: Set<String>, knownWords: Set<String>, arabic: Ocr.Engine, english: Ocr.Engine, paddle: PaddlePageOcr?) {
        val pdf = store.sourcePdf(id)
        if (!pdf.isFile) {
            store.setOcrNote(id, (store.ocrNext(id) ?: 0) + 1)
            // There is no source to resume. The existing text stays; never present a deleted scan as loading.
            store.setOcrNext(id, null)
            return
        }
        val layer = try { com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(this); com.tom_roush.pdfbox.pdmodel.PDDocument.load(pdf) } catch (e: Exception) { null }
        try {
            val stripper = com.tom_roush.pdfbox.text.PDFTextStripper().apply { sortByPosition = true }
            // PdfRenderer owns the file descriptor. If it cannot open it, close the descriptor here.
            val fd = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = try { PdfRenderer(fd) } catch (e: Exception) { fd.close(); throw e }
            renderer.use { r ->
                val total = r.pageCount
                var next = store.reconcileOcr(id, total)
                while (next < total && !shuttingDown && !isCancelled(id) && !store.ocrPaused(id)) {
                    val end = minOf(next + Ocr.PAGES_PER_CHAPTER, total)
                    val raw = ArrayList<RawPage>()
                    for (p in next until end) {
                        if (shuttingDown || isCancelled(id) || store.ocrPaused(id)) return
                        val own = try { layer?.let { stripper.startPage = p + 1; stripper.endPage = p + 1; stripper.getText(it) } } catch (e: Exception) { null }
                        try {
                            if (own != null && !Ocr.looksScanned(own, 1) && !ArabicFix.looksUnreadable(own)) {
                                raw.add(RawPage(own, layer = true))
                                val boxes = layer?.let { runCatching { PdfWords.words(it, p + 1) }.getOrDefault(emptyList()) }.orEmpty()
                                store.saveBoxes(id, p + 1, boxes)
                            } else {
                                val candidate = runCatching {
                                    paddle?.page(r, p) { shuttingDown || isCancelled(id) || store.ocrPaused(id) }
                                }.getOrNull()
                                if (shuttingDown || isCancelled(id) || store.ocrPaused(id)) return
                                if (candidate != null && (candidate.blank || candidate.text.any { it.isLetter() })) {
                                    // Posterior confidence is not calibrated against Tesseract's bands or book quality.
                                    // Retain the source and label every experimental result approximate.
                                    raw.add(RawPage(candidate.text, blank = candidate.blank, external = !candidate.blank))
                                    store.saveBoxes(id, p + 1, candidate.words)
                                } else {
                                    // Compare script evidence on every page; never inherit its predecessor's language.
                                    val ar = arabic.pageAndWords(r, p)
                                    val en = if (ar.confirmedBlank) ar else english.pageAndWords(r, p)
                                    val arabicEvidence = OcrLanguage.evidence(ar.words, OcrLanguage.Language.ARABIC)
                                    val englishEvidence = OcrLanguage.evidence(en.words, OcrLanguage.Language.ENGLISH)
                                    val chosen = OcrLanguage.choose(arabicEvidence, englishEvidence)
                                    val selected = if (chosen == OcrLanguage.Language.ENGLISH) en else ar
                                    val quality = if (chosen == OcrLanguage.Language.ENGLISH)
                                        OcrLanguage.englishQuality(englishEvidence) else null
                                    val arabicQuality = if (chosen == OcrLanguage.Language.ARABIC)
                                        OcrLanguage.confidenceQuality(arabicEvidence) else null
                                    raw.add(RawPage(selected.text, english = quality, blank = selected.confirmedBlank, arabic = arabicQuality))
                                    store.saveBoxes(id, p + 1, selected.words)
                                }
                            }
                        } catch (e: Exception) {
                            store.setOcrNote(id, p + 1)
                            // The earlier pages in this partial batch aren't committed; retry from next.
                            return
                        }
                        Ocr.progress.value = OcrProgress(id, p + 1, total)
                        getSystemService(NotificationManager::class.java).notify(2, note(p + 1, total))
                    }
                    if (shuttingDown || isCancelled(id) || store.ocrPaused(id)) return
                    // Do not remove cover/title-like pages or repeated prose from physical PDF slots.
                    // Legacy OCR cleanup cannot inspect (or remove) trusted text-layer/Paddle content.
                    val pages = PageText.preparePhysicalPages(raw.map { it.text }, raw.map { it.layer || it.external }, knownWords)
                    val cleaned = pages.mapIndexed { i, body ->
                        val origin = raw[i]
                        val text = if (origin.layer) PageText.joinWrappedLines(ArabicFix.fix(Text.clean(body))) else if (origin.external) body.trim() else Ocr.clean(body)
                        PageText.Page(text, alphabetLost = ArabicFix.looksUnreadable(text), trustedTextLayer = origin.layer, englishOcrQuality = origin.english, confirmedBlank = origin.blank, arabicOcrQuality = origin.arabic, externalOcrQuality = if (origin.external) PageText.Quality.APPROXIMATE else null)
                    }
                    val guarded = PageText.guardPages(cleaned, dict, next + 1)
                    guarded.pages.forEachIndexed { i, text -> store.savePageText(id, next + i + 1, text) }
                    val splits = Chaptering.of(guarded.pages, Ocr.PAGES_PER_CHAPTER) { a, b ->
                        getString(R.string.pages_range, next + a, next + b)
                    }
                    // The cursor is persisted in the chapter JSON itself, before the legacy pending flag.
                    store.commitOcrBatch(id, next, end, total, splits.map { Chapter(it.title, it.text.trim().ifBlank { "." }, it.pageStart + next) }, guarded.unreadable)
                    next = end
                }
            }
        } finally { runCatching { layer?.close() } }
    }

    companion object {
        private val queueLock = Any()
        private val processing = HashSet<String>()
        private val cancelled = HashSet<String>()

        fun start(ctx: Context): Boolean = runCatching {
            androidx.core.content.ContextCompat.startForegroundService(ctx, Intent(ctx, OcrService::class.java))
        }.isSuccess

        /** User may pause preparation without removing the source or committed pages. */
        fun pause(ctx: Context, id: String) = synchronized(queueLock) {
            val store = Store(ctx)
            val next = store.ocrNext(id) ?: return@synchronized
            store.setOcrPaused(id, true)
            store.setOcrNote(id, next + 1)
            Unit
        }

        /** Queued books disappear immediately; an active book stops between pages and owns its cleanup. */
        fun cancel(ctx: Context, id: String) = synchronized(queueLock) {
            val store = Store(ctx)
            if (store.ocrNext(id) == null) return@synchronized
            if (id in processing) cancelled.add(id) else store.delete(id)
            Unit
        }

        private fun isCancelled(id: String): Boolean = synchronized(queueLock) { id in cancelled }
    }
}

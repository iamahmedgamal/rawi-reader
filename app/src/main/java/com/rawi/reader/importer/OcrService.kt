package com.rawi.reader.importer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import com.rawi.reader.MainActivity
import com.rawi.reader.RawiApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Keeps the scan being read while the app is not in front.
 *
 * Reading a 279-page scan takes minutes. Without a foreground service Android is free to kill the
 * app the moment it leaves the screen, and the reading stops — the user comes back to a book that is
 * half read. The service keeps the process alive and shows the page count in the notification, which
 * is also the honest way to say what the phone is doing.
 */
class OcrService : LifecycleService() {

    companion object {
        const val CHANNEL_ID = "rawi_ocr"
        const val NOTIFICATION_ID = 1002
        const val ACTION_START = "com.rawi.reader.OCR_START"
        const val EXTRA_BOOK_ID = "ocr_book_id"

        /** Starts (or resumes) the scan reading for [bookId] in the foreground. */
        fun start(context: Context, bookId: Long) {
            val intent = Intent(context, OcrService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_BOOK_ID, bookId)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, OcrService::class.java))
        }

        /** The text the notification shows. Pure, so the wording is testable. */
        fun progressText(page: Int, pageCount: Int): String =
            if (pageCount <= 0) "بيقرا صفحات الكتاب"
            else "بيقرا الصفحة ${page.coerceIn(1, pageCount)} من $pageCount"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    /**
     * Reading a page takes seconds of pure CPU. With the screen off the phone will happily doze and
     * the reading stalls, so the service holds a partial wake lock only while it is working.
     */
    private var wakeLock: android.os.PowerManager.WakeLock? = null
    private var progressJob: Job? = null
    private var bookId: Long = 0L

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val id = intent?.getLongExtra(EXTRA_BOOK_ID, 0L) ?: 0L
        if (id == 0L) {
            stopSelf()
            return START_NOT_STICKY
        }
        bookId = id
        startForeground(NOTIFICATION_ID, notification(progressText(1, 0)))
        acquireWakeLock()
        val container = (application as RawiApplication).container
        // The worker resumes after the last stored page, so calling this twice is harmless.
        container.repository.ocrPdfFile(id)?.let { container.ocrWorker.start(id, it) }
        watchProgress()
        return START_NOT_STICKY
    }

    private fun watchProgress() {
        progressJob?.cancel()
        progressJob = scope.launch {
            OcrJobs.progress.collectLatest { map ->
                val progress = map[bookId] ?: return@collectLatest
                val manager = getSystemService(NotificationManager::class.java)
                if (progress.running) {
                    manager.notify(NOTIFICATION_ID, notification(progressText(progress.page, progress.pageCount)))
                } else {
                    manager.cancel(NOTIFICATION_ID)
                    releaseWakeLock()
                    stopSelf()
                }
            }
        }
    }

    private fun notification(text: String): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "قراءة صفحات الكتب المصوّرة",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("راوي")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(open)
            .build()
    }

    private fun acquireWakeLock() {
        if (wakeLock != null) return
        val power = getSystemService(PowerManager::class.java)
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "rawi:ocr").apply {
            setReferenceCounted(false)
            acquire(30 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    override fun onDestroy() {
        releaseWakeLock()
        progressJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }
}

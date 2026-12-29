/*
 * DiacritizerDownload - fetches the optional harakat model, or does nothing at all.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * The rules live in [Diacritizer]; this is the Android half. A download is started only by a tap in
 * settings, it is allowed on Wi-Fi by default, and the file is verified (size, then the zip opens and
 * carries the two graphs) before it counts as installed. A failure is recorded as a failure and the
 * reading path never consults it: the baseline keeps reading with the word list and the rules.
 */
package com.iamahmedgamal.reader.player

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File
import java.util.zip.ZipFile

class DiacritizerDownload(private val context: Context) {

    private val prefs by lazy { context.getSharedPreferences("diacritizer", Context.MODE_PRIVATE) }
    private val manager by lazy { context.getSystemService(DownloadManager::class.java) }

    /**
     * Where the zip lands. It must be the same path the request names, or verification reads a file
     * that was never written and every download ends as "did not finish": the app's own external files
     * directory is the one DownloadManager can write without a permission and that no other app can read.
     */
    fun file(): File = File(File(context.getExternalFilesDir(null), "diacritizer"), "ed_model_onnx.zip")

    /** The state the settings row shows, read from the download itself rather than remembered. */
    fun status(): Diacritizer.Status {
        if (prefs.getBoolean(KEY_INSTALLED, false) && file().isFile) return Diacritizer.Status(Diacritizer.State.INSTALLED, Diacritizer.BYTES, Diacritizer.BYTES)
        val id = prefs.getLong(KEY_REQUEST, -1L)
        if (id < 0L) return failedOrAbsent()
        val q = DownloadManager.Query().setFilterById(id)
        manager.query(q)?.use { c ->
            if (c.moveToFirst()) {
                val state = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                when (state) {
                    DownloadManager.STATUS_SUCCESSFUL -> return verify()
                    DownloadManager.STATUS_FAILED -> {
                        prefs.edit().remove(KEY_REQUEST).apply()
                        return Diacritizer.onFailure(Diacritizer.Status(), Diacritizer.Reason.NETWORK)
                    }
                    DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PENDING, DownloadManager.STATUS_PAUSED ->
                        return Diacritizer.onProgress(Diacritizer.onTap(Diacritizer.Status()), done)
                }
            }
        }
        return failedOrAbsent()
    }

    private fun failedOrAbsent(): Diacritizer.Status {
        val reason = prefs.getString(KEY_FAILURE, null)?.let { runCatching { Diacritizer.Reason.valueOf(it) }.getOrNull() }
        return if (reason != null) Diacritizer.Status(Diacritizer.State.FAILED, 0L, Diacritizer.BYTES, reason) else Diacritizer.Status()
    }

    /** Called from the row's tap, and nowhere else. */
    fun start() {
        val current = status()
        if (current.state == Diacritizer.State.DOWNLOADING || current.state == Diacritizer.State.INSTALLED) return
        val target = file()
        target.parentFile?.mkdirs()
        runCatching {
            val req = DownloadManager.Request(Uri.parse(Diacritizer.URL))
                .setTitle(context.getString(com.iamahmedgamal.reader.AppIdentity.labelResource) + " — " + context.getString(com.iamahmedgamal.reader.R.string.diacritizer_title))
                .setDestinationInExternalFilesDir(context, null, "diacritizer/ed_model_onnx.zip")
                // a download this size is never started on a phone's data plan by us
                .setAllowedOverMetered(false)
                .setAllowedOverRoaming(false)
            val id = manager.enqueue(req)
            prefs.edit().putLong(KEY_REQUEST, id).remove(KEY_FAILURE).apply()
        }.onFailure {
            prefs.edit().putString(KEY_FAILURE, Diacritizer.Reason.STORAGE.name).apply()
        }
    }

    /** Size first, then the archive has to open and carry both graphs: a truncated zip is not an install. */
    private fun verify(): Diacritizer.Status {
        val f = file()
        val ok = runCatching {
            if (f.length() != Diacritizer.BYTES) return@runCatching false
            ZipFile(f).use { z ->
                val names = z.entries().asSequence().map { it.name }.toList()
                names.any { it.endsWith("encoder.onnx") } && names.any { it.endsWith("decoder.onnx") }
            }
        }.getOrDefault(false)
        prefs.edit().apply {
            remove(KEY_REQUEST)
            if (ok) putBoolean(KEY_INSTALLED, true) else putString(KEY_FAILURE, Diacritizer.Reason.BAD_FILE.name)
        }.apply()
        return if (ok) Diacritizer.onComplete(Diacritizer.onTap(Diacritizer.Status()), verified = true)
        else Diacritizer.onFailure(Diacritizer.Status(), Diacritizer.Reason.BAD_FILE)
    }

    private companion object {
        const val KEY_REQUEST = "request"
        const val KEY_INSTALLED = "installed"
        const val KEY_FAILURE = "failure"
    }
}

package com.iamahmedgamal.reader.player

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import java.io.File

/** The only network operation is downloading a pinned static model after a user request.
 * Status and full verification are always called off the UI thread. */
class SupertonicDownload(private val context: Context) {
    enum class Phase { ABSENT, DOWNLOADING, INSTALLED, FAILED }
    data class State(val phase: Phase, val done: Long = 0L)
    private val prefs = context.getSharedPreferences("supertonic_pack", Context.MODE_PRIVATE)
    private val manager get() = context.getSystemService(DownloadManager::class.java)
    private fun archive() = File(requireNotNull(context.getExternalFilesDir(null)), "voicepacks/" + SupertonicPack.ID + ".tar.bz2")
    fun status(): State = synchronized(lock) {
        if (SupertonicEngine.installed(context)) return@synchronized State(Phase.INSTALLED, SupertonicPack.BYTES)
        val id = prefs.getLong("request", -1L)
        if (id < 0) return@synchronized State(if (prefs.getBoolean("failed", false)) Phase.FAILED else Phase.ABSENT)
        runCatching {
            manager.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
                if (!cursor.moveToFirst()) return@use fail(id)
                val done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                when (cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val target = archive()
                        SupertonicPack.install(target, File(context.filesDir, "voicepacks"))
                        prefs.edit().remove("request").remove("failed").apply()
                        manager.remove(id)
                        target.delete()
                        State(Phase.INSTALLED, SupertonicPack.BYTES)
                    }
                    DownloadManager.STATUS_FAILED -> fail(id)
                    else -> State(Phase.DOWNLOADING, done.coerceIn(0L, SupertonicPack.BYTES))
                }
            } ?: fail(id)
        }.getOrElse { fail(id) }
    }
    /** Requires explicit acknowledgement of displayed terms. Downloading over metered/roaming is off. */
    fun start(accepted: Boolean): State = synchronized(lock) {
        if (!accepted) return@synchronized State(Phase.ABSENT)
        when (val current = status()) {
            State(Phase.INSTALLED, SupertonicPack.BYTES) -> return@synchronized current
            else -> if (current.phase == Phase.DOWNLOADING) return@synchronized current
        }
        runCatching {
            val target = archive()
            target.parentFile?.mkdirs()
            require(context.filesDir.usableSpace >= 300_000_000L)
            target.delete()
            val request = DownloadManager.Request(Uri.parse(SupertonicPack.URL))
                .setTitle("Rawi voice model")
                .setAllowedOverMetered(false)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(context, null, "voicepacks/" + target.name)
            val id = manager.enqueue(request)
            prefs.edit().putLong("request", id).remove("failed").apply()
            State(Phase.DOWNLOADING)
        }.getOrElse { fail(-1L) }
    }
    fun cancel(): State = synchronized(lock) {
        val id = prefs.getLong("request", -1L)
        if (id >= 0) runCatching { manager.remove(id) }
        runCatching { archive().delete() }
        prefs.edit().remove("request").remove("failed").apply()
        if (SupertonicEngine.installed(context)) State(Phase.INSTALLED, SupertonicPack.BYTES) else State(Phase.ABSENT)
    }
    private fun fail(id: Long): State {
        if (id >= 0) runCatching { manager.remove(id) }
        runCatching { archive().delete() }
        prefs.edit().remove("request").putBoolean("failed", true).apply()
        return State(Phase.FAILED)
    }
    companion object { private val lock = Any() }
}

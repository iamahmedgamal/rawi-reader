package com.iamahmedgamal.reader.player

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * On-demand one-time downloader for the KemeTone Egyptian Arabic ONNX pack (~119.5 MB).
 * Runs ONLY when the user explicitly taps Download; keeps the APK lightweight and verifies every
 * file's exact byte length and SHA-256 checksum atomically via `.part` staging.
 */
object KemeToneDownload {
    enum class Phase { ABSENT, DOWNLOADING, INSTALLED, FAILED }
    data class State(val phase: Phase, val doneBytes: Long = 0L, val totalBytes: Long = KemeTonePack.TOTAL_BYTES, val error: String = "") {
        val fraction: Float get() = if (totalBytes <= 0L) 0f else (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
    }

    val progress = MutableStateFlow(State(Phase.ABSENT))
    private val running = AtomicBoolean(false)

    fun refresh(context: Context): State {
        val st = if (KemeTonePack.installed(KemeToneEngine.dir(context))) {
            State(Phase.INSTALLED, KemeTonePack.TOTAL_BYTES, KemeTonePack.TOTAL_BYTES)
        } else if (running.get()) {
            progress.value
        } else {
            State(Phase.ABSENT, 0L, KemeTonePack.TOTAL_BYTES)
        }
        progress.value = st
        return st
    }

    fun start(context: Context, onInstalled: () -> Unit = {}) {
        val appCtx = context.applicationContext
        val dir = KemeToneEngine.dir(appCtx)
        if (KemeTonePack.installed(dir)) {
            progress.value = State(Phase.INSTALLED, KemeTonePack.TOTAL_BYTES, KemeTonePack.TOTAL_BYTES)
            onInstalled()
            return
        }
        if (!running.compareAndSet(false, true)) return
        progress.value = State(Phase.DOWNLOADING, 0L, KemeTonePack.TOTAL_BYTES)
        Thread {
            try {
                dir.mkdirs()
                var completedBefore = 0L
                for (asset in KemeTonePack.assets) {
                    val target = File(dir, asset.name)
                    if (target.isFile && target.length() == asset.bytes && KemeTonePack.sha256(target) == asset.sha256) {
                        completedBefore += asset.bytes
                        progress.value = State(Phase.DOWNLOADING, completedBefore, KemeTonePack.TOTAL_BYTES)
                        continue
                    }
                    val part = File(dir, asset.name + ".part")
                    val con = (URL(asset.url).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 20_000
                        readTimeout = 60_000
                        instanceFollowRedirects = true
                    }
                    try {
                        val code = con.responseCode
                        check(code in 200..299) { "HTTP $code for ${asset.name}" }
                        val md = MessageDigest.getInstance("SHA-256")
                        var written = 0L
                        con.inputStream.buffered().use { input ->
                            part.outputStream().buffered().use { output ->
                                val buf = ByteArray(65536)
                                while (true) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    output.write(buf, 0, n)
                                    md.update(buf, 0, n)
                                    written += n
                                    progress.value = State(Phase.DOWNLOADING, completedBefore + written, KemeTonePack.TOTAL_BYTES)
                                }
                            }
                        }
                        val digest = md.digest().joinToString("") { "%02x".format(it) }
                        check(written == asset.bytes && digest == asset.sha256) {
                            "Checksum mismatch for ${asset.name}"
                        }
                        check(part.renameTo(target)) { "Could not save ${asset.name}" }
                        completedBefore += asset.bytes
                    } finally {
                        con.disconnect()
                        if (part.exists()) part.delete()
                    }
                }
                progress.value = State(Phase.INSTALLED, KemeTonePack.TOTAL_BYTES, KemeTonePack.TOTAL_BYTES)
                onInstalled()
            } catch (t: Throwable) {
                progress.value = State(Phase.FAILED, 0L, KemeTonePack.TOTAL_BYTES, t.message ?: "download failed")
            } finally {
                running.set(false)
            }
        }.start()
    }
}

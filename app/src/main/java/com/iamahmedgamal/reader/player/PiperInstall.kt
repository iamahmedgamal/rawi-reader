package com.iamahmedgamal.reader.player

import android.content.Context
import java.io.File

/**
 * Puts the voice model where the engine can open it. The model ships inside the APK because there is no
 * server to fetch it from and no account to fetch it with; the first run copies it once into app storage,
 * where onnxruntime can open it by path.
 *
 * Idempotent and cheap after the first run: one existence check when both files are already there.
 */
object PiperInstall {
    fun ensure(ctx: Context): Boolean = runCatching {
        val base = ctx.filesDir
        val model = PiperModel.modelFile(base)
        val config = PiperModel.configFile(base)
        if (model.isFile && model.length() > 0L && config.isFile) return true
        model.parentFile?.mkdirs()
        listOf(PiperModel.MODEL, PiperModel.CONFIG).forEach { name ->
            val out = File(File(base, PiperModel.DIR), name)
            ctx.assets.open("${PiperModel.DIR}/$name").use { input ->
                out.outputStream().use { output -> input.copyTo(output, 1 shl 16) }
            }
        }
        PiperModel.ready(base, true)
    }.getOrDefault(false)
}

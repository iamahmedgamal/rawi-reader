/*
 * CattArchive - the two graphs out of the downloaded zip, once.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * The download lands as one archive carrying an encoder and a decoder; onnxruntime wants two files on
 * disk, so they are taken out once and reused. No Android here: it is a zip and a directory, so the
 * extraction is checked on a host with an archive the test builds rather than discovered on a phone.
 *
 * A file too small to be a graph is not a graph. The check is deliberately crude, because the
 * download's own verification already decided the archive was complete.
 */
package com.iamahmedgamal.reader.voice

import java.io.File
import java.util.zip.ZipFile

object CattArchive {

    const val ENCODER = "encoder.onnx"
    const val DECODER = "decoder.onnx"

    /** Smaller than this and the entry is a placeholder, not a graph. */
    const val MIN_BYTES = 1L shl 20

    /** The two graphs if they are already out and look real, else null. */
    fun present(dir: File): Pair<File, File>? {
        val e = File(dir, ENCODER)
        val d = File(dir, DECODER)
        return if (e.isFile && d.isFile && e.length() > MIN_BYTES && d.length() > MIN_BYTES) e to d else null
    }

    /**
     * Takes the graphs out of [zip] into [dir]. Null when the archive does not carry both or the write
     * fails, and in that case nothing is left behind that could be mistaken for a model.
     */
    fun extract(zip: File, dir: File): Pair<File, File>? {
        present(dir)?.let { return it }
        if (!zip.isFile) return null
        if (!dir.isDirectory && !dir.mkdirs()) return null
        val written = ArrayList<File>(2)
        for (name in listOf(ENCODER, DECODER)) {
            val ok = runCatching {
                ZipFile(zip).use { z ->
                    val entry = z.entries().asSequence().firstOrNull { it.name.endsWith(name) }
                        ?: return null
                    val target = File(dir, name)
                    val part = File(dir, "$name.part")
                    z.getInputStream(entry).use { input ->
                        part.outputStream().use { out -> input.copyTo(out, 1 shl 16) }
                    }
                    if (!part.renameTo(target)) { part.delete(); return null }
                    written.add(target)
                    true
                }
            }.getOrDefault(false)
            if (!ok) { written.forEach { it.delete() }; return null }
        }
        return present(dir)
    }
}

package com.iamahmedgamal.reader.data

import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/** Publish whole files atomically. Never truncate the good copy before the new one is durable. */
internal object BookFiles {
    fun write(target: File, text: String) {
        val dir = target.absoluteFile.parentFile ?: throw IOException("Missing book directory")
        if (!dir.isDirectory && !dir.mkdirs() && !dir.isDirectory) throw IOException("Cannot create book directory")
        val tmp = File.createTempFile(".${target.name}.", ".part", dir)
        try {
            FileOutputStream(tmp).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.fd.sync()
            }
            if (!tmp.renameTo(target)) throw IOException("Cannot save book data")
        } finally { tmp.delete() }
    }
}

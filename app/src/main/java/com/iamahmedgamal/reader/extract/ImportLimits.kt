package com.iamahmedgamal.reader.extract

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipFile

/** Memory/storage limits for user-selected files and external links. Exceeding either cap fails
 * visibly; it never returns a successful, shortened book. */
object ImportLimits {
    const val MAX_TEXT_BYTES = 16L * 1024 * 1024
    const val MAX_TEXT_CHARS = 8_000_000
    const val MAX_ARTICLE_BYTES = 8L * 1024 * 1024
    const val MAX_ZIP_BYTES = 128L * 1024 * 1024
    const val MAX_PDF_BYTES = 1024L * 1024 * 1024
    const val MAX_PDF_PAGES = 20_000
    const val MAX_ENTRY_BYTES = 8L * 1024 * 1024
    const val MAX_EPUB_TEXT_BYTES = 24L * 1024 * 1024
    const val MAX_ZIP_ENTRIES = 20_000
    private const val FREE_RESERVE = 128L * 1024 * 1024

    fun tooLarge(): Nothing = throw ImportException("file too large to read safely")
    fun checkTextLength(chars: Int) { if (chars > MAX_TEXT_CHARS) tooLarge() }
    fun diskLimit(parent: File, max: Long): Long = minOf(max, (parent.usableSpace - FREE_RESERVE).coerceAtLeast(0L))

    /** Enforce the actual bytes read, not the size supplied by the remote server / archive header. */
    fun copy(input: InputStream, output: OutputStream, limit: Long): Long {
        require(limit >= 0)
        val buffer = ByteArray(65536)
        var total = 0L
        while (true) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException("import cancelled")
            val n = input.read(buffer)
            if (n < 0) return total
            if (n == 0) continue
            if (n.toLong() > limit - total) tooLarge()
            output.write(buffer, 0, n)
            total += n
        }
    }

    fun read(input: InputStream, limit: Long): ByteArray =
        ByteArrayOutputStream().use { output -> copy(input, output, limit); output.toByteArray() }

    fun boundedOutput(output: OutputStream, limit: Long): OutputStream = object : OutputStream() {
        var remaining = limit
        override fun write(b: Int) {
            if (remaining < 1L) tooLarge()
            output.write(b); remaining--
        }
        override fun write(b: ByteArray, off: Int, len: Int) {
            if (len.toLong() > remaining) tooLarge()
            output.write(b, off, len); remaining -= len
        }
        override fun flush() = output.flush()
        override fun close() = output.close()
    }

    fun copyFile(input: InputStream, target: File, limit: Long) {
        try { target.outputStream().buffered().use { copy(input, it, limit) } }
        catch (e: Exception) { target.delete(); throw e }
    }
}

/** EpubReader uses only an index and a few text entries; keep that interface lazy to avoid
 * decompressing every image/font/attachment in a supplied EPUB. */
interface EpubFiles {
    val keys: Set<String>
    operator fun get(path: String): ByteArray?
}

/** ZipFile avoids expanding skipped binary entries; index and requested payloads have independent
 * caps. Entries are never written using archive paths. */
class BoundedZip(
    file: File,
    private val entryLimit: Long = ImportLimits.MAX_ENTRY_BYTES,
    private val totalLimit: Long = ImportLimits.MAX_EPUB_TEXT_BYTES,
    countLimit: Int = ImportLimits.MAX_ZIP_ENTRIES,
) : EpubFiles, AutoCloseable {
    private val zip = ZipFile(file)
    private val index = LinkedHashMap<String, java.util.zip.ZipEntry>()
    private val seen = HashMap<String, ByteArray>()
    private var total = 0L
    init {
        try {
            var count = 0
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val e = entries.nextElement()
                if (++count > countLimit) ImportLimits.tooLarge()
                if (!e.isDirectory) {
                    if (index.put(e.name, e) != null) throw ImportException("archive has duplicate files")
                }
            }
        } catch (e: Exception) { zip.close(); throw e }
    }
    override val keys: Set<String> get() = index.keys
    override fun get(path: String): ByteArray? {
        seen[path]?.let { return it }
        val e = index[path] ?: return null
        val allowance = minOf(entryLimit, totalLimit - total)
        if (allowance < 0L || e.size > allowance) ImportLimits.tooLarge()
        val data = zip.getInputStream(e).use { ImportLimits.read(it, allowance) }
        total += data.size
        seen[path] = data
        return data
    }
    override fun close() { zip.close() }
}

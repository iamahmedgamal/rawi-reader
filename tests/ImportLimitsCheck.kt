import com.iamahmedgamal.reader.extract.*
import java.io.ByteArrayInputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

fun main() {
    var n = 0
    fun checkCase(ok: Boolean) { check(ok); n++ }
    fun failsLimit(block: () -> Unit) = runCatching(block).exceptionOrNull()?.let {
        ImportReason.of(it) == ImportReason.TOO_LARGE
    } == true
    checkCase(ImportLimits.read(ByteArrayInputStream(ByteArray(16)), 16).size == 16)
    checkCase(failsLimit { ImportLimits.read(ByteArrayInputStream(ByteArray(17)), 16) })
    checkCase(failsLimit { ImportLimits.checkTextLength(ImportLimits.MAX_TEXT_CHARS + 1) })
    val output = java.io.ByteArrayOutputStream()
    ImportLimits.boundedOutput(output, 4).use { bounded ->
        bounded.write(byteArrayOf(1, 2, 3, 4))
        checkCase(failsLimit { bounded.write(5) } && output.size() == 4)
    }
    val root = java.nio.file.Files.createTempDirectory("rawi-import-limit").toFile()
    try {
        val target = File(root, "partial")
        checkCase(failsLimit { ImportLimits.copyFile(ByteArrayInputStream(ByteArray(17)), target, 16) } && !target.exists())
        val file = File(root, "sample.epub")
        ZipOutputStream(file.outputStream()).use { zip ->
            for ((name, count) in listOf("a.xhtml" to 10, "b.xhtml" to 10, "cover.png" to 50000)) {
                zip.putNextEntry(ZipEntry(name)); zip.write(ByteArray(count)); zip.closeEntry()
            }
        }
        BoundedZip(file, entryLimit = 16, totalLimit = 16).use { zip ->
            checkCase("cover.png" in zip.keys)
            checkCase(zip["missing"] == null)
            checkCase(zip["a.xhtml"]!!.size == 10) // skipped image was never decompressed
            checkCase(zip["a.xhtml"]!!.size == 10) // repeated read does not exhaust cumulative budget
            checkCase(failsLimit { zip["b.xhtml"] })
        }
        BoundedZip(file, entryLimit = 16).use { zip -> checkCase(failsLimit { zip["cover.png"] }) }
        checkCase(failsLimit { BoundedZip(file, countLimit = 2).close() })
        checkCase(ImportReason.of(ImportException("archive has duplicate files")) == ImportReason.UNSUPPORTED)
        val corrupted = File(root, "bad.zip").apply { writeText("not a ZIP") }
        checkCase(runCatching { BoundedZip(corrupted).close() }.exceptionOrNull()?.let(ImportReason::of) == ImportReason.UNSUPPORTED)
    } finally { root.deleteRecursively() }
    println("$n checks, 0 failed")
}

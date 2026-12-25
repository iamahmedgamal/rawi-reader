package com.iamahmedgamal.reader.player

import java.io.File
import java.security.MessageDigest
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/** Pinned upstream model. No user document is involved in this static, optional asset transfer. */
object SupertonicPack {
    const val ID = "supertonic3-int8-20260511"
    const val PREFIX = "sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
    const val URL = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/$PREFIX.tar.bz2"
    const val BYTES = 128774318L
    const val SHA = "82fa96f91c4ef8abaae3a14a3f4153facf88bed821d1f7331cec2700f432c427"
    data class Asset(val bytes: Long, val sha: String)
    val assets = linkedMapOf(
        "duration_predictor.int8.onnx" to Asset(3700147, "c3eb91414d5ff8a7a239b7fe9e34e7e2bf8a8140d8375ffb14718b1c639325db"),
        "text_encoder.int8.onnx" to Asset(36416150, "c7befd5ea8c3119769e8a6c1486c4edc6a3bc8365c67621c881bbb774b9902ff"),
        "tts.json" to Asset(8253, "42078d3aef1cd43ab43021f3c54f47d2d75ceb4e75f627f118890128b06a0d09"),
        "unicode_indexer.bin" to Asset(262144, "8402ca48e5189a8950138580b0fff64db6f072f24ac07cd54ba8b2fbb9883b30"),
        "vector_estimator.int8.onnx" to Asset(78400833, "20cd86fa5c6effedfda0e7cffe5b0569ca401c440a0c3a1d72bf39286c0db3fd"),
        "vocoder.int8.onnx" to Asset(25991073, "e923d60f53f95eb1ce235f1dc33ec56d9c057823c96fa6f8acf98f32b0da6152"),
        "voice.bin" to Asset(517168, "67d5209b0ee8ce6c74105ffbe12fe6a7628aea3b4ba2fcb308a4a67938a93ce8")
    )
    private const val MARKER = "complete.sha256"
    fun sha256(f: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        f.inputStream().buffered().use { input ->
            val buf = ByteArray(65536)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
    fun verifyArchive(file: File) = file.isFile && file.length() == BYTES && sha256(file) == SHA
    fun installed(dir: File, deep: Boolean = false): Boolean = runCatching {
        File(dir, MARKER).readText() == SHA && assets.all { (name, spec) ->
            val f = File(dir, name)
            f.isFile && f.length() == spec.bytes && (!deep || sha256(f) == spec.sha)
        }
    }.getOrDefault(false)
    /** Only seven explicitly named regular files from the pinned archive are materialized.
     * Never use an archive-supplied filesystem path; no links, duplicates, extra payloads or partial installs. */
    fun install(archive: File, root: File): File {
        require(verifyArchive(archive)) { "Asset digest mismatch" }
        root.mkdirs()
        val destination = File(root, ID)
        if (installed(destination, deep = true)) return destination
        val staging = File.createTempFile("voice-part-", ".stage", root)
        require(staging.delete() && staging.mkdir())
        val found = mutableSetOf<String>()
        try {
            TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
                while (true) {
                    val entry = tar.nextTarEntry ?: break
                    if (entry.isDirectory && entry.name.trimEnd('/') == PREFIX) continue
                    val name = entry.name.removePrefix("$PREFIX/")
                    require(entry.name == "$PREFIX/$name" && entry.isFile && !entry.isSymbolicLink && !entry.isLink)
                    if (name == "README.md" || name == "LICENSE") {
                        require(entry.size in 0..262144)
                        continue
                    }
                    val spec = assets[name] ?: error("Unexpected pack entry")
                    require(found.add(name) && entry.size == spec.bytes)
                    val target = File(staging, name)
                    target.outputStream().buffered().use { output ->
                        val buf = ByteArray(65536)
                        var count = 0L
                        while (true) {
                            val n = tar.read(buf)
                            if (n < 0) break
                            count += n
                            require(count <= spec.bytes)
                            output.write(buf, 0, n)
                        }
                        require(count == spec.bytes)
                    }
                    require(sha256(target) == spec.sha)
                }
            }
            require(found == assets.keys)
            File(staging, MARKER).writeText(SHA)
            require(installed(staging, deep = true))
            if (destination.exists()) {
                // Only app-owned, corrupt pack directory; never a document or a user-selected path.
                require(destination.deleteRecursively())
            }
            require(staging.renameTo(destination))
            return destination
        } finally {
            staging.deleteRecursively()
        }
    }
}

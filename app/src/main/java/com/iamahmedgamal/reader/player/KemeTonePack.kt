package com.iamahmedgamal.reader.player

import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/**
 * On-demand Egyptian Arabic neural voice pack specification for KemeTone (Rabe3/kemetone, Apache-2.0,
 * quantized ONNX via ramy-ai-voice-7k3q/kemetone-onnx).
 *
 * Downloaded ONCE on demand with explicit user consent (~119.5 MB) into app-internal storage so the
 * APK remains lightweight. Every file is verified against its exact byte size and SHA-256 digest.
 */
object KemeTonePack {
    const val ID = "kemetone-onnx-v1"
    const val SAMPLE_RATE = 24000
    const val BASE_URL = "https://huggingface.co/ramy-ai-voice-7k3q/kemetone-onnx/resolve/main/"
    const val SIZE_LABEL = "120 MB"

    data class Asset(val name: String, val bytes: Long, val sha256: String) {
        val url: String get() = BASE_URL + name
    }

    val assets: List<Asset> = listOf(
        Asset("config.json", 3_514L, "97db078153515a6903c4043bbaefaed2e664ffedfd6109587000f2919f078ea1"),
        Asset("voice.npy", 522_368L, "36e3c1e7a44ae301115b57d4871bac9e61cf9fb15cc79aab87d631b9805f98c4"),
        Asset("dec_gen_q.onnx", 29_169_973L, "fd0cada3716a34db9d976fc02bb4d1dd752d392a35d2dc6a346cc16d991a54a2"),
        Asset("dec_head_q.onnx", 33_774_356L, "459d8addb0ca71c12a2265904b303a12c9f41dd2f66cc50e593404d8ae5934a"),
        Asset("encoder_qdq.onnx", 61_873_845L, "8bd6ae468641b974210e969914b8c029f1c96cfe2b2e33ef0540d516c6faf0e7"),
    )

    val TOTAL_BYTES: Long = assets.sumOf { it.bytes }

    fun installed(dir: File, deep: Boolean = false): Boolean =
        assets.all { a ->
            val f = File(dir, a.name)
            f.isFile && f.length() == a.bytes && (!deep || sha256(f) == a.sha256)
        }

    fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buf = ByteArray(65536)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Parses a little-endian float32 NumPy `.npy` file (v1.0 or v2.0) into a flat FloatArray
     * without external dependencies. KemeTone's `voice.npy` has shape (510, 1, 256) = 130,560 floats.
     */
    fun parseNpyFloat32(bytes: ByteArray): FloatArray {
        require(bytes.size >= 10 && bytes[0] == 0x93.toByte() && bytes[1] == 'N'.code.toByte() &&
            bytes[2] == 'U'.code.toByte() && bytes[3] == 'M'.code.toByte() &&
            bytes[4] == 'P'.code.toByte() && bytes[5] == 'Y'.code.toByte()) {
            "Invalid NPY magic header"
        }
        val major = bytes[6].toInt() and 0xFF
        val headerLen = if (major == 1) {
            ((bytes[8].toInt() and 0xFF) or ((bytes[9].toInt() and 0xFF) shl 8))
        } else {
            ByteBuffer.wrap(bytes, 8, 4).order(ByteOrder.LITTLE_ENDIAN).int
        }
        val dataOffset = (if (major == 1) 10 else 12) + headerLen
        require(dataOffset in 10 until bytes.size && (bytes.size - dataOffset) % 4 == 0) {
            "Invalid NPY payload size"
        }
        val count = (bytes.size - dataOffset) / 4
        val out = FloatArray(count)
        ByteBuffer.wrap(bytes, dataOffset, bytes.size - dataOffset)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asFloatBuffer()
            .get(out)
        return out
    }
}

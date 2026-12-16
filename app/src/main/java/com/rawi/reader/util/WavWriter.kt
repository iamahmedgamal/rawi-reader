package com.rawi.reader.util

import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Writes 16-bit PCM mono samples as a .wav file (used by Piper/Audar). */
object WavWriter {

    fun write(file: File, samples: FloatArray, sampleRate: Int) {
        val bytes = ByteArray(samples.size * 2)
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (s in samples) {
            val v = (s.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()
            buf.putShort(v)
        }
        FileOutputStream(file).use { out ->
            // RIFF header, 16-bit PCM mono
            fun writeString(s: String) = out.write(s.toByteArray(Charsets.US_ASCII))
            fun writeInt(v: Int) = out.write(
                ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(v).array()
            )
            fun writeShort(v: Short) = out.write(
                ByteBuffer.allocate(2).order(ByteOrder.LITTLE_ENDIAN).putShort(v).array()
            )
            val dataSize = bytes.size
            writeString("RIFF"); writeInt(36 + dataSize); writeString("WAVE")
            writeString("fmt "); writeInt(16); writeShort(1)
            writeShort(1); writeInt(sampleRate)
            writeInt(sampleRate * 2); writeShort(2); writeShort(16)
            writeString("data"); writeInt(dataSize)
            out.write(bytes)
        }
    }
}

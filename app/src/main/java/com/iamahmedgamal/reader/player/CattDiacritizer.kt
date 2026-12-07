/*
 * CattDiacritizer - the optional harakat model actually running, on the phone.
 * Copyright 2026 Ahmed Gamal. Licensed under the Apache License, Version 2.0.
 *
 * Two ONNX graphs from the CATT release: an encoder that reads the letter sequence once, and a
 * decoder run one step per letter, taking the highest-scoring tag each time. That loop is the cost -
 * about one decoder run per character - which is why the model is an optional download and why the
 * pieces are kept small.
 *
 * Nothing here touches the network or the Android framework: the two files are handed in, so this
 * same class runs on a host against the same graphs the phone gets. That is the only way to know the
 * port is faithful before a phone sees it.
 *
 * Failure is never the reader's problem: [diacritize] falls back to the text it was given, and the
 * caller keeps reading with the rules.
 */
package com.iamahmedgamal.reader.player

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import com.iamahmedgamal.reader.voice.CattArchive
import com.iamahmedgamal.reader.voice.CattChunker
import com.iamahmedgamal.reader.voice.CattTokenizer
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

class CattDiacritizer(
    encoder: File,
    decoder: File,
    threads: Int = 2,
) : AutoCloseable {

    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()
    private val encoderSession: OrtSession
    private val decoderSession: OrtSession

    init {
        val opts = OrtSession.SessionOptions()
        runCatching { opts.setIntraOpNumThreads(threads) }
        encoderSession = env.createSession(encoder.absolutePath, opts)
        decoderSession = env.createSession(decoder.absolutePath, opts)
    }

    /**
     * The same words in the same order, with harakat where the model puts them. Punctuation and
     * digits do not survive the model's own normalisation, so this is speech text, not page text.
     */
    fun diacritize(text: String): String {
        val pieces = CattChunker.chunks(text)
        if (pieces.isEmpty()) return text
        val sb = StringBuilder(text.length + text.length / 2)
        for (piece in pieces) {
            val cleaned = CattTokenizer.clean(piece)
            if (cleaned.isEmpty()) continue
            val out = runCatching { onePiece(cleaned) }.getOrNull() ?: cleaned
            if (sb.isNotEmpty()) sb.append(' ')
            sb.append(out)
        }
        return if (sb.isEmpty()) text else sb.toString()
    }

    private fun onePiece(cleaned: String): String {
        val ids = CattTokenizer.inputIds(cleaned)
        if (ids.size <= 2) return cleaned
        val len = ids.size
        val encoded = runEncoder(ids, len)
        var target = LongArray(1) { CattTokenizer.BOS }
        val spaceId = CattTokenizer.noTashkeelId()
        for (step in 0 until len - 1) {
            val next = runDecoderStep(target, encoded, len)
            val grown = target.copyOf(target.size + 1)
            grown[target.size] = next
            // the decoder never puts a haraka on a space, and neither may we
            for (i in grown.indices) if (ids[i] == CattTokenizer.SPACE_LETTER) grown[i] = spaceId
            target = grown
        }
        return CattTokenizer.decode(ids, target)
    }

    /** The whole piece in one pass: shape [1, len, 512] back as a flat array. */
    private fun runEncoder(ids: LongArray, len: Int): FloatArray {
        val src = OnnxTensor.createTensor(env, LongBuffer.wrap(ids), longArrayOf(1L, len.toLong()))
        val mask = maskTensor(len, len, lowerTriangular = false)
        val result = try {
            encoderSession.run(mapOf("src" to src, "src_mask" to mask))
        } finally {
            src.close()
            mask.close()
        }
        return result.use { r ->
            @Suppress("UNCHECKED_CAST")
            val rows = r.get(0).value as Array<Array<FloatArray>>
            val flat = FloatArray(len * 512)
            var k = 0
            for (row in rows[0]) for (x in row) flat[k++] = x
            flat
        }
    }

    /** One decoder step: the tag for the last position, given everything chosen so far. */
    private fun runDecoderStep(target: LongArray, encoded: FloatArray, srcLen: Int): Long {
        val t = target.size
        val trg = OnnxTensor.createTensor(env, LongBuffer.wrap(target), longArrayOf(1L, t.toLong()))
        val enc = OnnxTensor.createTensor(env, FloatBuffer.wrap(encoded), longArrayOf(1L, srcLen.toLong(), 512L))
        val trgMask = maskTensor(t, t, lowerTriangular = true)
        val srcTrgMask = maskTensor(t, srcLen, lowerTriangular = false)
        val result = try {
            decoderSession.run(
                mapOf("trg" to trg, "enc_src" to enc, "trg_mask" to trgMask, "src_trg_mask" to srcTrgMask),
            )
        } finally {
            trg.close()
            enc.close()
            trgMask.close()
            srcTrgMask.close()
        }
        return result.use { r ->
            @Suppress("UNCHECKED_CAST")
            val rows = r.get(0).value as Array<Array<FloatArray>>
            val row = rows[0][t - 1]
            var best = 0
            for (i in row.indices) if (row[i] > row[best]) best = i
            best.toLong()
        }
    }

    /** A boolean mask tensor of shape [1, 1, rows, cols]; the graphs take these as real bools. */
    private fun maskTensor(rows: Int, cols: Int, lowerTriangular: Boolean): OnnxTensor {
        val data = Array(1) { Array(1) { Array(rows) { r -> BooleanArray(cols) { c -> !lowerTriangular || c <= r } } } }
        return OnnxTensor.createTensor(env, data)
    }

    override fun close() {
        runCatching { encoderSession.close() }
        runCatching { decoderSession.close() }
    }

    companion object {
        /**
         * The model out of the downloaded archive, or null. Never throws and never half-loads: a
         * caller that gets null keeps reading with the rules, which is the whole failure rule.
         */
        fun open(zip: File, dir: File, threads: Int = 2): CattDiacritizer? = runCatching {
            val graphs = CattArchive.present(dir) ?: CattArchive.extract(zip, dir) ?: return null
            CattDiacritizer(graphs.first, graphs.second, threads)
        }.getOrNull()
    }
}

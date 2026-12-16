/*
 * EdgeToken.kt — Sec-MS-GEC token for Microsoft Edge's online read-aloud service.
 *
 * Copyright (C) the edge-tts authors.
 *
 * This file is free software: you can redistribute it and/or modify it under the
 * terms of the GNU General Public License as published by the Free Software
 * Foundation, either version 3 of the License, or (at your option) any later
 * version. It is distributed in the hope that it will be useful, but WITHOUT ANY
 * WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A
 * PARTICULAR PURPOSE. See the GNU General Public License for more details:
 * https://www.gnu.org/licenses/gpl-3.0.html
 *
 * The algorithm here reproduces the one used by the edge-tts project
 * (https://github.com/rany2/edge-tts, file edge_tts/drm.py, GPL-3.0) so that the
 * token this app sends is the one the service accepts. It is deliberately kept in
 * this single file behind [EdgeTokenProvider]: nothing else in the app knows how a
 * token is built, so replacing it (Azure Speech with a key, or an offline voice)
 * touches this file and one wiring line only.
 *
 * Everything else in this repository is independent of this file's licence: no
 * other source file includes or copies any part of it.
 */

package com.rawi.reader.tts

/** Builds the Sec-MS-GEC value sent with every Edge read-aloud connection. */
interface EdgeTokenProvider {
    /** Token for [unixSeconds], in the form the service expects. */
    fun secMsGec(unixSeconds: Long): String

    /** The Sec-MS-GEC-Version that matches the token format this provider emits. */
    val version: String
}

/**
 * Token v2: "<16 hex>-<64 hex>", where the 64 hex is the SHA-256 variant above and the
 * 16 hex is the CS64 digest, both over the Windows file time rounded down to five
 * minutes followed by the public trusted client token.
 */
object EdgeToken : EdgeTokenProvider {

    const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"

    override val version: String = "2-143.0.3650.75"

    private const val MASK = 0xFFFFFFFFL
    private const val WIN_EPOCH_SECONDS = 11_644_473_600L
    private const val FIVE_MINUTES = 300L
    private const val TICKS_PER_SECOND = 10_000_000L
    private const val ADJUSTMENT = 0xC9DC06A7L
    private const val SIGMA0_ADJUSTMENT = 0x059C0B80L
    private const val SIGMA1_ADJUSTMENT = 0x000B92C0L
    private const val CS64_FACTOR = 0x82893933L
    private const val CS64_ADJUSTMENT0 = 0xF2F90B1AL
    private const val CS64_ADJUSTMENT1 = 0x0B1A0000L

    private val IV = longArrayOf(
        0x6A09E667, 0xBB67AE85, 0x3C6EF372, 0xA54FF53A, 0x510E527F, 0x9B05688C, 0x1F83D9AB, 0x5BE0CD19,
    )

    private val STATE = longArrayOf(
        0xFD9FBEA2, 0x91243CE7, 0xBE499094, 0xCD2E1E0A, 0x6C006F49, 0x04BD35AB, 0xFEB0A7E4, 0x03EFFBD2,
    )

    private val SCHEDULE = longArrayOf(
        0xEB24BF9E, 0x1558691F, 0xA0C09EE2, 0x0CFA32BA, 0xA622EE8C, 0xD1DD9491, 0xC0DD25A0, 0xF9E70AB6,
        0xF0C31573, 0x7058CE4E, 0x7188E606, 0x00E5AB33, 0xD258B060, 0x72766564,
    )

    private val ROUND_CONSTANTS = longArrayOf(
        0x428A2F98, 0x71374491, 0xB5C0FBCF, 0xE9B5DBA5, 0x3956C25B, 0x59F111F1, 0x923F82A4, 0xAB1C5ED5,
        0xD807AA98, 0x12835B01, 0x243185BE, 0x550C7DC3, 0x72BE5D74, 0x80DEB1FE, 0x9BDC06A7, 0xC19BF174,
        0xE49B69C1, 0xEFBE4786, 0x0FC19DC6, 0x240CA1CC, 0x2DE92C6F, 0x4A7484AA, 0x5CB0A9DC, 0x76F988DA,
        0x983E5152, 0xA831C66D, 0xB00327C8, 0xBF597FC7, 0xC6E00BF3, 0xD5A79147, 0x06CA6351, 0x14292967,
        0x27B70A85, 0x2E1B2138, 0x4D2C6DFC, 0x53380D13, 0x650A7354, 0x766A0ABB, 0x81C2C92E, 0x92722C85,
        0xA2BFE8A1, 0xA81A664B, 0xC24B8B70, 0xC76C51A3, 0xD192E819, 0xD6990624, 0xF40E3585, 0x106AA070,
        0x19A4C116, 0x1E376C08, 0x2748774C, 0x34B0BCB5, 0x391C0CB3, 0x4ED8AA4A, 0x5B9CCA4F, 0x682E6FF3,
        0x748F82EE, 0x78A5636F, 0x84C87814, 0x8CC70208, 0x90BEFFFA, 0xA4506CEB, 0xBEF9A3F7, 0xC67178F2,
    )

    private val BLOCK_CONSTANTS = longArrayOf(
        0x428A2F98, 0x71374491, 0xB5C0FBCF, 0xE9B5DBA5, 0x3956C25B, 0x59F111F1, 0x923F82A4, 0xAB1C5ED5,
        0xD807AA98, 0x12835B01, 0x243185BE, 0x550C7DC3, 0x72BE5D74, 0x80DEB1FE, 0xC9DC06A7, 0xC19BF174,
        0xE49B69C1, 0xEFBE4786, 0x0FC19DC6, 0x240CA1CC, 0x2DE92C6F, 0x4A7484AA, 0x5CB0A9DC, 0x76F988DA,
        0x983E5152, 0xA831C66D, 0xB00327C8, 0xBF597FC7, 0xC6E00BF3, 0xD5A79147, 0x06CA6351, 0x14292967,
        0x27B70A85, 0x2E1B2138, 0x4D2C6DFC, 0x53380D13, 0x650A7354, 0x766A0ABB, 0x81C2C92E, 0x92722C85,
        0xA2BFE8A1, 0xA81A664B, 0xC24B8B70, 0xC76C51A3, 0xD192E819, 0xD6990624, 0xF40E3585, 0x106AA070,
        0x19A4C116, 0x1E376C08, 0x2748774C, 0x34B0BCB5, 0x391C0CB3, 0x4ED8AA4A, 0x5B9CCA4F, 0x682E6FF3,
        0x748F82EE, 0x78A5636F, 0x84C87814, 0x8CC70208, 0x90BEFFFA, 0xA4506CEB, 0xBEF9A3F7, 0xC67178F2,
    )

    private val CS64_COEFFICIENTS_A = longArrayOf(
        0xE82E91B1L, 0x44DE24C6L, 0x3BEB65BCL, 0xC89C5933L,
        0x8D1EC211L, 0x314EF5D5L, 0xE92491B1L, 0xF0A5B9D5L,
        0x06064CF3L, 0xDA79FA60L, 0xBED20560L, 0x89F9C9F8L,
        0x35FA38C6L, 0xCB49E3C6L,
    )

    private val CS64_COEFFICIENTS_B = longArrayOf(
        0xB32700D0L, 0x88DFF51DL, 0x29514038L, 0xB328CBDFL,
        0xD405B4D5L, 0x26E55F3CL, 0x607801C6L, 0x82B2C1FBL,
        0xFA51A3DAL, 0x207CC464L, 0x3C3C74F3L, 0xD2D14B61L,
        0xBB04A2C1L, 0xC5626167L,
    )

    override fun secMsGec(unixSeconds: Long): String {
        var ticks = unixSeconds + WIN_EPOCH_SECONDS
        ticks -= ticks % FIVE_MINUTES
        ticks *= TICKS_PER_SECOND
        val data = "$ticks$TRUSTED_CLIENT_TOKEN".toByteArray(Charsets.US_ASCII)
        val digest = sha256Digest(data)
        val cs64 = cs64Digest(data, digest)
        return leHex(cs64[0]) + leHex(cs64[1]) + "-" + digest.joinToString("") { "%02X".format(it) }
    }

    private fun leHex(value: Long): String {
        val sb = StringBuilder(8)
        for (shift in 0..24 step 8) sb.append("%02X".format((value ushr shift) and 0xFF))
        return sb.toString()
    }

    private fun rol16(value: Long): Long {
        val v = value and MASK
        return ((v shl 16) or (v ushr 16)) and MASK
    }

    private fun rotr(x: Long, n: Int): Long = ((x ushr n) or (x shl (32 - n))) and MASK

    private fun sigma0(x: Long): Long = rotr(x, 7) xor rotr(x, 18) xor (x ushr 3)

    private fun sigma1(x: Long): Long = rotr(x, 17) xor rotr(x, 19) xor (x ushr 10)

    private fun rounds(state: LongArray, words: LongArray, k: LongArray, first: Int): LongArray {
        var a = state[0]; var b = state[1]; var c = state[2]; var d = state[3]
        var e = state[4]; var f = state[5]; var g = state[6]; var h = state[7]
        for (i in first until 64) {
            val t1 = (h + (rotr(e, 6) xor rotr(e, 11) xor rotr(e, 25)) +
                ((e and f) xor (e.inv() and MASK and g)) + k[i] + words[i]) and MASK
            val t2 = ((rotr(a, 2) xor rotr(a, 13) xor rotr(a, 22)) +
                ((a and b) xor (a and c) xor (b and c))) and MASK
            h = g; g = f; f = e; e = (d + t1) and MASK
            d = c; c = b; b = a; a = (t1 + t2) and MASK
        }
        return longArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun expand(words: LongArray, first: Int) {
        for (i in first until 64) {
            words[i] = (sigma1(words[i - 2]) + words[i - 7] + sigma0(words[i - 15]) +
                words[i - 16]) and MASK
        }
    }

    private fun beWord(bytes: ByteArray, offset: Int): Long {
        var v = 0L
        for (i in 0 until 4) v = (v shl 8) or (bytes[offset + i].toLong() and 0xFF)
        return v
    }

    /** SHA-256 whose first block is seeded from the first seven bytes of [data]. */
    private fun sha256Digest(data: ByteArray): ByteArray {
        require(data.size >= 7) { "token input must be at least seven bytes" }
        val words = LongArray(64)
        for (i in 0 until 14) words[i] = SCHEDULE[i]
        words[14] = ((data[0].toLong() and 0xFF) shl 16) or
            ((data[1].toLong() and 0xFF) shl 8) or (data[2].toLong() and 0xFF)
        words[15] = beWord(data, 3)
        for (i in 16..29) {
            var v = SCHEDULE[i - 16]
            if (i - 2 >= 14) {
                v += if (i == 16) sigma1(words[i - 2]) xor SIGMA1_ADJUSTMENT else sigma1(words[i - 2])
            }
            if (i - 7 >= 14) v += words[i - 7]
            if (i - 15 >= 14) {
                v += if (i == 29) sigma0(words[i - 15]) xor SIGMA0_ADJUSTMENT else sigma0(words[i - 15])
            }
            words[i] = v and MASK
        }
        words[30] = (sigma1(words[28]) + words[23] + sigma0(words[15]) + words[14] +
            ADJUSTMENT - ROUND_CONSTANTS[14]) and MASK
        expand(words, 31)

        var state = LongArray(8)
        val working = rounds(STATE, words, BLOCK_CONSTANTS, 14)
        for (i in 0 until 8) state[i] = (IV[i] + working[i]) and MASK

        val length = 57 + data.size
        val padZeros = ((55 - length) % 64 + 64) % 64
        val tail = ByteArray(data.size - 7 + 1 + padZeros + 8)
        data.copyInto(tail, 0, 7, data.size)
        tail[data.size - 7] = 0x80.toByte()
        var bits = length.toLong() * 8
        for (i in 0 until 8) {
            tail[tail.size - 1 - i] = (bits and 0xFF).toByte()
            bits = bits ushr 8
        }
        var offset = 0
        while (offset < tail.size) {
            for (i in 0 until 16) words[i] = beWord(tail, offset + i * 4)
            expand(words, 16)
            val w = rounds(state, words, ROUND_CONSTANTS, 0)
            for (i in 0 until 8) state[i] = (state[i] + w[i]) and MASK
            offset += 64
        }

        val out = ByteArray(32)
        for (i in 0 until 8) {
            out[i * 4] = ((state[i] ushr 24) and 0xFF).toByte()
            out[i * 4 + 1] = ((state[i] ushr 16) and 0xFF).toByte()
            out[i * 4 + 2] = ((state[i] ushr 8) and 0xFF).toByte()
            out[i * 4 + 3] = (state[i] and 0xFF).toByte()
        }
        return out
    }

    private fun wordsLe4Even(bytes: ByteArray): LongArray {
        val n = (bytes.size + 3) / 4
        val out = LongArray(if (n % 2 == 1) n + 1 else n)
        for (i in 0 until n) {
            var v = 0L
            for (b in 0 until 4) {
                val index = i * 4 + b
                val byte = if (index < bytes.size) bytes[index].toLong() and 0xFF else 0L
                v = v or (byte shl (8 * b))
            }
            out[i] = v
        }
        return out
    }

    private fun cs64Digest(data: ByteArray, digest: ByteArray): LongArray {
        val keyA = (digest[0].toLong() and 0xFF) or ((digest[1].toLong() and 0xFF) shl 8) or
            ((digest[2].toLong() and 0xFF) shl 16) or ((digest[3].toLong() and 0xFF) shl 24) or 1L
        val keyB = (digest[4].toLong() and 0xFF) or ((digest[5].toLong() and 0xFF) shl 8) or
            ((digest[6].toLong() and 0xFF) shl 16) or ((digest[7].toLong() and 0xFF) shl 24) or 1L
        val factors = longArrayOf((keyA * CS64_FACTOR) and MASK, (keyB * CS64_FACTOR) and MASK)

        val count = CS64_COEFFICIENTS_A.size
        val prefixed = ByteArray(data.size + 1)
        data.copyInto(prefixed, 1)
        val words = wordsLe4Even(prefixed)
        val total = count + words.size
        val terms = LongArray(total)
        val offsets = LongArray(total)
        for (i in 0 until count) {
            terms[i] = (CS64_COEFFICIENTS_A[i] * factors[i % 2]) and MASK
            offsets[i] = CS64_COEFFICIENTS_B[i]
        }
        for ((index, word) in words.withIndex()) {
            val slot = count + index
            var term = (word * (if (index % 2 == 0) keyA else keyB)) and MASK
            var offset = (rol16(word) * (if (index % 2 == 0) 0xEF0569FBL else 0xC31713DBL)) and MASK
            if (index == 0) {
                term = (term + CS64_ADJUSTMENT0 * factors[0]) and MASK
                offset = (offset + CS64_ADJUSTMENT1) and MASK
            }
            terms[slot] = term
            offsets[slot] = offset
        }

        var swapAcc = 0L
        var swapLast = 0L
        var state = 0L
        var acc = 0L
        var i = 0
        while (i < total) {
            val x = terms[i]
            val y = terms[i + 1]
            var t = rol16((offsets[i] + x) and MASK)
            var q = (t * 0x76F50F34L) and MASK
            swapAcc = (swapAcc + ((rol16(q) * 0xC3EFEA97L + q) and MASK)) and MASK
            t = rol16((offsets[i + 1] + y) and MASK)
            q = (t * 0x1881CE3CL) and MASK
            swapLast = (rol16(q) * 0x35BD1EC9L + q) and MASK
            swapAcc = (swapAcc + swapLast) and MASK

            state = (state * keyA + x) and MASK
            state = (rol16(state) * 0xCF98B111L) and MASK
            state = (rol16(state) * 0x87085B9FL) and MASK
            state = (rol16(state) * 0x12CEB96DL) and MASK
            state = (rol16(state) * 0x257E1D83L) and MASK
            acc = (acc + state) and MASK
            var t2 = (state * keyB + y) and MASK
            t2 = (rol16(t2) * 0xA27416F5L) and MASK
            t2 = (rol16(t2) * 0xD38396FFL) and MASK
            state = (rol16((rol16(t2) * 0x7C932B89L) and MASK) * 0xBFA49F69L) and MASK
            acc = (acc + state) and MASK
            i += 2
        }
        return longArrayOf(swapLast xor state, swapAcc xor acc)
    }
}

package com.iamahmedgamal.reader.player

import java.nio.charset.StandardCharsets
import java.util.Locale

/**
 * The Sec-MS-GEC v2 token the Edge read-aloud endpoint demands before it will open a socket.
 *
 * A faithful port of `drm.py` from edge-tts 7.4.2 (MIT). The endpoint rejects the older v1 token
 * (plain SHA-256 of ticks+client id) with a 403; v2 is "<16 hex>-<64 hex>", a CS64 digest and a
 * SHA-256 whose constant tables are scrambled. Both halves are validated, so both are computed.
 *
 * Everything is a 32-bit word held in a Long masked to 32 bits: the tables are unsigned and Kotlin's
 * Int is signed, and the mixing multiplies words together where only the low 32 bits matter.
 */
internal object EdgeToken {
    private const val MASK = 0xFFFFFFFFL
    private const val WIN_EPOCH = 11644473600L
    private const val TRUSTED_CLIENT_TOKEN = "6A5AA1D4EAFF4E9FB37E23D68491D6F4"

    /** Full token for [unixSeconds]. The endpoint only accepts a 5-minute bucket, so this is stable. */
    fun token(unixSeconds: Double): String {
        var ticks = unixSeconds
        ticks += WIN_EPOCH.toDouble()
        ticks -= ticks % 300.0
        ticks *= 1e9 / 100.0
        val salted = String.format(Locale.ROOT, "%.0f", ticks) + TRUSTED_CLIENT_TOKEN
        val data = salted.toByteArray(StandardCharsets.US_ASCII)
        val digest = sha256Digest(data)
        val cs = cs64Digest(data, digest)
        return hexLe(cs[0]) + hexLe(cs[1]) + "-" + hexBe(digest)
    }

    fun tokenNow(): String = token(System.currentTimeMillis() / 1000.0)

    // ---- SHA-256 with the scrambled tables -------------------------------------------------

    private fun sha256Digest(data: ByteArray): ByteArray {
        require(data.size >= 7) { "token salt must contain at least seven bytes" }
        val length = 57 + data.size
        val body = data.copyOfRange(7, data.size)
        val padLen = ((55 - length) % 64 + 64) % 64
        val padded = ByteArray(body.size + 1 + padLen + 8)
        body.copyInto(padded, 0)
        padded[body.size] = 0x80.toByte()
        val bits = length.toLong() * 8
        for (i in 0 until 8) padded[padded.size - 1 - i] = ((bits ushr (8 * i)) and 0xFF).toByte()

        var state = sha256Init(data.copyOfRange(0, 7))
        var off = 0
        while (off < padded.size) {
            val w = LongArray(64)
            for (i in 0 until 16) {
                var v = 0L
                for (b in 0 until 4) v = (v shl 8) or (padded[off + i * 4 + b].toLong() and 0xFF)
                w[i] = v
            }
            expand(w, 16)
            val working = rounds(state, w, 0, block = false)
            state = LongArray(8) { u(state[it] + working[it]) }
            off += 64
        }
        val out = ByteArray(32)
        for (i in 0 until 8) {
            val v = state[i]
            for (b in 0 until 4) out[i * 4 + b] = ((v ushr (24 - 8 * b)) and 0xFF).toByte()
        }
        return out
    }

    /** The first seven bytes of the salt seed the schedule; rounds start at word 14. */
    private fun sha256Init(first7: ByteArray): LongArray {
        val w = LongArray(64)
        var v = 0L
        for (i in 0 until 3) v = (v shl 8) or (first7[i].toLong() and 0xFF)
        w[14] = v
        v = 0L
        for (i in 3 until 7) v = (v shl 8) or (first7[i].toLong() and 0xFF)
        w[15] = v
        for (index in 16 until 30) {
            var value = T.SHA256_SCHEDULE[index - 16].toLong() and MASK
            value += if (index == 16) sigma1(w[index - 2]) xor T.SIGMA1_ADJ else sigma1(w[index - 2])
            if (index - 7 >= 14) value += w[index - 7]
            if (index - 15 >= 14) value += if (index == 29) sigma0(w[index - 15]) xor T.SIGMA0_ADJ else sigma0(w[index - 15])
            w[index] = u(value)
        }
        w[30] = u(
            sigma1(w[28]) + w[23] + sigma0(w[15]) + w[14] +
                T.SHA256_ADJ + (T.SHA256_ROUND_CONSTANTS[14].toLong() and MASK) * -1L
        )
        expand(w, 31)
        val working = rounds(T.SHA256_STATE.map { it.toLong() and MASK }.toLongArray(), w, 14, block = true)
        return LongArray(8) { u((T.SHA256_INITIAL[it].toLong() and MASK) + working[it]) }
    }

    private fun expand(w: LongArray, from: Int) {
        for (index in from until 64) {
            val x = w[index - 2]
            val y = w[index - 15]
            val s1 = (x ushr 17) xor (x shl 15) xor (x ushr 19) xor (x shl 13) xor (x ushr 10)
            val s0 = (y ushr 7) xor (y shl 25) xor (y ushr 18) xor (y shl 14) xor (y ushr 3)
            w[index] = u(s1 + w[index - 7] + s0 + w[index - 16])
        }
    }

    private fun rounds(state: LongArray, w: LongArray, firstRound: Int, block: Boolean): LongArray {
        val k = if (block) T.SHA256_BLOCK_CONSTANTS else T.SHA256_ROUND_CONSTANTS
        var a = state[0]
        var b = state[1]
        var c = state[2]
        var d = state[3]
        var e = state[4]
        var f = state[5]
        var g = state[6]
        var h = state[7]
        for (i in firstRound until 64) {
            val t1 = u(
                h + (rotr(e, 6) xor rotr(e, 11) xor rotr(e, 25)) +
                    (g xor (e and (f xor g))) + (k[i].toLong() and MASK) + w[i]
            )
            val t2 = u(rotr(a, 2) xor rotr(a, 13) xor rotr(a, 22)) + ((a and b) or (c and (a or b)))
            h = g
            g = f
            f = e
            e = u(d + t1)
            d = c
            c = b
            b = a
            a = u(t1 + t2)
        }
        return longArrayOf(a, b, c, d, e, f, g, h)
    }

    private fun sigma0(value: Long): Long =
        u((value ushr 7) xor (value shl 25) xor (value ushr 18) xor (value shl 14) xor (value ushr 3))

    private fun sigma1(value: Long): Long =
        u((value ushr 17) xor (value shl 15) xor (value ushr 19) xor (value shl 13) xor (value ushr 10))

    // ---- CS64 ------------------------------------------------------------------------------

    private fun cs64Digest(data: ByteArray, digest: ByteArray): LongArray {
        val keyA = leU32(digest, 0) or 1L
        val keyB = leU32(digest, 4) or 1L
        val factors = longArrayOf(
            u(keyA * (T.CS64_FACTOR[0].toLong() and MASK)),
            u(keyB * (T.CS64_FACTOR[0].toLong() and MASK)),
        )
        val terms = ArrayList<Long>(64)
        val offsets = ArrayList<Long>(64)
        for (i in T.CS64_COEFFS_C.indices) {
            terms.add(u((T.CS64_COEFFS_C[i].toLong() and MASK) * factors[i % 2]))
            offsets.add(T.CS64_COEFFS_O[i].toLong() and MASK)
        }
        val words = wordsLe4Even(byteArrayOf(0) + data)
        for (index in words.indices) {
            val word = words[index]
            var term = u(word * (if (index % 2 == 0) keyA else keyB))
            var offset = u(rol16(word) * (if (index % 2 == 0) 0xEF0569FBL else 0xC31713DBL))
            if (index == 0) {
                term += u(T.CS64_ADJ0.toLong() and MASK) * factors[0]
                offset += T.CS64_ADJ1.toLong() and MASK
            }
            terms.add(u(term))
            offsets.add(u(offset))
        }
        var swapAcc = 0L
        var swapLast = 0L
        var state = 0L
        var acc = 0L
        var i = 0
        while (i < terms.size) {
            val x = terms[i]
            val y = terms[i + 1]
            var t = rol16(u(offsets[i] + x))
            var q = u(t * 0x76F50F34L)
            swapAcc += u(rol16(q) * 0xC3EFEA97L + q)
            t = rol16(u(offsets[i + 1] + y))
            q = u(t * 0x1881CE3CL)
            swapLast = u(rol16(q) * 0x35BD1EC9L + q)
            swapAcc = u(swapAcc + swapLast)

            state = u(state * keyA + x)
            state = u(rol16(state) * 0xCF98B111L)
            state = u(rol16(state) * 0x87085B9FL)
            state = u(rol16(state) * 0x12CEB96DL)
            state = u(rol16(state) * 0x257E1D83L)
            acc += state
            t = u(state * keyB + y)
            t = u(rol16(t) * 0xA27416F5L)
            t = u(rol16(t) * 0xD38396FFL)
            state = u(rol16(u(rol16(t) * 0x7C932B89L)) * 0xBFA49F69L)
            acc = u(acc + state)
            i += 2
        }
        return longArrayOf(swapLast xor state, swapAcc xor acc)
    }

    private fun wordsLe4Even(data: ByteArray): LongArray {
        val pad = ((4 - data.size % 4) % 4)
        val padded = data + ByteArray(pad)
        if (padded.isEmpty()) return LongArray(0)
        val n = padded.size / 4
        val out = LongArray(if (n % 2 == 0) n else n + 1)
        for (i in 0 until n) {
            var v = 0L
            for (b in 0 until 4) v = v or ((padded[i * 4 + b].toLong() and 0xFF) shl (8 * b))
            out[i] = v
        }
        return out
    }

    // ---- small helpers ---------------------------------------------------------------------

    private fun u(value: Long): Long = value and MASK

    private fun rotr(value: Long, bits: Int): Long = u((value ushr bits) or (value shl (32 - bits)))

    private fun rol16(value: Long): Long = u((value shl 16) or (value ushr 16))

    private fun leU32(bytes: ByteArray, at: Int): Long {
        var v = 0L
        for (b in 0 until 4) v = v or ((bytes[at + b].toLong() and 0xFF) shl (8 * b))
        return v
    }

    private fun hexLe(word: Long): String {
        val sb = StringBuilder(8)
        for (b in 0 until 4) sb.append(String.format(Locale.ROOT, "%02X", (word ushr (8 * b)) and 0xFF))
        return sb.toString()
    }

    private fun hexBe(bytes: ByteArray): String {
        val sb = StringBuilder(bytes.size * 2)
        for (byte in bytes) sb.append(String.format(Locale.ROOT, "%02X", byte.toInt() and 0xFF))
        return sb.toString()
    }
}

/** Constant tables for [EdgeToken], generated from edge-tts 7.4.2 drm.py. */
internal object T {
    val SHA256_INITIAL = intArrayOf(
        0x6A09E667, 0xBB67AE85.toInt(), 0x3C6EF372, 0xA54FF53A.toInt(),
        0x510E527F, 0x9B05688C.toInt(), 0x1F83D9AB, 0x5BE0CD19,
    )
    val SHA256_STATE = intArrayOf(
        0xFD9FBEA2.toInt(), 0x91243CE7.toInt(), 0xBE499094.toInt(), 0xCD2E1E0A.toInt(),
        0x6C006F49, 0x04BD35AB, 0xFEB0A7E4.toInt(), 0x03EFFBD2,
    )
    val SHA256_SCHEDULE = intArrayOf(
        0xEB24BF9E.toInt(), 0x1558691F, 0xA0C09EE2.toInt(), 0x0CFA32BA,
        0xA622EE8C.toInt(), 0xD1DD9491.toInt(), 0xC0DD25A0.toInt(), 0xF9E70AB6.toInt(),
        0xF0C31573.toInt(), 0x7058CE4E, 0x7188E606, 0x00E5AB33,
        0xD258B060.toInt(), 0x72766564,
    )
    val SHA256_ADJ = 0xC9DC06A7.toLong() and 0xFFFFFFFFL
    val SIGMA0_ADJ = 0x059C0B80L
    val SIGMA1_ADJ = 0x000B92C0L
    val CS64_COEFFS_C = intArrayOf(
        0xE82E91B1.toInt(), 0x44DE24C6, 0x3BEB65BC, 0xC89C5933.toInt(),
        0x8D1EC211.toInt(), 0x314EF5D5, 0xE92491B1.toInt(), 0xF0A5B9D5.toInt(),
        0x06064CF3, 0xDA79FA60.toInt(), 0xBED20560.toInt(), 0x89F9C9F8.toInt(),
        0x35FA38C6, 0xCB49E3C6.toInt(),
    )
    val CS64_COEFFS_O = intArrayOf(
        0xB32700D0.toInt(), 0x88DFF51D.toInt(), 0x29514038, 0xB328CBDF.toInt(),
        0xD405B4D5.toInt(), 0x26E55F3C, 0x607801C6, 0x82B2C1FB.toInt(),
        0xFA51A3DA.toInt(), 0x207CC464, 0x3C3C74F3, 0xD2D14B61.toInt(),
        0xBB04A2C1.toInt(), 0xC5626167.toInt(),
    )
    val CS64_FACTOR = intArrayOf(0x82893933.toInt())
    val CS64_ADJ0 = 0xF2F90B1A.toInt()
    val CS64_ADJ1 = 0x0B1A0000
    val SHA256_ROUND_CONSTANTS = intArrayOf(0x428A2F98, 0x71374491, 0xB5C0FBCF.toInt(), 0xE9B5DBA5.toInt(), 0x3956C25B, 0x59F111F1, 0x923F82A4.toInt(), 0xAB1C5ED5.toInt(), 0xD807AA98.toInt(), 0x12835B01, 0x243185BE, 0x550C7DC3, 0x72BE5D74, 0x80DEB1FE.toInt(), 0x9BDC06A7.toInt(), 0xC19BF174.toInt(), 0xE49B69C1.toInt(), 0xEFBE4786.toInt(), 0x0FC19DC6, 0x240CA1CC, 0x2DE92C6F, 0x4A7484AA, 0x5CB0A9DC, 0x76F988DA, 0x983E5152.toInt(), 0xA831C66D.toInt(), 0xB00327C8.toInt(), 0xBF597FC7.toInt(), 0xC6E00BF3.toInt(), 0xD5A79147.toInt(), 0x06CA6351, 0x14292967, 0x27B70A85, 0x2E1B2138, 0x4D2C6DFC, 0x53380D13, 0x650A7354, 0x766A0ABB, 0x81C2C92E.toInt(), 0x92722C85.toInt(), 0xA2BFE8A1.toInt(), 0xA81A664B.toInt(), 0xC24B8B70.toInt(), 0xC76C51A3.toInt(), 0xD192E819.toInt(), 0xD6990624.toInt(), 0xF40E3585.toInt(), 0x106AA070, 0x19A4C116, 0x1E376C08, 0x2748774C, 0x34B0BCB5, 0x391C0CB3, 0x4ED8AA4A, 0x5B9CCA4F, 0x682E6FF3, 0x748F82EE, 0x78A5636F, 0x84C87814.toInt(), 0x8CC70208.toInt(), 0x90BEFFFA.toInt(), 0xA4506CEB.toInt(), 0xBEF9A3F7.toInt(), 0xC67178F2.toInt())
    val SHA256_BLOCK_CONSTANTS = intArrayOf(0x428A2F98, 0x71374491, 0xB5C0FBCF.toInt(), 0xE9B5DBA5.toInt(), 0x3956C25B, 0x59F111F1, 0x923F82A4.toInt(), 0xAB1C5ED5.toInt(), 0xD807AA98.toInt(), 0x12835B01, 0x243185BE, 0x550C7DC3, 0x72BE5D74, 0x80DEB1FE.toInt(), 0xC9DC06A7.toInt(), 0xC19BF174.toInt(), 0xE49B69C1.toInt(), 0xEFBE4786.toInt(), 0x0FC19DC6, 0x240CA1CC, 0x2DE92C6F, 0x4A7484AA, 0x5CB0A9DC, 0x76F988DA, 0x983E5152.toInt(), 0xA831C66D.toInt(), 0xB00327C8.toInt(), 0xBF597FC7.toInt(), 0xC6E00BF3.toInt(), 0xD5A79147.toInt(), 0x06CA6351, 0x14292967, 0x27B70A85, 0x2E1B2138, 0x4D2C6DFC, 0x53380D13, 0x650A7354, 0x766A0ABB, 0x81C2C92E.toInt(), 0x92722C85.toInt(), 0xA2BFE8A1.toInt(), 0xA81A664B.toInt(), 0xC24B8B70.toInt(), 0xC76C51A3.toInt(), 0xD192E819.toInt(), 0xD6990624.toInt(), 0xF40E3585.toInt(), 0x106AA070, 0x19A4C116, 0x1E376C08, 0x2748774C, 0x34B0BCB5, 0x391C0CB3, 0x4ED8AA4A, 0x5B9CCA4F, 0x682E6FF3, 0x748F82EE, 0x78A5636F, 0x84C87814.toInt(), 0x8CC70208.toInt(), 0x90BEFFFA.toInt(), 0xA4506CEB.toInt(), 0xBEF9A3F7.toInt(), 0xC67178F2.toInt())
}

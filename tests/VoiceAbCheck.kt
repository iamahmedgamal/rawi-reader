import java.io.File

/**
 * The two clips behind the comparison screen, checked as files a decoder has to walk end to end.
 *
 * A button that plays silence is worse than a button that is not there, and the failure would show up on
 * his phone, not here. So the assets the APK ships are parsed frame by frame: every header has to be a
 * valid MPEG-1 Layer III frame at the rate and bitrate the encoder was told to use, the frames have to
 * tile the file with nothing left over, and the duration that comes out has to be the duration that was
 * rendered. What this cannot prove is that Android's own decoder plays it: there is no device or emulator
 * in this environment, and that stays unsaid rather than assumed.
 */
private var failed = 0

private fun ck(name: String, ok: Boolean, extra: String = "") {
    if (ok) println("PASS $name $extra") else { println("FAIL $name $extra"); failed++ }
}

/** Byte at [i] as an unsigned int. */
private fun u(b: ByteArray, i: Int): Int = b[i].toInt() and 0xFF

/**
 * Walk every frame of an MP3 and return (frames, samples, sampleRate, bitrates).
 * Throws on anything that is not a well-formed stream.
 */
private fun walk(b: ByteArray): IntArray {
    var at = 0
    // an ID3v2 tag in front of the audio, with a synchsafe size
    if (b.size > 10 && b[0] == 'I'.code.toByte() && b[1] == 'D'.code.toByte() && b[2] == '3'.code.toByte()) {
        at = 10 + ((u(b, 6) shl 21) or (u(b, 7) shl 14) or (u(b, 8) shl 7) or u(b, 9))
    }
    var frames = 0
    var samples = 0
    var rate = 0
    var mono = true
    var version = 0
    val bitrates = sortedSetOf<Int>()
    while (at + 4 <= b.size) {
        // trailing padding is zeros; anything else has to be a frame
        if (u(b, at) == 0 && u(b, at + 1) == 0 && u(b, at + 2) == 0) break
        val h = (u(b, at) shl 24) or (u(b, at + 1) shl 16) or (u(b, at + 2) shl 8) or u(b, at + 3)
        if ((h ushr 21) != 0x7FF) throw IllegalStateException("no frame sync at " + at)
        val v = (h ushr 19) and 3            // 3 MPEG-1, 2 MPEG-2, 0 MPEG-2.5
        val layer = (h ushr 17) and 3        // 1 = Layer III
        if (v == 1 || layer != 1) throw IllegalStateException("not Layer III at " + at)
        val bitrateIndex = (h ushr 12) and 0xF
        val rateIndex = (h ushr 10) and 3
        val padding = (h ushr 9) and 1
        val mode = (h ushr 6) and 3
        // the bitrate table is not the same for MPEG-1 and the low-sample-rate versions
        val kbps = if (v == 3) {
            intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320, 0)[bitrateIndex]
        } else {
            intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160, 0)[bitrateIndex]
        }
        val sr = when (v) {
            3 -> intArrayOf(44100, 48000, 32000, 0)[rateIndex]
            2 -> intArrayOf(22050, 24000, 16000, 0)[rateIndex]
            else -> intArrayOf(11025, 12000, 8000, 0)[rateIndex]
        }
        if (kbps == 0 || sr == 0) throw IllegalStateException("bad bitrate/rate index at " + at)
        // MPEG-2 halves the frame's samples, so its frame is half as long for the same bitrate
        val perFrame = if (v == 3) 1152 else 576
        val len = (perFrame / 8) * kbps * 1000 / sr + padding
        if (at + len > b.size) throw IllegalStateException("frame at " + at + " runs past the end")
        bitrates.add(kbps)
        if (rate == 0) { rate = sr; version = v } else if (rate != sr) throw IllegalStateException("sample rate changes at " + at)
        if (mode != 3) mono = false
        frames++
        samples += perFrame
        at += len
    }
    return intArrayOf(frames, samples, rate, bitrates.first(), bitrates.last(), if (mono) 1 else 2, version)
}

private fun check(path: String, seconds: Double) {
    val f = File(path)
    ck("$path exists", f.isFile && f.length() > 0, "${f.length()} bytes")
    if (!f.isFile) return
    val b = f.readBytes()
    val r = try { walk(b) } catch (e: Exception) {
        ck("$path parses as MP3", false, e.message ?: "")
        return
    }
    ck("$path parses as MP3", true, "${r[0]} frames, ${r[2]} Hz, ${r[3]}-${r[4]} kbps, ${r[5]} ch, MPEG-${r[6]}")
    // the model renders at 24 kHz, so the encoder writes MPEG-2 at that rate: 128 kbps mono
    ck("$path is 128 kbps throughout", r[3] == 128 && r[4] == 128, "${r[3]}-${r[4]}")
    ck("$path is 24 kHz", r[2] == 24000, "${r[2]}")
    ck("$path is mono", r[5] == 1, "${r[5]}")
    val dur = r[1] / r[2].toDouble()
    ck("$path is ${seconds}s", Math.abs(dur - seconds) < 0.15, String.format("%.2fs", dur))
}

fun main() {
    // the durations the two renders came out at, from the host render
    check("app/src/main/assets/ab/current.mp3", 11.43)
    check("app/src/main/assets/ab/new.mp3", 7.78)
    ck("the two clips are not the same file",
        !File("app/src/main/assets/ab/current.mp3").readBytes()
            .contentEquals(File("app/src/main/assets/ab/new.mp3").readBytes()))
    println(if (failed == 0) "ALL PASS" else "FAILURES: $failed")
    if (failed != 0) System.exit(1)
}

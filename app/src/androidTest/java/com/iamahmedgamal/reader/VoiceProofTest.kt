package com.iamahmedgamal.reader

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.iamahmedgamal.reader.player.EdgeTts
import com.iamahmedgamal.reader.player.NeuralSynth
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

/**
 * The one thing that has never been proven: the natural voice actually synthesising a sentence on an
 * Android device, with the audio kept so a person can listen to it.
 *
 * Everything before this was a JVM test of the protocol and a Python client on a desktop. On 2026-12-09
 * the app's own frame turned out to ask for a language that does not exist (the voice id where xml:lang
 * belongs), and the service answered nothing at all. This test is the guard against that returning: it
 * fails loudly if the endpoint answers no audio, and it writes the mp3 where the workflow can pull it.
 */
class VoiceProofTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val ctx = inst.targetContext
    private val tag = "READERTEST"

    @Test
    fun theNaturalVoiceSynthesisesOnThisDevice() {
        val sentence = "قال بيدبا إن العاقل لا يعدل بالإخوان شيئا، وإن العقل نور يهدي صاحبه إلى رشده."
        val started = System.currentTimeMillis()
        val result = EdgeTts().synthesize(sentence, EdgeTts.VOICE_SHAKIR)
        val ms = System.currentTimeMillis() - started
        when (result) {
            is NeuralSynth.Ok -> {
                val out = File(ctx.getExternalFilesDir(null), "voice-proof-shakir.mp3")
                out.writeBytes(result.mp3)
                Log.i(tag, "VOICEPROOF ok bytes=${result.mp3.size} ms=$ms file=${out.absolutePath}")
                assertTrue("audio is too small to be a sentence", result.mp3.size > 8_000)
            }
            is NeuralSynth.Failed -> {
                Log.i(tag, "VOICEPROOF failed reason=${result.reason} kind=${result.kind} blocked=${result.blocked} ms=$ms")
                fail("the natural voice did not synthesise: ${result.reason}")
            }
        }
    }
}

package com.iamahmedgamal.reader

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Run explicitly on a private isolated-lab install with the exact graph staged via run-as. */
class TinyVocaNeuralAndroidProof {
    @Test fun exactOfflineNeuralGraphGoldenFixtures() {
        assumeTrue("Research-only isolated lab", BuildConfig.ISOLATED_LAB)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val target = instrumentation.targetContext
        val model = File(target.filesDir, "tts-neural-lab/model.onnx")
        assertTrue("Stage the verified research graph privately, never as an app asset", model.isFile)
        TinyVocaNeuralGraphLab(model).use { lab ->
            val results = lab.benchmark(instrumentation.context.assets.open("tiny-voca-neural-golden.tsv"), null)
            assertEquals(10, results.size)
            results.forEach { Log.i("NEURAL_LAB", it) }
        }
    }
}

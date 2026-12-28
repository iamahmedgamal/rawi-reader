package com.iamahmedgamal.reader

import android.os.Build
import android.os.Process
import android.util.Base64
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Requires the separately authorized private ARM64 research build and private assets. */
class CaireneRawAndroidProof {
    @Test fun rawJniActualArm64() {
        assumeTrue("Research-only isolated lab", BuildConfig.ISOLATED_LAB)
        assertTrue("Actual ARM64 process required", Process.is64Bit() &&
            Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"))
        val inst = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        fun required(name: String): String {
            val v = args.getString(name)
            assertTrue("Explicit trusted proof SHA required: " + name, v?.matches(Regex("[0-9a-f]{64}")) == true)
            return requireNotNull(v)
        }
        val root = File(inst.targetContext.filesDir, "tts-neural-lab/cairene-raw-jni").canonicalFile
        val manifest = File(root, "data-manifest.tsv")
        val samples = File(root, "raw-samples.tsv")
        assertTrue("Private canonical bounded synthetic samples", samples.canonicalFile == samples &&
            samples.length() in 1L..1024L*1024)
        assertEquals(required("raw_samples_sha256"), CaireneRawJni.sha(samples, 1024L*1024))
        fun decode(v: String) = String(Base64.decode(v, Base64.DEFAULT), Charsets.UTF_8)
        val pairs = samples.readLines(Charsets.UTF_8).map {
            val fields = it.split('\t', limit = 2)
            assertEquals(2, fields.size); Pair(decode(fields[0]), decode(fields[1]))
        }
        assertEquals("Pinned synthetic record count", 373, pairs.size)
        CaireneRawJni.open(root, manifest, required("raw_manifest_sha256")).use { native ->
            pairs.forEachIndexed { i, pair -> assertEquals("Record " + i, pair.second, native.ipa(pair.first)) }
        }
    }
}

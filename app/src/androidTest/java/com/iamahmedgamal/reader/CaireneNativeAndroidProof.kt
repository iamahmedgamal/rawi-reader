package com.iamahmedgamal.reader

import android.os.Build
import android.os.Process
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/** Explicit native ARM64 lab only. Missing engine is a failed acceptance, never fake success. */
class CaireneNativeAndroidProof {
    @Test fun dynamicOriginalFiveExactTokenAndStressGoldens() {
        assumeTrue("Research-only isolated lab", BuildConfig.ISOLATED_LAB)
        assertTrue("Actual ARM64 process required", Process.is64Bit() &&
            Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"))
        val inst = InstrumentationRegistry.getInstrumentation()
        val expectedSha = InstrumentationRegistry.getArguments().getString("runtime_manifest_sha256")
        assertTrue("Provide separately verified runtime manifest SHA256", expectedSha?.matches(Regex("[0-9a-f]{64}")) == true)
        val root = inst.targetContext.filesDir
        val input = File(root, "tts-neural-lab/cairene-frontend")
        CaireneNativeFrontend.openPrivate(root, input, requireNotNull(expectedSha)).use { engine ->
            assertTrue("Actual pinned native dynamic G2P library and assets required", engine.isAvailable())
            val seen = mutableSetOf<String>()
            inst.context.assets.open("tiny-voca-neural-golden.tsv").bufferedReader().useLines { rows ->
                rows.filter { it.isNotBlank() }.forEach { row ->
                    val f = row.split('\t')
                    if (seen.add(f[0])) {
                        val result = engine.prepare(CaireneGoldenText.exact(f[0]))
                        assertEquals(f[0], CaireneNativeFrontend.Status.READY, result.status)
                        val packet = requireNotNull(result.packet)
                        assertArrayEquals(f[0] + " tokens", f[2].split(',').map(String::toLong).toLongArray(), packet.tokens())
                        assertArrayEquals(f[0] + " stress", f[3].split(',').map(String::toLong).toLongArray(), packet.stress())
                    }
                }
            }
            assertEquals(5, seen.size)
        }
    }
}

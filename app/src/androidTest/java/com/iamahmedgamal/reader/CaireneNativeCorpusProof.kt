package com.iamahmedgamal.reader

import android.os.Build
import android.os.Process
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Real dynamic comparison only. The corpus's reference tokens came from the independently pinned
 * custom desktop frontend, not from lookup or a fake Android engine.
 */
class CaireneNativeCorpusProof {
    @Test fun dynamicNativeSyntheticCorpusAndUnsupportedSource() {
        assumeTrue("Research-only isolated lab", BuildConfig.ISOLATED_LAB)
        assertTrue("Actual ARM64 process required", Process.is64Bit() &&
            Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"))
        val inst = InstrumentationRegistry.getInstrumentation()
        val manifestSha = InstrumentationRegistry.getArguments().getString("runtime_manifest_sha256")
        assertTrue("Supply an independently verified runtime manifest SHA256",
            manifestSha?.matches(Regex("[0-9a-f]{64}")) == true)
        val root = inst.targetContext.filesDir
        CaireneNativeFrontend.openPrivate(root, File(root, "tts-neural-lab/cairene-frontend"),
            requireNotNull(manifestSha)).use { engine ->
            assertTrue("Actual native G2P required, not the Java planning-only stage", engine.isAvailable())
            var exact = 0
            var unsupported = 0
            val seen = mutableSetOf<String>()
            inst.context.assets.open("cairene-dynamic-corpus-100.tsv").bufferedReader().useLines { rows ->
                rows.filter { it.isNotBlank() }.forEach { row ->
                    val f = row.split('\t')
                    assertEquals("Exact reference row shape", 9, f.size)
                    assertTrue("Distinct synthetic fixture", seen.add(f[0]))
                    val response = engine.prepare(f[2])
                    if (f[1] == "unsupported-source") {
                        // The upstream Python frontend may drop unsupported symbols/scripts before
                        // reporting unknowns. A reader must not play partial text as a complete read.
                        assertEquals(f[0], CaireneNativeFrontend.Status.UNSUPPORTED, response.status)
                        assertNull(f[0], response.packet)
                        unsupported++
                    } else {
                        assertEquals("exact", f[1])
                        assertEquals("prepared", f[3])
                        assertEquals("0", f[7])
                        assertEquals(f[0], CaireneNativeFrontend.Status.READY, response.status)
                        val packet = requireNotNull(response.packet)
                        assertArrayEquals(f[0] + " exact tokens", f[4].split(',').map(String::toLong).toLongArray(), packet.tokens())
                        assertArrayEquals(f[0] + " exact stress", f[5].split(',').map(String::toLong).toLongArray(), packet.stress())
                        exact++
                    }
                }
            }
            assertEquals(96, exact)
            assertEquals(4, unsupported)
            assertEquals(100, seen.size)
        }
    }
}

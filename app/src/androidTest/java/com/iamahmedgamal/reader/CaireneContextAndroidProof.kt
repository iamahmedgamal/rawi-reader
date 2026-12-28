package com.iamahmedgamal.reader

import android.os.Build
import android.os.Process
import android.util.Base64
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.util.Locale

/** Run only in separately authorized isolated ARM64 lab with privately generated resource + samples. */
class CaireneContextAndroidProof {
    @Test fun actualContextResourceLookupParity() {
        assumeTrue("Research-only isolated lab", BuildConfig.ISOLATED_LAB)
        assertTrue("Actual ARM64 process required", Process.is64Bit() &&
            Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a"))
        val inst = InstrumentationRegistry.getInstrumentation()
        val args = InstrumentationRegistry.getArguments()
        fun required(name: String): String {
            val v = args.getString(name)
            assertTrue("Explicit verified SHA required: " + name, v?.matches(Regex("[0-9a-f]{64}")) == true)
            return requireNotNull(v)
        }
        val indexSha = required("context_index_sha256")
        val runtimeSha = required("context_runtime_sha256")
        val cacheSha = required("context_cache_sha256")
        val samplesSha = required("context_samples_sha256")
        val root = File(inst.targetContext.filesDir, "tts-neural-lab/cairene-context").canonicalFile
        val file = File(root, "context.rvctx").canonicalFile
        val sampleFile = File(root, "actual-samples.tsv").canonicalFile
        assertTrue("Private canonical context resource", file.parentFile == root && file.isFile)
        assertTrue("Private bounded source samples", sampleFile.parentFile == root &&
            sampleFile.isFile && sampleFile.length() in 1L..2L*1024*1024)
        val bytes = sampleFile.readBytes()
        val hash = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
        assertEquals(samplesSha, hash)
        fun decode(s: String) = String(Base64.decode(s, Base64.DEFAULT), Charsets.UTF_8)
        var rows = 0
        var prefixed = 0
        val start = System.nanoTime()
        CaireneContextIndex.open(file, indexSha, runtimeSha, cacheSha).use { index ->
            val opened = System.nanoTime()
            assertEquals("Exact pinned context count", 580206, index.size())
            bytes.toString(Charsets.UTF_8).lineSequence().filter { it.isNotEmpty() }.forEach { row ->
                val f = row.split('\t', limit = 6)
                assertEquals("Source sample row shape", 6, f.size)
                val key = decode(f[0])
                val got = index.lookup(key)
                assertEquals(f[1] == "1", got.present)
                assertEquals(f[2].toInt(), got.rawTag)
                assertEquals(f[3].toInt(), index.tag(key))
                assertEquals(f[4].toInt(), got.flags)
                assertEquals(decode(f[5]), got.readings)
                if (f[2] != f[3]) prefixed++
                rows++
            }
            assertEquals(1999, rows)
            assertEquals(158, prefixed)
            Log.i("CAIRENE_CONTEXT", "rows=$rows prefixes=$prefixed open_ms=" +
                (opened-start)/1e6 + " lookups_ms=" + (System.nanoTime()-opened)/1e6)
        }
    }
}

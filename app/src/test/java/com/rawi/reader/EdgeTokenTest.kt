package com.rawi.reader

import com.rawi.reader.tts.EdgeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fixed vectors. Each expected string was produced by edge-tts 7.4.2
 * (`edge_tts.drm.generate_sec_ms_gec_v2(timestamp)`) and must match byte for byte:
 * the service accepts nothing else.
 */
class EdgeTokenTest {

    @Test
    fun tokens_matchTheReferenceImplementation() {
        val vectors = listOf(
            1_600_000_000L to
                "1F5E89103EC98A08-E69D008C1241797258F0EE06F56044C11FAEC4B60F95C6AB0DB3C5E79BE2F010",
            1_700_000_000L to
                "2CD23A2CA0B2595A-F3C846C370E05F9CC83ACC5F995C5F5D87A4D0F14CE8936A0F902E64099E38A2",
            1_766_000_000L to
                "1440210458CDAC90-E43109B802C1057B5276E6A8F6B216100B036D9DC967AD3953FBC37922E7A32E",
            1_766_123_456L to
                "AA175E9D04D02940-4AD34EDE776B8921E372966752BFE16FD561FB2DE7F1A1BC4BA85C26624798AD",
        )
        for ((timestamp, expected) in vectors) {
            assertEquals("token for $timestamp", expected, EdgeToken.secMsGec(timestamp))
        }
    }

    @Test
    fun token_isStableInsideAFiveMinuteWindow_andChangesOutside() {
        val windowStart = 1_766_000_100L // 1_766_000_100 % 300 == 0
        assertEquals(EdgeToken.secMsGec(windowStart), EdgeToken.secMsGec(windowStart + 60))
        assertEquals(EdgeToken.secMsGec(windowStart), EdgeToken.secMsGec(windowStart + 299))
        assertNotEquals(EdgeToken.secMsGec(windowStart), EdgeToken.secMsGec(windowStart + 300))
    }

    @Test
    fun token_hasTheV2Shape() {
        val token = EdgeToken.secMsGec(1_766_000_000L)
        assertEquals(81, token.length)
        assertEquals('-', token[16])
        assertTrue(token.replace("-", "").all { it in '0'..'9' || it in 'A'..'F' })
        assertEquals("2-143.0.3650.75", EdgeToken.version)
    }
}

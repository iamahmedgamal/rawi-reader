package com.iamahmedgamal.reader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.player.SupertonicDownload
import com.iamahmedgamal.reader.player.SupertonicEngine
import com.iamahmedgamal.reader.player.SupertonicPack
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.io.RandomAccessFile

/** Device-independent Android context/pack status proof. No JNI audio inference or live download. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class NarratorPackCheck {
    @Test fun noDownloadWithoutExplicitAcceptance() {
        val ctx: Context = ApplicationProvider.getApplicationContext()
        // This context is a fresh Robolectric test sandbox, not a user's filesystem.
        ctx.getSharedPreferences("supertonic_pack", Context.MODE_PRIVATE).edit().clear().commit()
        File(ctx.filesDir, "voicepacks").deleteRecursively()
        val flow = SupertonicDownload(ctx)
        assertEquals(SupertonicDownload.Phase.ABSENT, flow.start(accepted = false).phase)
        assertEquals(SupertonicDownload.Phase.ABSENT, flow.status().phase)
        assertTrue(!ctx.getSharedPreferences("supertonic_pack",Context.MODE_PRIVATE).contains("request"))
    }
    @Test fun realPackPrivateStoreTamperAndRepair() {
        val path = System.getProperty("rawi.voicePackTestArchive", "")
        assumeTrue(path.isNotBlank())
        val archive = File(path)
        assertTrue(SupertonicPack.verifyArchive(archive))
        val ctx: Context = ApplicationProvider.getApplicationContext()
        val root = File(ctx.filesDir, "voicepacks")
        ctx.getSharedPreferences("supertonic_pack", Context.MODE_PRIVATE).edit().clear().commit()
        try {
            val installed = SupertonicPack.install(archive, root)
            assertEquals(SupertonicEngine.dir(ctx), installed)
            assertTrue(SupertonicEngine.installed(ctx))
            assertEquals(SupertonicDownload.Phase.INSTALLED, SupertonicDownload(ctx).status().phase)
            RandomAccessFile(File(installed, "voice.bin"), "rw").use {
                val old = it.read(); it.seek(0); it.write(old xor 1)
            }
            assertEquals(SupertonicDownload.Phase.FAILED, SupertonicDownload(ctx).status().phase)
            SupertonicPack.install(archive, root)
            assertEquals(SupertonicDownload.Phase.INSTALLED, SupertonicDownload(ctx).status().phase)
        } finally {
            root.deleteRecursively()
            ctx.getSharedPreferences("supertonic_pack", Context.MODE_PRIVATE).edit().clear().commit()
        }
    }
}

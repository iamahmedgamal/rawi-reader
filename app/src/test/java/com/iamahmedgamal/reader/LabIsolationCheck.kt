package com.iamahmedgamal.reader

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.data.Chapter
import com.iamahmedgamal.reader.data.PlayStore
import com.iamahmedgamal.reader.data.Store
import com.iamahmedgamal.reader.player.VoicePrivacy
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/** Real Android package/resources, manifest components and package-scoped local storage under Robolectric. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class LabIsolationCheck {
    private val ctx: Context get() = ApplicationProvider.getApplicationContext()
    @Test fun packageIdentityAndExportedComponents() {
        val expected = if (BuildConfig.ISOLATED_LAB) "com.iamahmedgamal.reader.lab" else "com.iamahmedgamal.reader"
        assertEquals(expected, BuildConfig.APPLICATION_ID)
        assertEquals(expected, ctx.packageName)
        val manifest = ctx.packageManager.getPackageInfo(expected, PackageManager.GET_SERVICES or
            PackageManager.GET_PROVIDERS or PackageManager.GET_PERMISSIONS)
        assertNull(manifest.sharedUserId)
        assertEquals(0, ctx.applicationInfo.flags and ApplicationInfo.FLAG_ALLOW_BACKUP)
        assertFalse(manifest.requestedPermissions.orEmpty().contains("android.permission.REQUEST_INSTALL_PACKAGES"))
        val services = manifest.services.orEmpty().associateBy { it.name }
        assertEquals(false, services.getValue("com.iamahmedgamal.reader.player.ReadingService").exported)
        assertEquals(false, services.getValue("com.iamahmedgamal.reader.extract.OcrService").exported)
        for (provider in manifest.providers.orEmpty()) {
            assertFalse(provider.exported)
            assertTrue(provider.authority.split(";").all { it.startsWith("$expected.") })
        }
        assertFalse(VoicePrivacy.ONLINE_BOOK_SPEECH)
        if (BuildConfig.ISOLATED_LAB) assertFalse(PlayStore.open(ctx))
    }

    @Test fun syntheticBookAndCachesUseOnlyApplicationOwnedDirectories() {
        val store = Store(ctx)
        val initial = store.list().map { it.id }.toSet()
        try {
            val book = store.add("A synthetic harbour", listOf(Chapter("First", "The lantern keeper opened a notebook.")))
            val file = File(ctx.filesDir, "docs/${book.id}.json")
            assertTrue(file.isFile)
            assertTrue(file.canonicalPath.startsWith(ctx.filesDir.canonicalPath + File.separator))
            assertTrue(ctx.cacheDir.isDirectory)
            assertEquals("The lantern keeper opened a notebook.", Store(ctx).load(book.id)?.chapters?.single()?.text)
            assertEquals(ctx.filesDir.canonicalPath, store.sourcePdf(book.id).parentFile!!.parentFile!!.canonicalPath)
            if (BuildConfig.ISOLATED_LAB) assertTrue(ctx.packageName.endsWith(".lab"))
        } finally {
            store.list().filterNot { it.id in initial }.forEach { store.delete(it.id) }
        }
    }
}

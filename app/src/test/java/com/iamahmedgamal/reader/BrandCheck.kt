package com.iamahmedgamal.reader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class BrandCheck {
    @Test
    @Config(qualifiers = "en-rUS")
    fun englishDisplayIdentity() {
        val context: Context = ApplicationProvider.getApplicationContext()
        assertEquals("ReadVoxa", context.getString(R.string.app_name))
        assertEquals(AppIdentity.labelResource, context.applicationInfo.labelRes)
        assertEquals(if (BuildConfig.ISOLATED_LAB) "ReadVoxa Test" else "ReadVoxa",
            context.getString(AppIdentity.labelResource))
        assertEquals(if (BuildConfig.ISOLATED_LAB) "com.iamahmedgamal.reader.lab" else "com.iamahmedgamal.reader", context.packageName)
    }

    @Test
    @Config(qualifiers = "ar-rEG")
    fun arabicDisplayIdentity() {
        val context: Context = ApplicationProvider.getApplicationContext()
        assertEquals("ReadVoxa", context.getString(R.string.app_name))
        assertEquals(AppIdentity.labelResource, context.applicationInfo.labelRes)
        assertEquals(if (BuildConfig.ISOLATED_LAB) "ReadVoxa Test" else "ReadVoxa",
            context.getString(AppIdentity.labelResource))
        assertEquals(if (BuildConfig.ISOLATED_LAB) "com.iamahmedgamal.reader.lab" else "com.iamahmedgamal.reader", context.packageName)
        assertTrue(context.getString(R.string.intro_title).contains("\u2066ReadVoxa\u2069"))
    }
    @Test
    fun semanticContrastAcrossAllThemes() {
        fun contrast(a: Color, b: Color): Float {
            val x = a.luminance()
            val y = b.luminance()
            return (maxOf(x,y)+.05f)/(minOf(x,y)+.05f)
        }
        for ((name, scheme) in listOf("light" to Palette.light(), "dark" to Palette.dark(), "amoled" to Palette.dark(true))) {
            val pairs = mapOf(
                "text/background" to (scheme.onBackground to scheme.background),
                "text/surface" to (scheme.onSurface to scheme.surface),
                "muted/surface" to (scheme.onSurfaceVariant to scheme.surface),
                "muted/container" to (scheme.onSurfaceVariant to scheme.surfaceContainer),
                "muted/highest" to (scheme.onSurfaceVariant to scheme.surfaceContainerHighest),
                "accent/background" to (scheme.primary to scheme.background),
                "accent/surface" to (scheme.primary to scheme.surface),
                "onAccent/accent" to (scheme.onPrimary to scheme.primary),
                "primaryContainer" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                "secondary" to (scheme.onSecondary to scheme.secondary),
                "secondaryContainer" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                "tertiary" to (scheme.onTertiary to scheme.tertiary),
                "tertiaryContainer" to (scheme.onTertiaryContainer to scheme.tertiaryContainer),
                "error" to (scheme.onError to scheme.error),
                "errorContainer" to (scheme.onErrorContainer to scheme.errorContainer),
            )
            for ((role, colors) in pairs) {
                val ratio = contrast(colors.first, colors.second)
                assertTrue("$name $role contrast $ratio", ratio >= 4.5f)
            }
        }
        for ((cover, _) in Palette.coverShades) assertTrue("book cover ink contrast", contrast(Color.White, cover) >= 4.5f)
    }
}

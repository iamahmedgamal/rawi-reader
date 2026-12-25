package com.iamahmedgamal.reader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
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
        assertEquals(R.string.app_name, context.applicationInfo.labelRes)
        assertEquals("com.iamahmedgamal.reader", context.packageName)
    }

    @Test
    @Config(qualifiers = "ar-rEG")
    fun arabicDisplayIdentity() {
        val context: Context = ApplicationProvider.getApplicationContext()
        assertEquals("ريد فوكسا", context.getString(R.string.app_name))
        assertEquals(R.string.app_name, context.applicationInfo.labelRes)
        assertEquals("com.iamahmedgamal.reader", context.packageName)
    }
}

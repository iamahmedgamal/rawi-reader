package com.iamahmedgamal.reader

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.data.Store
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The raw preference is synthetic, package-scoped test state, never a user installation. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [33])
class TextFirstAudioPolicyCheck {
    @Test fun oldDeviceVoicePreferenceCannotEnableDisabledFallback() {
        val context: Context = ApplicationProvider.getApplicationContext()
        val prefs = context.getSharedPreferences("progress", Context.MODE_PRIVATE)
        try {
            assertFalse(BuildConfig.DEVICE_TTS)
            prefs.edit().putBoolean("phone_voice_chosen", true).commit()
            assertTrue(prefs.getBoolean("phone_voice_chosen", false))
            val store = Store(context)
            assertFalse(store.phoneVoiceChosen)
            store.phoneVoiceChosen = true
            assertFalse(store.phoneVoiceChosen)
            assertFalse(prefs.getBoolean("phone_voice_chosen", true))
        } finally {
            prefs.edit().remove("phone_voice_chosen").commit()
        }
    }
}

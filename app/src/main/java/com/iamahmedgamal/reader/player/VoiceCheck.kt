package com.iamahmedgamal.reader.player

import android.content.Context
import android.speech.tts.TextToSpeech
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Is there an Arabic voice on this phone, right now?
 *
 * The reading screen already refuses to speak with a voice that cannot read Arabic, but it only finds out
 * when he presses play on a book he has already imported. This asks the same question at import, so a phone
 * with no Arabic voice says so while the file is still in his hand and the picker is one tap away.
 *
 * An engine that never answers is not evidence that the voice is missing: the answer is then true, because a
 * warning he cannot act on is worse than no warning.
 */
object VoiceCheck {
    suspend fun hasArabicVoice(ctx: Context, timeoutMs: Long = 2500): Boolean =
        withTimeoutOrNull(timeoutMs) {
            withContext(Dispatchers.Main) {
                suspendCancellableCoroutine { cont ->
                    var engine: TextToSpeech? = null
                    engine = TextToSpeech(ctx) { status ->
                        val has = if (status != TextToSpeech.SUCCESS) true
                        else runCatching {
                            engine?.voices?.any { it.locale?.language?.equals("ar", true) == true && !it.isNetworkConnectionRequired } ?: true
                        }.getOrDefault(true)
                        runCatching { engine?.shutdown() }
                        if (cont.isActive) cont.resume(has)
                    }
                    cont.invokeOnCancellation { runCatching { engine?.shutdown() } }
                }
            }
        } ?: true
}

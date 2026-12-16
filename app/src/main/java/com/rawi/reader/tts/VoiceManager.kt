package com.rawi.reader.tts

import android.content.Context
import com.rawi.reader.data.model.EngineType

/**
 * Engine choice — Shakir first, and NO silent downgrade.
 *
 * Shakir (Egyptian neural, online + on-device cache) is the default.
 * If Shakir cannot read a sentence (offline and not cached, or the
 * service refuses), playback stops with a clear Arabic message.
 * It never quietly switches to the flat system voice: that switch is
 * the user's explicit choice in Settings.
 *
 * The same respect applies to an explicitly chosen offline engine:
 * if Piper/Audar is not ready, its own error message is shown instead
 * of silently reading in a different voice than the one picked.
 */
object VoiceManager {

    val ENGINE_PRIORITY: List<EngineType> = listOf(
        EngineType.SHAKIR,
        EngineType.AUDAR,
        EngineType.PIPER,
        EngineType.SYSTEM
    )

    /**
     * The engine that will read: exactly the preferred one.
     * (Kept suspend + Context for call-site compatibility and future
     * availability checks that only INFORM, never silently replace.)
     */
    suspend fun resolveEngine(
        context: Context,
        engines: Map<EngineType, TtsEngine>,
        preferred: EngineType
    ): TtsEngine {
        engines[preferred]?.let { return it }
        // Preferred engine not registered at all (build variant): fall
        // back in priority order rather than crash.
        for (type in ENGINE_PRIORITY) {
            engines[type]?.let { return it }
        }
        error("No TTS engine registered")
    }

    /** Pure policy, unit-tested: an engine error NEVER auto-switches
     *  to another (flatter) voice. */
    fun shouldAutoFallback(failed: EngineType): Boolean = false

    fun isNeedsInternetError(message: String?): Boolean =
        message != null && message.contains("محتاج نت")

    /** Short Arabic label for the engine currently reading. */
    fun engineLabel(type: EngineType): String = when (type) {
        EngineType.SHAKIR -> "شاكر — مصري طبيعي"
        EngineType.AUDAR -> "Audar — صوت معبّر (تجريبي)"
        EngineType.PIPER -> "Piper — صوت عصبي أوفلاين"
        EngineType.SYSTEM -> "صوت النظام (مسطح، باختيارك)"
    }
}

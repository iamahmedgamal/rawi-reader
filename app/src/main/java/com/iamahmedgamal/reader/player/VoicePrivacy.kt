package com.iamahmedgamal.reader.player

/**
 * Controls speech engine routing for ReadVox.
 * Expressive neural narration (MSA, Egyptian Arabic, English, multi-character casting) is enabled
 * using free Edge Neural TTS with local audio & word-timing caching.
 */
object VoicePrivacy {
    const val ONLINE_BOOK_SPEECH = true
    fun localPlatformVoice(requiresNetwork: Boolean, supportedLanguage: Boolean): Boolean = !requiresNetwork && supportedLanguage
}

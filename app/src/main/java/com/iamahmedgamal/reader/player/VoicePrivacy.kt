package com.iamahmedgamal.reader.player

/** Rawi's contract: private document text never goes to a speech provider. */
object VoicePrivacy {
    const val ONLINE_BOOK_SPEECH = false
    fun localPlatformVoice(requiresNetwork: Boolean, supportedLanguage: Boolean): Boolean = !requiresNetwork && supportedLanguage
}

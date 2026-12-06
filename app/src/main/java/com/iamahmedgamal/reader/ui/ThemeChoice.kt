package com.iamahmedgamal.reader.ui

/**
 * The stored theme mode, turned into the two questions the app asks at launch: is it dark, and is it the
 * pure-black palette. Kept out of the Activity so a JVM check can hold it: a mode that maps wrongly is a
 * setting that does nothing, and nothing about that needs a phone to test.
 *
 * Modes are `Store.theme`: 0 follows the phone, 1 light, 2 dark, 3 pure black.
 */
object ThemeChoice {
    fun dark(mode: Int, systemDark: Boolean): Boolean = when (mode) {
        1 -> false
        2, 3 -> true
        else -> systemDark
    }

    /** Only mode 3 is the pure-black palette; a dark phone in mode 0 keeps the softer dark. */
    fun amoled(mode: Int): Boolean = mode == 3
}

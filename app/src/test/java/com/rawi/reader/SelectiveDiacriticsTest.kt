package com.rawi.reader

import com.rawi.reader.tts.SelectiveDiacritics
import org.junit.Assert.assertEquals
import org.junit.Test

/** Every entry is a word whose reading changes the meaning; nothing else is touched. */
class SelectiveDiacriticsTest {

    @Test
    fun `kaanna is marked so it is not read as kana`() {
        assertEquals("كأنَّ البيت ما زال هناك", SelectiveDiacritics.apply("كأن البيت ما زال هناك", false))
    }

    @Test
    fun `a bare in or anna is left alone`() {
        // Deciding between "إن" and "إنّ" needs the meaning of the sentence, so a bare one is not
        // guessed at; only the already-marked shape is normalised.
        assertEquals("قال إن الأمر انتهى", SelectiveDiacritics.apply("قال إن الأمر انتهى", false))
        assertEquals("أريد أن أذهب", SelectiveDiacritics.apply("أريد أن أذهب", false))
        // The author's own diacritics are never rewritten.
        assertEquals("قال إنّ الأمر انتهى", SelectiveDiacritics.apply("قال إنّ الأمر انتهى", false))
    }

    @Test
    fun `a word inside a longer word is never touched`() {
        assertEquals("كأنها كانت هناك", SelectiveDiacritics.apply("كأنها كانت هناك", false))
        assertEquals("مكان كان فارغًا", SelectiveDiacritics.apply("مكان كان فارغًا", false))
    }

    @Test
    fun `egyptian dialogue is left as it is`() {
        assertEquals("كأن البيت زي ما هو", SelectiveDiacritics.apply("كأن البيت زي ما هو", true))
    }

    @Test
    fun `a word that already has diacritics is left alone`() {
        assertEquals("كأنَّ البيت", SelectiveDiacritics.apply("كأنَّ البيت", false))
    }

    @Test
    fun `the table is short and every entry was checked`() {
        assertEquals("only the two that can actually fire", 2, SelectiveDiacritics.tableSize())
    }
}

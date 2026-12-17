package com.rawi.reader

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import com.rawi.reader.ui.screens.SentenceNav
import com.rawi.reader.ui.screens.navIcon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * The reader is Arabic, so the screen is RTL. Auto-mirrored icons flip with the layout: the
 * mirrored back arrow points RIGHT in Arabic (that is "previous"), the mirrored forward arrow
 * points LEFT ("next"). These two were the other way round on the phone.
 */
class SentenceNavTest {

    @Test
    fun `previous points right in Arabic and next points left`() {
        // In RTL the mirrored back arrow is the rightward one, the mirrored forward arrow is leftward.
        assertEquals(Icons.AutoMirrored.Filled.ArrowBack, navIcon(SentenceNav.PREVIOUS))
        assertEquals(Icons.AutoMirrored.Filled.ArrowForward, navIcon(SentenceNav.NEXT))
    }

    @Test
    fun `the two buttons never share an icon`() {
        assertNotEquals(navIcon(SentenceNav.PREVIOUS), navIcon(SentenceNav.NEXT))
    }
}

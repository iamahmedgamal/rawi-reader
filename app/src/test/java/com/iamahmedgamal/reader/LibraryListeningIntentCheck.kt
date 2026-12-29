package com.iamahmedgamal.reader

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.iamahmedgamal.reader.ui.LibraryView
import com.iamahmedgamal.reader.ui.Palette
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "en-rUS-w320dp-h780dp-xxhdpi")
class LibraryListeningIntentCheck {
    @get:Rule val compose = createComposeRule()
    private fun row(id: String, title: String, status: LibraryView.Status) =
        LibRow(id, title, LibraryView.Kind.PDF, status, "p2", 0, 0)

    @Test fun ordinaryRowDoesNotRequestAudioAndHeroExplicitlyDoes() {
        val opened = mutableListOf<String>()
        val listened = mutableListOf<String>()
        val rows = listOf(row("one", "Harbour", LibraryView.Status.READING),
            row("two", "Quiet garden", LibraryView.Status.NEW))
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                Surface {
                    LibraryScreen(rows, false, {}, {}, {}, { opened.add(it.id) }, {}, {}, { 0L },
                        onListen = { listened.add(it.id) }, canRequestAudio = true)
                }
            }
        }
        compose.onNodeWithText("Quiet garden").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(listOf("two"), opened); assertEquals(emptyList<String>(), listened) }
        compose.onNodeWithText("Resume listening").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("two"), opened); assertEquals(listOf("one"), listened) }
    }

    @Test fun largeTextScanningHeroOpensDocumentWithoutQueueingAudio() {
        val opened = mutableListOf<String>()
        val listened = mutableListOf<String>()
        val row = row("scan", "A photographed book", LibraryView.Status.SCANNING)
        compose.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, 2f)) {
                MaterialTheme(colorScheme = Palette.dark()) {
                    Surface {
                        LibraryScreen(listOf(row), false, {}, {}, {}, { opened.add(it.id) }, {}, {}, { 0L },
                            onListen = { listened.add(it.id) }, canRequestAudio = true)
                    }
                }
            }
        }
        compose.onNodeWithText("Open document").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("scan"), opened); assertEquals(emptyList<String>(), listened) }
    }

    @Test fun missingNarratorHeroOpensTextAndHidesListeningEstimate() {
        val opened = mutableListOf<String>()
        val listened = mutableListOf<String>()
        val row = row("one", "Harbour", LibraryView.Status.READING).copy(timeLeft = "About 12 minutes left")
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                Surface {
                    LibraryScreen(listOf(row), false, {}, {}, {}, { opened.add(it.id) }, {}, {}, { 0L },
                        onListen = { listened.add(it.id) }, canRequestAudio = false)
                }
            }
        }
        compose.onNodeWithText("Narration is not ready. You can still open your documents without audio.").assertIsDisplayed()
        compose.onNodeWithText("Resume listening").assertDoesNotExist()
        compose.onNodeWithText("About 12 minutes left").assertDoesNotExist()
        compose.onNodeWithText("Continue reading").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("one"), opened); assertEquals(emptyList<String>(), listened) }
    }

    @Test fun finishedBookWithoutNarratorOpensDocumentInsteadOfResettingItForAudio() {
        val opened = mutableListOf<String>()
        val listened = mutableListOf<String>()
        val row = row("finished", "A finished book", LibraryView.Status.READING).copy(finished = true)
        compose.setContent {
            MaterialTheme(colorScheme = Palette.light()) {
                Surface {
                    LibraryScreen(listOf(row), false, {}, {}, {}, { opened.add(it.id) }, {}, {}, { 0L },
                        onListen = { listened.add(it.id) })
                }
            }
        }
        compose.onNodeWithText("Listen from the start").assertDoesNotExist()
        compose.onNodeWithText("Open document").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("finished"), opened); assertEquals(emptyList<String>(), listened) }
    }

}

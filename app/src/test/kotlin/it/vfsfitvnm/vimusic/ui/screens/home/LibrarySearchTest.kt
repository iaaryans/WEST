package it.vfsfitvnm.vimusic.ui.screens.home

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySearchTest {
    @Test fun blankQueryMatchesEverything() { assertTrue(libraryMatches("  ", null)) }
    @Test fun ignoresCaseAndWhitespace() { assertTrue(libraryMatches(" karma ", "KARMA Sad")) }
    @Test fun matchesSecondaryField() { assertTrue(libraryMatches("artist", "Song", "Artist name")) }
    @Test fun handlesNullAndNoMatch() { assertFalse(libraryMatches("missing", null, "Song")) }
}

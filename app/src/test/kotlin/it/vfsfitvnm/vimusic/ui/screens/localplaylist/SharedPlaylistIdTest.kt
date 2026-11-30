package it.vfsfitvnm.vimusic.ui.screens.localplaylist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SharedPlaylistIdTest {
    @Test fun acceptsShortId() { assertEquals("Abcdef0123_-WXYZ", validSharedPlaylistId("Abcdef0123_-WXYZ")) }
    @Test fun rejectsMalformedIds() {
        assertNull(validSharedPlaylistId(null))
        assertNull(validSharedPlaylistId("short"))
        assertNull(validSharedPlaylistId("Abcdef0123/!WXYZ"))
    }
}

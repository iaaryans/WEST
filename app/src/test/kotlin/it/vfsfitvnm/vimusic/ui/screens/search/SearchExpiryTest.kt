package it.vfsfitvnm.vimusic.ui.screens.search
import org.junit.Test
import org.junit.Assert.*

class SearchExpiryTest {
    private val base=1797000000000L
    private val window=172800000L
    @Test fun exactBoundary() {
        assertEquals(window,SearchExpiry.remaining(base,base))
        assertEquals(1L,SearchExpiry.remaining(base,base+window-1))
        assertEquals(0L,SearchExpiry.remaining(base,base+window))
        assertEquals(0L,SearchExpiry.remaining(base,base+window+1))
    }
    @Test fun independentClocks() {
        val now=base+window
        assertEquals(0L,SearchExpiry.remaining(base,now))
        assertEquals(60000L,SearchExpiry.remaining(base+60000,now))
        assertEquals(window,SearchExpiry.remaining(now,now))
    }
    @Test fun invalidTime() {
        assertEquals(0L,SearchExpiry.remaining(0L,base))
        assertEquals(0L,SearchExpiry.remaining(base+5,base))
    }
}

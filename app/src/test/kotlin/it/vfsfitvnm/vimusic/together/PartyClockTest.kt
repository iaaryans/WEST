package it.vfsfitvnm.vimusic.together

import org.junit.Assert.*
import org.junit.Test

class PartyClockTest {
    @Test fun medianOfLowestRttRejectsOutliersAndDuplicates() {
        val clock = PartyClock()
        clock.begin()
        for (i in 0L..7L) {
            val sent = 1000L + i * 3000L
            val rtt = if (i < 3) 40L + i * 10L else 700L
            val offset = if (i < 3) 2000L + i else 9000L
            clock.markSent(sent)
            clock.receive(sent, sent + rtt, sent + rtt / 2 + offset)
            assertNull(clock.receive(sent, sent + rtt, 123L))
        }
        assertEquals(2001L, clock.estimate()!!.offset)
        assertEquals(50L, clock.estimate()!!.rtt)
        clock.begin()
        assertNull(clock.estimate())
    }
}

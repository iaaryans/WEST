package it.vfsfitvnm.vimusic.together

import org.junit.Assert.*
import org.junit.Test

class PartyClockTest {
    @Test fun heartbeatRecoversWithoutChangingOffsetSamples() {
        val clock = PartyClock()
        fun ping(t: Long, rtt: Long): Long? {
            clock.sentHeartbeat(t)
            return clock.heartbeatRtt(t, t + rtt)
        }
        assertEquals(800L, ping(0L, 800L))
        assertNull(clock.heartbeatRtt(0L, 900L))
        ping(5000L, 90L)
        assertEquals(100L, ping(10000L, 100L))
        assertEquals(100L, ping(15000L, 900L))
        assertNull(clock.estimate())
        clock.sentHeartbeat(20000L)
        clock.resetNetwork()
        assertNull(clock.heartbeatRtt(20000L, 20100L))
        assertEquals(50L, ping(25000L, 50L))
    }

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

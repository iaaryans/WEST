package it.vfsfitvnm.vimusic.together

import org.junit.Assert.*
import org.junit.Test

class PartySyncPolicyTest {
    @Test fun futureAnchorAndPauseDoNotAdvance() {
        assertEquals(1000L, PartySyncPolicy.target(1000, 2000, 1000, true, 9000))
        assertEquals(1000L, PartySyncPolicy.target(1000, 2000, 5000, false, 9000))
    }
    @Test fun targetsRespectDuration() {
        assertEquals(9000L, PartySyncPolicy.target(1000, 2000, 20000, true, 9000))
        assertFalse(PartySyncPolicy.validPosition(1_000_000_000L, 180_000L))
    }
    @Test fun readinessCorrectsDriftWithoutRepeatedSeeks() {
        assertTrue(PartySyncPolicy.shouldSeek(400, false, true, 500))
        assertFalse(PartySyncPolicy.shouldSeek(900, false, false, 200))
        assertTrue(PartySyncPolicy.shouldSeek(2000, false, false, 2000))
        assertEquals(1f, PartySyncPolicy.speed(40), 0f)
        assertTrue(PartySyncPolicy.speed(-300) < 1f)
    }
}

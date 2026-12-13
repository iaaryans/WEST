package it.vfsfitvnm.vimusic

import java.time.LocalDateTime
import org.junit.Test
import org.junit.Assert.*

class WinterClockTest {
    @Test fun boundaries() {
        val first = LocalDateTime.of(2026,12,19,0,0)
        assertEquals(-1,WinterClock.dayAt(first.minusNanos(1)))
        for(i in 0..14) {
            val d=first.plusDays(i.toLong())
            assertEquals(i,WinterClock.dayAt(d))
            assertEquals(i,WinterClock.dayAt(d.plusDays(1).minusNanos(1)))
        }
        assertEquals(15,WinterClock.dayAt(LocalDateTime.of(2027,1,3,0,0)))
    }
    @Test fun countdownAndRestore() {
        var elapsed=41L
        val real=LocalDateTime.of(2026,12,12,17,0)
        val clock=WinterClock({real},{elapsed})
        clock.select(LocalDateTime.of(2026,12,31,23,59,50))
        elapsed+=9999
        assertEquals(12,WinterClock.dayAt(clock.now()))
        elapsed++
        assertEquals(LocalDateTime.of(2027,1,1,0,0),clock.now())
        elapsed+=172800000
        assertEquals(15,WinterClock.dayAt(clock.now()))
        clock.select(null)
        assertEquals(real,clock.now())
    }
}

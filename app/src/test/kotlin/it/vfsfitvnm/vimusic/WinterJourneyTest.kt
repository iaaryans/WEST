package it.vfsfitvnm.vimusic
import java.time.*
import org.junit.Test
import org.junit.Assert.*

class WinterJourneyTest {
    @Test fun milestones() {
        Journey.limits.forEachIndexed { i,min ->
            assertEquals(i,Journey.level(min*60000L-1))
            assertEquals(i+1,Journey.level(min*60000L))
        }
    }
    @Test fun capsule() {
        val date=LocalDate.of(2026,12,25)
        assertEquals(date,Journey.unlock(date.minusDays(1)))
        assertEquals(date.plusYears(1),Journey.unlock(date))
        assertEquals(date.plusYears(1),Journey.unlock(date.plusDays(8)))
    }
    @Test fun midnight() {
        val z=ZoneId.of("Asia/Kolkata")
        fun time(h:Int)=LocalDate.of(2027,1,1).atTime(h,15).atZone(z).toInstant().toEpochMilli()
        assertEquals(900000L,Journey.nightMs(time(0),3600000,z))
        assertEquals(2700000L,Journey.nightMs(time(3),3600000,z))
        assertEquals(0L,Journey.nightMs(time(8),3600000,z))
    }
    @Test fun moods() {
        listOf("untitled","dance","sad","lo-fi","ishq","remix").forEachIndexed { i,title->assertEquals(i,Journey.weather(title)) }
    }
}

package it.vfsfitvnm.vimusic
import org.junit.Test
import org.junit.Assert.*
class WinterCycleTest {
    @Test fun fifteenUniqueMixes() {
        assertEquals(15,(0..14).map { WinterCycle.mix(it)!!.second }.toSet().size)
        assertNull(WinterCycle.mix(-1))
        assertNull(WinterCycle.mix(15))
    }
    @Test fun dayCycle() {
        assertEquals(listOf(3,0,1,2,3),listOf(5,6,11,17,20).map { WinterCycle.period(it) })
    }
    @Test fun countdown() {
        assertEquals(0f,WinterCycle.thaw(12,86390,0f),0f)
        assertEquals(.55f,WinterCycle.thaw(12,86395,.5f),.001f)
        assertEquals(1f,WinterCycle.thaw(13,0,0f),0f)
    }
}

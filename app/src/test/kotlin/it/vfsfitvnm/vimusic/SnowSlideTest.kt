package it.vfsfitvnm.vimusic

import org.junit.Assert.*
import org.junit.Test

class SnowSlideTest {
    @Test fun ignoreTremorAndShortTaps() {
        val s=SnowSlide()
        repeat(180) { s.step(3f,.016f) }
        repeat(6) { s.step(5f,.016f) }
        s.step(0f,.016f)
        assertEquals(0,s.direction)
        assertEquals(0,s.front)
    }
    @Test fun sweepBothWaysAtMultipleFrameRates() {
        for(side in listOf(-1,1)) for(fps in listOf(18,30,60,90,120)) {
            val s=SnowSlide()
            val visited=mutableListOf<Int>()
            repeat(2*fps) {
                val prev=s.front
                s.step(side*4f,1f/fps)
                for(n in prev until s.front) visited.add(if(s.direction>0) 95-n else n)
            }
            assertEquals(side,s.direction)
            assertEquals(if(side==1) (95 downTo 0).toList() else (0..95).toList(),visited)
            s.step(0f,1f/fps)
            assertEquals(0,s.direction)
        }
    }
    @Test fun noRetriggerWhileHeld() {
        val s=SnowSlide()
        repeat(90) { s.step(4f,.016f) }
        repeat(100) { s.step(2.4f,.016f) }
        assertEquals(96,s.front)
        repeat(60) { s.step(-5f,.016f) }
        assertEquals(-1,s.direction)
        assertEquals(96,s.front)
    }
}

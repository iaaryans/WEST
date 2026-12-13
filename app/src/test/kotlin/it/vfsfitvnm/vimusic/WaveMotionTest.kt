package it.vfsfitvnm.vimusic

import org.junit.Assert.*
import org.junit.Test

class WaveMotionTest {
    @Test fun allFiveBarsStayInsideTheLogo() {
        val centers=listOf(123,122,119,118,119)
        val radii=listOf(23,51,85,51,24)
        for(i in centers.indices) {
            val samples=(0..600).map { WaveMotion.height(i,it/60f) }
            assertTrue(samples.maxOrNull()!!-samples.minOrNull()!! > .5f)
            samples.forEach { scale ->
                assertTrue(scale>0)
                assertTrue(centers[i]-radii[i]*scale >= 0)
                assertTrue(centers[i]+radii[i]*scale < 220)
            }
        }
    }
    @Test fun adjacentBarsHaveDifferentPhases() {
        for(i in 0..3) assertTrue((0..60).any {
            kotlin.math.abs(WaveMotion.height(i,it/60f)-WaveMotion.height(i+1,it/60f)) > .25f
        })
    }
}

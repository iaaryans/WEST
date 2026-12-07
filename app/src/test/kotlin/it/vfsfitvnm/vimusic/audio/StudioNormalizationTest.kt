package it.vfsfitvnm.vimusic.audio
import org.junit.Assert.*
import org.junit.Test
class StudioNormalizationTest {
    @Test fun absentAndQuietMetadataAreNeutral() {
        assertEquals(1.0, normalizationGain(null), 0.0)
        assertEquals(1.0, normalizationGain(Float.NaN), 0.0)
        assertEquals(1.0, normalizationGain(-10f), 0.0)
    }
    @Test fun attenuationNeverExceedsTwelveDb() {
        assertEquals(Math.pow(10.0,-12.0/20.0), normalizationGain(100f), 1e-9)
        assertEquals(Math.pow(10.0,-5.0/20.0), normalizationGain(0f), 1e-9)
    }
}
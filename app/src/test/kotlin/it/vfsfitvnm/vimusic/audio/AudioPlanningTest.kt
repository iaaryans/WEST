package it.vfsfitvnm.vimusic.audio

import it.vfsfitvnm.innertube.models.PlayerResponse.StreamingData.AdaptiveFormat
import org.junit.Assert.*
import org.junit.Test

class HeadphoneCurveTest {
    @Test fun acceptsGraphicEqAndInterpolatesOnLogFrequency() {
        val curve = parseHeadphoneCurve("GraphicEQ: 20 -4; 2000 4")!!
        assertEquals(0.0, curve.gainAt(200.0), 1e-9)
        assertEquals(-4.0, curve.gainAt(10.0), 1e-9)
        assertEquals(4.0, curve.gainAt(20000.0), 1e-9)
    }
    @Test fun rejectsMalformedOrUnsafeInput() {
        listOf("Filter 1: ON PK Fc 100 Hz Gain 5 dB Q 1", "GraphicEQ: 20 NaN; 200 2",
            "GraphicEQ: 20 0; 20 1", "GraphicEQ: 100 0; 20 1",
            "GraphicEQ: 20 100; 200 1", "GraphicEQ: 20 0", "GraphicEQ: 20 0; 200 1 extra",
            "GraphicEQ: 20 0; 40000 1", "x".repeat(MAX_HEADPHONE_PROFILE_CHARS+1)).forEach { assertNull(parseHeadphoneCurve(it)) }
    }
    @Test fun savedProfileRoundTrips() {
        val value = SavedHeadphoneCurve("Example model", parseHeadphoneCurve("GraphicEQ: 20 -4; 2000 4")!!)
        assertEquals(value, SavedHeadphoneCurve.decode(value.encode()))
        assertNull(SavedHeadphoneCurve.decode("bad"))
    }
}

class AudioPlanningTest {
    private fun format(tag: Int, bps: Long, mime: String = "audio/webm") =
        AdaptiveFormat(itag=tag, bitrate=bps, mimeType=mime, url="https://example.invalid/$tag")
    private val formats = listOf(format(249, 50000), format(250, 70000), format(251, 135000),
        format(140, 128000, "audio/mp4"), format(999, 900000, "video/mp4"))
    @Test fun qualitySelectsAvailableAudioOnly() {
        assertEquals(249, plannedAudioFormat(formats, PlannedAudioQuality.DataSaver)?.itag)
        assertEquals(251, plannedAudioFormat(formats, PlannedAudioQuality.High)?.itag)
        assertEquals(251, plannedAudioFormat(formats, PlannedAudioQuality.Standard)?.itag)
    }
    @Test fun neverSwitchesPinnedPartialFormat() {
        assertEquals(249, plannedAudioFormat(formats, PlannedAudioQuality.High,249)?.itag)
        assertNull(plannedAudioFormat(formats, PlannedAudioQuality.High,777))
        assertNotEquals(plannedAudioCacheKey("song",249), plannedAudioCacheKey("song",251))
        assertNotEquals(plannedAudioCacheKey("song",249), plannedAudioCacheKey("other",249))
    }
    @Test fun prefetchIsBoundedAndGuarded() {
        val input = PrefetchConditions(true,true,true,false,false,"a","b",25000,30000,1024)
        assertEquals(PERSONAL_PREFETCH_LIMIT_BYTES-1024, plannedPrefetchBytes(input))
        listOf(input.copy(enabled=false),input.copy(unmetered=false),input.copy(playing=false),
            input.copy(inTogether=true),input.copy(repeatOne=true),input.copy(nextId="a"),
            input.copy(bufferedAheadMs=0),input.copy(remainingMs=5000),input.copy(cachedBytes=PERSONAL_PREFETCH_LIMIT_BYTES))
            .forEach { assertEquals(0L, plannedPrefetchBytes(it)) }
    }
}

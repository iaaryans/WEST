package it.vfsfitvnm.vimusic.audio

import androidx.media3.common.Format
import org.junit.Assert.*
import org.junit.Test

class ImmersiveAudioTest {
    @Test fun onlyExplicitAtmosEffectEnablesBrandedShortcut() {
        assertTrue(isReportedDolbyAtmosEffect("Dolby Atmos", "Dolby Laboratories"))
        assertTrue(isReportedDolbyAtmosEffect("Atmos", "Dolby"))
        assertFalse(isReportedDolbyAtmosEffect("Dolby Audio", "Dolby Laboratories"))
        assertFalse(isReportedDolbyAtmosEffect("E-AC-3 JOC", null))
        assertFalse(isReportedDolbyAtmosEffect("Spatial Audio", "Android"))
        assertFalse(isReportedDolbyAtmosEffect(null, null))
    }

    @Test fun originalDisablesSpatialization() {
        assertFalse(ImmersiveAudioMode.Original.allowsSpatialization)
        assertTrue(ImmersiveAudioMode.Automatic.allowsSpatialization)
        assertTrue(ImmersiveAudioMode.Spatial.allowsSpatialization)
    }
    @Test fun stereoShowsSourceMetadata() {
        val f = Format.Builder().setSampleMimeType("audio/opus").setChannelCount(2).setSampleRate(48000).build()
        assertEquals("Opus · 48 kHz · Stereo", audioFormatLabel(f))
    }
    @Test fun jocNeverClaimsAtmosRendering() {
        val f = Format.Builder().setSampleMimeType("audio/eac3-joc").setChannelCount(6).build()
        assertEquals("E-AC-3 JOC · 5.1 ch", audioFormatLabel(f))
    }
    @Test fun unknownMetadataIsOmitted() {
        assertEquals("", audioFormatLabel(Format.Builder().build()))
    }
}

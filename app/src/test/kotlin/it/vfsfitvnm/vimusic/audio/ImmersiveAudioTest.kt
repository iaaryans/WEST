package it.vfsfitvnm.vimusic.audio

import androidx.media3.common.Format
import org.junit.Assert.*
import org.junit.Test

class ImmersiveAudioTest {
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

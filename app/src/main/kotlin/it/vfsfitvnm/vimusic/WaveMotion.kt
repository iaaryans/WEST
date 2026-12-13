package it.vfsfitvnm.vimusic

import kotlin.math.sin

internal object WaveMotion {
    // A visual equalizer driven by playback state, with no audio capture.
    private val peak = floatArrayOf(2.65f,1.55f,1.12f,1.55f,2.65f)
    fun height(index:Int, seconds:Float):Float {
        val wave=.5f+.34f*sin(seconds*8.4f-index*1.15f)+.16f*sin(seconds*13f+index*1.7f)
        return .42f+(peak[index]-.42f)*wave
    }
}

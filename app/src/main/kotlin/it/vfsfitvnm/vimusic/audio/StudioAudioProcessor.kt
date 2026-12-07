package it.vfsfitvnm.vimusic.audio

import android.content.SharedPreferences
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.exoplayer.audio.BaseAudioProcessor
import java.nio.ByteBuffer
import kotlin.math.*

internal const val studioEqKey = "westStudioEq"
internal const val studioBalanceKey = "westStudioBalance"
internal const val studioMonoKey = "westStudioMono"
internal const val studioPreampKey = "westStudioPreamp"
internal const val studioBassKey = "westStudioBass"
internal const val studioVocalKey = "westStudioVocal"
internal const val studioFrequencyKey = "westStudioFrequency"
internal const val studioParamGainKey = "westStudioParamGain"
internal const val studioQKey = "westStudioQ"
internal const val studioCrossfeedKey = "westStudioCrossfeed"
internal val studioDspKeys = setOf(studioEqKey,studioBalanceKey,studioMonoKey,studioPreampKey,
    studioBassKey,studioVocalKey,studioFrequencyKey,studioParamGainKey,studioQKey,studioCrossfeedKey)

internal fun studioDspConfig(p: SharedPreferences) = StudioDspConfig(
    parseStudioBands(p.getString(studioEqKey,null)),
    p.getInt(studioBalanceKey,0).coerceIn(-100,100),
    p.getBoolean(studioMonoKey,false),
    p.getInt(studioPreampKey,0).coerceIn(-12,0),
    p.getInt(studioBassKey,0).coerceIn(0,6),
    p.getInt(studioVocalKey,0).coerceIn(0,6),
    StudioBand(p.getInt(studioFrequencyKey,1000).coerceIn(31,16000),
        p.getInt(studioParamGainKey,0).coerceIn(-6,6),p.getInt(studioQKey,140).coerceIn(50,400)),
    p.getInt(studioCrossfeedKey,0).coerceIn(0,30)
)

/** Decoded stereo PCM only; encoded/multichannel output bypasses WEST processing. */
internal class StudioAudioProcessor : BaseAudioProcessor() {
    @Volatile var config = StudioDspConfig()
    private var applied: StudioDspConfig? = null
    private var left = emptyList<StudioBiquad>()
    private var right = emptyList<StudioBiquad>()
    private var lLow = 0.0
    private var rLow = 0.0

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        if (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT && inputAudioFormat.channelCount == 2)
            inputAudioFormat else AudioFormat.NOT_SET

    override fun onFlush() {
        applied = null; left = emptyList(); right = emptyList(); lLow = 0.0; rLow = 0.0
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val current = config
        val output = replaceOutputBuffer(inputBuffer.remaining())
        if (current.flat) {
            if (applied != current) onFlush()
            applied = current
            output.put(inputBuffer); output.flip()
            return
        }
        if (applied != current) {
            val filters = current.filters.filter { it.db != 0 && it.hz < inputAudioFormat.sampleRate * .45 }
            left = filters.map { StudioBiquad(inputAudioFormat.sampleRate,it) }
            right = filters.map { StudioBiquad(inputAudioFormat.sampleRate,it) }
            lLow = 0.0; rLow = 0.0
            applied = current
        }
        val gain = current.gain
        val lGain = gain * (1.0 - maxOf(0,current.balance)/100.0)
        val rGain = gain * (1.0 - maxOf(0,-current.balance)/100.0)
        val mix = current.crossfeed / 100.0
        val smoothing = 1 - exp(-2 * PI * 700 / inputAudioFormat.sampleRate)
        while (inputBuffer.remaining() >= 4) {
            var l = inputBuffer.short.toDouble()
            var r = inputBuffer.short.toDouble()
            if (current.mono) { val m = (l+r)*.5; l=m; r=m }
            for (filter in left) l=filter.process(l)
            for (filter in right) r=filter.process(r)
            if (mix > 0) {
                lLow += smoothing*(l-lLow); rLow += smoothing*(r-rLow)
                l = l*(1-mix)+rLow*mix; r = r*(1-mix)+lLow*mix
            }
            output.putShort((l*lGain).roundToInt().coerceIn(-32768,32767).toShort())
            output.putShort((r*rGain).roundToInt().coerceIn(-32768,32767).toShort())
        }
        output.put(inputBuffer)
        output.flip()
    }
}

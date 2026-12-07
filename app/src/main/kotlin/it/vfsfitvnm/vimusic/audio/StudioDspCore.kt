package it.vfsfitvnm.vimusic.audio

import kotlin.math.*

internal val studioBandHz = listOf(31,63,125,250,500,1000,2000,4000,8000,16000)

internal data class StudioBand(val hz: Int, val db: Int, val q100: Int = 140)
internal data class StudioDspConfig(
    val bands: List<Int> = List(10) { 0 },
    val balance: Int = 0,
    val mono: Boolean = false,
    val preamp: Int = 0,
    val bass: Int = 0,
    val vocal: Int = 0,
    val parametric: StudioBand = StudioBand(1000,0),
    val crossfeed: Int = 0
) {
    val filters: List<StudioBand> get() = studioBandHz.zip(bands).map { StudioBand(it.first,it.second) } +
        listOf(StudioBand(80,bass,70),StudioBand(2200,vocal,90),parametric)
    val flat: Boolean get() = bands.all { it == 0 } && balance == 0 && !mono && preamp == 0 &&
        bass == 0 && vocal == 0 && parametric.db == 0 && crossfeed == 0
    // Reduce gain for stacked boosts. This is headroom, not a true-peak limiter.
    val gain: Double get() = 10.0.pow(minOf(preamp.toDouble(), -filters.sumOf { maxOf(it.db,0) }.toDouble()) / 20.0)
}

internal fun parseStudioBands(raw: String?): List<Int> =
    raw?.split(',')?.map { it.toIntOrNull()?.coerceIn(-6,6) ?: 0 }
        ?.takeIf { it.size == studioBandHz.size } ?: List(10) { 0 }

internal class StudioBiquad(rate: Int, band: StudioBand) {
    private val a = 10.0.pow(band.db / 40.0)
    private val w = 2 * PI * band.hz / rate
    private val alpha = sin(w) / (2 * (band.q100 / 100.0))
    private val a0 = 1 + alpha / a
    private val b0 = (1 + alpha * a) / a0
    private val b1 = -2 * cos(w) / a0
    private val b2 = (1 - alpha * a) / a0
    private val a1 = -2 * cos(w) / a0
    private val a2 = (1 - alpha / a) / a0
    private var z1 = 0.0
    private var z2 = 0.0
    fun process(x: Double): Double {
        val y = b0*x+z1
        z1 = b1*x-a1*y+z2
        z2 = b2*x-a2*y
        return y
    }
}

/** Metadata-based attenuation only; never amplify unknown or quiet sources. */
internal fun normalizationGain(loudnessDb: Float?): Double {
    if (loudnessDb == null || !loudnessDb.isFinite()) return 1.0
    val attenuationDb = (-loudnessDb.toDouble() - 5.0).coerceIn(-12.0, 0.0)
    return 10.0.pow(attenuationDb / 20.0)
}

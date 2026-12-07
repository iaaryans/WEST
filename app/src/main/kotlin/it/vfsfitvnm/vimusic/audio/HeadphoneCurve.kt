package it.vfsfitvnm.vimusic.audio

import kotlin.math.ln

/** User-provided AutoEq GraphicEQ text only. No third-party profile database is bundled. */
internal data class HeadphonePoint(val hz: Double, val db: Double)

internal data class HeadphoneCurve(val points: List<HeadphonePoint>) {
    /** Log-frequency interpolation for preview; not an applied or fitted filter. */
    fun gainAt(hz: Double): Double {
        require(hz.isFinite() && hz > 0)
        if (hz <= points.first().hz) return points.first().db
        if (hz >= points.last().hz) return points.last().db
        val right = points.indexOfFirst { it.hz >= hz }
        val a = points[right - 1]
        val b = points[right]
        val fraction = ln(hz / a.hz) / ln(b.hz / a.hz)
        return a.db + (b.db - a.db) * fraction
    }

    fun graphicEqText(): String = "GraphicEQ: " + points.joinToString("; ") { "${it.hz} ${it.db}" }
}

internal const val MAX_HEADPHONE_PROFILE_CHARS = 64 * 1024
internal const val MAX_HEADPHONE_PROFILE_POINTS = 1024

internal fun parseHeadphoneCurve(text: String): HeadphoneCurve? {
    if (text.length > MAX_HEADPHONE_PROFILE_CHARS) return null
    val content = text.trim().removePrefix("\uFEFF").trim()
    if (!content.startsWith("GraphicEQ:", ignoreCase = true)) return null
    val body = content.substringAfter(':').trim().removeSuffix(";")
    val items = body.split(';')
    if (items.size !in 2..MAX_HEADPHONE_PROFILE_POINTS) return null
    val points = mutableListOf<HeadphonePoint>()
    for (item in items) {
        val parts = item.trim().split(Regex("\\s+"))
        if (parts.size != 2) return null
        val hz = parts[0].toDoubleOrNull() ?: return null
        val db = parts[1].toDoubleOrNull() ?: return null
        if (!hz.isFinite() || !db.isFinite() || hz !in 10.0..30000.0 || db !in -40.0..40.0) return null
        if (points.isNotEmpty() && hz <= points.last().hz) return null
        points.add(HeadphonePoint(hz, db))
    }
    return HeadphoneCurve(points.toList())
}

internal data class SavedHeadphoneCurve(val name: String, val curve: HeadphoneCurve) {
    fun encode(): String = name.replace('\n', ' ').replace('\r', ' ').take(80) + "\n" + curve.graphicEqText()

    companion object {
        fun decode(value: String): SavedHeadphoneCurve? {
            val name = value.substringBefore('\n').take(80)
            if (name.isBlank() || !value.contains('\n')) return null
            val curve = parseHeadphoneCurve(value.substringAfter('\n')) ?: return null
            return SavedHeadphoneCurve(name, curve)
        }
    }
}

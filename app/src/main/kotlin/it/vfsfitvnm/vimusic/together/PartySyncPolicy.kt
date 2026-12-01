package it.vfsfitvnm.vimusic.together

import kotlin.math.abs

internal object PartySyncPolicy {
    fun validPosition(position: Long, duration: Long): Boolean =
        position in 0L..86_400_000L && (duration <= 0L || position <= duration + 5000L)

    fun target(position: Long, anchor: Long, now: Long, playing: Boolean, duration: Long): Long {
        val start = position.coerceIn(0L, 86_400_000L)
        val elapsed = if (playing) (now - anchor).coerceIn(0L, 86_400_000L) else 0L
        return (start + elapsed).coerceAtMost(if (duration > 0L) duration else 86_400_000L)
    }

    fun shouldSeek(drift: Long, changed: Boolean, ready: Boolean, sinceSeek: Long): Boolean {
        val error = abs(drift)
        return when {
            changed -> error >= 250L
            ready -> error >= 400L && sinceSeek >= 500L
            error >= 1200L -> sinceSeek >= 2000L
            error >= 400L -> sinceSeek >= 4000L
            else -> false
        }
    }

    fun speed(drift: Long): Float =
        if (abs(drift) < 60L) 1f else (1f + drift.toFloat() / 8000f).coerceIn(.97f, 1.03f)
}

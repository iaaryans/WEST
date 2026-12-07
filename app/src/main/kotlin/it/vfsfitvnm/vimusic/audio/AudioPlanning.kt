package it.vfsfitvnm.vimusic.audio

import it.vfsfitvnm.innertube.models.PlayerResponse.StreamingData.AdaptiveFormat

/** Pure, testable planning. The existing resolver is unchanged until playback/cache migration is validated. */
internal enum class PlannedAudioQuality { DataSaver, Standard, High }

internal fun plannedAudioFormat(
    formats: List<AdaptiveFormat>, quality: PlannedAudioQuality, pinnedItag: Int? = null
): AdaptiveFormat? {
    val candidates = formats.filter {
        !it.url.isNullOrBlank() && it.itag > 0 &&
            (it.mimeType.startsWith("audio/webm", true) || it.mimeType.startsWith("audio/mp4", true))
    }
    // Never splice a different format into partially cached content.
    if (pinnedItag != null) return candidates.firstOrNull { it.itag == pinnedItag }
    fun bitrate(f: AdaptiveFormat): Long = (f.averageBitrate ?: f.bitrate ?: 0L).coerceAtLeast(0L)
    val measured = candidates.filter { bitrate(it) > 0L }.sortedWith(compareBy<AdaptiveFormat> { bitrate(it) }.thenBy { it.itag })
    if (measured.isEmpty()) return candidates.firstOrNull { it.itag == 251 } ?: candidates.firstOrNull { it.itag == 140 } ?: candidates.firstOrNull()
    return when (quality) {
        PlannedAudioQuality.High -> measured.last()
        PlannedAudioQuality.Standard -> measured.lastOrNull { bitrate(it) <= 160000L } ?: measured.first()
        PlannedAudioQuality.DataSaver -> measured.lastOrNull { bitrate(it) <= 64000L } ?: measured.first()
    }
}

/** Versioned future cache keys. No existing cached files are renamed or deleted. */
internal fun plannedAudioCacheKey(mediaId: String, itag: Int): String {
    require(mediaId.isNotBlank() && itag > 0)
    return "west-audio-v2:$itag:$mediaId"
}

internal data class PrefetchConditions(
    val enabled: Boolean, val unmetered: Boolean, val playing: Boolean, val inTogether: Boolean,
    val repeatOne: Boolean, val currentId: String?, val nextId: String?, val bufferedAheadMs: Long,
    val remainingMs: Long, val cachedBytes: Long
)

internal const val PERSONAL_PREFETCH_LIMIT_BYTES = 512L * 1024

/** One bounded next-track prefix, only when current playback is sufficiently buffered. */
internal fun plannedPrefetchBytes(input: PrefetchConditions): Long {
    if (!input.enabled || !input.unmetered || !input.playing || input.inTogether || input.repeatOne ||
        input.currentId.isNullOrBlank() || input.nextId.isNullOrBlank() || input.currentId == input.nextId ||
        input.bufferedAheadMs < 20000 || input.remainingMs !in 10000L..60000L || input.cachedBytes < 0) return 0
    return (PERSONAL_PREFETCH_LIMIT_BYTES - input.cachedBytes.coerceAtMost(PERSONAL_PREFETCH_LIMIT_BYTES)).coerceAtLeast(0)
}

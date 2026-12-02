package it.vfsfitvnm.vimusic.intelligence

/**
 * Pure Kotlin queue policy. Manual/search selections retain their ordering; only
 * automatically discovered radio candidates are personalized and re-ranked.
 * No network, Android or player dependency: deterministic and unit-testable.
 */
internal object SmartQueueRanker {
    const val STYLE_KEY = "westSmartQueueStyle"
    const val DEFAULT_STYLE = "Similar"

    data class Track(val id: String, val title: String = "", val artist: String = "")

    data class Signals(
        val preferredArtists: Set<String> = emptySet(),
        val preferredSongs: Set<String> = emptySet(),
        val favoriteSongs: Set<String> = emptySet(),
        val recentlyPlayed: Set<String> = emptySet(),
        val artistAffinity: Map<String, Int> = emptyMap(),
        val mutedSongs: Set<String> = emptySet(),
        val boostedSongs: Set<String> = emptySet(),
        val discoveryPercent: Int = 35,
        val style: String = DEFAULT_STYLE,
        val skippedSongs: Set<String> = emptySet()
    )

    private fun normalize(value: String): String =
        value.lowercase().filter(Char::isLetterOrDigit)

    private fun artistKeys(value: String): Set<String> =
        value.split(Regex("(?i)\\s*(?:,|;|&|\\bfeat\\.?\\s+|\\bft\\.?\\s+)\\s*"))
            .map(::normalize).filter(String::isNotEmpty).toSet()

    private val versionPattern = Regex("""(?i)\b(karaoke|instrumental|cover|nightcore|sped up|slowed|remix|live|acoustic)\b""")
    private fun version(title: String) = versionPattern.find(title)?.value?.lowercase().orEmpty()

    // Script is evidence about writing systems, not a claimed song language.
    private fun script(title: String): Int {
        val devanagari = title.count { it in '\u0900'..'\u097f' }
        val arabic = title.count { it in '\u0600'..'\u06ff' }
        val latin = title.count { it in 'a'..'z' || it in 'A'..'Z' }
        return when {
            devanagari >= 3 && devanagari > arabic && devanagari > latin -> 1
            arabic >= 3 && arabic > devanagari && arabic > latin -> 2
            latin >= 4 && latin > devanagari && latin > arabic -> 3
            else -> 0
        }
    }

    private fun contextScore(current: Track?, item: Track): Double {
        if (current == null) return 0.0
        val currentScript = script(current.title)
        val itemScript = script(item.title)
        val scriptScore = if (currentScript == 0 || itemScript == 0) 0.0
            else if (currentScript == itemScript && currentScript != 3) 9.0
            else if (currentScript != itemScript && currentScript != 3 && itemScript != 3) -18.0 else 0.0
        val currentVersion = version(current.title)
        val itemVersion = version(item.title)
        val versionScore = if (itemVersion.isNotBlank() && itemVersion != currentVersion) -20.0 else 0.0
        return scriptScore + versionScore
    }

    private fun sharesArtist(a: String, b: String): Boolean =
        artistKeys(a).intersect(artistKeys(b)).isNotEmpty()

    /** A single track tap is not a request to play every visible search hit. */
    fun seedQueue(selected: Track, visible: List<Track>): List<Track> {
        if (selected.id.isBlank()) return emptyList()
        val related = visible.asSequence()
            .filter { it.id.isNotBlank() && it.id != selected.id && sharesArtist(selected.artist, it.artist) }
            .filter { version(it.title).isEmpty() || version(it.title) == version(selected.title) }
            .filterNot { normalize(it.title).isNotEmpty() && normalize(it.title) == normalize(selected.title) }
            .distinctBy { it.id }.take(2).toList()
        return listOf(selected) + related
    }

    /** Explicit collection playback retains the selected track and visible order. */
    fun searchQueue(selected: Track, visible: List<Track>, maxItems: Int = 12): List<Track> {
        if (selected.id.isBlank() || maxItems <= 0) return emptyList()
        val selectedPosition = visible.indexOfFirst { it.id == selected.id }
        val after = if (selectedPosition < 0) visible else visible.drop(selectedPosition + 1)
        val before = if (selectedPosition < 0) emptyList() else visible.take(selectedPosition)
        return (listOf(selected) + after + before)
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(maxItems)
    }

    /**
     * Rank discovery only, never a user-curated queue. The catalog supplies
     * related candidates; WEST applies the user's actual preferences and history.
     */
    fun radioQueue(
        candidates: List<Track>,
        current: Track?,
        existingIds: Set<String>,
        signals: Signals,
        limit: Int = 16
    ): List<Track> {
        if (limit <= 0) return emptyList()
        val currentArtist = current?.artist.orEmpty()
        val preferredKeys = signals.preferredArtists.flatMap { artistKeys(it) }.toSet()
        val affinities = mutableMapOf<String, Int>()
        signals.artistAffinity.forEach { (name, strength) ->
            artistKeys(name).forEach { key -> affinities[key] = maxOf(affinities[key] ?: 0, strength) }
        }
        val discovery = signals.discoveryPercent.coerceIn(0, 100) / 100.0
        val artistWeight = when (signals.style) {
            "Discover" -> 8.0
            "Balanced" -> 20.0
            else -> 32.0
        }
        val tasteCap = when (signals.style) {
            "Discover" -> 6.0
            "Balanced" -> 18.0
            else -> 12.0
        }

        // Provider radio order is our strongest cross-artist similarity signal.
        // Do not invent genre, language, tempo or mood metadata.
        val ranked = candidates.asSequence()
            .filter { it.id.isNotBlank() && it.id != current?.id && it.id !in existingIds && it.id !in signals.mutedSongs }
            .filterNot { current != null && normalize(current.title).isNotEmpty() &&
                normalize(it.title) == normalize(current.title) && sharesArtist(it.artist, currentArtist) }
            .distinctBy { it.id }
            .mapIndexed { position, item ->
                val keys = artistKeys(item.artist)
                val sameArtist = sharesArtist(item.artist, currentArtist)
                val preferred = keys.any { it in preferredKeys }
                val affinity = keys.maxOfOrNull { affinities[it] ?: 0 } ?: 0
                val providerScore = (30 - position.coerceAtMost(30)) * 3.0
                val personalization = (
                    (if (preferred) 8.0 else 0.0) +
                    (if (item.id in signals.preferredSongs) 5.0 else 0.0) +
                    (if (item.id in signals.favoriteSongs) 5.0 else 0.0) +
                    (if (item.id in signals.boostedSongs) 6.0 else 0.0) +
                    affinity.coerceIn(0, 8) * .5
                ).coerceAtMost(tasteCap) * (1.0 - discovery * .35)
                val repeatPenalty = if (item.id in signals.recentlyPlayed) {
                    if (signals.style == "Discover") 24.0 else 16.0
                } else 0.0
                val skipPenalty = if (item.id in signals.skippedSongs) 48.0 else 0.0
                item to (providerScore + (if (sameArtist) artistWeight else 0.0) + personalization + contextScore(current, item) - repeatPenalty - skipPenalty)
            }
            .sortedByDescending { it.second }
            .toList()

        // Do not force artist rotation over a more relevant next track.
        val chosen = ArrayList<Track>(limit)
        val versions = HashSet<Pair<String, Set<String>>>()
        for ((track, _) in ranked) {
            val title = normalize(track.title)
            val keys = artistKeys(track.artist)
            if (title.isNotEmpty() && keys.isNotEmpty() && !versions.add(title to keys)) continue
            chosen += track
            if (chosen.size >= limit) break
        }
        return chosen
    }
}

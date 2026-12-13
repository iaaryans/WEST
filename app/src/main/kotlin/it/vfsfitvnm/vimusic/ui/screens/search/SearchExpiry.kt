package it.vfsfitvnm.vimusic.ui.screens.search

internal object SearchExpiry {
    const val window = 48L * 60 * 60 * 1000
    fun remaining(start:Long, now:Long):Long {
        if(start<=0 || start>now) return 0
        return (window-(now-start)).coerceAtLeast(0)
    }
}

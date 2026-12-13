package it.vfsfitvnm.vimusic

import java.time.LocalDateTime

internal class WinterClock(
    private val localNow: () -> LocalDateTime,
    private val elapsedMs: () -> Long
) {
    private var anchor: LocalDateTime? = null
    private var start=0L
    fun select(value:LocalDateTime?) {
        start=elapsedMs()
        anchor=value
    }
    fun now():LocalDateTime = anchor?.plusNanos((elapsedMs()-start)*1000000L) ?: localNow()
    companion object {
        private val first=java.time.LocalDate.of(2026,12,19).toEpochDay()
        fun dayAt(value:LocalDateTime)=(value.toLocalDate().toEpochDay()-first).toInt()
    }
}

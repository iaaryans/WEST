package it.vfsfitvnm.vimusic.together

/** NTP-style midpoint estimates on a monotonic clock. Keep only a fresh batch. */
internal class PartyClock {
    data class Sample(val offset: Long, val rtt: Long)
    // Heartbeats measure current transport delay independently of clock alignment.
    private var heartbeat: Long? = null
    private val recent = mutableListOf<Long>()

    fun resetNetwork() {
        heartbeat = null
        recent.clear()
        begin()
    }

    fun sentHeartbeat(now: Long) { heartbeat = now }

    fun heartbeatRtt(sentAt: Long, now: Long): Long? {
        if (heartbeat != sentAt) return null
        heartbeat = null
        val elapsed = now - sentAt
        if (elapsed !in 0L..5000L) return null
        recent.add(elapsed)
        if (recent.size > 3) recent.removeAt(0)
        return recent.sorted()[recent.size / 2]
    }

    private val sent = mutableSetOf<Long>()
    private val samples = mutableListOf<Sample>()

    fun begin() {
        sent.clear()
        samples.clear()
    }

    fun markSent(now: Long) {
        if (sent.size < 16) sent.add(now)
    }

    fun receive(sentAt: Long, receivedAt: Long, serverAt: Long): Sample? {
        if (!sent.remove(sentAt)) return null
        val rtt = receivedAt - sentAt
        if (rtt !in 0L..2500L || serverAt <= 0L) return null
        samples.add(Sample(serverAt - (sentAt + rtt / 2L), rtt))
        return estimate()
    }

    fun estimate(): Sample? {
        if (samples.size < 3) return null
        val best = samples.sortedBy { it.rtt }.take(3)
        return Sample(best.map { it.offset }.sorted()[1], best.map { it.rtt }.sorted()[1])
    }
}

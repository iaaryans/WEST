package it.vfsfitvnm.vimusic.together

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.abs

/** Server-authoritative rooms. All player access happens on its main looper. */
object WestTogether {
    const val DEFAULT_SERVER = "https://west-together.onrender.com"
    data class Room(val code: String = "", val status: String = "", val members: List<Pair<String, String>> = emptyList(),
                    val host: Boolean = false, val hostOnly: Boolean = false, val track: String = "", val busy: Boolean = false,
                    val capacity: Int = 5, val connectedMembers: Set<String> = emptySet(),
                    val upcoming: List<QueueEntry> = emptyList(), val activity: List<String> = emptyList(),
                    val latencyMs: Long? = null, val playing: Boolean = false)
    data class QueueEntry(val index: Int, val id: String, val title: String, val artist: String)
    data class Preview(val code: String, val host: String, val members: Int, val capacity: Int, val full: Boolean)
    suspend fun preview(code: String): Preview = withContext(Dispatchers.IO) {
        require(code.matches(Regex("[A-Z0-9]{6}"))) { "Enter a valid room code." }
        http.newCall(Request.Builder().url("$DEFAULT_SERVER/api/parties/$code/preview").build()).execute().use { response ->
            val data = runCatching { JSONObject(response.body?.string().orEmpty()) }.getOrNull()
            if (!response.isSuccessful) error(when (response.code) {
                404 -> "Party not found or expired."
                429 -> "Too many attempts. Try again shortly."
                else -> "Couldn't reach the party. Try again."
            })
            val obj = data ?: error("Couldn't read party details.")
            Preview(obj.getString("code"), obj.optString("hostName"), obj.optInt("memberCount"),
                obj.optInt("maxMembers", 5), obj.optBoolean("isFull"))
        }
    }
    private val mutable = MutableStateFlow(Room())
    val room = mutable.asStateFlow()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    // Free Render instances may need time to wake before the first response.
    private val http = OkHttpClient.Builder().connectTimeout(30, TimeUnit.SECONDS).readTimeout(75, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS).build()
    private var player: Player? = null
    private var socket: WebSocket? = null
    private var session: Session? = null
    private var generation = 0
    private var applying = false
    private var suppressUntil = 0L
    private var clockSynced = false
    private var pendingSeed = false
    private var lastCorrectionAt = 0L
    private var publishJob: Job? = null
    private var quietUntil = 0L
    private var awaitPlayback = -1L
    private var awaitQueue = -1L
    private var driftStrikes = 0
    private var lastAnchor = Long.MIN_VALUE
    private var lastPosition = Long.MIN_VALUE
    private var lastTrackId: String? = null
    private var lastPlaying = false
    private var remoteTransport: Boolean? = null
    private var locallyPaused = false
    private var focusLost = false
    private var retryDelay = 1000L
    private data class PersonalQueue(val items: List<MediaItem>, val index: Int, val position: Long, val playing: Boolean)
    private var personalQueue: PersonalQueue? = null
    private var playback: JSONObject? = null
    private var queue = JSONArray()
    private var queueSeq = -1L
    private var offset = 0L
    private var bestRtt = Long.MAX_VALUE
    private var correction: Job? = null
    private var scheduled: Job? = null
    private var desiredPlay = false
    private var oldRepeat = Player.REPEAT_MODE_OFF
    private var oldShuffle = false
    private var reconnect: Job? = null
    private var disconnectedAt = 0L
    private data class Session(val base: String, val code: String, val token: String, val member: String)
    val active get() = session != null

    // Adapted from BitChord PartySync (GPL-3.0): debounce local intent and
    // wait for authoritative sequence acknowledgements before reconciliation.
    private val listener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!active || applying || mutable.value.status != "Connected") return
            if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS) {
                focusLost = true
                scheduled?.cancel()
                publishJob?.cancel()
                clearPending()
                return
            }
            if (reason != Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) return
            if (SystemClock.elapsedRealtime() < suppressUntil && remoteTransport == playWhenReady) return
            if (focusLost) {
                focusLost = false
                reconcile(true)
                return
            }
            if (mutable.value.hostOnly && !mutable.value.host) {
                locallyPaused = !playWhenReady
                if (playWhenReady) reconcile(true)
                return
            }
            localIntent()
        }

        override fun onEvents(player: Player, events: Player.Events) {
            if (!active || applying || focusLost || mutable.value.status != "Connected") return
            if (SystemClock.elapsedRealtime() < suppressUntil) return
            if (!events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION,
                    Player.EVENT_POSITION_DISCONTINUITY)) return
            if (mutable.value.hostOnly && !mutable.value.host) {
                reconcile(true)
                return
            }
            localIntent()
        }
    }

    private fun clearPending() {
        quietUntil = 0L
        awaitPlayback = -1L
        awaitQueue = -1L
    }

    private fun localIntent() {
        if (!active || mutable.value.status != "Connected" || focusLost) return
        if (mutable.value.hostOnly && !mutable.value.host) return
        scheduled?.cancel()
        quietUntil = SystemClock.elapsedRealtime() + 4500L
        awaitPlayback = Long.MAX_VALUE
        awaitQueue = Long.MAX_VALUE
        publishJob?.cancel()
        publishJob = scope.launch {
            delay(120L)
            publishLocal()
        }
    }

    private fun acknowledge() {
        if ((playback?.optLong("seq", -1L) ?: -1L) >= awaitPlayback && queueSeq >= awaitQueue) clearPending()
    }

    private fun publishLocal() {
        val p = player ?: run { clearPending(); return }
        val item = p.currentMediaItem ?: run { clearPending(); return }
        if (!item.mediaId.matches(Regex("[A-Za-z0-9_-]{11}"))) { clearPending(); return }
        if (mutable.value.status != "Connected" || focusLost || (mutable.value.hostOnly && !mutable.value.host)) {
            clearPending()
            return
        }
        val state = playback ?: run { clearPending(); return }
        val basePlayback = state.optLong("seq", 0L)
        val baseQueue = queueSeq.coerceAtLeast(0L)
        var playbackControls = 0
        var queueControls = 0
        val current = p.currentMediaItemIndex.coerceAtLeast(0)
        val start = (current - 10).coerceAtLeast(0)
        val localItems = (start until minOf(p.mediaItemCount, current + 26)).map { p.getMediaItemAt(it) }
            .filter { it.mediaId.matches(Regex("[A-Za-z0-9_-]{11}")) }
        val localIds = localItems.map { it.mediaId }
        val currentIndex = (start until current).count { p.getMediaItemAt(it).mediaId.matches(Regex("[A-Za-z0-9_-]{11}")) }
        val remoteIds = (0 until queue.length()).mapNotNull { queue.optJSONObject(it)?.optString("videoId") }
        if (localIds != remoteIds && currentIndex in localItems.indices) {
            val items = JSONArray()
            localItems.forEach { items.put(it.track()) }
            if (sendControl("setQueue", JSONObject().put("queue", items).put("queueIndex", currentIndex))) queueControls++
        }
        val position = p.currentPosition.coerceAtLeast(0L)
        val playing = p.playWhenReady
        when {
            state.optJSONObject("track")?.optString("videoId") != item.mediaId -> {
                val track = item.track().apply { if (p.duration > 0) put("durationMs", p.duration) }
                val fields = JSONObject().put("track", track).put("positionMs", position)
                    .put("isPlaying", playing).put("queueIndex", currentIndex)
                if (sendControl("setTrack", fields)) playbackControls++
            }
            state.optBoolean("isPlaying") != playing -> {
                if (sendControl(if (playing) "play" else "pause", JSONObject().put("positionMs", position))) playbackControls++
            }
            clockSynced && abs(position - targetPosition(state)) > 650L -> {
                if (sendControl("seek", JSONObject().put("positionMs", position))) playbackControls++
            }
        }
        awaitPlayback = basePlayback + playbackControls + queueControls
        awaitQueue = baseQueue + queueControls
        if (playbackControls == 0 && queueControls == 0) clearPending() else acknowledge()
    }

    private fun targetPosition(state: JSONObject): Long =
        (state.optLong("positionMs") + if (state.optBoolean("isPlaying"))
            (SystemClock.elapsedRealtime() + offset - state.optLong("anchorMs")).coerceAtLeast(0L) else 0L).coerceAtLeast(0L)

    fun attach(value: Player) {
        player?.removeListener(listener)
        player = value
        value.addListener(listener)
    }
    fun detach() {
        leave()
        player?.removeListener(listener)
        player = null
    }
    fun enter(context: Context, address: String, nickname: String, code: String?, capacity: Int = 5) {
        if (active || mutable.value.busy) return
        val base = address.trim().trimEnd('/')
        val url = base.toHttpUrlOrNull()
        if (url == null || !url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() ||
            url.encodedPath != "/" || url.query != null || url.fragment != null || nickname.isBlank()) {
            mutable.value = Room(status = "Enter an HTTPS server address and nickname")
            return
        }
        val normalized = code?.trim()?.uppercase(java.util.Locale.ROOT)
        if (normalized != null && !normalized.matches(Regex("[A-Z0-9]{6}"))) {
            mutable.value = Room(status = "Enter a six-character room code")
            return
        }
        val prefs = context.getSharedPreferences("west_together", Context.MODE_PRIVATE)
        val id = prefs.getString("device", null) ?: UUID.randomUUID().toString()
        prefs.edit().putString("device", id).putString("server", base).putString("nickname", nickname.trim()).apply()
        val attempt = ++generation
        mutable.value = Room(status = "Connecting…", busy = true)
        scope.launch {
            try {
                withTimeoutOrNull(10_000L) { while (player == null && attempt == generation) delay(100) }
                if (attempt != generation) return@launch
                if (player == null) error("Player is starting. Try again.")
                val body = JSONObject().put("userId", id).put("deviceId", id).put("displayName", nickname.trim().take(40))
                if (normalized == null) body.put("maxMembers", capacity.coerceIn(2, 10))
                val endpoint = if (normalized == null) "/api/parties" else "/api/parties/$normalized/join"
                val request = Request.Builder().url(base + endpoint).post(body.toString().toRequestBody("application/json".toMediaType())).build()
                val result = withContext(Dispatchers.IO) {
                    http.newCall(request).execute().use {
                        val data = runCatching { JSONObject(it.body?.string().orEmpty()) }.getOrNull()
                        if (!it.isSuccessful) error(when (it.code) {
                            404 -> "Room not found or expired. Check the invitation."
                            429 -> "Too many attempts. Please try again shortly."
                            502, 503, 504 -> "Server is waking up. Try again shortly."
                            else -> data?.optString("message")?.takeIf { message -> message.isNotBlank() } ?: "Could not join room"
                        })
                        data ?: error("Server unavailable. Try again.")
                    }
                }
                if (attempt != generation) return@launch
                val s = Session(base, result.getString("code"), result.getString("token"), result.getJSONObject("you").getString("memberId"))
                session = s
                playback = null
                queue = JSONArray()
                queueSeq = -1L
                bestRtt = Long.MAX_VALUE
                clockSynced = false
                pendingSeed = normalized == null
                clearPending()
                driftStrikes = 0
                lastAnchor = Long.MIN_VALUE
                lastPosition = Long.MIN_VALUE
                lastTrackId = null
                remoteTransport = null
                focusLost = false
                locallyPaused = false
                retryDelay = 1000L
                suppressUntil = 0L
                lastCorrectionAt = 0L
                disconnectedAt = 0
                offset = (result.optJSONObject("party")?.optLong("serverMs", System.currentTimeMillis())
                    ?: System.currentTimeMillis()) - SystemClock.elapsedRealtime()
                player?.let {
                    personalQueue = PersonalQueue((0 until it.mediaItemCount).map { index -> it.getMediaItemAt(index) },
                        it.currentMediaItemIndex, it.currentPosition, it.playWhenReady)
                    oldRepeat = it.repeatMode
                    oldShuffle = it.shuffleModeEnabled
                    it.repeatMode = Player.REPEAT_MODE_OFF
                    it.shuffleModeEnabled = false
                }
                mutable.value = Room(code = s.code, status = "Connecting…")
                result.optJSONObject("party")?.let { snapshot ->
                    updateMembers(snapshot)
                    snapshot.optJSONObject("queue")?.let(::updateQueue)
                    playback = snapshot.optJSONObject("playback")
                }
                connect(s, attempt)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (attempt == generation) mutable.value = Room(status = e.message ?: "Connection failed")
            }
        }
    }

    private fun connect(s: Session, attempt: Int) {
        val request = Request.Builder().url(s.base + "/ws/parties/" + s.code)
            .header("Authorization", "Bearer " + s.token).build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                scope.launch {
                    if (generation != attempt || socket != ws) { ws.cancel(); return@launch }
                    correction?.cancel()
                    correction = scope.launch {
                        repeat(4) {
                            send(JSONObject().put("type", "ping").put("clientMs", SystemClock.elapsedRealtime()))
                            delay(300)
                        }
                        var lastPing = SystemClock.elapsedRealtime()
                        while (isActive) {
                            delay(700L)
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastPing >= 5000L) {
                                send(JSONObject().put("type", "ping").put("clientMs", now))
                                player?.let { p -> send(JSONObject().put("type", "report")
                                    .put("positionMs", p.currentPosition).put("isPlaying", p.isPlaying)) }
                                lastPing = now
                            }
                            reconcile(false)
                        }
                    }
                }
            }
            override fun onMessage(ws: WebSocket, text: String) {
                scope.launch {
                    if (generation != attempt || socket != ws) return@launch
                    runCatching { receive(JSONObject(text)) }.onFailure { Log.w("WestTogether", "Invalid party frame", it) }
                }
            }
            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                scope.launch {
                    if (generation == attempt && socket == ws) {
                        if (response?.code == 401 || response?.code == 404) {
                            leave(false)
                            mutable.value = Room(status = "Room not found or expired. Check the invitation.")
                        } else lost(s, attempt)
                    }
                }
            }
            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                scope.launch { if (generation == attempt && socket == ws) lost(s, attempt) }
            }
        })
    }
    private fun lost(s: Session, attempt: Int) {
        correction?.cancel()
        scheduled?.cancel()
        clockSynced = false
        publishJob?.cancel()
        clearPending()
        bestRtt = Long.MAX_VALUE
        mutable.value = mutable.value.copy(status = "Reconnecting…")
        if (disconnectedAt == 0L) disconnectedAt = SystemClock.elapsedRealtime()
        
        reconnect?.cancel()
        reconnect = scope.launch {
            delay(retryDelay / 2 + kotlin.random.Random.nextLong(retryDelay + 1))
            retryDelay = (retryDelay * 2).coerceAtMost(30_000L)
            if (generation == attempt && session == s) connect(s, attempt)
        }
    }
    private fun receive(frame: JSONObject) {
        when (frame.optString("type")) {
            "pong" -> {
                val now = SystemClock.elapsedRealtime()
                val then = frame.optLong("clientMs")
                val rtt = now - then
                if (rtt in 0..bestRtt && frame.has("serverMs")) {
                    bestRtt = rtt
                    offset = frame.optLong("serverMs") - (now + then) / 2
                    val first = !clockSynced
                    clockSynced = true
                    mutable.value = mutable.value.copy(latencyMs = rtt)
                    if (first) reconcile(true)
                }
            }
            "welcome" -> {
                disconnectedAt = 0
                retryDelay = 1000L
                clearPending()
                val p = frame.getJSONObject("party")
                updateMembers(p)
                updateQueue(p.getJSONObject("queue"))
                playback = p.getJSONObject("playback")
                refreshPartyPlayback()
                mutable.value = mutable.value.copy(status = "Connected")
                pendingSeed = false
                reconcile(true)
            }
            "state" -> {
                val next = frame.getJSONObject("playback")
                val previous = playback?.optLong("seq", -1) ?: -1
                if (next.optLong("seq") < previous) return
                playback = next
                refreshPartyPlayback()
                acknowledge()
                if (next.optLong("queueSeq") != queueSeq) send(JSONObject().put("type", "syncQueue"))
                reconcile(next.optLong("seq") > previous)
            }
            "queue" -> {
                updateQueue(frame.getJSONObject("queue"))
                refreshPartyPlayback()
                acknowledge()
                if (playback?.optLong("queueSeq") == queueSeq) reconcile(true)
            }
            "members" -> {
                updateMembers(frame)
                if (!mutable.value.hostOnly || mutable.value.host) locallyPaused = false
                reconcile(true)
            }
            "activity" -> {
                val detail = frame.optString("detail").take(160)
                val by = frame.optString("by").take(40)
                if (detail.isNotBlank()) mutable.value = mutable.value.copy(
                    activity = (listOf(if (by.isBlank()) detail else "$by · $detail") + mutable.value.activity).take(30))
            }
            "bye" -> { leave(false); mutable.value = Room(status = "Session ended") }
            "error" -> {
                val reason = frame.optString("error")
                if (reason == "bad_token" || reason == "no_such_party") {
                    leave(false)
                    mutable.value = Room(status = "Room not found or expired. Check the invitation.")
                } else {
                    Log.w("WestTogether", "Party control rejected: " + reason)
                    clearPending()
                    send(JSONObject().put("type", "sync"))
                    send(JSONObject().put("type", "syncQueue"))
                    reconcile(true)
                }
            }
        }
    }
    private fun updateMembers(obj: JSONObject) {
        val members = obj.optJSONArray("members") ?: return
        val list = (0 until members.length()).map { members.getJSONObject(it) }
        mutable.value = mutable.value.copy(members = list.map { it.getString("memberId") to
                (it.optString("displayName") + if (it.optBoolean("isHost")) " · Host" else "") },
            host = list.any { it.optString("memberId") == session?.member && it.optBoolean("isHost") },
            hostOnly = obj.optBoolean("hostOnlyControl", mutable.value.hostOnly),
            capacity = obj.optInt("maxMembers", mutable.value.capacity),
            connectedMembers = list.filter { it.optBoolean("connected") }.map { it.optString("memberId") }.toSet())
    }
    private fun updateQueue(obj: JSONObject) {
        val seq = obj.optLong("seq")
        if (seq >= queueSeq) { queueSeq = seq; queue = obj.optJSONArray("items") ?: JSONArray() }
    }
    private fun refreshPartyPlayback() {
        val state = playback ?: return
        val current = state.optInt("queueIndex", -1)
        val upcoming = if (state.optLong("queueSeq") == queueSeq) (0 until queue.length()).mapNotNull { index ->
            val item = queue.optJSONObject(index) ?: return@mapNotNull null
            if (index <= current) null else QueueEntry(index, item.optString("videoId"), item.optString("title"), item.optString("artist"))
        } else emptyList()
        mutable.value = mutable.value.copy(track = state.optJSONObject("track")?.optString("title").orEmpty(),
            playing = state.optBoolean("isPlaying"), upcoming = upcoming)
    }

    private fun reconcile(force: Boolean) {
        val p = player ?: return
        val state = playback ?: return
        if (mutable.value.status != "Connected" || focusLost || SystemClock.elapsedRealtime() < quietUntil) return
        if (p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) return
        val track = state.optJSONObject("track")
        if (track == null) {
            if (mutable.value.host && clockSynced && p.currentMediaItem?.mediaId?.matches(Regex("[A-Za-z0-9_-]{11}")) == true) {
                quietUntil = SystemClock.elapsedRealtime() + 4500L
                publishLocal()
            }
            return
        }
        val id = track.optString("videoId")
        if (!id.matches(Regex("[A-Za-z0-9_-]{11}"))) return
        mutable.value = mutable.value.copy(track = track.optString("title"))
        val playing = state.optBoolean("isPlaying") && !locallyPaused
        val position = if (clockSynced) targetPosition(state) else state.optLong("positionMs").coerceAtLeast(0L)
        val delayMs = state.optLong("anchorMs") - (SystemClock.elapsedRealtime() + offset)
        val items = (0 until queue.length()).mapNotNull { queue.optJSONObject(it) }
            .filter { it.optString("videoId").matches(Regex("[A-Za-z0-9_-]{11}")) }.map { it.toMediaItem() }
        val index = state.optInt("queueIndex", -1)
        val valid = state.optLong("queueSeq") == queueSeq && index in items.indices && items[index].mediaId == id
        if (!valid && p.currentMediaItem?.mediaId == id && state.optLong("queueSeq") != queueSeq) return
        val wanted = if (valid) items else listOf(track.toMediaItem())
        val seekIndex = if (valid) index else 0
        val same = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId } == wanted.map { it.mediaId }
        val now = SystemClock.elapsedRealtime()
        val anchorChanged = lastAnchor != state.optLong("anchorMs") || lastPosition != state.optLong("positionMs") ||
            lastTrackId != id || lastPlaying != state.optBoolean("isPlaying")
        val drift = abs(p.currentPosition - position)
        if (drift <= 1200L || p.playbackState != Player.STATE_READY) driftStrikes = 0
        else if (now - lastCorrectionAt >= 6000L) driftStrikes++
        val seek = p.currentMediaItemIndex != seekIndex ||
            (clockSynced && !locallyPaused && p.playbackState == Player.STATE_READY &&
                ((anchorChanged && drift > 350L) || driftStrikes >= 2))
        applying = true
        try {
            if (!same || seek) {
                suppressUntil = now + 450L
                if (!same) {
                    p.setMediaItems(wanted, seekIndex, position)
                    p.prepare()
                } else p.seekTo(seekIndex, position)
                lastCorrectionAt = now
                driftStrikes = 0
            }
            if (!clockSynced && playing) return
            val shouldPlayNow = playing && delayMs <= 0
            remoteTransport = shouldPlayNow
            if (p.playWhenReady != shouldPlayNow) {
                suppressUntil = now + 450L
                if (shouldPlayNow && p.playbackState == Player.STATE_IDLE) p.prepare()
                p.playWhenReady = shouldPlayNow
            }
            if (playing && delayMs > 0) {
                if (scheduled?.isActive != true || anchorChanged) {
                    scheduled?.cancel()
                    scheduled = scope.launch {
                        delay(delayMs)
                        scheduled = null
                        reconcile(true)
                    }
                }
            } else { scheduled?.cancel(); scheduled = null }
            lastAnchor = state.optLong("anchorMs")
            lastPosition = state.optLong("positionMs")
            lastTrackId = id
            lastPlaying = state.optBoolean("isPlaying")
        } finally { applying = false }
    }
    private fun JSONObject.toMediaItem(): MediaItem {
        val id = getString("videoId")
        return MediaItem.Builder().setMediaId(id).setUri(id).setCustomCacheKey(id)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(optString("title")).setArtist(optString("artist"))
                .setArtworkUri(optString("thumbnailUrl").takeIf { it.startsWith("https://") }?.let(Uri::parse)).build()).build()
    }
    private fun MediaItem.track() = JSONObject().put("videoId", mediaId)
        .put("title", mediaMetadata.title?.toString().orEmpty()).put("artist", mediaMetadata.artist?.toString().orEmpty())
        .put("thumbnailUrl", mediaMetadata.artworkUri?.toString())
    private fun send(value: JSONObject): Boolean = socket?.send(value.toString()) == true
    private fun sendControl(action: String, fields: JSONObject): Boolean =
        send(fields.put("type", "control").put("action", action))
    fun control(action: String, fields: JSONObject = JSONObject()) {
        if (mutable.value.status != "Connected") return
        if (action in listOf("next", "previous", "seek", "play", "pause", "queueMove", "queueRemove", "queueClear")) {
            if (mutable.value.hostOnly && !mutable.value.host) return
            publishJob?.cancel()
            quietUntil = SystemClock.elapsedRealtime() + 4500L
            awaitPlayback = (playback?.optLong("seq", 0L) ?: 0L) + 1L
            awaitQueue = if (action in listOf("queueMove", "queueRemove", "queueClear")) queueSeq + 1L else queueSeq
            if (!sendControl(action, fields)) clearPending()
        } else sendControl(action, fields)
    }
    fun leave(notify: Boolean = true) {
        ++generation
        val s = session
        session = null
        correction?.cancel(); reconnect?.cancel(); scheduled?.cancel(); publishJob?.cancel()
        clearPending()
        socket?.cancel(); socket = null
        playback = null
        clockSynced = false
        pendingSeed = false
        suppressUntil = 0L
        mutable.value = Room()
        if (s != null) {
            player?.let { p ->
                p.repeatMode = oldRepeat
                p.shuffleModeEnabled = oldShuffle
                personalQueue?.let { saved ->
                    if (saved.items.isNotEmpty()) {
                        p.setMediaItems(saved.items, saved.index.coerceIn(saved.items.indices), saved.position.coerceAtLeast(0L))
                        p.prepare()
                        p.playWhenReady = saved.playing
                    } else { p.pause(); p.clearMediaItems() }
                }
            }
            personalQueue = null
            locallyPaused = false
            focusLost = false
            if (notify) scope.launch(Dispatchers.IO) {
                runCatching {
                    http.newCall(Request.Builder().url(s.base + "/api/parties/" + s.code + "/leave")
                        .header("Authorization", "Bearer " + s.token).post("".toRequestBody()).build()).execute().close()
                }
            }
        }
    }
}

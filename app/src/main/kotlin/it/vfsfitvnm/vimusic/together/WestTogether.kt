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
                    val host: Boolean = false, val hostOnly: Boolean = false, val track: String = "", val busy: Boolean = false)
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

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (!active || applying || !clockSynced || SystemClock.elapsedRealtime() < suppressUntil || mutable.value.status != "Connected") return
            if (mutable.value.hostOnly && !mutable.value.host) {
                if (events.containsAny(Player.EVENT_TIMELINE_CHANGED, Player.EVENT_POSITION_DISCONTINUITY, Player.EVENT_PLAY_WHEN_READY_CHANGED)) reconcile(true)
                return
            }
            val item = player.currentMediaItem ?: return
            val changedTrack = item.mediaId != playback?.optJSONObject("track")?.optString("videoId")
            if (changedTrack && events.containsAny(Player.EVENT_MEDIA_ITEM_TRANSITION, Player.EVENT_TIMELINE_CHANGED)) {
                publishTrack(player)
            }
            if (events.contains(Player.EVENT_TIMELINE_CHANGED) &&
                (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId } !=
                (0 until queue.length()).map { queue.getJSONObject(it).optString("videoId") }) publishQueue(player)
            if (!changedTrack && events.contains(Player.EVENT_POSITION_DISCONTINUITY)) {
                val state = playback
                val expected = state?.optLong("positionMs", 0) ?: 0
                val elapsed = if (state?.optBoolean("isPlaying") == true)
                    (SystemClock.elapsedRealtime() + offset - state.optLong("anchorMs")).coerceAtLeast(0) else 0
                if (abs(player.currentPosition - expected - elapsed) > 300)
                    control("seek", JSONObject().put("positionMs", player.currentPosition))
            }
            if (!changedTrack && events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) && player.playWhenReady != desiredPlay) {
                control(if (player.playWhenReady) "play" else "pause", JSONObject().put("positionMs", player.currentPosition))
            }
        }
    }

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
    fun enter(context: Context, address: String, nickname: String, code: String?) {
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
                suppressUntil = 0L
                lastCorrectionAt = 0L
                disconnectedAt = 0
                offset = (result.optJSONObject("party")?.optLong("serverMs", System.currentTimeMillis())
                    ?: System.currentTimeMillis()) - SystemClock.elapsedRealtime()
                player?.let {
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
                        while (isActive) {
                            delay(3000)
                            send(JSONObject().put("type", "ping").put("clientMs", SystemClock.elapsedRealtime()))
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
        bestRtt = Long.MAX_VALUE
        mutable.value = mutable.value.copy(status = "Reconnecting…")
        if (disconnectedAt == 0L) disconnectedAt = SystemClock.elapsedRealtime()
        if (SystemClock.elapsedRealtime() - disconnectedAt > 40_000) {
            leave()
            mutable.value = Room(status = "Connection lost. Join the session again.")
            return
        }
        reconnect?.cancel()
        reconnect = scope.launch {
            delay(1500L + kotlin.random.Random.nextLong(1500L))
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
                    if (first) reconcile(true)
                }
            }
            "welcome" -> {
                disconnectedAt = 0
                val p = frame.getJSONObject("party")
                updateMembers(p)
                updateQueue(p.getJSONObject("queue"))
                playback = p.getJSONObject("playback")
                mutable.value = mutable.value.copy(status = "Connected")
                if (pendingSeed && playback?.optJSONObject("track") == null) {
                    pendingSeed = false
                    player?.let { publishTrack(it); publishQueue(it) }
                } else {
                    pendingSeed = false
                    reconcile(true)
                }
            }
            "state" -> {
                val next = frame.getJSONObject("playback")
                val previous = playback?.optLong("seq", -1) ?: -1
                if (next.optLong("seq") < previous) return
                playback = next
                if (next.optLong("queueSeq") != queueSeq) send(JSONObject().put("type", "syncQueue"))
                reconcile(next.optLong("seq") > previous)
            }
            "queue" -> {
                updateQueue(frame.getJSONObject("queue"))
                if (playback?.optLong("queueSeq") == queueSeq) reconcile(true)
            }
            "members" -> updateMembers(frame)
            "bye" -> { leave(false); mutable.value = Room(status = "Session ended") }
            "error" -> {
                val reason = frame.optString("error")
                if (reason == "bad_token" || reason == "no_such_party") {
                    leave(false)
                    mutable.value = Room(status = "Room not found or expired. Check the invitation.")
                } else {
                    Log.w("WestTogether", "Party control rejected: " + reason)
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
            hostOnly = obj.optBoolean("hostOnlyControl"))
    }
    private fun updateQueue(obj: JSONObject) {
        val seq = obj.optLong("seq")
        if (seq >= queueSeq) { queueSeq = seq; queue = obj.optJSONArray("items") ?: JSONArray() }
    }
    private fun reconcile(force: Boolean) {
        val p = player ?: return
        val state = playback ?: return
        val track = state.optJSONObject("track") ?: return
        if (!clockSynced || mutable.value.status != "Connected") return
        val id = track.optString("videoId")
        if (!id.matches(Regex("[A-Za-z0-9_-]{11}"))) return
        mutable.value = mutable.value.copy(track = track.optString("title"))
        val playing = state.optBoolean("isPlaying")
        val delayMs = state.optLong("anchorMs") - (SystemClock.elapsedRealtime() + offset)
        val position = state.optLong("positionMs") + if (playing) (-delayMs).coerceAtLeast(0) else 0
        desiredPlay = playing
        applying = true
        try {
            val items = (0 until queue.length()).map { queue.getJSONObject(it) }
                .filter { it.optString("videoId").matches(Regex("[A-Za-z0-9_-]{11}")) }.map { it.toMediaItem() }
            val index = state.optInt("queueIndex", -1)
            val valid = state.optLong("queueSeq") == queueSeq && index in items.indices && items[index].mediaId == id
            val wanted = if (valid) items else listOf(track.toMediaItem())
            val seekIndex = if (valid) index else 0
            val same = (0 until p.mediaItemCount).map { p.getMediaItemAt(it).mediaId } == wanted.map { it.mediaId }
            val now = SystemClock.elapsedRealtime()
            val drift = abs(p.currentPosition - position)
            val mustSeek = p.currentMediaItemIndex != seekIndex ||
                (force && drift > 350) ||
                (p.playbackState == Player.STATE_READY && drift > 1200 && now - lastCorrectionAt > 3000)
            if (!same || mustSeek || p.playWhenReady != playing) suppressUntil = now + 700
            if (!same) {
                p.setMediaItems(wanted, seekIndex, position)
                p.prepare()
                lastCorrectionAt = now
            } else if (mustSeek) {
                p.seekTo(seekIndex, position)
                lastCorrectionAt = now
            }
            scheduled?.cancel()
            if (playing && delayMs > 0) {
                p.playWhenReady = false
                scheduled = scope.launch {
                    delay(delayMs)
                    applying = true
                    try { suppressUntil = SystemClock.elapsedRealtime() + 700; p.playWhenReady = true } finally { applying = false }
                }
            } else p.playWhenReady = playing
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
    private fun publishTrack(p: Player) {
        val item = p.currentMediaItem ?: return
        if (!item.mediaId.matches(Regex("[A-Za-z0-9_-]{11}"))) return
        control("setTrack", JSONObject().put("track", item.track().apply {
            if (p.duration > 0) put("durationMs", p.duration)
        }).put("positionMs", p.currentPosition).put("isPlaying", p.playWhenReady))
    }
    private fun publishQueue(p: Player) {
        val start = p.currentMediaItemIndex.coerceAtLeast(0)
        val items = JSONArray()
        for (i in start until minOf(p.mediaItemCount, start + 26)) {
            val item = p.getMediaItemAt(i)
            if (item.mediaId.matches(Regex("[A-Za-z0-9_-]{11}"))) items.put(item.track())
        }
        if (items.length() > 0) control("setQueue", JSONObject().put("queue", items).put("queueIndex", 0))
    }
    private fun send(value: JSONObject) { socket?.send(value.toString()) }
    fun control(action: String, fields: JSONObject = JSONObject()) {
        send(fields.put("type", "control").put("action", action))
    }
    fun leave(notify: Boolean = true) {
        ++generation
        val s = session
        session = null
        correction?.cancel(); reconnect?.cancel(); scheduled?.cancel()
        socket?.cancel(); socket = null
        playback = null
        clockSynced = false
        pendingSeed = false
        suppressUntil = 0L
        mutable.value = Room()
        if (s != null) {
            player?.let { it.repeatMode = oldRepeat; it.shuffleModeEnabled = oldShuffle }
            if (notify) scope.launch(Dispatchers.IO) {
                runCatching {
                    http.newCall(Request.Builder().url(s.base + "/api/parties/" + s.code + "/leave")
                        .header("Authorization", "Bearer " + s.token).post("".toRequestBody()).build()).execute().close()
                }
            }
        }
    }
}

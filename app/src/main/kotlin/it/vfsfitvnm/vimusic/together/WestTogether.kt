package it.vfsfitvnm.vimusic.together

import it.vfsfitvnm.vimusic.BuildConfig
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.PlaybackParameters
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
    private val gateway = BuildConfig.WEST_GATEWAY_URL
    val v2Origin = BuildConfig.WEST_TOGETHER_V2_URL
    val preferredServer get() = v2Origin.ifEmpty { DEFAULT_SERVER }
    private var authorityEpoch: String? = null
    private fun isV2(base: String) = v2Origin.isNotEmpty() && base == v2Origin
    private val v2Code = Regex("[A-HJ-NP-Z2-9]{6}")
    private var socketBase = DEFAULT_SERVER
    private val edgeRead = OkHttpClient.Builder().callTimeout(5, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build()
    private val edgeSocket = OkHttpClient.Builder().connectTimeout(8, TimeUnit.SECONDS).readTimeout(10, TimeUnit.SECONDS)
        .pingInterval(15, TimeUnit.SECONDS).retryOnConnectionFailure(false)
        .followRedirects(false).followSslRedirects(false).build()

    private fun previewResponse(path: String): Response {
        if (gateway.isNotEmpty()) {
            try {
                val response = edgeRead.newCall(Request.Builder().url(gateway + path).build()).execute()
                if (response.isSuccessful) return response
                response.close()
            } catch (_: java.io.IOException) { /* Safe GET fallback only. */ }
        }
        return http.newCall(Request.Builder().url(DEFAULT_SERVER + path).build()).execute()
    }
    data class Room(val code: String = "", val status: String = "", val members: List<Pair<String, String>> = emptyList(),
                    val host: Boolean = false, val hostOnly: Boolean = false, val track: String = "", val busy: Boolean = false,
                    val capacity: Int = 5, val connectedMembers: Set<String> = emptySet(),
                    val upcoming: List<QueueEntry> = emptyList(), val activity: List<String> = emptyList(),
                    val latencyMs: Long? = null, val playing: Boolean = false,
                    val autoplay: Boolean = false, val buffering: Boolean = false, val adjusting: Boolean = false,
                    val server: String = DEFAULT_SERVER)
    data class QueueEntry(val index: Int, val id: String, val title: String, val artist: String)
    data class Preview(val code: String, val host: String, val members: Int, val capacity: Int, val full: Boolean)
    suspend fun preview(code: String, base: String = DEFAULT_SERVER): Preview = withContext(Dispatchers.IO) {
        require(base == DEFAULT_SERVER || isV2(base)) { "Unsupported room server." }
        require(code.matches(if (isV2(base)) v2Code else Regex("[A-Z0-9]{6}"))) { "Enter a valid room code." }
        val response = if (isV2(base)) edgeRead.newCall(Request.Builder().url(base + "/v2/rooms/$code/preview").build()).execute()
            else previewResponse("/api/parties/$code/preview")
        response.use { response ->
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
    private var appContext: Context? = null
    private var recommend: (suspend (String) -> List<MediaItem>)? = null
    private var preload: (suspend (String) -> Unit)? = null
    private var preloadJob: Job? = null
    private var preloadId: String? = null
    private var readySeq = -1L
    private val partyClock = PartyClock()
    private var clockBatch: Job? = null
    private var lastClockBatchAt = 0L
    private var lastCommandAt = 0L
    private var lastCommandBase = -1L
    data class SyncDiagnostics(val offsetMs: Long? = null, val rttMs: Long? = null,
        val seq: Long = -1L, val driftMs: Long? = null, val history: List<Long> = emptyList(),
        val commandMs: Long? = null, val state: String = "Disconnected",
        val route: String = "None", val reconnects: Int = 0)
    private val diagnosticsMutable = MutableStateFlow(SyncDiagnostics())
    val diagnostics = diagnosticsMutable.asStateFlow()

    private fun sampleClock() {
        clockBatch?.cancel()
        partyClock.begin()
        lastClockBatchAt = SystemClock.elapsedRealtime()
        clockBatch = scope.launch {
            repeat(8) {
                val now = SystemClock.elapsedRealtime()
                partyClock.markSent(now)
                send(JSONObject().put("type", "ping").put("clientMs", now)
                    .put("coordinatedStart", true).put("rttMs", mutable.value.latencyMs))
                delay(120L)
            }
        }
    }

    private fun recordDiagnostics(p: Player, state: JSONObject, drift: Long?) {
        val previous = diagnosticsMutable.value
        diagnosticsMutable.value = previous.copy(
            offsetMs = offset.takeIf { clockSynced }, rttMs = mutable.value.latencyMs,
            seq = state.optLong("seq", -1L), driftMs = drift,
            history = if (drift != null) (previous.history + drift).takeLast(120) else previous.history,
            state = when {
                state.optBoolean("preparing") -> "Preparing"
                p.playerError != null -> "Unavailable"
                p.playbackState == Player.STATE_BUFFERING -> "Buffering"
                p.playbackState == Player.STATE_READY -> "Ready"
                else -> "Waiting"
            })
    }

    private var explicitSeek = false
    private var playlistEdit = false
    private var autoplayJob: Job? = null
    private var autoplayAttemptAt = -60_000L
    private var endHandledSeq = -1L
    private var oldParameters = PlaybackParameters.DEFAULT
    private var lastResumeStamp = 0L
    private var wasBuffering = false
    private var lastPrepareAt = -30_000L
    private var lastQueueRequestAt = -30_000L
    private var lastClockSampleAt = 0L
    private var cachedQueueItems: List<MediaItem> = emptyList()
    private var cachedQueueIds: List<String> = emptyList()
    private var autoTransition = false
    private var guestBoundarySeq = -1L
    private var guestBoundaryUntil = 0L
    private var recoveryAttempt = false
    private var lastFrameAt = 0L
    private var nextRetryAt = 0L
    private var prepareFailures = 0
    private const val RESUME_MAX_AGE_MS = 40_000L

    private fun saveResume() {
        val s = session ?: return
        val now = System.currentTimeMillis()
        if (now - lastResumeStamp in 0L..15000L) return
        lastResumeStamp = now
        appContext?.getSharedPreferences("west_together", Context.MODE_PRIVATE)?.edit()
            ?.putString("resumeCode", s.code)?.putLong("resumeAt", now)?.apply()
    }

    private fun clearResume() {
        appContext?.getSharedPreferences("west_together", Context.MODE_PRIVATE)?.edit()
            ?.remove("resumeCode")?.remove("resumeAt")?.remove("resumeMember")?.apply()
    }

    fun recover(context: Context) {
        appContext = context.applicationContext
        if (active || mutable.value.busy || recoveryAttempt) return
        recoveryAttempt = true
        val prefs = context.getSharedPreferences("west_together", Context.MODE_PRIVATE)
        val code = prefs.getString("resumeCode", null) ?: return
        val nickname = prefs.getString("nickname", "").orEmpty()
        val age = System.currentTimeMillis() - prefs.getLong("resumeAt", 0L)
        val encryptedMember = prefs.getString("resumeMember", null)
        if (age !in 0L..RESUME_MAX_AGE_MS || !v2Code.matches(code) || nickname.isBlank() || encryptedMember == null) {
            clearResume()
            mutable.value = Room(status = "Previous party disconnected. Join again.")
            return
        }
        enterRoom(context, v2Origin, nickname, code, 5, encryptedMember)
    }

    private fun speed(p: Player, value: Float) {
        if (abs(p.playbackParameters.speed - value) > .004f || p.playbackParameters.pitch != 1f)
            p.playbackParameters = PlaybackParameters(value, 1f)
    }

    private fun updateSyncUi(buffering: Boolean, adjusting: Boolean) {
        if (mutable.value.buffering != buffering || mutable.value.adjusting != adjusting)
            mutable.value = mutable.value.copy(buffering = buffering, adjusting = adjusting)
    }

    private fun maybeAutoplay() {
        val s = session ?: return
        val r = mutable.value
        if (!r.host || !r.autoplay || r.status != "Connected" || !clockSynced ||
            r.upcoming.size > 2 || autoplayJob?.isActive == true ||
            SystemClock.elapsedRealtime() - autoplayAttemptAt < 20_000L) return
        val id = playback?.optJSONObject("track")?.optString("videoId") ?: return
        val provider = recommend ?: return
        autoplayAttemptAt = SystemClock.elapsedRealtime()
        autoplayJob = scope.launch {
            try {
                val candidates = provider(id)
                if (session != s || !mutable.value.host || !mutable.value.autoplay ||
                    mutable.value.status != "Connected" ||
                    playback?.optJSONObject("track")?.optString("videoId") != id) return@launch
                val existing = (0 until queue.length()).mapNotNull { queue.optJSONObject(it)?.optString("videoId") }.toSet() + id
                val batch = candidates.filter { it.mediaId.matches(Regex("[A-Za-z0-9_-]{11}")) && it.mediaId !in existing }
                    .distinctBy { it.mediaId }.take(8)
                if (batch.isNotEmpty()) {
                    val items = JSONArray()
                    batch.forEach { items.put(it.track().put("fromAutoplay", true)) }
                    sendControl("queueAdd", JSONObject().put("tracks", items))
                }
            } catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { Log.w("WestTogether", "Party autoplay unavailable", failure) }
        }
    }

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

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (active && !applying && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO)
                autoTransition = true
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (!active || applying || mutable.value.status != "Connected") return
            if (playbackState == Player.STATE_READY) { prepareFailures = 0; nextRetryAt = 0L }
            if (playbackState == Player.STATE_READY || playbackState == Player.STATE_IDLE ||
                playbackState == Player.STATE_ENDED) scope.launch { yield(); reconcile(true) }
        }

        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
            if (active && !applying && reason == Player.DISCONTINUITY_REASON_SEEK) explicitSeek = true
        }
        override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
            if (active && !applying && reason == Player.TIMELINE_CHANGE_REASON_PLAYLIST_CHANGED) playlistEdit = true
        }
        override fun onEvents(player: Player, events: Player.Events) {
            val userSeek = explicitSeek
            val queueEdit = playlistEdit
            explicitSeek = false
            playlistEdit = false
            val automatic = autoTransition
            autoTransition = false
            if (!active || applying || focusLost || mutable.value.status != "Connected") return
            if (SystemClock.elapsedRealtime() < suppressUntil) return
            if (automatic && events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                if (mutable.value.host) localIntent(immediate = true)
                else {
                    // Do not publish a guest's natural transition or seek the
                    // guest back to the old song while the host is advancing.
                    guestBoundarySeq = playback?.optLong("seq", -1L) ?: -1L
                    guestBoundaryUntil = SystemClock.elapsedRealtime() + 2500L
                    applying = true
                    try {
                        remoteTransport = false
                        suppressUntil = SystemClock.elapsedRealtime() + 450L
                        player.pause()
                    } finally { applying = false }
                }
                return
            }
            if (!userSeek && !queueEdit) return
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

    private fun localIntent(immediate: Boolean = false) {
        if (!active || mutable.value.status != "Connected" || focusLost) return
        if (mutable.value.hostOnly && !mutable.value.host) return
        scheduled?.cancel()
        quietUntil = SystemClock.elapsedRealtime() + 4500L
        awaitPlayback = Long.MAX_VALUE
        awaitQueue = Long.MAX_VALUE
        publishJob?.cancel()
        publishJob = scope.launch {
            if (!immediate) delay(70L) else yield()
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
        if (session?.let { isV2(it.base) } == true) {
            publishV2(p, state)
            return
        }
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
        val remoteIds = cachedQueueIds
        if (localIds != remoteIds && currentIndex in localItems.indices) {
            val items = JSONArray()
            localItems.forEach { items.put(it.track()) }
            if (sendControl("setQueue", JSONObject().put("queue", items).put("queueIndex", currentIndex))) queueControls++
        }
        val position = p.currentPosition.coerceAtLeast(0L)
        if (!PartySyncPolicy.validPosition(position, p.duration)) { clearPending(); return }
        val playing = p.playWhenReady
        when {
            state.optJSONObject("track")?.optString("videoId") != item.mediaId -> {
                val track = item.track().apply { if (p.duration in 1L..86_400_000L) put("durationMs", p.duration) }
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
        awaitPlayback = basePlayback + playbackControls
        awaitQueue = baseQueue + queueControls
        if (playbackControls == 0 && queueControls == 0) clearPending() else acknowledge()
    }

    private fun publishV2(p: Player, state: JSONObject) {
        val current = p.currentMediaItemIndex.coerceAtLeast(0)
        val start = (current - 8).coerceAtLeast(0)
        val indices = (start until minOf(p.mediaItemCount, start + 25)).filter {
            p.getMediaItemAt(it).mediaId.matches(Regex("[A-Za-z0-9_-]{11}"))
        }
        val index = indices.indexOf(current)
        val position = p.currentPosition.coerceAtLeast(0L)
        if (index < 0 || !PartySyncPolicy.validPosition(position, p.duration)) { clearPending(); return }
        val ids = indices.map { p.getMediaItemAt(it).mediaId }
        val playing = p.playWhenReady
        if (ids == cachedQueueIds && index == state.optInt("queueIndex") &&
            state.optBoolean("isPlaying") == playing && (!clockSynced || abs(position - targetPosition(state)) <= 650L)) {
            clearPending(); return
        }
        val items = JSONArray()
        indices.forEach { i ->
            val track = p.getMediaItemAt(i).track()
            if (i == current && p.duration in 1L..86_400_000L) track.put("durationMs", p.duration)
            items.put(track)
        }
        awaitPlayback = state.optLong("seq", 0L) + 1L
        awaitQueue = queueSeq
        if (!sendControl("publishPlayback", JSONObject().put("queue", items).put("queueIndex", index)
                .put("positionMs", position).put("isPlaying", playing))) clearPending()
    }

    private fun targetPosition(state: JSONObject): Long =
        PartySyncPolicy.target(state.optLong("positionMs"), state.optLong("anchorMs"),
            SystemClock.elapsedRealtime() + offset, state.optBoolean("isPlaying"),
            state.optJSONObject("track")?.optLong("durationMs", -1L) ?: -1L)

    private fun maybePreload(p: Player, state: JSONObject) {
        if (!p.isPlaying || p.playbackState != Player.STATE_READY ||
            p.totalBufferedDuration < 8000L || state.optLong("queueSeq") != queueSeq) return
        val id = cachedQueueItems.getOrNull(state.optInt("queueIndex", -1) + 1)?.mediaId ?: return
        if (id == p.currentMediaItem?.mediaId || id == preloadId) return
        val warm = preload ?: return
        preloadJob?.cancel()
        preloadId = id
        preloadJob = scope.launch {
            try { warm(id) }
            catch (cancel: CancellationException) { throw cancel }
            catch (failure: Exception) { Log.d("WestTogether", "Next-track cache warm-up unavailable") }
        }
    }

    fun attach(value: Player, warmNext: suspend (String) -> Unit, suggestions: suspend (String) -> List<MediaItem>) {
        recommend = suggestions
        preload = warmNext
        recoveryAttempt = false
        player?.removeListener(listener)
        player = value
        value.addListener(listener)
    }
    fun detach() {
        saveResume()
        leave(notify = false, keepResume = true)
        player?.removeListener(listener)
        player = null
        recommend = null
        preload = null
    }
    fun enter(context: Context, address: String, nickname: String, code: String?, capacity: Int = 5) {
        enterRoom(context, address, nickname, code, capacity, null)
    }

    private fun enterRoom(context: Context, address: String, nickname: String, code: String?, capacity: Int, encryptedMember: String?) {
        if (active || mutable.value.busy) return
        appContext = context.applicationContext
        val base = address.trim().trimEnd('/')
        val url = base.toHttpUrlOrNull()
        if ((base != DEFAULT_SERVER && !isV2(base)) || url == null || !url.isHttps || url.username.isNotEmpty() || url.password.isNotEmpty() ||
            url.encodedPath != "/" || url.query != null || url.fragment != null || nickname.isBlank()) {
            mutable.value = Room(status = "Enter an HTTPS server address and nickname")
            return
        }
        val normalized = code?.trim()?.uppercase(java.util.Locale.ROOT)
        if (normalized != null && !normalized.matches(if (isV2(base)) v2Code else Regex("[A-Z0-9]{6}"))) {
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
                // Warm the free instance with a safe GET rather than retrying
                // a room-creation POST that might already have succeeded.
                mutable.value = mutable.value.copy(status = "Getting Together ready…")
                withContext(Dispatchers.IO) {
                    (if (isV2(base)) edgeRead else http).newCall(Request.Builder().url(base + if (isV2(base)) "/v2/health" else "/healthz").build()).execute().use {
                        if (!it.isSuccessful) error("Server is waking up. Try again shortly.")
                    }
                }
                if (attempt != generation) return@launch
                mutable.value = mutable.value.copy(status = "Connecting…")
                val body = JSONObject().put("displayName", nickname.trim().take(40))
                if (!isV2(base)) body.put("userId", id).put("deviceId", id)
                if (normalized == null) body.put("maxMembers", capacity.coerceIn(2, 10))
                val endpoint = if (isV2(base)) {
                    if (normalized == null) "/v2/rooms" else "/v2/rooms/$normalized/join"
                } else if (normalized == null) "/api/parties" else "/api/parties/$normalized/join"
                val request = Request.Builder().url(base + endpoint).post(body.toString().toRequestBody("application/json".toMediaType())).build()
                val result = withContext(Dispatchers.IO) {
                    if (encryptedMember != null) {
                        require(isV2(base) && normalized != null)
                        val saved = RoomCredential.open(encryptedMember)
                        require(saved.getString("room") == normalized)
                        val token = saved.getString("token")
                        val read = Request.Builder().url("$base/v2/rooms/$normalized")
                            .header("Authorization", "Bearer $token").build()
                        return@withContext edgeRead.newCall(read).execute().use { response ->
                            check(response.isSuccessful) { "Previous session ended. Join again." }
                            val room = JSONObject(response.body?.string().orEmpty()).getJSONObject("room")
                            check(room.getString("epoch") == saved.getString("epoch"))
                            JSONObject().put("room", room).put("token", token).put("memberId", saved.getString("memberId"))
                        }
                    }
                    (if (isV2(base)) edgeRead else http).newCall(request).execute().use {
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
                val v2Room = if (isV2(base)) result.getJSONObject("room") else null
                val s = if (v2Room != null) Session(base, v2Room.getString("roomId"), result.getString("token"), result.getString("memberId"))
                    else Session(base, result.getString("code"), result.getString("token"), result.getJSONObject("you").getString("memberId"))
                val encrypted = if (encryptedMember == null && v2Room != null) withContext(Dispatchers.IO) {
                    RoomCredential.seal(JSONObject().put("room", s.code).put("epoch", v2Room.getString("epoch"))
                        .put("memberId", s.member).put("token", s.token))
                } else encryptedMember
                if (attempt != generation) return@launch
                prefs.edit().putString("resumeMember", encrypted).apply()
                authorityEpoch = v2Room?.getString("epoch")
                session = s
                socketBase = if (isV2(base)) base else gateway.ifEmpty { DEFAULT_SERVER }
                lastResumeStamp = 0L
                saveResume()
                playback = null
                queue = JSONArray()
                cachedQueueItems = emptyList()
                cachedQueueIds = emptyList()
                queueSeq = -1L
                bestRtt = Long.MAX_VALUE
                clockSynced = false
                pendingSeed = normalized == null
                readySeq = -1L
                preloadId = null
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
                wasBuffering = false
                lastPrepareAt = -30_000L
                prepareFailures = 0
                nextRetryAt = 0L
                lastQueueRequestAt = -30_000L
                lastClockSampleAt = 0L
                guestBoundarySeq = -1L
                guestBoundaryUntil = 0L
                autoTransition = false
                autoplayAttemptAt = -60_000L
                endHandledSeq = -1L
                disconnectedAt = 0
                offset = (result.optJSONObject("party")?.optLong("serverMs", System.currentTimeMillis())
                    ?: System.currentTimeMillis()) - SystemClock.elapsedRealtime()
                player?.let {
                    personalQueue = PersonalQueue((0 until it.mediaItemCount).map { index -> it.getMediaItemAt(index) },
                        it.currentMediaItemIndex, it.currentPosition, it.playWhenReady)
                    oldRepeat = it.repeatMode
                    oldShuffle = it.shuffleModeEnabled
                    oldParameters = it.playbackParameters
                    speed(it, 1f)
                    it.repeatMode = Player.REPEAT_MODE_OFF
                    it.shuffleModeEnabled = false
                }
                mutable.value = Room(code = s.code, status = "Connecting…", server = s.base)
                if (v2Room != null) applyV2Snapshot(v2Room)
                if (v2Room != null && normalized != null) player?.pause()
                result.optJSONObject("party")?.let { snapshot ->
                    updateMembers(snapshot)
                    snapshot.optJSONObject("queue")?.let(::updateQueue)
                    playback = snapshot.optJSONObject("playback")
                }
                connect(s, attempt)
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (attempt == generation) {
                    if (session != null) leave(false) else clearResume()
                    mutable.value = Room(status = e.message ?: "Connection failed")
                }
            }
        }
    }

    private fun connect(s: Session, attempt: Int) {
        diagnosticsMutable.value = diagnosticsMutable.value.copy(route = if (isV2(s.base)) "Cloudflare Durable Objects" else if (socketBase == DEFAULT_SERVER) "Render direct" else "Cloudflare")
        val request = Request.Builder().url(socketBase + if (isV2(s.base)) "/v2/rooms/${s.code}/socket" else "/ws/parties/${s.code}")
            .header("Authorization", "Bearer " + s.token).build()
        lastFrameAt = SystemClock.elapsedRealtime()
        val client = if (socketBase == DEFAULT_SERVER) http else edgeSocket
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(ws: WebSocket, response: Response) {
                scope.launch {
                    if (generation != attempt || socket != ws) { ws.cancel(); return@launch }
                    correction?.cancel()
                    correction = scope.launch {
                        partyClock.resetNetwork()
                        mutable.value = mutable.value.copy(latencyMs = null)
                        sampleClock()
                        var lastPing = SystemClock.elapsedRealtime()
                        var lastTick = lastPing
                        while (isActive) {
                            delay(if (mutable.value.playing || mutable.value.buffering || playback?.optBoolean("preparing") == true) 250L else 800L)
                            val now = SystemClock.elapsedRealtime()
                            if (now - lastTick > 2500L || now - lastClockBatchAt >= 30_000L) sampleClock()
                            lastTick = now
                            if (now - lastFrameAt > 20_000L) {
                                ws.cancel()
                                break
                            }
                            if (now - lastPing >= 5000L && clockBatch?.isActive != true) {
                                partyClock.sentHeartbeat(now)
                                send(JSONObject().put("type", "ping").put("clientMs", now).put("coordinatedStart", true).put("rttMs", mutable.value.latencyMs))
                                player?.let { p -> if (PartySyncPolicy.validPosition(p.currentPosition, p.duration)) send(JSONObject().put("type", "report")
                                    .put("positionMs", p.currentPosition).put("isPlaying", p.isPlaying)
                                    .put("videoId", p.currentMediaItem?.mediaId).put("seq", playback?.optLong("seq", -1L) ?: -1L)) }
                                lastPing = now
                                saveResume()
                            }
                            reconcile(false)
                        }
                    }
                }
            }
            override fun onMessage(ws: WebSocket, text: String) {
                scope.launch {
                    if (generation != attempt || socket != ws) return@launch
                    lastFrameAt = SystemClock.elapsedRealtime()
                    runCatching { receive(JSONObject(text)) }.onFailure { Log.w("WestTogether", "Invalid party frame", it) }
                }
            }
            override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                scope.launch {
                    if (generation == attempt && socket == ws) {
                        if ((isV2(s.base) || socketBase == DEFAULT_SERVER) && response?.code in listOf(401, 403, 404)) {
                            leave(false)
                            mutable.value = Room(status = "Room not found or expired. Check the invitation.")
                        } else lost(s, attempt)
                    }
                }
            }
            override fun onClosing(ws: WebSocket, code: Int, reason: String) {
                ws.close(if (code == 1005) 1000 else code, null)
            }
            override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                scope.launch {
                    if (generation != attempt || socket != ws) return@launch
                    if (isV2(s.base) && code in listOf(4001, 4003, 4004)) {
                        leave(false); mutable.value = Room(status = "Session ended")
                    } else lost(s, attempt)
                }
            }
        })
    }
    private fun lost(s: Session, attempt: Int) {
        // Switch transport only; the same Render room and token are retained.
        if (!isV2(s.base)) socketBase = if (socketBase == DEFAULT_SERVER && gateway.isNotEmpty()) gateway else DEFAULT_SERVER
        correction?.cancel()
        clockBatch?.cancel()
        scheduled?.cancel()
        diagnosticsMutable.value = diagnosticsMutable.value.copy(state = "Reconnecting", driftMs = null, reconnects = diagnosticsMutable.value.reconnects + 1)
        clockSynced = false
        readySeq = -1L
        preloadJob?.cancel()
        preloadId = null
        publishJob?.cancel()
        autoplayJob?.cancel()
        player?.let { p ->
            speed(p, 1f)
            if (isV2(s.base)) { applying = true; try { p.pause() } finally { applying = false } }
        }
        updateSyncUi(false, false)
        clearPending()
        bestRtt = Long.MAX_VALUE
        mutable.value = mutable.value.copy(status = "Reconnecting…")
        if (disconnectedAt == 0L) disconnectedAt = SystemClock.elapsedRealtime()
        if (SystemClock.elapsedRealtime() - disconnectedAt > 45_000L) {
            leave(false)
            mutable.value = Room(status = "Connection lost. Join the party again.")
            return
        }
        
        reconnect?.cancel()
        reconnect = scope.launch {
            delay(retryDelay / 2 + kotlin.random.Random.nextLong(retryDelay + 1))
            retryDelay = (retryDelay * 2).coerceAtMost(30_000L)
            if (generation == attempt && session == s) connect(s, attempt)
        }
    }
    val snowball=MutableStateFlow(0L)
    val winterRelay=MutableStateFlow(false)
    private var lastThrow=0L
    fun throwSnowball() {
        val now=SystemClock.elapsedRealtime()
        if(now-lastThrow<1800) return
        lastThrow=now
        if(winterRelay.value && session?.let { isV2(it.base) }==true && send(JSONObject().put("type","snowball"))) return
        snowball.value=if(clockSynced) now+offset else System.currentTimeMillis()
    }
    private fun receive(frame: JSONObject) {
        if(frame.optString("type")=="welcome") winterRelay.value=frame.optBoolean("snowRelay",false)
        if(frame.optString("type")=="snowball") {
            snowball.value=frame.optLong("at",0L)
            return
        }
        if (session?.let { isV2(it.base) } == true && frame.optString("type") in listOf("welcome", "state")) {
            receiveV2(frame)
            return
        }
        when (frame.optString("type")) {
            "pong" -> {
                val now = SystemClock.elapsedRealtime()
                val then = frame.optLong("clientMs")
                partyClock.heartbeatRtt(then, now)?.let { delayMs ->
                    if (clockSynced) mutable.value = mutable.value.copy(latencyMs = delayMs)
                    else if (clockBatch?.isActive != true) sampleClock()
                    return
                }
                val sample = partyClock.receive(then, now, frame.optLong("serverMs")) ?: return
                val changed = !clockSynced || abs(offset - sample.offset) >= 20L
                offset = sample.offset
                clockSynced = true
                mutable.value = mutable.value.copy(latencyMs = sample.rtt)
                if (changed) { scheduled?.cancel(); scheduled = null; reconcile(true) }
            }
            "welcome" -> {
                disconnectedAt = 0
                retryDelay = 1000L
                clearPending()
                val p = frame.getJSONObject("party")
                queueSeq = -1L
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
                if (lastCommandAt > 0L && next.optLong("seq") > lastCommandBase && next.optString("updatedBy") == session?.member) {
                    diagnosticsMutable.value = diagnosticsMutable.value.copy(commandMs = SystemClock.elapsedRealtime() - lastCommandAt)
                    lastCommandAt = 0L
                }
                refreshPartyPlayback()
                acknowledge()
                if (next.optLong("queueSeq") != queueSeq && SystemClock.elapsedRealtime() - lastQueueRequestAt >= 750L) {
                    lastQueueRequestAt = SystemClock.elapsedRealtime()
                    send(JSONObject().put("type", "syncQueue"))
                }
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
                    if (session?.let { isV2(it.base) } != true) send(JSONObject().put("type", "syncQueue"))
                    reconcile(true)
                }
            }
        }
    }
    private fun applyV2Snapshot(snapshot: JSONObject): Boolean {
        val s = session ?: return false
        if (snapshot.optString("roomId") != s.code || snapshot.optString("epoch") != authorityEpoch ||
            snapshot.optLong("seq", -1L) < (playback?.optLong("seq", -1L) ?: -1L)) return false
        val members = snapshot.getJSONArray("members")
        val online = snapshot.optJSONArray("connectedMembers") ?: JSONArray()
        val connected = (0 until online.length()).map { online.getString(it) }.toSet()
        val normalized = JSONArray()
        for (i in 0 until members.length()) {
            val m = members.getJSONObject(i)
            normalized.put(JSONObject().put("memberId", m.getString("id"))
                .put("displayName", m.optString("displayName")).put("isHost", m.optBoolean("isHost"))
                .put("connected", m.getString("id") in connected))
        }
        if ((0 until members.length()).none { members.getJSONObject(it).optString("id") == s.member }) {
            leave(false); mutable.value = Room(status = "Session ended"); return false
        }
        updateMembers(JSONObject().put("members", normalized).put("hostOnlyControl", snapshot.getBoolean("hostOnly"))
            .put("maxMembers", snapshot.getInt("maxMembers")))
        updateQueue(JSONObject().put("seq", snapshot.getLong("queueSeq")).put("items", snapshot.getJSONArray("queue")))
        playback = snapshot
        if (!mutable.value.hostOnly || mutable.value.host) locallyPaused = false
        refreshPartyPlayback()
        return true
    }

    private fun receiveV2(frame: JSONObject) {
        val snapshot = frame.getJSONObject("room")
        if (frame.optString("type") == "welcome") {
            disconnectedAt = 0L; retryDelay = 1000L; clearPending()
        }
        val previous = playback?.optLong("seq", -1L) ?: -1L
        if (!applyV2Snapshot(snapshot)) return
        mutable.value = mutable.value.copy(status = "Connected")
        acknowledge()
        reconcile(snapshot.getLong("seq") > previous)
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
        if (seq > queueSeq) {
            queueSeq = seq
            queue = obj.optJSONArray("items") ?: JSONArray()
            cachedQueueItems = (0 until queue.length()).mapNotNull { queue.optJSONObject(it) }
                .filter { it.optString("videoId").matches(Regex("[A-Za-z0-9_-]{11}")) }.map { it.toMediaItem() }
            cachedQueueIds = cachedQueueItems.map { it.mediaId }
        }
    }
    private fun refreshPartyPlayback() {
        val state = playback ?: return
        val current = state.optInt("queueIndex", -1)
        val upcoming = if (state.optLong("queueSeq") == queueSeq) (0 until queue.length()).mapNotNull { index ->
            val item = queue.optJSONObject(index) ?: return@mapNotNull null
            if (index <= current) null else QueueEntry(index, item.optString("videoId"), item.optString("title"), item.optString("artist"))
        } else emptyList()
        mutable.value = mutable.value.copy(track = state.optJSONObject("track")?.optString("title").orEmpty(),
            playing = state.optBoolean("isPlaying"), upcoming = upcoming,
            autoplay = state.optBoolean("autoplayEnabled"))
    }

    private fun reconcile(force: Boolean) {
        val p = player ?: return
        val state = playback ?: return
        if (mutable.value.status != "Connected" || focusLost || SystemClock.elapsedRealtime() < quietUntil) {
            speed(p, 1f)
            return
        }
        if (p.playbackSuppressionReason != Player.PLAYBACK_SUPPRESSION_REASON_NONE) {
            speed(p, 1f)
            return
        }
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
        val preparing = state.optBoolean("preparing")
        val playing = state.optBoolean("isPlaying") && !locallyPaused
        val rawPosition = if (clockSynced) targetPosition(state) else state.optLong("positionMs").coerceAtLeast(0L)
        val duration = track.optLong("durationMs", -1L)
        val position = if (duration > 0L) rawPosition.coerceAtMost(duration) else rawPosition
        val delayMs = state.optLong("anchorMs") - (SystemClock.elapsedRealtime() + offset)
        val items = cachedQueueItems
        val index = state.optInt("queueIndex", -1)
        val valid = state.optLong("queueSeq") == queueSeq && index in items.indices && items[index].mediaId == id
        val preserveQueue = !valid && p.currentMediaItem?.mediaId == id && state.optLong("queueSeq") != queueSeq
        val wanted = if (valid) items else if (preserveQueue) emptyList() else listOf(track.toMediaItem())
        val seekIndex = if (valid) index else if (preserveQueue) p.currentMediaItemIndex.coerceAtLeast(0) else 0
        val wantedIds = if (valid) cachedQueueIds else listOf(id)
        val same = preserveQueue || (p.mediaItemCount == wantedIds.size &&
            wantedIds.indices.all { p.getMediaItemAt(it).mediaId == wantedIds[it] })
        val now = SystemClock.elapsedRealtime()
        if (!mutable.value.host && state.optLong("seq") == guestBoundarySeq &&
            now < guestBoundaryUntil && p.currentMediaItem?.mediaId != id) return
        guestBoundaryUntil = 0L
        val anchorChanged = lastAnchor != state.optLong("anchorMs") || lastPosition != state.optLong("positionMs") ||
            lastTrackId != id || lastPlaying != state.optBoolean("isPlaying")
        val buffering = p.playbackState == Player.STATE_BUFFERING
        val resumed = wasBuffering && p.playbackState == Player.STATE_READY
        wasBuffering = buffering
        val signedDrift = position - p.currentPosition
        val drift = abs(signedDrift)
        recordDiagnostics(p, state, signedDrift.takeIf { clockSynced && p.playbackState == Player.STATE_READY && p.currentMediaItem?.mediaId == id && playing && !preparing && delayMs <= 0 })
        if (p.currentMediaItem?.mediaId == id && p.playbackState == Player.STATE_ENDED && playing) {
            speed(p, 1f)
            updateSyncUi(false, false)
            if (mutable.value.host && clockSynced) {
                val seq = state.optLong("seq")
                if (mutable.value.upcoming.isNotEmpty()) {
                    if (endHandledSeq != seq) { endHandledSeq = seq; control("next") }
                } else if (mutable.value.autoplay) {
                    maybeAutoplay()
                } else if (endHandledSeq != seq) {
                    endHandledSeq = seq
                    control("pause", JSONObject().put("positionMs", p.currentPosition))
                }
            }
            return
        }
        if (drift <= 1200L || p.playbackState != Player.STATE_READY) driftStrikes = 0
        else if (now - lastCorrectionAt >= 6000L) driftStrikes++
        val seek = p.currentMediaItem?.mediaId != id || p.currentMediaItemIndex != seekIndex ||
            (clockSynced && !locallyPaused && p.playbackState == Player.STATE_READY &&
                PartySyncPolicy.shouldSeek(signedDrift, anchorChanged, resumed, now - lastCorrectionAt))
        applying = true
        try {
            if (preparing || !clockSynced) {
                remoteTransport = false
                if (p.playWhenReady) { suppressUntil = now + 450L; p.pause() }
            }
            if (!same || seek) {
                speed(p, 1f)
                suppressUntil = now + 450L
                if (!same) {
                    // Preserve the active media source when only surrounding queue
                    // entries change. Replace the timeline only if the track differs.
                    val current = p.currentMediaItemIndex
                    if (p.currentMediaItem?.mediaId == id && current in 0 until p.mediaItemCount &&
                        seekIndex in wanted.indices && wanted[seekIndex].mediaId == id) {
                        if (current + 1 < p.mediaItemCount) p.removeMediaItems(current + 1, p.mediaItemCount)
                        if (current > 0) p.removeMediaItems(0, current)
                        if (seekIndex > 0) p.addMediaItems(0, wanted.subList(0, seekIndex))
                        if (seekIndex + 1 < wanted.size) p.addMediaItems(wanted.subList(seekIndex + 1, wanted.size))
                        if (drift > 1500L && p.playbackState == Player.STATE_READY) p.seekTo(seekIndex, position)
                    } else {
                        val sameTimeline = p.mediaItemCount == wantedIds.size && wantedIds.indices.all { p.getMediaItemAt(it).mediaId == wantedIds[it] }
                        if (sameTimeline) p.seekTo(seekIndex, position) else p.setMediaItems(wanted, seekIndex, position)
                        if (p.playbackState == Player.STATE_IDLE) p.prepare()
                        lastPrepareAt = now
                        prepareFailures = 0
                        nextRetryAt = 0L
                    }
                } else p.seekTo(seekIndex, position)
                lastCorrectionAt = now
                driftStrikes = 0
            }
            if (!clockSynced && playing) { updateSyncUi(buffering, true); return }
            if (preparing && clockSynced && p.playbackState == Player.STATE_READY && p.currentMediaItem?.mediaId == id &&
                abs(p.currentPosition - position) <= 350L && readySeq != state.optLong("seq")) {
                if (send(JSONObject().put("type", "ready").put("seq", state.optLong("seq")).put("videoId", id)))
                    readySeq = state.optLong("seq")
            }
            val shouldPlayNow = !preparing && playing && delayMs <= 0
            remoteTransport = shouldPlayNow
            // IDLE can retain playWhenReady=true after a source failure.
            // Prepare independently of a transport flag change; rate-limit retries.
            if ((playing || preparing) && p.playbackState == Player.STATE_IDLE && now - lastPrepareAt >= 2500L && now >= nextRetryAt) {
                prepareFailures = (prepareFailures + 1).coerceAtMost(5)
                nextRetryAt = now + (1500L * (1L shl prepareFailures)).coerceAtMost(30_000L)
                lastPrepareAt = now
                suppressUntil = now + 450L
                p.prepare()
            }
            if (p.playWhenReady != shouldPlayNow) {
                suppressUntil = now + 450L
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
            val adjust = same && !seek && !buffering && clockSynced && shouldPlayNow &&
                p.playbackState == Player.STATE_READY && drift >= 60L
            speed(p, if (adjust) PartySyncPolicy.speed(signedDrift) else 1f)
            updateSyncUi(buffering || preparing, adjust || seek)
            if (shouldPlayNow) maybePreload(p, state)
            maybeAutoplay()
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
        .put("title", mediaMetadata.title?.toString()?.take(300)?.ifBlank { "Track" } ?: "Track").put("artist", mediaMetadata.artist?.toString()?.take(200).orEmpty())
        .put("thumbnailUrl", mediaMetadata.artworkUri?.toString())
    private fun send(value: JSONObject): Boolean {
        if (session?.let { isV2(it.base) } == true) {
            when (value.optString("type")) {
                "report", "ready" -> return false
                "syncQueue" -> value.put("type", "sync")
            }
        }
        return socket?.send(value.toString()) == true
    }
    private fun sendControl(action: String, fields: JSONObject): Boolean {
        if (session?.let { isV2(it.base) } == true) {
            val state = playback ?: return false
            val epoch = authorityEpoch ?: return false
            if (action == "queueMove") fields.put("from", fields.optInt("fromIndex", -1)).put("to", fields.optInt("toIndex", -1))
            if (action == "queueRemove" && !fields.has("index")) {
                val id = fields.optString("videoId")
                val index = ((state.optInt("queueIndex", -1) + 1) until queue.length()).firstOrNull { queue.optJSONObject(it)?.optString("videoId") == id } ?: return false
                fields.put("index", index)
            }
            return send(fields.put("type", "control").put("action", action).put("epoch", epoch).put("expectedSeq", state.getLong("seq")))
        }
        if (action in listOf("play", "pause", "seek", "next", "previous", "setTrack")) {
            val version = playback?.optLong("seq", -1L) ?: -1L
            if (version >= 0L) fields.put("expectedVersion", version)
            lastCommandAt = SystemClock.elapsedRealtime()
            lastCommandBase = version
        }
        if (action in listOf("setQueue", "queueMove", "queueRemove", "queueClear") && queueSeq >= 0L)
            fields.put("expectedQueueVersion", queueSeq)
        return send(fields.put("type", "control").put("action", action))
    }
    fun control(action: String, fields: JSONObject = JSONObject()) {
        if (mutable.value.status != "Connected") return
        if (action in listOf("next", "previous", "seek", "play", "pause", "queueMove", "queueRemove", "queueClear")) {
            if (mutable.value.hostOnly && !mutable.value.host) return
            publishJob?.cancel()
            quietUntil = SystemClock.elapsedRealtime() + 4500L
            val queueAction = action in listOf("queueMove", "queueRemove", "queueClear")
            awaitPlayback = (playback?.optLong("seq", 0L) ?: 0L) + if (queueAction) 0L else 1L
            awaitQueue = if (queueAction) queueSeq + 1L else queueSeq
            if (!sendControl(action, fields)) clearPending()
        } else sendControl(action, fields)
    }
    fun leave(notify: Boolean = true, keepResume: Boolean = false) {
        if (!keepResume) clearResume()
        ++generation
        val s = session
        session = null
        authorityEpoch = null
        correction?.cancel(); clockBatch?.cancel(); reconnect?.cancel(); scheduled?.cancel(); publishJob?.cancel(); autoplayJob?.cancel(); preloadJob?.cancel()
        diagnosticsMutable.value = SyncDiagnostics()
        lastCommandAt = 0L
        preloadId = null
        readySeq = -1L
        clearPending()
        socket?.cancel(); socket = null
        playback = null
        cachedQueueItems = emptyList()
        cachedQueueIds = emptyList()
        queue = JSONArray()
        clockSynced = false
        pendingSeed = false
        suppressUntil = 0L
        mutable.value = Room()
        if (s != null) {
            player?.let { p ->
                p.repeatMode = oldRepeat
                p.shuffleModeEnabled = oldShuffle
                p.playbackParameters = oldParameters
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
                    (if (isV2(s.base)) edgeRead else http).newCall(Request.Builder().url(s.base + if (isV2(s.base)) "/v2/rooms/${s.code}/leave" else "/api/parties/${s.code}/leave")
                        .header("Authorization", "Bearer " + s.token).post("".toRequestBody()).build()).execute().close()
                }
            }
        }
    }
}

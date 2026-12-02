package it.vfsfitvnm.vimusic.together

import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Private staging transport. All state and credentials live only in memory. */
internal class TogetherStagingClient {
    companion object {
        private const val BASE = "https://west-together-staging.adarshsingh9025.workers.dev"
        val ROOM_ID = Regex("[a-f0-9]{32}")
        private val JSON = "application/json".toMediaType()
    }
    data class State(val status: String = "Disconnected", val roomId: String = "", val memberId: String = "",
        val snapshot: JSONObject? = null, val offset: Long? = null, val rtt: Long? = null,
        val reconnects: Int = 0, val awaiting: Boolean = false)
    val state = MutableStateFlow(State())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val http = OkHttpClient.Builder().callTimeout(15, TimeUnit.SECONDS).connectTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false).build()
    private val sockets = http.newBuilder().callTimeout(0, TimeUnit.MILLISECONDS).readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(15, TimeUnit.SECONDS).build()
    private var secret = ""
    private var token = ""
    private var ws: WebSocket? = null
    private var generation = 0
    private var reconnect: Job? = null
    private var pulse: Job? = null
    private var ack: Job? = null
    private var busy = false
    private var closed = false

    private fun request(id: String, suffix: String = "", auth: Boolean = false): Request.Builder {
        require(ROOM_ID.matches(id))
        return Request.Builder().url("$BASE/v2/rooms/$id$suffix").header("x-west-staging-key", secret).apply {
            if (auth) header("Authorization", "Bearer $token")
        }
    }
    private suspend fun execute(req: Request): JSONObject = withContext(Dispatchers.IO) {
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) error("HTTP ${r.code}")
            JSONObject(r.body?.string().orEmpty())
        }
    }
    fun enter(key: String, nickname: String, room: String?) {
        if (closed || busy || token.isNotEmpty()) return
        if (key.length !in 32..256 || key.any { it <= ' ' || it.code >= 127 } || nickname.isBlank() ||
            (room != null && !ROOM_ID.matches(room))) {
            state.value = State(status = "Check key, nickname and room ID"); return
        }
        busy = true; secret = key
        val id = room ?: UUID.randomUUID().toString().replace("-", "")
        state.value = State(status = "Joining…", roomId = id)
        scope.launch {
            try {
                val payload = JSONObject().put("displayName", nickname.take(80)).put("maxMembers", 5)
                val result = execute(request(id, if (room == null) "" else "/join").post(payload.toString().toRequestBody(JSON)).build())
                val received = result.getString("token")
                require(received.matches(Regex("[a-f0-9]{64}")))
                val snapshot = result.getJSONObject("room")
                require(snapshot.getString("roomId") == id)
                token = received
                state.value = State(status = "Connecting", roomId = id, memberId = result.getString("memberId"), snapshot = snapshot)
                connect()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { stop("Room request failed — check key and ID") }
            finally { busy = false }
        }
    }
    private fun connect() {
        if (closed || token.isEmpty()) return
        val attempt = ++generation
        pulse?.cancel(); ack?.cancel(); ws?.cancel()
        state.value = state.value.copy(status = "Connecting", offset = null, rtt = null, awaiting = false)
        ws = sockets.newWebSocket(request(state.value.roomId, "/socket", true).build(), object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) { scope.launch {
                if (attempt != generation || closed) return@launch
                pulse = scope.launch {
                    while (isActive) {
                        webSocket.send(JSONObject().put("type", "ping").put("clientMs", SystemClock.elapsedRealtime()).toString())
                        delay(3000)
                    }
                }
            } }
            override fun onMessage(webSocket: WebSocket, text: String) { scope.launch {
                if (attempt != generation || closed) return@launch
                runCatching { receive(JSONObject(text)) }.onFailure { lost(attempt) }
            } }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(if (code == 1005) 1000 else code, null) }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) { scope.launch {
                if (attempt != generation || closed) return@launch
                if (code in listOf(4001, 4003, 4004)) stop("Session ended ($code)") else lost(attempt)
            } }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) { scope.launch {
                if (attempt != generation || closed) return@launch
                if (response?.code in listOf(401, 403, 404)) stop("Session rejected") else lost(attempt)
            } }
        })
    }
    private fun receive(f: JSONObject) {
        val old = state.value
        when (f.optString("type")) {
            "welcome", "state" -> {
                val room = f.getJSONObject("room")
                require(room.getString("roomId") == old.roomId)
                val prev = old.snapshot
                require(prev == null || prev.getString("epoch") == room.getString("epoch"))
                if (prev != null && room.getLong("seq") < prev.getLong("seq")) return
                ack?.cancel()
                state.value = old.copy(status = "Connected", snapshot = room, awaiting = false)
            }
            "pong" -> {
                val now = SystemClock.elapsedRealtime()
                val sent = f.optLong("clientMs", -1)
                val rtt = now - sent
                if (sent >= 0 && rtt in 0L..10000L && f.has("serverMs")) {
                    state.value = old.copy(offset = f.getLong("serverMs") - (sent + rtt / 2), rtt = rtt)
                }
            }
            "error" -> {
                ack?.cancel(); state.value = old.copy(awaiting = false)
                ws?.send(JSONObject().put("type", "sync").toString())
            }
        }
    }
    private fun lost(attempt: Int) {
        if (attempt != generation || closed || token.isEmpty()) return
        generation++; pulse?.cancel(); ack?.cancel(); ws?.cancel(); ws = null
        state.value = state.value.copy(status = "Reconnecting", offset = null, rtt = null, awaiting = false, reconnects = state.value.reconnects + 1)
        reconnect?.cancel(); reconnect = scope.launch { delay(1000L * state.value.reconnects.coerceIn(1,10)); connect() }
    }
    fun command(action: String, fields: JSONObject = JSONObject()) {
        val s = state.value; val room = s.snapshot ?: return
        if (s.status != "Connected" || s.awaiting) return
        val frame = fields.put("type", "control").put("action", action).put("epoch", room.getString("epoch")).put("expectedSeq", room.getLong("seq"))
        if (ws?.send(frame.toString()) == true) {
            state.value = s.copy(awaiting = true)
            ack?.cancel(); ack = scope.launch {
                delay(4000); state.value = state.value.copy(awaiting = false)
                ws?.send(JSONObject().put("type", "sync").toString())
            }
        }
    }
    fun leave() {
        if (busy || token.isEmpty()) return
        val req = request(state.value.roomId, "/leave", true).post("{}".toRequestBody(JSON)).build()
        busy = true; generation++; reconnect?.cancel(); pulse?.cancel(); ack?.cancel(); ws?.cancel(); ws = null
        state.value = state.value.copy(status = "Leaving…", offset = null)
        scope.launch {
            try { execute(req); stop("Disconnected") }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { stop("Leave not confirmed; room expires automatically") }
            finally { busy = false }
        }
    }
    private fun stop(status: String) {
        generation++; reconnect?.cancel(); pulse?.cancel(); ack?.cancel(); ws?.cancel(); ws = null
        token = ""; secret = ""; state.value = State(status = status)
    }
    fun close() { closed = true; stop("Disconnected"); scope.cancel(); http.dispatcher.cancelAll(); sockets.dispatcher.cancelAll() }
}

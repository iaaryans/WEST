package it.vfsfitvnm.vimusic.together

import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.color
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** Foreground-only, private test UI; does not change the legacy Together protocol. */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun TogetherStagingDialog(onDismiss: () -> Unit) {
    val client = remember { TogetherStagingClient() }
    val state by client.state.collectAsState()
    val player = LocalPlayerServiceBinder.current?.player
    // Observe actual Media3 timeline changes rather than reading a non-observable getter.
    var localQueue by remember(player) { mutableStateOf(stagingLocalQueue(player)) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                localQueue = stagingLocalQueue(player)
            }
        }
        player?.addListener(listener)
        localQueue = stagingLocalQueue(player)
        onDispose { player?.removeListener(listener) }
    }
    val clipboard = LocalClipboardManager.current
    val (palette, type) = LocalAppearance.current
    var key by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("WEST Tester") }
    var roomId by remember { mutableStateOf("") }
    var seekMs by remember { mutableStateOf("30000") }
    var drift by remember { mutableStateOf<Long?>(null) }
    var usePlayer by remember { mutableStateOf(false) }
    DisposableEffect(client) { onDispose { client.close() } }
    LaunchedEffect(player, usePlayer) {
        val p = player ?: return@LaunchedEffect
        if (!usePlayer) return@LaunchedEffect
        val repeat = p.repeatMode; val shuffle = p.shuffleModeEnabled
        p.repeatMode = Player.REPEAT_MODE_OFF; p.shuffleModeEnabled = false
        try {
            while (true) {
                val legacy = WestTogether.room.value
                if (legacy.code.isNotBlank() || legacy.busy) break
                val s = client.state.value
                val room = s.snapshot
                val track = room?.optJSONObject("track")
                val offset = s.offset
                if (s.status != "Connected" || offset == null || track == null) { p.pause(); drift = null }
                else if (room != null) {
                    val id = track.optString("videoId")
                    val items = room.optJSONArray("queue") ?: JSONArray()
                    val wanted = (0 until items.length()).mapNotNull { items.optJSONObject(it) }
                        .filter { it.optString("videoId").matches(Regex("[A-Za-z0-9_-]{11}")) }
                    val index = room.optInt("queueIndex", -1)
                    if (index in wanted.indices && wanted[index].optString("videoId") == id) {
                        val target = PartySyncPolicy.target(room.optLong("positionMs"), room.optLong("anchorMs"),
                            SystemClock.elapsedRealtime() + offset, room.optBoolean("isPlaying"), track.optLong("durationMs", -1))
                        val same = p.mediaItemCount == wanted.size && wanted.indices.all { p.getMediaItemAt(it).mediaId == wanted[it].optString("videoId") }
                        if (!same) {
                            p.setMediaItems(wanted.map { t ->
                                val v = t.getString("videoId")
                                MediaItem.Builder().setMediaId(v).setUri(v).setCustomCacheKey(v)
                                    .setMediaMetadata(MediaMetadata.Builder().setTitle(t.optString("title")).setArtist(t.optString("artist")).build()).build()
                            }, index, target)
                            p.prepare()
                        } else if (p.currentMediaItemIndex != index || (p.playbackState == Player.STATE_READY && abs(p.currentPosition - target) > 1200L)) p.seekTo(index, target)
                        p.playWhenReady = room.optBoolean("isPlaying")
                        drift = if (p.playbackState == Player.STATE_READY && p.currentMediaItem?.mediaId == id) p.currentPosition - target else null
                    }
                }
                delay(1000)
            }
        } finally {
            val legacy = WestTogether.room.value
            if (legacy.code.isBlank() && !legacy.busy) { p.pause(); p.repeatMode = repeat; p.shuffleModeEnabled = shuffle }
        }
    }
    val room = state.snapshot
    val members = room?.optJSONArray("members")
    val host = (0 until (members?.length() ?: 0)).any { members?.optJSONObject(it)?.let { m ->
        m.optString("id") == state.memberId && m.optBoolean("isHost")
    } == true }
    val ready = state.status == "Connected" && !state.awaiting
    val canControl = ready && (host || room?.optBoolean("hostOnly") == false)
    val canClose = state.memberId.isBlank() && state.status != "Joining…"
    Dialog(onDismissRequest = { if (canClose) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(palette.background0).verticalScroll(rememberScrollState()).imePadding().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BasicText("Together 2.0 — PRIVATE TEST", style = type.xxl.color(palette.text))
            BasicText("Keep this panel open. Enabling playback can replace the local queue. This is not a production listening party.", style = type.s.color(palette.textSecondary))
            if (state.memberId.isBlank()) {
                if (state.status != "Joining…") {
                    StageField("Staging key (not saved)", key, true) { key = it.take(256) }
                    StageField("Nickname", nickname) { nickname = it.take(80) }
                    StageField("32-character room ID", roomId) { roomId = it.trim().take(32) }
                    StageButton("Create test room", key.length >= 32) { client.enter(key, nickname, null); key = "" }
                    StageButton("Join test room", key.length >= 32 && TogetherStagingClient.ROOM_ID.matches(roomId)) { client.enter(key, nickname, roomId); key = "" }
                }
            } else {
                BasicText("Room: ${state.roomId}", style = type.s.color(palette.text))
                StageButton("Copy room ID") { clipboard.setText(AnnotatedString(state.roomId)) }
                BasicText(if (host) "Host" else "Guest", style = type.m.color(palette.text))
                BasicText("Revision: ${room?.optLong("seq")} · Members: ${members?.length() ?: 0}", style = type.s.color(palette.textSecondary))
                BasicText("Track: ${room?.optJSONObject("track")?.optString("title") ?: "None"} · ${if (room?.optBoolean("isPlaying") == true) "Playing" else "Paused"}", style = type.m.color(palette.text))
                BasicText("RTT: ${state.rtt ?: "—"} ms · drift: ${drift ?: "—"} ms · reconnects: ${state.reconnects}", style = type.s.color(palette.textSecondary))
                StageButton(if (usePlayer) "Disable local playback" else "Enable local playback", player != null && state.status != "Leaving…") { usePlayer = !usePlayer }
                BasicText("Local queue: ${localQueue.size} playable tracks", style = type.s.color(palette.textSecondary))
                localQueue.firstOrNull()?.let { item ->
                    BasicText(item.mediaMetadata.title?.toString()?.ifBlank { item.mediaId } ?: item.mediaId,
                        style = type.s.color(palette.text))
                }
                val shareReason = when {
                    state.status != "Connected" -> "Wait for Connected (WebSocket)."
                    state.awaiting -> "Waiting for the previous command."
                    !canControl -> "Only the host can share a queue."
                    player == null -> "Player not connected. Close test, play a song, then reopen."
                    localQueue.isEmpty() -> "No supported song loaded. Leave, close test, then play a WEST online song."
                    else -> ""
                }
                if (shareReason.isNotEmpty()) BasicText(shareReason, style = type.s.color(palette.textSecondary))
                StageButton("Share current local queue", shareReason.isEmpty()) {
                    val items = stagingLocalQueue(player)
                    if (items.isNotEmpty()) {
                        val queue = JSONArray()
                        items.forEach { item -> queue.put(JSONObject()
                            .put("videoId", item.mediaId)
                            .put("title", item.mediaMetadata.title?.toString()?.take(300)?.ifBlank { "Track" } ?: "Track")
                            .put("artist", item.mediaMetadata.artist?.toString()?.take(200).orEmpty())) }
                        client.command("setQueue", JSONObject().put("queue", queue).put("queueIndex", 0))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StageButton("Play", canControl) { client.command("play") }
                    StageButton("Pause", canControl) { client.command("pause") }
                }
                StageField("Seek (milliseconds)", seekMs) { seekMs = it.filter(Char::isDigit).take(8) }
                StageButton("Seek", canControl && seekMs.toLongOrNull() != null) { client.command("seek", JSONObject().put("positionMs", seekMs.toLong())) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StageButton("Previous", canControl) { client.command("previous") }
                    StageButton("Next", canControl) { client.command("next") }
                }
                StageButton("Leave room", state.status != "Leaving…") { usePlayer = false; client.leave() }
            }
            BasicText(state.status, style = type.s.color(palette.textSecondary))
            StageButton("Close private test", canClose, onDismiss)
        }
    }
}
private fun stagingLocalQueue(player: Player?): List<MediaItem> {
    val p = player ?: return emptyList()
    val start = p.currentMediaItemIndex.coerceAtLeast(0)
    return (start until minOf(start + 25, p.mediaItemCount))
        .map { p.getMediaItemAt(it) }
        .filter { it.mediaId.matches(Regex("[A-Za-z0-9_-]{11}")) }
}

@Composable private fun StageField(label: String, value: String, password: Boolean = false, change: (String) -> Unit) {
    val (palette, type) = LocalAppearance.current
    BasicText(label, style = type.s.color(palette.textSecondary))
    BasicTextField(value, change, modifier = Modifier.fillMaxWidth().background(palette.background1).padding(12.dp), singleLine = true,
        textStyle = type.m.color(palette.text), cursorBrush = SolidColor(palette.text),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None)
}
@Composable private fun StageButton(label: String, enabled: Boolean = true, action: () -> Unit) {
    val (palette, type) = LocalAppearance.current
    BasicText(label, Modifier.background(palette.background1).clickable(enabled = enabled, onClick = action).padding(12.dp),
        style = type.m.color(if (enabled) palette.text else palette.textSecondary))
}

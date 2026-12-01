package it.vfsfitvnm.vimusic.together

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.glassBrush
import it.vfsfitvnm.vimusic.utils.color

@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WestTogetherDialog(inviteServer: String? = null, inviteCode: String? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val prefs = remember { context.getSharedPreferences("west_together", 0) }
    val room by WestTogether.room.collectAsState()
    var showDiagnostics by remember { mutableStateOf(false) }
    val server = WestTogether.DEFAULT_SERVER
    var nickname by rememberSaveable { mutableStateOf(prefs.getString("nickname", "").orEmpty()) }
    var code by rememberSaveable(inviteCode) { mutableStateOf(inviteCode.orEmpty()) }
    var mode by rememberSaveable(inviteCode) { mutableStateOf(if (inviteCode.isNullOrBlank()) "landing" else "join") }
    var capacity by rememberSaveable { mutableStateOf(5) }
    var preview by remember { mutableStateOf<WestTogether.Preview?>(null) }
    var previewBusy by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf("") }
    val roomCode = parseRoomCode(code)
    LaunchedEffect(roomCode) { preview = null; previewError = "" }
    val (palette, typography) = LocalAppearance.current
    val back: () -> Unit = {
        if (room.code.isBlank() && mode != "landing" && !room.busy && !previewBusy) { mode = "landing"; preview = null }
        else onDismiss()
    }
    LaunchedEffect(room.code) { if (room.code.isNotBlank()) mode = "landing" }

    Dialog(onDismissRequest = back,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Column(Modifier.fillMaxSize().background(palette.background0)
            .background(Brush.verticalGradient(listOf(palette.accent.copy(alpha = .08f),
                palette.background0.copy(alpha = 0f), palette.background0))).imePadding()) {
            Box(Modifier.padding(horizontal = 22.dp, vertical = 14.dp).size(48.dp)
                .clip(CircleShape).background(palette.glassBrush())
                .clickable(role = Role.Button, onClick = back)
                .semantics { contentDescription = "Back" }, contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(20.dp)) {
                    val a = Offset(size.width * .65f, size.height * .18f)
                    val b = Offset(size.width * .32f, size.height * .50f)
                    val c = Offset(size.width * .65f, size.height * .82f)
                    drawLine(palette.text, a, b, strokeWidth = 2.5.dp.toPx())
                    drawLine(palette.text, b, c, strokeWidth = 2.5.dp.toPx())
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp).padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                BasicText("Listen together", Modifier.fillMaxWidth(), style = typography.xxl.color(palette.text)
                    .copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(32.dp))
                if (room.code.isBlank()) {
                    TogetherArtwork()
                    Spacer(Modifier.height(28.dp))
                    BasicText(when (mode) { "create" -> "Create a party"; "join" -> "Join a party"; else -> "Start a party" },
                        style = typography.xxl.color(palette.text).copy(fontSize = 28.sp,
                            fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center))
                    Spacer(Modifier.height(12.dp))
                    BasicText(when (mode) {
                        "create" -> "Choose a name your friends will recognize."
                        "join" -> "Enter a room code or paste your friend's invitation."
                        else -> "Because music sounds better together. Invite friends to listen and add songs in real time, wherever they are."
                    }, style = typography.s.color(palette.textSecondary).copy(textAlign = TextAlign.Center))
                    Spacer(Modifier.height(30.dp))
                    if (mode == "landing") {
                        TogetherAction("Create a party", enabled = !room.busy, primary = true) { mode = "create" }
                        Spacer(Modifier.height(12.dp))
                        TogetherAction("Join existing", enabled = !room.busy) { mode = "join" }
                    } else {
                        TogetherField("Your nickname", nickname, !room.busy && !previewBusy) { nickname = it.take(40) }
                        if (mode == "create") {
                            Spacer(Modifier.height(16.dp))
                            TogetherCapacity(capacity, 2, !room.busy) { capacity = it }
                        }
                        if (mode == "join") {
                            Spacer(Modifier.height(16.dp))
                            TogetherField("Room code or invitation link", code, !room.busy && !previewBusy) { code = it }
                            Spacer(Modifier.height(8.dp))
                            TogetherAction("Paste invitation", enabled = !room.busy && !previewBusy) { clipboard.getText()?.text?.let { code = it } }
                            if (code.isNotBlank() && roomCode == null) {
                                BasicText("Enter a valid six-character room code or invitation.",
                                    Modifier.fillMaxWidth().padding(top = 8.dp), style = typography.xs.color(palette.textSecondary))
                            }
                        }
                        Spacer(Modifier.height(24.dp))
                        val found = preview
                        if (mode == "join" && found != null && found.code == roomCode) {
                            TogetherCard {
                                BasicText("Join ${found.host.ifBlank { "this host" }}'s party", style = typography.m.color(palette.text))
                                BasicText("${found.members}/${found.capacity} listeners", style = typography.s.color(palette.textSecondary))
                                if (found.full) BasicText("This party is full.", style = typography.xs.color(palette.red))
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                        if (previewError.isNotBlank()) BasicText(previewError, Modifier.padding(bottom = 12.dp),
                            style = typography.xs.color(palette.red))
                        TogetherAction(when {
                            room.busy -> "Connecting…"
                            previewBusy -> "Finding party…"
                            mode == "join" && found == null -> "Find party"
                            mode == "join" -> "Join a party"
                            else -> "Create a party"
                        }, enabled = !room.busy && !previewBusy && nickname.isNotBlank() &&
                            (mode != "join" || (roomCode != null && found?.full != true)), primary = true) {
                            if (mode == "join" && found == null) {
                                val target = roomCode ?: return@TogetherAction
                                previewBusy = true
                                previewError = ""
                                scope.launch {
                                    try { preview = WestTogether.preview(target) }
                                    catch (cancel: CancellationException) { throw cancel }
                                    catch (failure: Exception) { previewError = failure.message ?: "Couldn't find party." }
                                    finally { previewBusy = false }
                                }
                            } else WestTogether.enter(context, server, nickname.trim(), if (mode == "join") roomCode else null, capacity)
                        }
                    }
                    if (room.status.isNotBlank()) BasicText(togetherStatus(room.status),
                        Modifier.padding(top = 16.dp), style = typography.xs.color(palette.textSecondary).copy(textAlign = TextAlign.Center))
                } else {
                    TogetherArtwork(compact = true)
                    Spacer(Modifier.height(18.dp))
                    BasicText("Your party", Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { showDiagnostics = !showDiagnostics }) }, style = typography.xxl.color(palette.text).copy(fontSize = 28.sp, fontWeight = FontWeight.SemiBold))
                    if (showDiagnostics) SyncDebugPanel()
                    BasicText(togetherStatus(room.status), Modifier.padding(top = 8.dp), style = typography.xs.color(palette.textSecondary))
                    if (room.status == "Connected") BasicText(when {
                        room.buffering -> "Buffering…"
                        room.adjusting -> "Sync adjusting…"
                        room.latencyMs == null -> "Calibrating connection…"
                        room.latencyMs!! > 600L -> "Connection unstable"
                        else -> "Connected"
                    }, style = typography.xs.color(palette.textSecondary))
                    Spacer(Modifier.height(22.dp))
                    TogetherCard {
                        BasicText("ROOM CODE", style = typography.xs.color(palette.textSecondary))
                        BasicText(room.code, style = typography.xxl.color(palette.accent).copy(fontWeight = FontWeight.Bold, letterSpacing = 3.sp))
                        TogetherAction("Copy room code") { clipboard.setText(AnnotatedString(room.code)) }
                        if (room.track.isNotBlank()) {
                            BasicText(if (room.playing) "Now playing" else "Paused", style = typography.xs.color(palette.textSecondary))
                            BasicText(room.track, style = typography.s.color(palette.text))
                        }
                        TogetherAction("Share invitation", primary = true) {
                            val text = "Join my WEST Together session!\n${server.trimEnd('/')}/invite/${room.code}\nRoom: ${room.code}"
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
                                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Invite friends"))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    TogetherCard {
                        BasicText("Members (${room.members.size}/${room.capacity})", style = typography.m.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
                        room.members.forEach { (id, name) ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(38.dp).background(palette.accent.copy(alpha = .14f), CircleShape),
                                    contentAlignment = Alignment.Center) {
                                    BasicText(name.take(1).uppercase(), style = typography.m.color(palette.text))
                                }
                                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                                    BasicText(name, style = typography.s.color(palette.text))
                                    BasicText(if (id in room.connectedMembers) "Online" else "Reconnecting",
                                        style = typography.xs.color(palette.textSecondary))
                                }
                                if (room.host && !name.endsWith(" · Host")) BasicText("Remove",
                                    Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) {
                                        WestTogether.control("kick", org.json.JSONObject().put("memberId", id))
                                    }.padding(10.dp), style = typography.xs.color(palette.red))
                            }
                        }
                        if (room.host) TogetherCapacity(room.capacity, maxOf(2, room.members.size), room.status == "Connected") {
                            WestTogether.control("setMaxMembers", org.json.JSONObject().put("maxMembers", it))
                        }
                        if (room.host) TogetherAction(if (room.hostOnly) "Allow everyone to control" else "Host-only controls") {
                            WestTogether.control("setHostOnlyControl", org.json.JSONObject().put("enabled", !room.hostOnly))
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    TogetherCard {
                        BasicText("Up next", style = typography.m.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
                        val canControl = room.status == "Connected" && (!room.hostOnly || room.host)
                        if (room.host) TogetherAction(if (room.autoplay) "AutoPlay · On" else "AutoPlay · Off", enabled = canControl) {
                            WestTogether.control("setAutoplay", org.json.JSONObject().put("enabled", !room.autoplay))
                        }
                        if (room.upcoming.isEmpty()) BasicText("Add songs from WEST to build your shared queue.",
                            style = typography.xs.color(palette.textSecondary))
                        room.upcoming.forEachIndexed { index, track ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                BasicText(track.title.ifBlank { "Untitled track" }, style = typography.s.color(palette.text))
                                if (track.artist.isNotBlank()) BasicText(track.artist, style = typography.xs.color(palette.textSecondary))
                                if (canControl) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(Modifier.weight(1f)) {
                                        TogetherAction("Move up", enabled = index > 0) {
                                            WestTogether.control("queueMove", org.json.JSONObject()
                                                .put("fromIndex", track.index).put("toIndex", track.index - 1))
                                        }
                                    }
                                    Box(Modifier.weight(1f)) {
                                        TogetherAction("Remove") {
                                            WestTogether.control("queueRemove", org.json.JSONObject().put("videoId", track.id))
                                        }
                                    }
                                }
                            }
                        }
                        if (room.upcoming.isNotEmpty() && canControl) TogetherAction("Clear upcoming queue") {
                            WestTogether.control("queueClear")
                        }
                    }
                    if (room.activity.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        TogetherCard {
                            BasicText("Party activity", style = typography.m.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
                            room.activity.take(10).forEach { BasicText(it, style = typography.xs.color(palette.textSecondary)) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    TogetherAction("Leave session") { WestTogether.leave(); mode = "landing" }
                }
            }
        }
    }
}

@Composable
private fun TogetherCapacity(value: Int, minimum: Int, enabled: Boolean, onChange: (Int) -> Unit) {
    val (palette, typography) = LocalAppearance.current
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BasicText("Party capacity", Modifier.weight(1f), style = typography.s.color(palette.text))
        Box(Modifier.size(44.dp).clip(CircleShape).background(palette.glassBrush())
            .clickable(enabled = enabled && value > minimum, role = Role.Button) { onChange(value - 1) },
            contentAlignment = Alignment.Center) { BasicText("−", style = typography.l.color(palette.text)) }
        BasicText(value.toString(), Modifier.padding(horizontal = 12.dp), style = typography.m.color(palette.text))
        Box(Modifier.size(44.dp).clip(CircleShape).background(palette.glassBrush())
            .clickable(enabled = enabled && value < 10, role = Role.Button) { onChange(value + 1) },
            contentAlignment = Alignment.Center) { BasicText("+", style = typography.l.color(palette.text)) }
    }
}

@Composable
private fun TogetherArtwork(compact: Boolean = false) {
    val (palette, _) = LocalAppearance.current
    Box(Modifier.size(if (compact) 140.dp else 210.dp).background(
        Brush.radialGradient(listOf(palette.accent.copy(alpha = .24f), palette.accent.copy(alpha = .08f),
            palette.accent.copy(alpha = 0f))), CircleShape), contentAlignment = Alignment.Center) {
        Box(Modifier.size(if (compact) 90.dp else 134.dp).clip(CircleShape)
            .background(palette.glassBrush()).border(1.dp, palette.accent.copy(alpha = .38f), CircleShape),
            contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(if (compact) 42.dp else 60.dp)) {
                val w = size.width
                val h = size.height
                val stroke = Stroke(2.5.dp.toPx())
                drawCircle(palette.text, w * .13f, Offset(w * .36f, h * .30f), style = stroke)
                drawCircle(palette.text.copy(alpha = .65f), w * .105f, Offset(w * .73f, h * .34f), style = stroke)
                drawArc(palette.text, 180f, 180f, false, Offset(w * .09f, h * .53f),
                    Size(w * .54f, h * .49f), style = stroke)
                drawArc(palette.text.copy(alpha = .65f), 215f, 145f, false, Offset(w * .55f, h * .56f),
                    Size(w * .39f, h * .42f), style = stroke)
            }
        }
    }
}

@Composable
private fun TogetherCard(content: @Composable ColumnScope.() -> Unit) {
    val (palette, _) = LocalAppearance.current
    val shape = RoundedCornerShape(24.dp)
    Column(Modifier.fillMaxWidth().clip(shape).background(palette.glassBrush())
        .border(1.dp, palette.text.copy(alpha = .08f), shape).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun TogetherAction(label: String, enabled: Boolean = true, primary: Boolean = false, onClick: () -> Unit) {
    val (palette, typography) = LocalAppearance.current
    val shape = RoundedCornerShape(32.dp)
    val base = Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(shape)
    val surface = if (primary) base.background(if (enabled) palette.text else palette.background2)
        else base.background(palette.glassBrush()).border(1.dp, palette.text.copy(alpha = .09f), shape)
    val ink = if (!enabled) palette.textDisabled else if (primary) palette.background0 else palette.text
    Box(surface.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = 18.dp, vertical = 14.dp), contentAlignment = Alignment.Center) {
        BasicText(label, style = typography.s.color(ink).copy(fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center))
    }
}

@Composable
private fun TogetherField(label: String, value: String, enabled: Boolean, onChange: (String) -> Unit) {
    val (palette, typography) = LocalAppearance.current
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(label, style = typography.xs.color(palette.textSecondary))
        BasicTextField(value = value, onValueChange = onChange, enabled = enabled, singleLine = true,
            textStyle = typography.s.color(palette.text), cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth().clip(shape).background(palette.glassBrush())
                .border(1.dp, palette.text.copy(alpha = .12f), shape).padding(16.dp))
    }
}

private fun togetherStatus(status: String): String = when {
    status.isBlank() -> "Connecting…"
    status == "Connected" || status.startsWith("Connecting") || status.startsWith("Reconnecting") || status.startsWith("Getting Together ready") -> status
    status.contains("not found", ignoreCase = true) || status.contains("expired", ignoreCase = true) -> "Room not found or expired. Check the invitation."
    status.contains("full", ignoreCase = true) -> "This party is full."
    status.startsWith("Player is starting") -> "Player is starting. Try again."
    status.startsWith("Connection lost") -> "Connection lost. Join the party again."
    else -> "Couldn't connect. Check your internet or room code and try again."
}

private val roomInvite = Regex(
    """(?:https://west-together\.onrender\.com/invite/|west://party/)([a-z0-9]{6})(?=[/?#\s]|$)""",
    RegexOption.IGNORE_CASE
)

private fun parseRoomCode(input: String): String? {
    val candidate = roomInvite.find(input)?.groupValues?.get(1) ?: input.trim()
    return candidate.replace(Regex("""[\s-]+"""), "").uppercase(java.util.Locale.ROOT)
        .replace('O', '0').replace('I', '1').replace('L', '1')
        .takeIf { it.matches(Regex("[0-9A-Z]{6}")) }
}


/** Long-press the party heading to inspect real local measurements. */
@Composable
private fun SyncDebugPanel() {
    val stats by WestTogether.diagnostics.collectAsState()
    val (palette, typography) = LocalAppearance.current
    TogetherCard {
        BasicText("Sync diagnostics", style = typography.m.color(palette.text))
        BasicText("RTT: ${stats.rttMs ?: "—"} ms · drift: ${stats.driftMs ?: "—"} ms",
            style = typography.xs.color(palette.textSecondary))
        BasicText("Server − monotonic offset: ${stats.offsetMs ?: "—"} ms",
            style = typography.xs.color(palette.textSecondary))
        BasicText("Anchor #${stats.seq} · command: ${stats.commandMs ?: "—"} ms · ${stats.state}",
            style = typography.xs.color(palette.textSecondary))
        val history = stats.history
        Canvas(Modifier.fillMaxWidth().height(60.dp)) {
            val scale = maxOf(200L, history.maxOfOrNull { kotlin.math.abs(it) } ?: 200L).toFloat()
            drawLine(palette.textSecondary.copy(alpha = .3f), Offset(0f, size.height / 2), Offset(size.width, size.height / 2))
            if (history.size > 1) for (i in 1 until history.size) {
                val x0 = size.width * (i - 1) / (history.size - 1)
                val x1 = size.width * i / (history.size - 1)
                val y0 = size.height / 2 - history[i-1] / scale * size.height / 2
                val y1 = size.height / 2 - history[i] / scale * size.height / 2
                drawLine(palette.accent, Offset(x0, y0), Offset(x1, y1), strokeWidth = 1.5.dp.toPx())
            }
        }
        BasicText("Position drift history (not measured speaker latency)", style = typography.xs.color(palette.textSecondary))
    }
}

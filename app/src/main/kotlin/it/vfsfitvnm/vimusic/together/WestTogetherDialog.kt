package it.vfsfitvnm.vimusic.together

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextOverflow
import it.vfsfitvnm.vimusic.ui.components.themed.BrowseBackdrop
import it.vfsfitvnm.vimusic.ui.components.themed.LocalReducedMotion
import it.vfsfitvnm.vimusic.ui.styling.glassSurface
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
    var stagingOpen by remember { mutableStateOf(false) }
    if (it.vfsfitvnm.vimusic.BuildConfig.WEST_TOGETHER_TEST && stagingOpen && room.code.isBlank() && !room.busy) {
        TogetherStagingDialog { stagingOpen = false }
        return
    }
    var showDiagnostics by remember { mutableStateOf(false) }
    val server = WestTogether.preferredServer
    var nickname by rememberSaveable { mutableStateOf(prefs.getString("nickname", "").orEmpty()) }
    var code by rememberSaveable(inviteCode) { mutableStateOf(inviteCode.orEmpty()) }
    var mode by rememberSaveable(inviteCode) { mutableStateOf(if (inviteCode.isNullOrBlank()) "landing" else "join") }
    var capacity by rememberSaveable { mutableStateOf(5) }
    var preview by remember { mutableStateOf<WestTogether.Preview?>(null) }
    var previewBusy by remember { mutableStateOf(false) }
    var previewError by remember { mutableStateOf("") }
    val joinServer = togetherInviteAuthority(code, inviteServer, server)
    val roomCode = parseRoomCode(code, joinServer)
    LaunchedEffect(roomCode, joinServer) { preview = null; previewError = "" }
    val (palette, typography) = LocalAppearance.current
    val back: () -> Unit = {
        if (room.code.isBlank() && mode != "landing" && !room.busy && !previewBusy) { mode = "landing"; preview = null }
        else onDismiss()
    }
    LaunchedEffect(room.code) { if (room.code.isNotBlank()) mode = "landing" }

    Dialog(onDismissRequest = back,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        Box(Modifier.fillMaxSize().background(palette.background0)) {
        BrowseBackdrop(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize().background(palette.background0.copy(alpha = .18f)).imePadding()) {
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
                BasicText("WEST Together", Modifier.fillMaxWidth(), style = typography.xxl.color(palette.text)
                    .copy(fontWeight = FontWeight.Bold))
                BasicText("Different places. Same rhythm.", Modifier.fillMaxWidth().padding(top = 4.dp),
                    style = typography.xs.color(palette.textSecondary))
                Spacer(Modifier.height(20.dp))
                if (room.code.isBlank()) {
                    if (mode == "landing") {
                        TogetherCard {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TogetherArtwork() }
                            BasicText("Start a party", Modifier.fillMaxWidth(), style = typography.l.color(palette.text)
                                .copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                            BasicText("Listen in sync, invite friends and share the queue.", Modifier.fillMaxWidth(),
                                style = typography.xs.color(palette.textSecondary).copy(textAlign = TextAlign.Center))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                                TogetherTag("Real-time sync")
                                Spacer(Modifier.width(8.dp))
                                TogetherTag("Shared queue")
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        TogetherAction("Create a room", enabled = !room.busy, primary = true) { mode = "create" }
                        Spacer(Modifier.height(10.dp))
                        TogetherAction("Join a room", enabled = !room.busy) { mode = "join" }
                        if (it.vfsfitvnm.vimusic.BuildConfig.WEST_TOGETHER_TEST) {
                            Spacer(Modifier.height(12.dp))
                            TogetherAction("Together 2.0 — private test", enabled = !room.busy) { stagingOpen = true }
                        }
                    } else {
                        BasicText(if (mode == "create") "Create a room" else "Join a room",
                            Modifier.fillMaxWidth().padding(bottom = 6.dp), style = typography.l.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
                        BasicText(if (mode == "create") "Choose your nickname and room capacity." else "Enter a code or paste an invitation.",
                            Modifier.fillMaxWidth().padding(bottom = 18.dp), style = typography.xs.color(palette.textSecondary))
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
                            mode == "join" && found == null -> "Find room"
                            mode == "join" -> "Join room"
                            else -> "Create room"
                        }, enabled = !room.busy && !previewBusy && nickname.isNotBlank() &&
                            (mode != "join" || (roomCode != null && found?.full != true)), primary = true) {
                            if (mode == "join" && found == null) {
                                val target = roomCode ?: return@TogetherAction
                                previewBusy = true
                                previewError = ""
                                scope.launch {
                                    try { preview = WestTogether.preview(target, joinServer) }
                                    catch (cancel: CancellationException) { throw cancel }
                                    catch (failure: Exception) { previewError = failure.message ?: "Couldn't find party." }
                                    finally { previewBusy = false }
                                }
                            } else WestTogether.enter(context, if (mode == "join") joinServer else server, nickname.trim(), if (mode == "join") roomCode else null, capacity)
                        }
                    }
                    if (room.status.isNotBlank()) BasicText(togetherStatus(room.status),
                        Modifier.padding(top = 16.dp), style = typography.xs.color(palette.textSecondary).copy(textAlign = TextAlign.Center))
                } else {
                    val connected = room.members.count { it.first in room.connectedMembers }
                    TogetherCard {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(palette.accent.copy(alpha = .18f)),
                                contentAlignment = Alignment.Center) {
                                TogetherGlyph(Modifier.size(26.dp), palette.text)
                            }
                            Column(Modifier.weight(1f)) {
                                BasicText("Your room", Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { showDiagnostics = !showDiagnostics }) },
                                    style = typography.l.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
                                BasicText(if (room.host) "Host · $connected online" else "$connected online",
                                    style = typography.xs.color(palette.textSecondary))
                            }
                            TogetherConnectionTag(room)
                        }
                        if (showDiagnostics) SyncDebugPanel()
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                BasicText("ROOM CODE", style = typography.xxs.color(palette.textSecondary))
                                BasicText(room.code, style = typography.l.color(palette.text).copy(fontWeight = FontWeight.Bold, letterSpacing = 2.sp))
                            }
                            BasicText("Copy", Modifier.clip(RoundedCornerShape(12.dp)).background(palette.glassSurface)
                                .clickable(role = Role.Button) { clipboard.setText(AnnotatedString(if (room.server == WestTogether.DEFAULT_SERVER && WestTogether.v2Origin.isNotEmpty()) "LEGACY-${room.code}" else room.code)) }.padding(12.dp),
                                style = typography.xs.color(palette.text))
                        }
                        if (room.track.isNotBlank()) {
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(palette.glassSurface).padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                TogetherWave(Modifier.size(28.dp), palette.accent, room.playing && !room.buffering && room.status == "Connected")
                                Column(Modifier.weight(1f)) {
                                    BasicText(if (room.playing) "Now playing" else "Paused", style = typography.xxs.color(palette.textSecondary))
                                    BasicText(room.track, style = typography.s.color(palette.text), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        TogetherAction("Invite friends", primary = true) {
                            val link = if (room.server == WestTogether.DEFAULT_SERVER) "${room.server}/invite/${room.code}"
                                else "west://party/${room.code}?server=${android.net.Uri.encode(room.server)}"
                            val prefix = if (room.server == WestTogether.DEFAULT_SERVER && WestTogether.v2Origin.isNotEmpty()) "LEGACY-" else ""
                            val text = "Join my WEST Together session!\n$link\nRoom: $prefix${room.code}"
                            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND)
                                .setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Invite friends"))
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    TogetherCard {
                        BasicText("Members ($connected online · ${room.members.size}/${room.capacity})", style = typography.m.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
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
                    var queueExpanded by rememberSaveable(room.code) { mutableStateOf(false) }
                    TogetherCard {
                        Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { queueExpanded = !queueExpanded }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            BasicText("Shared queue · ${room.upcoming.size}", Modifier.weight(1f), style = typography.m.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
                            BasicText(if (queueExpanded) "Hide" else "Show", style = typography.xs.color(palette.textSecondary))
                        }
                        if (queueExpanded) {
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
                    }
                    if (room.activity.isNotEmpty()) {
                        Spacer(Modifier.height(16.dp))
                        TogetherCard {
                            BasicText("Party activity", style = typography.m.color(palette.text).copy(fontWeight = FontWeight.SemiBold))
                            room.activity.take(10).forEach { BasicText(it, style = typography.xs.color(palette.textSecondary)) }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    TogetherAction("Leave room", destructive = true) { WestTogether.leave(); mode = "landing" }
                }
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
private fun TogetherArtwork() {
    val (palette) = LocalAppearance.current
    Box(Modifier.fillMaxWidth().height(112.dp).clip(RoundedCornerShape(18.dp))
        .background(Brush.radialGradient(listOf(palette.accent.copy(alpha = .23f), palette.accent.copy(alpha = 0f)))),
        contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).clip(CircleShape).background(palette.glassSurface)
                .border(1.dp, palette.text.copy(alpha = .15f), CircleShape), contentAlignment = Alignment.Center) {
                TogetherPerson(Modifier.size(30.dp), palette.text)
            }
            TogetherWave(Modifier.size(48.dp), palette.accent, false)
            Box(Modifier.size(56.dp).clip(CircleShape).background(palette.glassSurface)
                .border(1.dp, palette.text.copy(alpha = .15f), CircleShape), contentAlignment = Alignment.Center) {
                TogetherPerson(Modifier.size(30.dp), palette.text)
            }
        }
    }
}

@Composable
private fun TogetherPerson(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(2.dp.toPx())
        drawCircle(tint, size.width * .15f, Offset(size.width * .5f, size.height * .27f), style = stroke)
        drawArc(tint, 180f, 180f, false, Offset(size.width * .14f, size.height * .53f),
            Size(size.width * .72f, size.height * .55f), style = stroke)
    }
}

@Composable
private fun TogetherWave(modifier: Modifier, tint: Color, playing: Boolean) {
    val reduced = LocalReducedMotion.current
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (playing) 1f else .65f,
        animationSpec = tween(if (reduced) 0 else 180))
    Canvas(modifier) {
        val bars = listOf(.25f, .57f, .90f, .48f, .28f)
        bars.forEachIndexed { i, height ->
            val x = size.width * (i + 1) / 6f
            val half = size.height * height / 2
            drawLine(tint.copy(alpha = alpha), Offset(x, size.height / 2 - half),
                Offset(x, size.height / 2 + half), strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
        }
    }
}

@Composable
private fun TogetherTag(label: String) {
    val (palette, type) = LocalAppearance.current
    BasicText(label, Modifier.clip(CircleShape).background(palette.glassSurface).padding(horizontal = 9.dp, vertical = 6.dp),
        style = type.xxs.color(palette.textSecondary), maxLines = 1)
}

/** A green indicator means the server connection is established, not measured speaker sync. */
private fun roomStatusLabel(room: WestTogether.Room): String = when {
    room.code.isBlank() -> if (room.busy) "Connecting" else "Together"
    room.status != "Connected" -> "Reconnecting"
    room.buffering -> "Buffering"
    room.adjusting -> "Syncing"
    room.latencyMs == null -> "Calibrating"
    room.latencyMs > 600L -> "Unstable"
    else -> "Connected"
}

@Composable
private fun TogetherConnectionTag(room: WestTogether.Room) {
    val (palette, type) = LocalAppearance.current
    val good = room.status == "Connected" && !room.buffering && !room.adjusting && room.latencyMs != null && room.latencyMs <= 600L
    val tint = if (good) Color(0xff43b879) else palette.textSecondary
    Row(Modifier.clip(CircleShape).background(palette.glassSurface).padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.size(7.dp).background(tint, CircleShape))
        BasicText(roomStatusLabel(room), style = type.xxs.color(palette.text), maxLines = 1)
    }
}

@Composable
private fun TogetherGlyph(modifier: Modifier, tint: Color) {
    Canvas(modifier) {
        val stroke = Stroke(1.8.dp.toPx())
        val w = size.width
        val h = size.height
        drawCircle(tint, w * .13f, Offset(w * .32f, h * .28f), style = stroke)
        drawCircle(tint.copy(alpha = .72f), w * .11f, Offset(w * .72f, h * .32f), style = stroke)
        drawArc(tint, 180f, 180f, false, Offset(w * .06f, h * .54f), Size(w * .54f, h * .46f), style = stroke)
        drawArc(tint.copy(alpha = .72f), 215f, 145f, false, Offset(w * .53f, h * .55f), Size(w * .41f, h * .43f), style = stroke)
    }
}

/** Compact player entry. Connection status and member counts come from the real room state. */
@Composable
internal fun TogetherPlayerPill(room: WestTogether.Room, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (palette, type) = LocalAppearance.current
    val reduced = LocalReducedMotion.current
    val active = room.code.isNotBlank()
    val good = active && room.status == "Connected" && !room.buffering && !room.adjusting &&
        room.latencyMs != null && room.latencyMs <= 600L
    val background by animateColorAsState(
        if (active) palette.accent.copy(alpha = .20f) else palette.glassSurface,
        animationSpec = tween(if (reduced) 0 else 180))
    val count = room.members.count { it.first in room.connectedMembers }
    val shape = RoundedCornerShape(22.dp)
    Row(modifier.heightIn(min = 44.dp).clip(shape).background(background)
        .border(1.dp, palette.text.copy(alpha = .13f), shape)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TogetherGlyph(Modifier.size(21.dp), palette.text)
        Column {
            BasicText(if (active) "Together · $count" else "Together",
                style = type.xs.color(palette.text).copy(fontWeight = FontWeight.SemiBold), maxLines = 1)
            if (active || room.busy) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.size(6.dp).background(if (good) Color(0xff43b879) else palette.textSecondary, CircleShape))
                BasicText(roomStatusLabel(room), style = type.xxs.color(palette.textSecondary), maxLines = 1)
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
private fun TogetherAction(label: String, enabled: Boolean = true, primary: Boolean = false, destructive: Boolean = false, onClick: () -> Unit) {
    val (palette, typography) = LocalAppearance.current
    val shape = RoundedCornerShape(18.dp)
    val base = Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(shape)
    val surface = if (primary) base.background(if (enabled) palette.accent.copy(alpha = .30f) else palette.background2)
        else base.background(palette.glassBrush()).border(1.dp, palette.text.copy(alpha = .09f), shape)
    val ink = if (!enabled) palette.textDisabled else if (destructive) palette.red else palette.text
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

private fun togetherInviteAuthority(input: String, inviteServer: String?, defaultServer: String): String {
    val legacy = WestTogether.DEFAULT_SERVER
    val v2 = WestTogether.v2Origin
    if (input.trim().startsWith("LEGACY-", ignoreCase = true) || input.contains("$legacy/invite/", ignoreCase = true)) return legacy
    val deepLink = roomInvite.find(input)?.value
    if (deepLink != null && deepLink.startsWith("west://", ignoreCase = true)) {
        val full = input.substring(input.indexOf(deepLink)).takeWhile { !it.isWhitespace() }
        val requested = runCatching { android.net.Uri.parse(full).getQueryParameter("server") }.getOrNull()
        if (requested != null) return requested
        return legacy
    }
    if (inviteServer == legacy || (v2.isNotEmpty() && inviteServer == v2)) return inviteServer
    return defaultServer
}

private fun parseRoomCode(input: String, base: String): String? {
    if (base != WestTogether.DEFAULT_SERVER && base != WestTogether.v2Origin) return null
    val raw = input.trim()
    val candidate = roomInvite.find(raw)?.groupValues?.get(1)
        ?: if (raw.startsWith("LEGACY-", ignoreCase = true)) raw.substring(7) else raw
    val normalized = candidate.replace(Regex("""[\s-]+"""), "").uppercase(java.util.Locale.ROOT)
    return if (base == WestTogether.DEFAULT_SERVER) normalized.replace('O', '0').replace('I', '1').replace('L', '1')
        .takeIf { it.matches(Regex("[0-9A-Z]{6}")) }
    else normalized.takeIf { it.matches(Regex("[A-HJ-NP-Z2-9]{6}")) }
}


/** Long-press the party heading to inspect real local measurements. */
@Composable
private fun SyncDebugPanel() {
    val stats by WestTogether.diagnostics.collectAsState()
    val (palette, typography) = LocalAppearance.current
    TogetherCard {
        BasicText("Sync diagnostics", style = typography.m.color(palette.text))
        BasicText("Route: ${stats.route} · reconnects: ${stats.reconnects}", style = typography.m.color(palette.text))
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

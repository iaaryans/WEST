package it.vfsfitvnm.vimusic.together

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.ui.components.themed.DefaultDialog
import it.vfsfitvnm.vimusic.ui.components.themed.DialogTextButton
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.color

@Composable
fun WestTogetherDialog(inviteServer: String? = null, inviteCode: String? = null, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("west_together", 0) }
    val room by WestTogether.room.collectAsState()
    val server = WestTogether.DEFAULT_SERVER
    var nickname by rememberSaveable { mutableStateOf(prefs.getString("nickname", "").orEmpty()) }
    var code by rememberSaveable(inviteCode) { mutableStateOf(inviteCode.orEmpty()) }
    val roomCode = parseRoomCode(code)
    val (palette, typography) = LocalAppearance.current
    DefaultDialog(onDismiss = onDismiss, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BasicText("WEST Together", style = typography.m.color(palette.text))
            BasicText(if (room.status.isBlank()) "Listen in sync with your friends." else room.status,
                style = typography.xs.color(palette.textSecondary))
            if (room.code.isBlank()) {
                TogetherField("Your nickname", nickname) { nickname = it }
                DialogTextButton("Create session", enabled = !room.busy && nickname.isNotBlank(), primary = true,
                    onClick = { WestTogether.enter(context, server, nickname, null) })
                TogetherField("Room code or invitation link", code) { code = it }
                if (roomCode == null || nickname.isBlank()) BasicText(
                    if (nickname.isBlank()) "Enter your nickname to continue." else "Enter the host’s six-character code or paste their invitation.",
                    style = typography.xs.color(palette.textSecondary))
                DialogTextButton("Join session", enabled = !room.busy && nickname.isNotBlank() && roomCode != null,
                    onClick = { roomCode?.let { WestTogether.enter(context, server, nickname, it) } })
            } else {
                BasicText("Room · ${room.code}", style = typography.m.color(palette.accent))
                BasicText(room.track, style = typography.s.color(palette.text))
                DialogTextButton("Share invitation", onClick = {
                    val text = "Join my WEST Together session!\n${server.trimEnd('/')}/invite/${room.code}\nRoom: ${room.code}"
                    context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Invite friends"))
                })
                BasicText("Members (${room.members.size}/5)", style = typography.s.color(palette.text))
                room.members.forEach { (id, name) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        BasicText(name, style = typography.xs.color(palette.text))
                        if (room.host && !name.endsWith(" · Host")) DialogTextButton("Remove", onClick = {
                            WestTogether.control("kick", org.json.JSONObject().put("memberId", id))
                        })
                    }
                }
                if (room.host) DialogTextButton(if (room.hostOnly) "Allow everyone to control" else "Host-only controls",
                    onClick = { WestTogether.control("setHostOnlyControl", org.json.JSONObject().put("enabled", !room.hostOnly)) })
                DialogTextButton("Leave session", onClick = { WestTogether.leave() })
            }
            DialogTextButton("Close", onClick = onDismiss)
        }
    }
}

@Composable
private fun TogetherField(label: String, value: String, onChange: (String) -> Unit) {
    val (palette, typography) = LocalAppearance.current
    BasicText(label, style = typography.xs.color(palette.textSecondary))
    BasicTextField(value = value, onValueChange = onChange, singleLine = true,
        textStyle = typography.s.color(palette.text), cursorBrush = SolidColor(palette.accent),
        modifier = Modifier.fillMaxWidth().background(palette.background0, RoundedCornerShape(12.dp)).padding(12.dp))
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

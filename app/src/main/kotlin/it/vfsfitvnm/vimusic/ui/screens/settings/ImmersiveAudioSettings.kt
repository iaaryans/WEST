package it.vfsfitvnm.vimusic.ui.screens.settings

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.audio.ImmersiveAudioMode
import it.vfsfitvnm.vimusic.audio.AudioDeviceCapabilities
import it.vfsfitvnm.vimusic.audio.audioDeviceCapabilities
import it.vfsfitvnm.vimusic.audio.hasJocDecoder
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.immersiveAudioModeKey
import it.vfsfitvnm.vimusic.utils.rememberPreference
import it.vfsfitvnm.vimusic.utils.semiBold
import it.vfsfitvnm.vimusic.utils.toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
internal fun ImmersiveAudioSettings(onEqualizer: () -> Unit) {
    val context = LocalContext.current
    val (palette, type) = LocalAppearance.current
    var mode by rememberPreference(immersiveAudioModeKey, ImmersiveAudioMode.Automatic)
    var capabilities by remember { mutableStateOf<AudioDeviceCapabilities?>(null) }
    val openSoundSettings: () -> Unit = {
        val opened = runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }.isSuccess
        if (!opened) context.toast("Open Sound settings on your device")
    }

    // Refresh only while this settings section is composed. No service, network,
    // audio processing or permanent monitoring is added.
    LaunchedEffect(context) {
        val decoder = withContext(Dispatchers.IO) { hasJocDecoder() }
        while (true) {
            capabilities = withContext(Dispatchers.IO) { audioDeviceCapabilities(context, decoder) }
            delay(2500)
        }
    }

    SettingsGroup("Immersive Audio") {
        Column(Modifier.fillMaxWidth().background(palette.background1).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.fillMaxWidth().height(104.dp)) {
                val center = this.center
                rotate(-18f, center) {
                    repeat(6) { i ->
                        val width = size.width * (.20f + i * .12f)
                        val height = size.height * (.22f + i * .12f)
                        drawOval(palette.accent.copy(alpha = .80f - i * .10f),
                            Offset(center.x - width / 2, center.y - height / 2),
                            Size(width, height), style = Stroke(1.4.dp.toPx()))
                    }
                }
                drawCircle(palette.accent.copy(alpha = .28f), 21.dp.toPx(), center)
                drawCircle(palette.accent, 21.dp.toPx(), center, style = Stroke(2.dp.toPx()))
                repeat(5) { i ->
                    val height = (if (i == 2) 22 else if (i == 1 || i == 3) 15 else 9).dp.toPx()
                    val x = center.x + (i - 2) * 6.dp.toPx()
                    drawLine(palette.text, Offset(x, center.y - height / 2), Offset(x, center.y + height / 2),
                        strokeWidth = 2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                }
            }
            BasicText("Feel every dimension.", style = type.l.semiBold.copy(color = palette.text))
            BasicText("WEST Immersive Audio", style = type.xxs.copy(color = palette.textSecondary))
        }
        SettingsDescription("PLAYBACK MODE")
        ImmersiveAudioMode.values().forEach { choice ->
            val active = choice == mode
            Row(Modifier.fillMaxWidth().background(palette.background1)
                .selectable(active, role = Role.RadioButton, onClick = { mode = choice })
                .heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BasicText(choice.title, style = type.xs.semiBold.copy(color = palette.text))
                    BasicText(choice.description, style = type.xxs.copy(color = palette.textSecondary))
                }
                Box(Modifier.size(21.dp).border(1.5.dp, if (active) palette.accent else palette.textSecondary, CircleShape),
                    contentAlignment = Alignment.Center) {
                    if (active) Box(Modifier.size(11.dp).background(palette.accent, CircleShape))
                }
            }
        }
        SettingsDescription("Spatial audio is controlled by Android and the audio device. Original Stereo disables app-requested spatialization; it does not downmix multichannel tracks.")
        SettingsDescription("DEVICE CAPABILITIES")
        // Only advertise a named effect when reported by the framework.
        if (capabilities?.reportedDolbyAtmosEffect == true) {
            SettingsEntry(title = "Dolby Atmos", text = "", onClick = openSoundSettings)
        }
        SettingsEntry(title = "System sound settings", text = "Manage device audio effects",
            onClick = openSoundSettings)
        if (capabilities?.let { it.jocDecoder || it.directJoc } == true) {
            SettingsEntry(title = "Dolby audio format compatibility", text = "", onClick = null)
        }
        SettingsEntry(title = "Head Tracking", text = "", onClick = null,
            trailingContent = { CapabilityDot(capabilities?.headTracking, "Head tracker availability") })
        SettingsEntry(title = "Equalizer", text = "", onClick = onEqualizer)
        SettingsDescription("Device audio effects follow your phone's settings. Some devices do not report their Dolby controls to apps; use System sound settings to manage them.")
    }
}

@Composable
private fun CapabilityDot(supported: Boolean?, description: String) {
    val palette = LocalAppearance.current.colorPalette
    Box(Modifier.size(10.dp).background(
        if (supported == true) palette.accent else palette.textSecondary.copy(alpha = .35f), CircleShape)
        .semantics { contentDescription = description + when (supported) {
            true -> ": available"; false -> ": not available"; null -> ": checking"
        } })
}

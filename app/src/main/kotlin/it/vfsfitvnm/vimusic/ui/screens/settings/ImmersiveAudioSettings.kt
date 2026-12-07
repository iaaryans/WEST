package it.vfsfitvnm.vimusic.ui.screens.settings

import android.content.Intent
import android.media.audiofx.AudioEffect
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import it.vfsfitvnm.vimusic.utils.volumeNormalizationKey
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.runtime.saveable.rememberSaveable
import it.vfsfitvnm.vimusic.ui.components.themed.LocalReducedMotion
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder
import androidx.media3.common.Player
import kotlin.math.sin
import kotlin.math.PI
import kotlin.math.abs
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
    var expanded by rememberSaveable { mutableStateOf(false) }
    var mode by rememberPreference(immersiveAudioModeKey, ImmersiveAudioMode.Automatic)
    var capabilities by remember { mutableStateOf<AudioDeviceCapabilities?>(null) }
    val openSoundSettings: () -> Unit = {
        val opened = runCatching { context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS)) }.isSuccess
        if (!opened) context.toast("Open Sound settings on your device")
    }

    // Refresh only while this settings section is composed. No service, network,
    // audio processing or permanent monitoring is added.
    LaunchedEffect(context, expanded) {
        if (!expanded) return@LaunchedEffect
        val decoder = withContext(Dispatchers.IO) { hasJocDecoder() }
        while (true) {
            capabilities = withContext(Dispatchers.IO) { audioDeviceCapabilities(context, decoder) }
            delay(2500)
        }
    }

    SettingsGroup("Audio Studio") {
        Column(Modifier.fillMaxWidth().background(palette.background1).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SonicAura(mode)
            BasicText("Sound, reimagined.", style = type.l.semiBold.copy(color = palette.text))
            BasicText("WEST Sound Engine", style = type.xxs.copy(color = palette.textSecondary))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(palette.background2).padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                listOf(ImmersiveAudioMode.Automatic, ImmersiveAudioMode.Original).forEach { choice ->
                    val active = choice == mode || (choice == ImmersiveAudioMode.Automatic && mode == ImmersiveAudioMode.Spatial)
                    val label = when (choice) {
                        ImmersiveAudioMode.Automatic -> "Automatic"
                        ImmersiveAudioMode.Original -> "Original"
                        ImmersiveAudioMode.Spatial -> "Spatial"
                    }
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(22.dp))
                        .background(if (active) palette.accent.copy(alpha = .22f) else palette.background2)
                        .selectable(active, role = Role.RadioButton, onClick = { mode = choice })
                        .heightIn(min = 44.dp).padding(horizontal = 4.dp, vertical = 10.dp),
                        contentAlignment = Alignment.Center) {
                        BasicText(label, style = type.xxs.semiBold.copy(color = if (active) palette.accent else palette.textSecondary))
                    }
                }
            }
        }
        StudioNormalizationControl()
        HeadphoneProfileSettings()
        SettingsEntry("Advanced settings", "", onClick = { expanded = !expanded },
            trailingContent = { BasicText(if (expanded) "−" else "+", style = type.s.copy(color = palette.textSecondary)) })
        if (expanded) {
        StudioDspSettings(mode != ImmersiveAudioMode.Original)
        SettingsDescription("Spatial audio is controlled by Android and the audio device. Original bypasses WEST DSP and disables app-requested spatialization; it does not downmix multichannel tracks.")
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
        if (capabilities?.headTracking == true) SettingsEntry(title = "Head Tracking", text = "", onClick = null,
            trailingContent = { CapabilityDot(true, "Head tracker availability") })
        SettingsEntry(title = "System equalizer", text = "", onClick = onEqualizer)
        SettingsDescription("Device audio effects follow your phone's settings. Some devices do not report their Dolby controls to apps; use System sound settings to manage them.")
        }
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

/** Decoded PCM envelope when available; otherwise ambient motion. */
@Composable
private fun SonicAura(mode: ImmersiveAudioMode) {
    val palette = LocalAppearance.current.colorPalette
    val reduce = LocalReducedMotion.current
    val binder = LocalPlayerServiceBinder.current
    val player = binder?.player
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var foreground by remember(lifecycle) { mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, _ -> foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    var envelope by remember { mutableStateOf<FloatArray?>(null) }
    var playing by remember(player) { mutableStateOf(player?.isPlaying == true) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    LaunchedEffect(binder, foreground, playing, reduce) {
        envelope = null
        if (binder == null || !foreground || !playing || reduce) return@LaunchedEffect
        binder.subscribeStudioMeter()
        try {
            while (true) {
                envelope = binder.studioMeterSnapshot()
                delay(55L)
            }
        } finally { binder.unsubscribeStudioMeter(); envelope = null }
    }
    val phase = remember { Animatable(0f) }
    LaunchedEffect(reduce, playing, foreground) {
        if (reduce || !foreground) {
            phase.snapTo(0f)
        } else {
            while (true) {
                phase.animateTo(1f, tween(if (playing) 5200 else 9500, easing = LinearEasing))
                phase.snapTo(0f)
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(184.dp)) {
        val t = phase.value * (2 * PI).toFloat()
        val c = center
        val radius = minOf(size.width, size.height) * .44f
        val breath = 1f + .045f * sin(t)
        drawCircle(Brush.radialGradient(listOf(palette.accent.copy(alpha = .25f), palette.accent.copy(alpha = 0f)),
            center = c, radius = radius * 1.15f), radius * 1.15f, c)
        repeat(11) { i ->
            val r = radius * (.35f + i * .065f) * breath
            val squash = if (mode == ImmersiveAudioMode.Spatial) .70f + .08f * sin(t + i * .3f) else 1f
            rotate(if (mode == ImmersiveAudioMode.Spatial) 18f + 16f * sin(t + i * .3f) else 0f, c) {
                drawOval(palette.accent.copy(alpha = .72f - i * .045f),
                    Offset(c.x-r,c.y-r*squash), Size(r*2,r*2*squash), style = Stroke(1.1.dp.toPx()))
            }
        }
        repeat(25) { i ->
            val amplitude = envelope?.getOrNull(i)?.let { .08f + .92f * it } ?: (.22f + .78f * abs(sin(i * .61f + t) * sin(i * .23f - t)))
            val h = radius * .52f * amplitude * if (playing) 1f else .55f
            val x = c.x + (i-12) * radius / 17f
            drawLine(palette.accent.copy(alpha = .92f), Offset(x,c.y-h/2), Offset(x,c.y+h/2),
                strokeWidth = 2.4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

@Composable
private fun StudioNormalizationControl() {
    var normalized by rememberPreference(volumeNormalizationKey, false)
    SwitchSettingEntry("Loudness normalization", "Reduce loud tracks using available metadata", normalized,
        onCheckedChange = { normalized = it })
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun AudioStudioDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val binder = LocalPlayerServiceBinder.current
    val (palette, type) = LocalAppearance.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().clickable(onClick = onDismiss), contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(.88f)
                .clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp))
                .background(palette.background0).clickable(onClick = {})
                .verticalScroll(rememberScrollState()).padding(bottom = 20.dp)) {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    BasicText("Audio Studio", Modifier.weight(1f), style = type.l.semiBold.copy(color = palette.text))
                    BasicText("Close", Modifier.clickable(onClick = onDismiss).padding(12.dp),
                        style = type.xs.semiBold.copy(color = palette.accent))
                }
                ImmersiveAudioSettings(onEqualizer = {
                    val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                        binder?.player?.audioSessionId?.let { putExtra(AudioEffect.EXTRA_AUDIO_SESSION, it) }
                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                    }
                    runCatching { launcher.launch(intent) }.onFailure { context.toast("System equalizer unavailable") }
                })
            }
        }
    }
}

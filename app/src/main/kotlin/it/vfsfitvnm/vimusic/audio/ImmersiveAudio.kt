package it.vfsfitvnm.vimusic.audio

import android.annotation.TargetApi
import android.content.Context
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodecList
import android.media.audiofx.AudioEffect
import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

internal enum class ImmersiveAudioMode(val title: String, val description: String) {
    Automatic("Automatic", "Best supported playback"),
    Spatial("Spatial Audio", "Use system spatial audio when supported"),
    Original("Original Stereo", "Do not request spatial processing");

    val allowsSpatialization: Boolean get() = this != Original
}

internal fun westAudioAttributes(mode: ImmersiveAudioMode): AudioAttributes =
    AudioAttributes.Builder().setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
        .setSpatializationBehavior(if (mode.allowsSpatialization)
            C.SPATIALIZATION_BEHAVIOR_AUTO else C.SPATIALIZATION_BEHAVIOR_NEVER)
        .build()

internal data class AudioDeviceCapabilities(
    val jocDecoder: Boolean = false,
    val directJoc: Boolean = false,
    val spatialAvailable: Boolean = false,
    val spatialEnabled: Boolean = false,
    val headTracking: Boolean = false,
    val reportedDolbyAtmosEffect: Boolean = false
)

internal fun audioDeviceCapabilities(context: Context, jocDecoder: Boolean): AudioDeviceCapabilities {
    val reportedAtmos = runCatching {
        AudioEffect.queryEffects()?.any { isReportedDolbyAtmosEffect(it.name, it.implementor) } == true
    }.getOrDefault(false)
    val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        ?: return AudioDeviceCapabilities(jocDecoder = jocDecoder, reportedDolbyAtmosEffect = reportedAtmos)
    val direct = if (Build.VERSION.SDK_INT >= 29) runCatching { directJocSupported() }.getOrDefault(false) else false
    val base = AudioDeviceCapabilities(jocDecoder = jocDecoder, directJoc = direct,
        reportedDolbyAtmosEffect = reportedAtmos)
    return if (Build.VERSION.SDK_INT >= 33) runCatching { spatialCapabilities(manager, base) }.getOrDefault(base) else base
}

// A decoder alone does not prove a device provides Dolby Atmos processing.
internal fun isReportedDolbyAtmosEffect(name: String?, implementor: String?): Boolean {
    val description = listOfNotNull(name, implementor).joinToString(" ")
    return description.contains("dolby", ignoreCase = true) &&
        description.contains("atmos", ignoreCase = true)
}

internal fun hasJocDecoder(): Boolean = runCatching {
    MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.any { codec ->
        !codec.isEncoder && codec.supportedTypes.any { it.equals("audio/eac3-joc", ignoreCase = true) }
    }
}.getOrDefault(false)

@TargetApi(29)
private fun directJocSupported(): Boolean {
    val attributes = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()
    val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_E_AC3_JOC)
        .setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_OUT_5POINT1).build()
    return AudioTrack.isDirectPlaybackSupported(format, attributes)
}

@TargetApi(33)
private fun spatialCapabilities(manager: AudioManager, base: AudioDeviceCapabilities): AudioDeviceCapabilities {
    val spatializer = manager.spatializer
    val attributes = android.media.AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build()
    val format = AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(48000).setChannelMask(AudioFormat.CHANNEL_OUT_5POINT1).build()
    return base.copy(
        spatialAvailable = spatializer.isAvailable && spatializer.canBeSpatialized(attributes, format),
        spatialEnabled = spatializer.isEnabled,
        headTracking = spatializer.isHeadTrackerAvailable
    )
}

/** Selected track metadata, not proof of the device's rendered Dolby output. */
@Composable
internal fun rememberAudioFormat(player: ExoPlayer, mediaId: String? = null): Format? {
    fun selected(): Format? {
        val currentId = player.currentMediaItem?.mediaId ?: return null
        if ((mediaId != null && currentId != mediaId) || player.playbackState == Player.STATE_IDLE) return null
        return player.currentTracks.groups.asSequence().filter { it.type == C.TRACK_TYPE_AUDIO }
            .mapNotNull { group -> (0 until group.length).firstOrNull { group.isTrackSelected(it) }?.let { group.getTrackFormat(it) } }
            .firstOrNull()
    }
    var format by remember(player, mediaId) { mutableStateOf(selected()) }
    DisposableEffect(player, mediaId) {
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                format = selected()
            }
        }
        player.addListener(listener)
        format = selected()
        onDispose { player.removeListener(listener) }
    }
    return format
}

internal fun audioFormatLabel(format: Format): String {
    val codec = when (format.sampleMimeType) {
        "audio/opus" -> "Opus"
        "audio/mp4a-latm" -> "AAC"
        "audio/eac3-joc" -> "E-AC-3 JOC"
        "audio/eac3" -> "E-AC-3"
        "audio/ac3" -> "AC-3"
        "audio/ac4" -> "AC-4"
        "audio/flac" -> "FLAC"
        "audio/mpeg" -> "MP3"
        "audio/raw" -> "PCM"
        "audio/vorbis" -> "Vorbis"
        else -> null
    }
    return listOfNotNull(codec,
        format.sampleRate.takeIf { it > 0 }?.let {
            val hz = it / 1000f
            (if (it % 1000 == 0) (it / 1000).toString() else hz.toString()) + " kHz"
        },
        when (format.channelCount) {
            1 -> "Mono"
            2 -> "Stereo"
            6 -> "5.1 ch"
            8 -> "8 ch"
            else -> format.channelCount.takeIf { it > 0 }?.let { "$it ch" }
        },
        format.bitrate.takeIf { it > 0 }?.let { "${it / 1000} kbps" }
    ).joinToString(" · ")
}

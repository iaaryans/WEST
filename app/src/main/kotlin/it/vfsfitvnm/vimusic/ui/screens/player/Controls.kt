package it.vfsfitvnm.vimusic.ui.screens.player
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition

import it.vfsfitvnm.vimusic.ui.components.themed.LocalReducedMotion


import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.animation.Crossfade
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.with
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import it.vfsfitvnm.vimusic.ui.styling.detailSurface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import it.vfsfitvnm.vimusic.audio.rememberAudioFormat
import it.vfsfitvnm.vimusic.audio.audioFormatLabel
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.C
import androidx.media3.common.Player
import it.vfsfitvnm.vimusic.Database
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.models.Song
import it.vfsfitvnm.vimusic.query
import it.vfsfitvnm.vimusic.ui.components.SeekBar
import it.vfsfitvnm.vimusic.ui.components.themed.IconButton
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.favoritesIcon
import it.vfsfitvnm.vimusic.utils.bold
import it.vfsfitvnm.vimusic.utils.forceSeekToNext
import it.vfsfitvnm.vimusic.utils.forceSeekToPrevious
import it.vfsfitvnm.vimusic.utils.formatAsDuration
import it.vfsfitvnm.vimusic.utils.rememberPreference
import it.vfsfitvnm.vimusic.utils.secondary
import it.vfsfitvnm.vimusic.utils.semiBold
import it.vfsfitvnm.vimusic.utils.shuffleQueue
import androidx.compose.foundation.shape.CircleShape
import it.vfsfitvnm.vimusic.utils.trackLoopEnabledKey
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun Controls(
    mediaId: String,
    title: String?,
    artist: String?,
    shouldBePlaying: Boolean,
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier
) {
    val (colorPalette, typography) = LocalAppearance.current

    val binder = LocalPlayerServiceBinder.current
    binder?.player ?: return

    val selectedAudioFormat = rememberAudioFormat(binder.player, mediaId)
    var studioOpen by rememberSaveable { mutableStateOf(false) }
    if (studioOpen) it.vfsfitvnm.vimusic.ui.screens.settings.AudioStudioDialog { studioOpen = false }

    var trackLoopEnabled by rememberPreference(trackLoopEnabledKey, defaultValue = false)

    var scrubbingPosition by remember(mediaId) {
        mutableStateOf<Long?>(null)
    }

    var likedAt by rememberSaveable {
        mutableStateOf<Long?>(null)
    }
    // All short interaction pulses use one coroutine owner, so quick repeated
    // taps cancel the previous spring instead of leaving stacked animations.
    val motionScope = rememberCoroutineScope()
    val reduce = LocalReducedMotion.current
    val playPulse = remember { Animatable(1f) }
    val favoritePulse = remember { Animatable(1f) }


    LaunchedEffect(mediaId) {
        Database.likedAt(mediaId).distinctUntilChanged().collect { likedAt = it }
    }


    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(colorPalette.detailSurface)
            .border(1.dp, colorPalette.text.copy(alpha = .09f), RoundedCornerShape(24.dp))
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Spacer(
            modifier = Modifier
                .weight(0.12f)
        )

        // Drive both labels from one stable value, keeping the outgoing track's
        // actual text alive until its transition finishes.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AnimatedContent(
            targetState = Triple(mediaId, title.orEmpty(), artist.orEmpty()),
            transitionSpec = {
                if (reduce) EnterTransition.None with ExitTransition.None else
                (slideInVertically(tween(290, easing = FastOutSlowInEasing)) { it / 5 } +
                    fadeIn(tween(240))) with
                    (slideOutVertically(tween(190)) { -it / 6 } + fadeOut(tween(170)))
            },
            modifier = Modifier.weight(1f)
        ) { metadata ->
            Column {
                BasicText(
                    text = metadata.second,
                    style = typography.l.bold,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                BasicText(
                    text = metadata.third,
                    style = typography.s.semiBold.secondary,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

            IconButton(
                icon = if (likedAt == null) R.drawable.heart_outline else R.drawable.heart,
                color = colorPalette.favoritesIcon,
                description = if (likedAt == null) "Like song" else "Unlike song",
                onClick = {
                    if (!reduce) motionScope.launch {
                        favoritePulse.snapTo(0.78f)
                        favoritePulse.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium))
                    }
                    val currentMediaItem = binder.player.currentMediaItem
                    query {
                        if (Database.like(
                                mediaId,
                                if (likedAt == null) System.currentTimeMillis() else null
                            ) == 0
                        ) {
                            currentMediaItem
                                ?.takeIf { it.mediaId == mediaId }
                                ?.let {
                                    Database.insert(currentMediaItem, Song::toggleLike)
                                }
                        }
                    }
                },
                modifier = Modifier
                    .size(44.dp)
                    .padding(10.dp)
                    .graphicsLayer { scaleX = favoritePulse.value; scaleY = favoritePulse.value }
            )
        }

        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val label = selectedAudioFormat?.let(::audioFormatLabel).orEmpty()
            BasicText(label, Modifier.weight(1f), style = typography.xxs.copy(color = colorPalette.textSecondary),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconButton(icon = R.drawable.equalizer, color = colorPalette.accent,
                description = "Audio Studio", onClick = { studioOpen = true },
                modifier = Modifier.size(40.dp).padding(9.dp))
        }

        Spacer(
            modifier = Modifier
                .weight(0.22f)
        )

        SeekBar(
            winterPlayback = true,
            value = scrubbingPosition ?: position,
            minimumValue = 0,
            maximumValue = duration,
            onDragStart = {
                scrubbingPosition = it
            },
            onDrag = { delta ->
                scrubbingPosition = if (duration != C.TIME_UNSET) {
                    scrubbingPosition?.plus(delta)?.coerceIn(0, duration)
                } else {
                    null
                }
            },
            onDragEnd = {
                scrubbingPosition?.let(binder.player::seekTo)
                scrubbingPosition = null
            },
            color = colorPalette.accent,
            backgroundColor = colorPalette.text.copy(alpha = 0.20f),
            barHeight = 4.dp,
            scrubberRadius = 6.dp,
            modifier = Modifier.height(24.dp),
            shape = CircleShape
        )

        Spacer(
            modifier = Modifier
                .height(2.dp)
        )

        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
        ) {
            BasicText(
                text = formatAsDuration(scrubbingPosition ?: position),
                style = typography.xxs.semiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            if (duration != C.TIME_UNSET) {
                BasicText(
                    text = formatAsDuration(duration),
                    style = typography.xxs.semiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Spacer(
            modifier = Modifier
                .weight(0.48f)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
        ) {
            IconButton(
                icon = R.drawable.shuffle,
                color = colorPalette.textSecondary,
                description = "Shuffle queue",
                onClick = { binder.player.shuffleQueue() },
                modifier = Modifier.weight(1f).size(44.dp).padding(10.dp)
            )

            IconButton(
                icon = R.drawable.play_skip_back,
                color = colorPalette.text,
                onClick = binder.player::forceSeekToPrevious,
                modifier = Modifier
                    .weight(1f)
                    .size(44.dp)
                    .padding(10.dp)
            )

            Spacer(
                modifier = Modifier
                    .width(8.dp)
            )

            Box(
                modifier = Modifier
                    .graphicsLayer { scaleX = playPulse.value; scaleY = playPulse.value }
                    .clip(RoundedCornerShape(24.dp))
                    .clickable {
                        if (!reduce) motionScope.launch {
                            playPulse.snapTo(0.87f)
                            playPulse.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium))
                        }
                        if (shouldBePlaying) {
                            binder.player.pause()
                        } else {
                            if (binder.player.playbackState == Player.STATE_IDLE) {
                                binder.player.prepare()
                            }
                            binder.player.play()
                        }
                    }
                    .background(colorPalette.accent)
                    .size(66.dp)
            ) {
                Crossfade(
                    targetState = shouldBePlaying,
                    animationSpec = tween(durationMillis = if (reduce) 0 else 170),
                    modifier = Modifier.align(Alignment.Center)
                ) { playing ->
                    Image(
                        painter = painterResource(if (playing) R.drawable.pause else R.drawable.play),
                        contentDescription = if (playing) "Pause" else "Play",
                        colorFilter = ColorFilter.tint(colorPalette.onAccent),
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(
                modifier = Modifier
                    .width(8.dp)
            )

            IconButton(
                icon = R.drawable.play_skip_forward,
                color = colorPalette.text,
                onClick = binder::skipToNextOrDiscover,
                modifier = Modifier
                    .weight(1f)
                    .size(44.dp).padding(10.dp)
            )

            IconButton(
                icon = R.drawable.infinite,
                color = if (trackLoopEnabled) colorPalette.accent else colorPalette.textSecondary,
                onClick = { trackLoopEnabled = !trackLoopEnabled },
                modifier = Modifier
                    .weight(1f)
                    .size(44.dp).padding(10.dp)
            )
        }

        Spacer(
            modifier = Modifier
                .weight(0.28f)
        )
    }
}

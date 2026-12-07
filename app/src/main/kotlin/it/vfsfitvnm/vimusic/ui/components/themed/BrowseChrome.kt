package it.vfsfitvnm.vimusic.ui.components.themed

import it.vfsfitvnm.vimusic.ui.styling.glassSurface
import it.vfsfitvnm.vimusic.ui.styling.dockSurface
import androidx.compose.ui.draw.clipToBounds
import android.os.Build
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder

import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.isLandscape
import it.vfsfitvnm.vimusic.utils.semiBold

val LocalReducedMotion = staticCompositionLocalOf { false }
internal val LocalBrowseBackdrop = staticCompositionLocalOf { false }

/** Keep standalone screens opaque; browsing tabs reveal the single shared background. */
@Composable
internal fun browsePageColor(color: Color): Color =
    if (LocalBrowseBackdrop.current) Color.Transparent else color

/** Blur only a small cached artwork image, never the scrolling content or text. */
@Composable
internal fun BrowseBackdrop(modifier: Modifier = Modifier) {
    val (palette) = LocalAppearance.current
    val context = LocalContext.current
    val player = LocalPlayerServiceBinder.current?.player
    var artwork by remember(player) { mutableStateOf(player?.currentMediaItem?.mediaMetadata?.artworkUri) }
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                artwork = mediaItem?.mediaMetadata?.artworkUri
            }
            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                artwork = mediaMetadata.artworkUri
            }
        }
        player?.addListener(listener)
        onDispose { player?.removeListener(listener) }
    }
    val nativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val request = remember(context, artwork, nativeBlur) {
        val pixels = if (nativeBlur) 96 else 12
        ImageRequest.Builder(context).data(artwork).size(pixels, pixels)
            .precision(Precision.EXACT).crossfade(false).build()
    }
    Box(modifier.background(palette.background0)) {
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(
            listOf(palette.accent.copy(alpha = if (palette.isDark) .24f else .12f), palette.background0)
        )))
        if (artwork != null) {
            AsyncImage(model = request, contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
                    .then(if (nativeBlur) Modifier.blur(44.dp) else Modifier)
                    .alpha(if (palette.isDark) .58f else .36f))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            palette.background0.copy(alpha = if (palette.isDark) .40f else .48f),
            palette.background0.copy(alpha = if (palette.isDark) .62f else .68f)
        ))))
    }
}

internal val BrowseDockBottomGap = 6.dp
// The mini-player already has 4dp of internal vertical inset; this yields 8dp visual spacing.
internal val BrowseDockPlayerLiftExtra = 4.dp

@OptIn(ExperimentalAnimationApi::class)
@Composable
fun BrowseShell(index: Int, select: (Int) -> Unit, onDockHeight: (Dp) -> Unit = {}, content: @Composable (Int) -> Unit) {
    val (palette, type) = LocalAppearance.current
    val insets = LocalPlayerAwareWindowInsets.current
    // Keep per-tab LazyList position and onboarding-safe screen state while
    // composing only the active tab (no second off-screen Home tree).
    val tabStateHolder = rememberSaveableStateHolder()
    val wide = isLandscape
    val tab: @Composable (Int, Modifier) -> Unit = { i, mod ->
        val selected = i == index
        val reduced = LocalReducedMotion.current
        val tint by animateColorAsState(
            if (selected) palette.accent else palette.textSecondary,
            animationSpec = tween(if (reduced) 0 else 170)
        )
        val background by animateColorAsState(
            if (selected) palette.accent.copy(alpha = 0.14f) else palette.background1,
            animationSpec = tween(if (reduced) 0 else 170)
        )
        val scale by animateFloatAsState(
            if (selected && !reduced) 1.035f else 1f,
            animationSpec = spring(dampingRatio = .82f, stiffness = 660f)
        )
        Column(mod.graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape).background(if (wide) background else androidx.compose.ui.graphics.Color.Transparent)
            .selectable(selected, role = Role.Tab, onClick = { select(i) }).heightIn(min = if (wide) 48.dp else 54.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Image(painterResource(listOf(R.drawable.home_outline, R.drawable.sparkles, R.drawable.search, R.drawable.library)[i]), null,
                Modifier.size(20.dp), colorFilter = ColorFilter.tint(tint))
            BasicText(listOf("Home", "Moodspace", "Search", "Library")[i], style = type.xxs.semiBold.copy(color = tint))
        }
    }
    val page: @Composable () -> Unit = {
        // Animate only the incoming tab. AnimatedContent retained two entire
        // heavyweight browsing trees simultaneously and caused frame drops.
        key(index) {
            val reduced = LocalReducedMotion.current
            val reveal = remember { Animatable(if (reduced) 1f else 0f) }
            LaunchedEffect(index, reduced) {
                if (reduced) reveal.snapTo(1f)
                else reveal.animateTo(1f, tween(durationMillis = 170, easing = FastOutSlowInEasing))
            }
            val enterDistance = with(LocalDensity.current) { 9.dp.toPx() }
            val revealing by remember(reveal, reduced) { derivedStateOf { !reduced && reveal.value < 1f } }
            val transitionModifier = if (revealing) Modifier.graphicsLayer {
                alpha = reveal.value
                translationX = (1f - reveal.value) * enterDistance
            } else Modifier
            Box(Modifier.fillMaxSize().then(transitionModifier)) {
                tabStateHolder.SaveableStateProvider(index) { content(index) }
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    BrowseBackdrop(Modifier.matchParentSize())
    CompositionLocalProvider(LocalBrowseBackdrop provides true) {
    if (wide) Row(Modifier.fillMaxSize()) {
        Column(Modifier.padding(insets.only(WindowInsetsSides.Start + WindowInsetsSides.Vertical).asPaddingValues())
            .width(86.dp).verticalScroll(rememberScrollState())) {
            repeat(4) { tab(it, Modifier.fillMaxWidth()) }
        }
        Box(Modifier.weight(1f)) { page() }
    } else Box(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        var dockHeight by remember { mutableStateOf(60.dp) }
        val dockGap = BrowseDockBottomGap
        // The dock overlays the page instead of occupying a full-width layout row.
        // Scrollable children still receive sufficient bottom content padding,
        // including the actual dock height, player and system gesture insets.
        val pageInsets = insets.add(WindowInsets(bottom = dockHeight + dockGap + BrowseDockPlayerLiftExtra + 6.dp))
        Box(Modifier.fillMaxSize().clipToBounds()) {
            CompositionLocalProvider(LocalPlayerAwareWindowInsets provides pageInsets) { page() }
        }
        val reduced = LocalReducedMotion.current
        val currentIndex by rememberUpdatedState(index)
        val currentSelect by rememberUpdatedState(select)
        var drag by remember { mutableStateOf<Float?>(null) }
        val target = drag ?: index.toFloat()
        val position by animateFloatAsState(target, tween(if (reduced || drag != null) 0 else 250, easing = FastOutSlowInEasing))
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .padding(WindowInsets.systemBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom).asPaddingValues())
            .padding(start = 14.dp, end = 14.dp, bottom = dockGap)
            .onSizeChanged { measured ->
                val height = with(density) { measured.height.toDp() }
                dockHeight = height
                onDockHeight(height)
            }
            .clip(CircleShape)
            .background(palette.dockSurface).border(1.dp, palette.text.copy(alpha = .10f), CircleShape).padding(3.dp)
            .drawBehind {
                val w = size.width / 4f
                drawRoundRect(palette.accent.copy(alpha = .19f), Offset(w * position, 0f),
                    Size(w, size.height), CornerRadius(size.height / 2f))
            }.pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { point ->
                        drag = (point.x / (size.width / 4f) - .5f).coerceIn(0f, 3f)
                    },
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        drag = ((drag ?: currentIndex.toFloat()) + delta / (size.width / 4f)).coerceIn(0f, 3f)
                    },
                    onDragEnd = {
                        val next = kotlin.math.round(drag ?: currentIndex.toFloat()).toInt()
                        currentSelect(next)
                        drag = null
                    },
                    onDragCancel = { drag = null }
                )
            }) { repeat(4) { tab(it, Modifier.weight(1f)) } }
    }
    }
    }
}

@Composable
fun FilterPage(labels: List<String>, index: Int, select: (Int) -> Unit, back: (() -> Unit)? = null,
               header: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    val (palette, type) = LocalAppearance.current
    val insets = LocalPlayerAwareWindowInsets.current
    Column(Modifier.fillMaxSize().background(browsePageColor(palette.background0))
        .padding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).asPaddingValues())) {
        header()
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (back != null) IconButton(icon = R.drawable.chevron_back, color = palette.text, onClick = back,
                description = "Back", modifier = Modifier.padding(12.dp).size(22.dp))
            labels.forEachIndexed { i, text ->
                BasicText(text, Modifier.clip(CircleShape)
                    .background(if (i == index) palette.glassSurface else androidx.compose.ui.graphics.Color.Transparent)
                    .selectable(i == index, role = Role.Tab, onClick = { select(i) }).padding(horizontal = 12.dp, vertical = 12.dp),
                    style = type.xs.semiBold.copy(color = if (i == index) palette.accent else palette.textSecondary))
            }
        }
        Box(Modifier.weight(1f)) {
            CompositionLocalProvider(LocalPlayerAwareWindowInsets provides insets.only(WindowInsetsSides.Bottom)) { content() }
        }
    }
}

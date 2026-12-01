package it.vfsfitvnm.vimusic.ui.components.themed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.tween
import it.vfsfitvnm.vimusic.ui.styling.dockSurface
import kotlin.math.abs
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.color
import it.vfsfitvnm.vimusic.utils.semiBold

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun NavigationRail(
    topIconButtonId: Int,
    onTopIconButtonClick: () -> Unit,
    tabIndex: Int,
    onTabIndexChanged: (Int) -> Unit,
    landscape: Boolean,
    content: @Composable (@Composable (Int, String, Int) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    dragSelection: Boolean = false
) {
    val (palette, type) = LocalAppearance.current
    val reduced = LocalReducedMotion.current
    val selectedIndex by rememberUpdatedState(tabIndex)
    val selectTab by rememberUpdatedState(onTabIndexChanged)
    var dragCenter by remember { mutableStateOf<Float?>(null) }
    val surface = Modifier
        .clip(CircleShape)
        .background(if (dragSelection) palette.dockSurface else palette.background1)
        .border(1.dp, palette.text.copy(alpha = 0.10f), CircleShape)

    val action: @Composable () -> Unit = {
        Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onTopIconButtonClick),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painterResource(topIconButtonId),
                if (topIconButtonId == R.drawable.chevron_back) "Back" else "Settings",
                Modifier.size(22.dp),
                colorFilter = ColorFilter.tint(palette.text)
            )
        }
    }

    val tabBounds = remember { mutableStateMapOf<Int, Pair<Float, Float>>() }
    val tabs: @Composable () -> Unit = {
        content { index, label, icon ->
            val active = index == tabIndex
            val requester = remember { BringIntoViewRequester() }
            LaunchedEffect(active) { if (active) requester.bringIntoView() }
            val fill by animateColorAsState(if (active) palette.accent.copy(alpha = 0.16f) else Color.Transparent, tween(if (reduced) 0 else 170))
            val tint by animateColorAsState(if (active) palette.accent else palette.textSecondary, tween(if (reduced) 0 else 170))
            val scale by animateFloatAsState(if (active && !reduced) 1.06f else 1f, tween(if (reduced) 0 else 170))
            // Drag the selected pill to switch tabs; swiping elsewhere scrolls the rail.
            val dragModifier = if (dragSelection && active && !landscape) Modifier.pointerInput(index) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        dragCenter = tabBounds[index]?.let { it.first + it.second / 2f }
                    },
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        val centers = tabBounds.values.map { it.first + it.second / 2f }
                        val center = dragCenter
                        if (center != null && centers.isNotEmpty()) {
                            dragCenter = (center + delta).coerceIn(centers.minOrNull() ?: center, centers.maxOrNull() ?: center)
                        }
                    },
                    onDragEnd = {
                        val center = dragCenter
                        val next = if (center == null) selectedIndex else tabBounds.entries.minByOrNull {
                            abs(it.value.first + it.value.second / 2f - center)
                        }?.key ?: selectedIndex
                        dragCenter = null
                        selectTab(next)
                    },
                    onDragCancel = { dragCenter = null }
                )
            } else Modifier
            Column(
                Modifier.onGloballyPositioned { tab ->
                    if (!landscape) {
                        tabBounds[index] = tab.positionInParent().x to tab.size.width.toFloat()
                    }
                }.bringIntoViewRequester(requester).then(dragModifier)
                    .clip(CircleShape).background(if (landscape) fill else Color.Transparent)
                    .selectable(selected = active, role = Role.Tab, onClick = { onTabIndexChanged(index) })
                    .heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Image(painterResource(icon), null,
                    Modifier.size(20.dp).graphicsLayer { scaleX = scale; scaleY = scale },
                    colorFilter = ColorFilter.tint(tint))
                BasicText(label, style = type.xxs.semiBold.color(tint), maxLines = 1)
            }
        }
    }
    if (landscape) {
        Column(
            modifier.width(112.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            action()
            tabs()
        }
    } else {
        Row(
            modifier.fillMaxWidth().then(surface).padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            action()
            val bounds = tabBounds[tabIndex]
            val targetLeft = dragCenter?.let { it - (bounds?.second ?: 0f) / 2f } ?: bounds?.first ?: 0f
            val left by animateFloatAsState(targetLeft, tween(if (reduced || dragCenter != null) 0 else 230))
            val width by animateFloatAsState(bounds?.second ?: 0f, tween(if (reduced) 0 else 230))
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).drawBehind {
                if (width > 0f) drawRoundRect(
                    color = palette.accent.copy(alpha = 0.16f),
                    topLeft = Offset(left, 0f), size = Size(width, size.height),
                    cornerRadius = CornerRadius(size.height / 2f)
                )
            },
                verticalAlignment = Alignment.CenterVertically) { tabs() }
        }
    }
}

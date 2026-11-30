package it.vfsfitvnm.vimusic.ui.screens.home

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.R
import it.vfsfitvnm.vimusic.ui.components.themed.browsePageColor
import it.vfsfitvnm.vimusic.ui.components.themed.LocalReducedMotion
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.glassSurface
import it.vfsfitvnm.vimusic.utils.bold
import it.vfsfitvnm.vimusic.utils.semiBold

@Composable
internal fun ActionLabel(text: String, action: () -> Unit) {
    val (palette, type) = LocalAppearance.current
    BasicText(text, Modifier.clickable(role = Role.Button, onClick = action).padding(12.dp),
        style = type.xs.semiBold.copy(color = palette.accent))
}

@Composable
internal fun LibraryPage(index: Int, select: (Int) -> Unit, search: String, onSearch: (String) -> Unit,
                         favorites: () -> Unit, offline: () -> Unit, content: @Composable () -> Unit) {
    val (palette, type) = LocalAppearance.current
    val insets = LocalPlayerAwareWindowInsets.current
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(browsePageColor(palette.background0))
        .padding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).asPaddingValues())) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically) {
            BasicText("Your Library", Modifier.weight(1f), style = type.xxl.bold.copy(color = palette.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClick = {
                searchOpen = !searchOpen
                if (!searchOpen) onSearch("")
            }), contentAlignment = Alignment.Center) {
                Image(painterResource(if (searchOpen) R.drawable.close else R.drawable.search),
                    if (searchOpen) "Close library search" else "Search library",
                    Modifier.size(22.dp), colorFilter = ColorFilter.tint(palette.text))
            }
        }
        if (searchOpen) BasicTextField(value = search, onValueChange = onSearch, singleLine = true,
            textStyle = type.xs.copy(color = palette.text), cursorBrush = SolidColor(palette.accent),
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                .clip(RoundedCornerShape(14.dp)).background(palette.glassSurface).padding(12.dp),
            decorationBox = { field -> Box {
                if (search.isEmpty()) BasicText("Search your collection", style = type.xs.copy(color = palette.textSecondary))
                field()
            } })
        LibraryShortcuts(favorites, offline)
        LibraryDragTabs(index, select)
        Box(Modifier.weight(1f)) {
            CompositionLocalProvider(LocalPlayerAwareWindowInsets provides insets.only(WindowInsetsSides.Bottom)) { content() }
        }
    }
}

/** Same continuous selection gesture as the main browse navigation. */
@Composable
internal fun LibraryDragTabs(index: Int, select: (Int) -> Unit) {
    val (palette, type) = LocalAppearance.current
    val labels = listOf("Playlists", "Songs", "Artists", "Albums")
    val reduced = LocalReducedMotion.current
    val currentIndex by rememberUpdatedState(index)
    val currentSelect by rememberUpdatedState(select)
    var drag by remember { mutableStateOf<Float?>(null) }
    val position by animateFloatAsState(
        drag ?: index.toFloat(),
        tween(if (reduced || drag != null) 0 else 250, easing = FastOutSlowInEasing)
    )
    val highlighted = kotlin.math.round(drag ?: index.toFloat()).toInt()
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
            .clip(RoundedCornerShape(18.dp)).background(palette.glassSurface).padding(4.dp)
            .drawBehind {
                val width = size.width / labels.size
                drawRoundRect(
                    color = palette.accent.copy(alpha = .20f),
                    topLeft = Offset(width * position, 0f),
                    size = Size(width, size.height),
                    cornerRadius = CornerRadius(14.dp.toPx())
                )
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { point ->
                        val width = size.width.toFloat() / labels.size
                        drag = (point.x / width - .5f).coerceIn(0f, labels.lastIndex.toFloat())
                    },
                    onHorizontalDrag = { change, delta ->
                        change.consume()
                        val width = size.width.toFloat() / labels.size
                        drag = ((drag ?: currentIndex.toFloat()) + delta / width)
                            .coerceIn(0f, labels.lastIndex.toFloat())
                    },
                    onDragEnd = {
                        val next = kotlin.math.round(drag ?: currentIndex.toFloat()).toInt()
                            .coerceIn(0, labels.lastIndex)
                        currentSelect(next)
                        drag = null
                    },
                    onDragCancel = { drag = null }
                )
            }
    ) {
        labels.forEachIndexed { i, label ->
            val tint by animateColorAsState(
                if (i == highlighted) palette.text else palette.textSecondary,
                tween(if (reduced || drag != null) 0 else 170)
            )
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .selectable(i == index, role = Role.Tab, onClick = { select(i) })
                    .heightIn(min = 44.dp).padding(horizontal = 2.dp),
                contentAlignment = Alignment.Center
            ) {
                BasicText(label, style = type.xxs.semiBold.copy(color = tint),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
internal fun LibraryShortcuts(favorites: () -> Unit, offline: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LibraryShortcutCard("Favorites", "Liked songs", R.drawable.heart, favorites, Modifier.weight(1f))
        LibraryShortcutCard("Offline", "Downloads", R.drawable.download, offline, Modifier.weight(1f))
    }
}

@Composable
private fun LibraryShortcutCard(label: String, subtitle: String, icon: Int, action: () -> Unit, modifier: Modifier) {
    val (palette, type) = LocalAppearance.current
    val shape = RoundedCornerShape(16.dp)
    Row(modifier.clip(shape).background(palette.glassSurface).border(1.dp, palette.text.copy(alpha = .10f), shape)
        .clickable(role = Role.Button, onClick = action).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Image(painterResource(icon), null, Modifier.size(23.dp), colorFilter = ColorFilter.tint(palette.accent))
        Column(Modifier.weight(1f)) {
            BasicText(label, style = type.xs.semiBold.copy(color = palette.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(subtitle, style = type.xxs.copy(color = palette.textSecondary), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
internal fun <T> LibraryCollectionControls(title: String, count: Int, choices: List<Pair<T, String>>,
    current: T, onSort: (T) -> Unit, ascending: Boolean, onOrder: () -> Unit,
    grid: Boolean? = null, onLayout: (() -> Unit)? = null) {
    val (palette, type) = LocalAppearance.current
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                BasicText(title, style = type.s.semiBold.copy(color = palette.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                BasicText(count.toString() + if (count == 1) " item" else " items", style = type.xxs.copy(color = palette.textSecondary))
            }
            LibraryAction("Sort", R.drawable.sort, { expanded = !expanded })
            if (grid != null && onLayout != null) LibraryAction(if (grid) "List" else "Grid", R.drawable.library, onLayout)
        }
        if (expanded) Column(Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp))
            .background(palette.background1).padding(4.dp)) {
            choices.forEach { (value, label) ->
                BasicText((if (current == value) "✓  " else "    ") + label,
                    Modifier.fillMaxWidth().selectable(current == value, role = Role.RadioButton, onClick = {
                        onSort(value); expanded = false
                    }).padding(12.dp), style = type.xs.copy(color = palette.text))
            }
            BasicText(if (ascending) "Order: ascending ↑" else "Order: descending ↓",
                Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOrder).padding(12.dp),
                style = type.xs.copy(color = palette.text))
        }
    }
}

@Composable
internal fun LibraryEmptyState(title: String, description: String) {
    val (palette, type) = LocalAppearance.current
    Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(18.dp))
        .background(palette.glassSurface).padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(title, style = type.s.semiBold.copy(color = palette.text))
        BasicText(description, style = type.xs.copy(color = palette.textSecondary))
    }
}

@Composable
internal fun LibraryAction(label: String, icon: Int, action: () -> Unit, modifier: Modifier = Modifier) {
    val (palette, type) = LocalAppearance.current
    Row(modifier.clip(RoundedCornerShape(14.dp)).background(palette.glassSurface)
        .clickable(role = Role.Button, onClick = action).heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Image(painterResource(icon), null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(palette.text))
        BasicText(label, style = type.xxs.semiBold.copy(color = palette.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

internal fun libraryMatches(query: String, vararg fields: String?): Boolean {
    val term = query.trim()
    return term.isEmpty() || fields.any { it?.contains(term, ignoreCase = true) == true }
}

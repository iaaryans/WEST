package it.vfsfitvnm.vimusic.ui.components.themed

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.ui.styling.glassSurface
import it.vfsfitvnm.vimusic.ui.styling.detailSurface
import androidx.compose.ui.draw.clipToBounds
import it.vfsfitvnm.vimusic.utils.bold
import it.vfsfitvnm.vimusic.utils.semiBold

internal val LocalMediaDetail = staticCompositionLocalOf { false }

@Composable
internal fun MediaDetailScaffold(
    topIconButtonId: Int,
    onTopIconButtonClick: () -> Unit,
    tabIndex: Int,
    onTabChanged: (Int) -> Unit,
    tabs: List<Pair<String, Int>>,
    content: @Composable (Int) -> Unit
) {
    val (palette, type) = LocalAppearance.current
    val insets = LocalPlayerAwareWindowInsets.current
    Box(Modifier.fillMaxSize()) {
        BrowseBackdrop(Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(palette.background0.copy(alpha = if (palette.isDark) .34f else .44f)))
        CompositionLocalProvider(LocalBrowseBackdrop provides true, LocalMediaDetail provides true) {
            Column(Modifier.fillMaxSize().padding(insets.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal).asPaddingValues())) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(48.dp).clip(CircleShape).background(palette.detailSurface)
                        .clickable(role = Role.Button, onClick = onTopIconButtonClick), contentAlignment = Alignment.Center) {
                        Image(painterResource(topIconButtonId), "Back", Modifier.size(22.dp), colorFilter = ColorFilter.tint(palette.text))
                    }
                    if (tabs.size > 1) {
                        Row(Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(palette.detailSurface)
                            .horizontalScroll(rememberScrollState()).padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            tabs.forEachIndexed { index, (label, _) ->
                                val active = index == tabIndex
                                Box(Modifier.clip(RoundedCornerShape(20.dp))
                                    .background(if (active) palette.accent.copy(alpha = .20f) else Color.Transparent)
                                    .selectable(active, role = Role.Tab, onClick = { onTabChanged(index) })
                                    .heightIn(min = 44.dp).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                                    BasicText(label, style = type.xxs.semiBold.copy(color = if (active) palette.text else palette.textSecondary), maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().padding(insets.only(WindowInsetsSides.Bottom).asPaddingValues()).clipToBounds()) {
                    CompositionLocalProvider(LocalPlayerAwareWindowInsets provides insets.only(WindowInsetsSides.Top).only(WindowInsetsSides.Bottom)) {
                        key(tabIndex) { content(tabIndex) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun MediaDetailHeader(
    title: String,
    subtitle: String? = null,
    @DrawableRes icon: Int? = null,
    artwork: String? = null,
    actionsContent: @Composable RowScope.() -> Unit = {}
) {
    val (palette, type) = LocalAppearance.current
    val shape = RoundedCornerShape(20.dp)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
        .clip(shape).background(palette.detailSurface).border(1.dp, palette.text.copy(alpha = .09f), shape)
        .padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (icon != null) Box(Modifier.size(64.dp).clip(RoundedCornerShape(14.dp))
                .background(palette.accent.copy(alpha = .18f)), contentAlignment = Alignment.Center) {
                Image(painterResource(icon), null, Modifier.size(28.dp), colorFilter = ColorFilter.tint(palette.text))
                if (!artwork.isNullOrBlank()) AsyncImage(model = artwork, contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BasicText(title, style = type.l.bold.copy(color = palette.text),
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
                subtitle?.let { BasicText(it, style = type.xxs.copy(color = palette.textSecondary), maxLines = 2, overflow = TextOverflow.Ellipsis) }
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp), content = actionsContent)
    }
}

@Composable
internal fun DetailAction(
    label: String,
    @DrawableRes icon: Int,
    enabled: Boolean = true,
    primary: Boolean = false,
    onClick: () -> Unit
) {
    val (palette, type) = LocalAppearance.current
    val tint = if (enabled) palette.text else palette.textDisabled
    Row(Modifier.clip(RoundedCornerShape(14.dp))
        .background(if (primary && enabled) palette.accent.copy(alpha = .24f) else palette.detailSurface)
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .heightIn(min = 48.dp).widthIn(min = 48.dp).padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)) {
        Image(painterResource(icon), label, Modifier.size(19.dp), colorFilter = ColorFilter.tint(tint))
        if (primary || label == "Play offline") BasicText(label, style = type.xxs.semiBold.copy(color = tint), maxLines = 1)
    }
}

@Composable
internal fun DetailEmptyState(title: String, message: String) {
    val (palette, type) = LocalAppearance.current
    Column(Modifier.fillMaxWidth().padding(16.dp).clip(RoundedCornerShape(18.dp))
        .background(palette.detailSurface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        BasicText(title, style = type.s.semiBold.copy(color = palette.text))
        BasicText(message, style = type.xs.copy(color = palette.textSecondary))
    }
}

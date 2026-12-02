package it.vfsfitvnm.vimusic.ui.screens.settings

import android.text.format.Formatter
import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.utils.semiBold
import it.vfsfitvnm.vimusic.utils.secondary
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.LocalPlayerServiceBinder
import it.vfsfitvnm.vimusic.enums.CoilDiskCacheMaxSize
import it.vfsfitvnm.vimusic.enums.ExoPlayerDiskCacheMaxSize
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.coilDiskCacheMaxSizeKey
import it.vfsfitvnm.vimusic.utils.exoPlayerDiskCacheMaxSizeKey
import it.vfsfitvnm.vimusic.utils.rememberPreference

@OptIn(ExperimentalCoilApi::class)
@ExperimentalAnimationApi
@Composable
fun CacheSettings() {
    val context = LocalContext.current
    val (colorPalette) = LocalAppearance.current
    val binder = LocalPlayerServiceBinder.current

    var coilDiskCacheMaxSize by rememberPreference(
        coilDiskCacheMaxSizeKey,
        CoilDiskCacheMaxSize.`64MB`
    )
    var exoPlayerDiskCacheMaxSize by rememberPreference(
        exoPlayerDiskCacheMaxSizeKey,
        ExoPlayerDiskCacheMaxSize.`512MB`
    )

    Column(
        modifier = Modifier
            .background(colorPalette.background0)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                LocalPlayerAwareWindowInsets.current
                    .only(WindowInsetsSides.Vertical + WindowInsetsSides.End)
                    .asPaddingValues()
            )
    ) {
        SettingsHeader("Storage")
        SettingsDescription("Older unused cached resources are cleared when limits are reached. Restart WEST to apply new limits. Higher limits improve offline playback.")
        val totalCache = (Coil.imageLoader(context).diskCache?.size ?: 0L) + (binder?.cache?.cacheSpace ?: 0L)
        SettingsGroup("Storage presets") {
            SettingsEntry(title = "Low storage", text = "64 MB artwork + 32 MB audio; applies on restart", onClick = { coilDiskCacheMaxSize = CoilDiskCacheMaxSize.`64MB`; exoPlayerDiskCacheMaxSize = ExoPlayerDiskCacheMaxSize.`32MB` })
            SettingsEntry(title = "Balanced storage", text = "64 MB artwork + 512 MB audio; applies on restart", onClick = { coilDiskCacheMaxSize = CoilDiskCacheMaxSize.`64MB`; exoPlayerDiskCacheMaxSize = ExoPlayerDiskCacheMaxSize.`512MB` })
            SettingsEntry(title = "More offline cache", text = "256 MB artwork + 2 GB audio; applies on restart", onClick = { coilDiskCacheMaxSize = CoilDiskCacheMaxSize.`256MB`; exoPlayerDiskCacheMaxSize = ExoPlayerDiskCacheMaxSize.`2GB` })
        }
        SettingsGroup("Total cache in use") {
            CacheUsage(Formatter.formatShortFileSize(context, totalCache), totalCache, null)
        }

        Coil.imageLoader(context).diskCache?.let { diskCache ->
            val used = diskCache.size
            SettingsGroup("Image cache") {
                CacheUsage(Formatter.formatShortFileSize(context, used), used,
                    coilDiskCacheMaxSize.bytes.toLong())
                EnumValueSelectorSettingsEntry(
                    title = "Max size",
                    selectedValue = coilDiskCacheMaxSize,
                    onValueSelected = { coilDiskCacheMaxSize = it }
                )
            }
        }
        binder?.cache?.let { cache ->
            val used = cache.cacheSpace
            SettingsGroup("Song cache") {
                CacheUsage(Formatter.formatShortFileSize(context, used), used,
                    if (exoPlayerDiskCacheMaxSize == ExoPlayerDiskCacheMaxSize.Unlimited) null
                    else exoPlayerDiskCacheMaxSize.bytes.toLong())
                EnumValueSelectorSettingsEntry(
                    title = "Max size",
                    selectedValue = exoPlayerDiskCacheMaxSize,
                    onValueSelected = { exoPlayerDiskCacheMaxSize = it }
                )
            }
        }
    }
}


@Composable
private fun CacheUsage(label: String, used: Long, limit: Long?) {
    val (palette, type) = LocalAppearance.current
    Column(Modifier.fillMaxWidth().background(palette.background1).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(label, style = type.xxl.semiBold)
        if (limit != null && limit > 0L) {
            val ratio = (used.toDouble() / limit).coerceIn(0.0, 1.0).toFloat()
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
                .background(palette.background2)) {
                Box(Modifier.fillMaxWidth(ratio).height(8.dp).background(palette.accent))
            }
            BasicText("${(ratio * 100).toInt()}% of cache limit used", style = type.xxs.secondary)
        } else BasicText("Used • no fixed cache limit", style = type.xxs.secondary)
    }
}

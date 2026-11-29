package it.vfsfitvnm.vimusic.ui.screens.settings

import androidx.compose.animation.ExperimentalAnimationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import it.vfsfitvnm.vimusic.utils.semiBold
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import it.vfsfitvnm.vimusic.LocalPlayerAwareWindowInsets
import it.vfsfitvnm.vimusic.enums.ColorPaletteMode
import it.vfsfitvnm.vimusic.enums.ColorPaletteName
import it.vfsfitvnm.vimusic.enums.ThumbnailRoundness
import it.vfsfitvnm.vimusic.ui.components.themed.Header
import it.vfsfitvnm.vimusic.ui.styling.LocalAppearance
import it.vfsfitvnm.vimusic.utils.applyFontPaddingKey
import it.vfsfitvnm.vimusic.utils.colorPaletteModeKey
import it.vfsfitvnm.vimusic.utils.colorPaletteNameKey
import it.vfsfitvnm.vimusic.utils.isAtLeastAndroid13
import it.vfsfitvnm.vimusic.utils.isShowingThumbnailInLockscreenKey
import it.vfsfitvnm.vimusic.utils.rememberPreference
import it.vfsfitvnm.vimusic.utils.thumbnailRoundnessKey
import it.vfsfitvnm.vimusic.utils.useSystemFontKey

@ExperimentalAnimationApi
@Composable
fun AppearanceSettings() {
    val (colorPalette) = LocalAppearance.current

    var colorPaletteName by rememberPreference(colorPaletteNameKey, ColorPaletteName.Dynamic)
    var colorPaletteMode by rememberPreference(colorPaletteModeKey, ColorPaletteMode.System)
    var thumbnailRoundness by rememberPreference(
        thumbnailRoundnessKey,
        ThumbnailRoundness.Light
    )
    var useSystemFont by rememberPreference(useSystemFontKey, false)
    var applyFontPadding by rememberPreference(applyFontPaddingKey, false)
    var isShowingThumbnailInLockscreen by rememberPreference(
        isShowingThumbnailInLockscreenKey,
        false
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
        SettingsHeader("Appearance & motion")
        var reducedMotion by rememberPreference("reduceMotion", false)
        SettingsGroup("Theme") {
            ThemePreviewPicker(colorPaletteName) { colorPaletteName = it }
            EnumValueSelectorSettingsEntry(
                title = "Theme mode",
                selectedValue = colorPaletteMode,
                isEnabled = colorPaletteName != ColorPaletteName.PureBlack,
                onValueSelected = { colorPaletteMode = it }
            )
        }
        SettingsGroup("Motion") {
            SwitchSettingEntry("Reduce motion", "Simpler transitions and no decorative pulses", reducedMotion, { reducedMotion = it })
        }
        SettingsGroup("Shapes") {
            EnumValueSelectorSettingsEntry(
                title = "Thumbnail roundness",
                selectedValue = thumbnailRoundness,
                onValueSelected = { thumbnailRoundness = it },
                trailingContent = {
                    Spacer(Modifier.border(1.dp, colorPalette.accent, thumbnailRoundness.shape())
                        .background(colorPalette.background1, thumbnailRoundness.shape()).size(36.dp))
                }
            )
        }
        SettingsGroup("Typography") {
            SwitchSettingEntry("Use system font", "Use the font applied by the system", useSystemFont, { useSystemFont = it })
            SwitchSettingEntry("Apply font padding", "Add spacing around texts", applyFontPadding, { applyFontPadding = it })
        }
        if (!isAtLeastAndroid13) {
            SettingsGroup("Lock screen") {
                SwitchSettingEntry("Show song cover", "Use the playing song cover as the lockscreen wallpaper",
                    isShowingThumbnailInLockscreen, { isShowingThumbnailInLockscreen = it })
            }
        }
    }
}


@Composable
private fun ThemePreviewPicker(selected: ColorPaletteName, onSelect: (ColorPaletteName) -> Unit) {
    val (palette, type) = LocalAppearance.current
    Row(Modifier.fillMaxWidth().background(palette.background1).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ColorPaletteName.values().forEach { theme ->
            val active = selected == theme
            val sample = when (theme) {
                ColorPaletteName.Default -> Color(0xFFE3E5EB)
                ColorPaletteName.Dynamic -> palette.accent
                ColorPaletteName.PureBlack -> Color.Black
            }
            val ink = if (theme == ColorPaletteName.Default) Color(0xFF30333B) else Color.White
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                .border(1.dp, if (active) palette.accent else palette.background2, RoundedCornerShape(12.dp))
                .selectable(selected = active, role = Role.RadioButton, onClick = { onSelect(theme) })
                .padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(Modifier.fillMaxWidth().height(76.dp).clip(RoundedCornerShape(8.dp))
                    .background(sample).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.fillMaxWidth().height(22.dp).background(ink.copy(alpha = 0.22f), RoundedCornerShape(4.dp)))
                    Box(Modifier.fillMaxWidth(0.72f).height(4.dp).background(ink.copy(alpha = 0.7f), RoundedCornerShape(3.dp)))
                    Box(Modifier.fillMaxWidth(0.46f).height(4.dp).background(ink.copy(alpha = 0.4f), RoundedCornerShape(3.dp)))
                }
                BasicText(when (theme) { ColorPaletteName.PureBlack -> "Pure black"; else -> theme.name },
                    style = type.xxs.semiBold.copy(color = if (active) palette.accent else palette.text))
            }
        }
    }
}

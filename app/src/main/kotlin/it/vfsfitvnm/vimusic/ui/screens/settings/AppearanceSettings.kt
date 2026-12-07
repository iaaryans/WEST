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
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import android.content.SharedPreferences
import it.vfsfitvnm.vimusic.utils.preferences
import it.vfsfitvnm.vimusic.utils.getEnum
import it.vfsfitvnm.vimusic.utils.putEnum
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

    val context = LocalContext.current
    val preferences = context.preferences
    fun readTheme() = ThemeChoice(
        preferences.getEnum(colorPaletteNameKey, ColorPaletteName.Dynamic),
        preferences.getEnum(colorPaletteModeKey, ColorPaletteMode.System)
    )
    var theme by remember(preferences) { mutableStateOf(readTheme()) }
    DisposableEffect(preferences) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            if (key == colorPaletteNameKey || key == colorPaletteModeKey || key == null) theme = readTheme()
        }
        preferences.registerOnSharedPreferenceChangeListener(listener)
        onDispose { preferences.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    fun selectTheme(choice: ThemeChoice) {
        theme = choice
        // Update the two existing preference keys together; do not introduce
        // a separate palette engine or overwrite unrelated appearance settings.
        preferences.edit().putEnum(colorPaletteNameKey, choice.source)
            .putEnum(colorPaletteModeKey, choice.mode).apply()
    }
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
            ThemePreviewPicker(theme) { selectTheme(it.choice(theme)) }
            // Classic light/system combinations from previous versions remain
            // available; selecting Signature always uses the existing artwork engine.
            if (theme.preset == AppearancePreset.Light || theme.preset == AppearancePreset.System) {
                SettingsEntry(
                    title = "Color source",
                    text = if (theme.source == ColorPaletteName.Dynamic) "Artwork · Tap for classic colors" else "Classic · Tap for artwork colors",
                    onClick = { selectTheme(theme.copy(source = if (theme.source == ColorPaletteName.Dynamic)
                        ColorPaletteName.Default else ColorPaletteName.Dynamic)) }
                )
            }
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
private fun ThemePreviewPicker(selected: ThemeChoice, onSelect: (AppearancePreset) -> Unit) {
    val (palette, type) = LocalAppearance.current
    Column(Modifier.fillMaxWidth().background(palette.background1)) {
        AppearancePreset.values().forEach { preset ->
            val active = selected.preset == preset
            val (sample, ink) = when (preset) {
                AppearancePreset.Signature -> Color(0xFF30252E) to Color(0xFFE9A6BC)
                AppearancePreset.Light -> Color(0xFFE8E5DC) to Color(0xFF59574E)
                AppearancePreset.Dark -> Color(0xFF252525) to Color(0xFFD1D1D1)
                AppearancePreset.Amoled -> Color.Black to Color(0xFFE5E5E5)
                AppearancePreset.System -> Color(0xFF797980) to Color.White
            }
            Row(Modifier.fillMaxWidth().selectable(active, role = Role.RadioButton,
                onClick = { onSelect(preset) }).padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.size(width = 48.dp, height = 62.dp).clip(RoundedCornerShape(10.dp))
                    .background(sample).border(1.dp, if (active) palette.accent else palette.text.copy(alpha = .14f),
                        RoundedCornerShape(10.dp)).padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Box(Modifier.fillMaxWidth(.65f).height(4.dp).background(ink, RoundedCornerShape(2.dp)))
                    Box(Modifier.fillMaxWidth().height(22.dp).background(ink.copy(alpha = .30f), RoundedCornerShape(4.dp)))
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.fillMaxWidth().height(7.dp).background(ink.copy(alpha = .75f), RoundedCornerShape(5.dp)))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    BasicText(preset.title, style = type.xs.semiBold.copy(color = palette.text))
                    BasicText(preset.description, style = type.xxs.copy(color = palette.textSecondary))
                }
                Box(Modifier.size(21.dp).border(1.5.dp, if (active) palette.accent else palette.textSecondary,
                    androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
                    if (active) Box(Modifier.size(11.dp).background(palette.accent, androidx.compose.foundation.shape.CircleShape))
                }
            }
        }
    }
}

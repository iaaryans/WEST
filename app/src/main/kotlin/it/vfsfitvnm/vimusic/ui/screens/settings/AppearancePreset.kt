package it.vfsfitvnm.vimusic.ui.screens.settings

import it.vfsfitvnm.vimusic.enums.ColorPaletteMode
import it.vfsfitvnm.vimusic.enums.ColorPaletteName

/** Presets are aliases for existing preference combinations, not new palettes. */
internal data class ThemeChoice(val source: ColorPaletteName, val mode: ColorPaletteMode) {
    val preset: AppearancePreset
        get() = when {
            source == ColorPaletteName.PureBlack -> AppearancePreset.Amoled
            mode == ColorPaletteMode.Light -> AppearancePreset.Light
            mode == ColorPaletteMode.System -> AppearancePreset.System
            source == ColorPaletteName.Dynamic -> AppearancePreset.Signature
            else -> AppearancePreset.Dark
        }
}

internal enum class AppearancePreset(val title: String, val description: String) {
    Signature("WEST Signature", "Immersive artwork-driven dark appearance"),
    Light("Light", "Clean and bright appearance"),
    Dark("Dark", "Classic dark appearance"),
    Amoled("AMOLED", "Pure black appearance"),
    System("Follow System", "Match your phone's theme");

    fun choice(previous: ThemeChoice): ThemeChoice {
        val source = if (previous.source == ColorPaletteName.Default) ColorPaletteName.Default else ColorPaletteName.Dynamic
        return when (this) {
            Signature -> ThemeChoice(ColorPaletteName.Dynamic, ColorPaletteMode.Dark)
            Light -> ThemeChoice(source, ColorPaletteMode.Light)
            Dark -> ThemeChoice(ColorPaletteName.Default, ColorPaletteMode.Dark)
            Amoled -> ThemeChoice(ColorPaletteName.PureBlack, previous.mode)
            System -> ThemeChoice(source, ColorPaletteMode.System)
        }
    }
}

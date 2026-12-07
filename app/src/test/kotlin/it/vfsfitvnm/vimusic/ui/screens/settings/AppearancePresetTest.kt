package it.vfsfitvnm.vimusic.ui.screens.settings

import it.vfsfitvnm.vimusic.enums.ColorPaletteMode
import it.vfsfitvnm.vimusic.enums.ColorPaletteName
import org.junit.Assert.assertEquals
import org.junit.Test

class AppearancePresetTest {
    @Test fun signatureUsesExistingDynamicDark() {
        val previous = ThemeChoice(ColorPaletteName.Default, ColorPaletteMode.Light)
        assertEquals(ThemeChoice(ColorPaletteName.Dynamic, ColorPaletteMode.Dark),
            AppearancePreset.Signature.choice(previous))
    }

    @Test fun allLegacyCombinationsRemainRecognizable() {
        for (source in ColorPaletteName.values()) for (mode in ColorPaletteMode.values()) {
            val previous = ThemeChoice(source, mode)
            assertEquals(previous, previous.preset.choice(previous))
        }
    }

    @Test fun amoledPreservesUnderlyingMode() {
        val previous = ThemeChoice(ColorPaletteName.Dynamic, ColorPaletteMode.System)
        assertEquals(ThemeChoice(ColorPaletteName.PureBlack, ColorPaletteMode.System),
            AppearancePreset.Amoled.choice(previous))
    }
}

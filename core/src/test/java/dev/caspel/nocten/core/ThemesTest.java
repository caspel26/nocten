package dev.caspel.nocten.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ThemesTest {
    @Test void palettesPreserveSourceColorsAndDistinctSemanticRoles() {
        assertEquals(Themes.LILAC_NIGHTS, Themes.DEFAULT);
        int[] structures = {0xB9A0E7, 0xF0B27A, 0x8FD6CF, 0xB7D488, 0xD9D3C7};
        for (Themes theme : Themes.values()) {
            var colors = theme.colors();
            assertEquals(structures[theme.ordinal()], colors.structure());
            assertNotEquals(colors.structure(), colors.selection());
            assertNotEquals(colors.selection(), colors.danger());
            assertNotEquals(colors.structure(), colors.danger());
            assertTrue(LoreModel.contrast(colors.selection(), colors.background()) >= 5.2);
        }
        assertEquals(0x3A1D14, Themes.EMBER.colors().deep());
        assertEquals(0x5FC9C0, Themes.TIDE.colors().highlight());
    }
}

package dev.caspel.nocten.core;

/** HUD palettes in opaque 24-bit RGB. */
public enum Themes {
    LILAC_NIGHTS("Lilac Nights", 0xB9A0E7, 0x7952BB, 0x5F3DA5, 0x2A1F45, 0x0D0D10, 0xA687EA, 0xF1E9FF),
    EMBER("Ember", 0xF0B27A, 0xC4622D, 0x8F3F1E, 0x3A1D14, 0x100C0A, 0xFF9A5A, 0xFFF0DF),
    TIDE("Tide", 0x8FD6CF, 0x2F8F8A, 0x1F6A70, 0x12343B, 0x0A0F11, 0x5FC9C0, 0xE6FFFB),
    ORCHARD("Orchard", 0xB7D488, 0x5E8F3C, 0x46702E, 0x1B2D17, 0x0C100A, 0x9BD36B, 0xF7FFE4),
    PAPER("Paper", 0xD9D3C7, 0x8A7A5C, 0x6B5E46, 0x2D2820, 0x121110, 0xE2C98E, 0xFFFFFF);

    public static final Themes DEFAULT = LILAC_NIGHTS;

    /** Every colour role the HUD and the screens draw with. Presets use the shared shadow and danger tones. */
    public record Colors(int structure, int accent, int secondary, int deep, int background,
                         int highlight, int selection, int shadow, int danger, int dangerText) {
        public static final int SHADOW = 0x08040F, DANGER = 0xFF6B7D, DANGER_TEXT = 0xFF9AA8;

        public Colors(int structure, int accent, int secondary, int deep, int background, int highlight, int selection) {
            this(structure, accent, secondary, deep, background, highlight, selection, SHADOW, DANGER, DANGER_TEXT);
        }

        public int durabilityOk() { return 0xE9E4F4; }
        public int durabilityLow() { return 0xFFC45E; }
    }

    private final String displayName;
    private final Colors colors;

    Themes(String displayName, int structure, int accent, int secondary, int deep,
           int background, int highlight, int selection) {
        this.displayName = displayName;
        colors = new Colors(structure, accent, secondary, deep, background, highlight, selection);
    }

    public String displayName() { return displayName; }
    public Colors colors() { return colors; }
}

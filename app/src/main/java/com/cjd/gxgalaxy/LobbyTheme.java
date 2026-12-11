package com.cjd.gxgalaxy;

/**
 * Lobby themes (v0.4): drawn space backgrounds for the
 * Lobby plus an accent that re-tints the reactor ring, the
 * lobby gauges and the BOOST & PLAY button.
 *
 * Every theme is original generated art — a vertical
 * gradient, soft nebula blobs and a seeded starfield, all
 * drawn by StarfieldView from the numbers here. No images
 * ship with the app. Themes are lobby-only in v0.4: the
 * in-game overlay keeps the family violet/cyan palette.
 *
 * Pure data + clamping: desktop-tested.
 */
public final class LobbyTheme {

    public static final class Theme {
        public final String name;
        /** Gradient top / bottom of the lobby background. */
        public final int top;
        public final int bottom;
        /** Nebula blob colour (drawn at low alpha). */
        public final int blob;
        /** Star colour. */
        public final int star;

        Theme(String name, int top, int bottom, int blob, int star) {
            this.name = name;
            this.top = top;
            this.bottom = bottom;
            this.blob = blob;
            this.star = star;
        }
    }

    public static final Theme[] THEMES = {
            new Theme("Nebula Violet",
                    0xFF0D0621, 0xFF05060F, 0xFF8B5CF6, 0xFFE9E4FF),
            new Theme("Deep Cyan",
                    0xFF021A24, 0xFF04070F, 0xFF22D3EE, 0xFFDFF8FF),
            new Theme("Crimson Drift",
                    0xFF21060F, 0xFF0A050A, 0xFFF43F5E, 0xFFFFE4E6),
            new Theme("Emerald Void",
                    0xFF03211A, 0xFF050A08, 0xFF34D399, 0xFFDCFCE7),
    };

    /** Accent choices: the ring's primary colour. */
    public static final int[] ACCENTS = {
            0xFF8B5CF6, 0xFF22D3EE, 0xFFF471B5,
            0xFF34D399, 0xFFFBBF24, 0xFFFB7185};
    public static final String[] ACCENT_NAMES = {
            "Violet", "Cyan", "Magenta",
            "Emerald", "Amber", "Rose"};

    private LobbyTheme() {
    }

    public static Theme theme(int idx) {
        if (idx < 0) idx = 0;
        if (idx >= THEMES.length) idx = THEMES.length - 1;
        return THEMES[idx];
    }

    public static int themeIndex(int idx) {
        if (idx < 0) return 0;
        if (idx >= THEMES.length) return THEMES.length - 1;
        return idx;
    }

    public static int accentIndex(int idx) {
        if (idx < 0) return 0;
        if (idx >= ACCENTS.length) return ACCENTS.length - 1;
        return idx;
    }

    public static int accent(int idx) {
        return ACCENTS[accentIndex(idx)];
    }

    public static String accentName(int idx) {
        return ACCENT_NAMES[accentIndex(idx)];
    }

    /**
     * The ring's second colour for an accent: the two-tone
     * spin reads best when the pair is never the same colour.
     */
    public static int secondaryFor(int accentIdx) {
        switch (accentIndex(accentIdx)) {
            case 1:
                return 0xFF8B5CF6; // Cyan accent, violet second
            case 2:
                return 0xFF22D3EE; // Magenta accent, cyan second
            case 3:
                return 0xFF22D3EE; // Emerald accent, cyan second
            case 4:
                return 0xFFF471B5; // Amber accent, magenta second
            case 5:
                return 0xFF8B5CF6; // Rose accent, violet second
            default:
                return 0xFF22D3EE; // Violet accent, cyan second
        }
    }
}

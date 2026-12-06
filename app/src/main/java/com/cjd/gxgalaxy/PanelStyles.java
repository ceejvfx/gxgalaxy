package com.cjd.gxgalaxy;

/**
 * Game-bar panel styles (v0.8): the bar and the wings can
 * wear three looks, picked once in Settings (global — the
 * bar should feel like one instrument, not change costume
 * per game).
 *
 *   0 GALAXY   — the house style since v0.2: violet-to-cyan
 *                gradient edges, frosted dark fills.
 *   1 COMPACT  — flatter and smaller: thin plain edges, less
 *                padding, smaller tile text. For players who
 *                want the bar to take as little of the game
 *                as possible.
 *   2 CONTRAST — near-black solid fills with a strong cyan
 *                edge and bigger tile text. For bright games
 *                and bright rooms, where the frosted style
 *                washes out.
 *   3 DECK     — the Console Deck (v0.11): not a skin but a
 *                shape — a wide console deck docked at the
 *                bottom centre of the screen, CPU tiles on
 *                the left wing, GPU tiles on the right, the
 *                brand and clock in the middle, tiles paged
 *                with dots. Picking it changes how the bar
 *                is BUILT, in both orientations; the other
 *                three styles dress the classic bar/wings.
 *
 * This class is only the catalogue: names, descriptions and
 * the numeric parameters the overlay reads. The Android
 * side maps a style to its drawable set.
 */
public final class PanelStyles {

    public static final int GALAXY = 0;
    public static final int COMPACT = 1;
    public static final int CONTRAST = 2;
    public static final int DECK = 3;
    public static final int COUNT = 4;

    public static final String[] NAMES = {
            "Galaxy", "Compact", "High contrast", "Console Deck"};

    public static final String[] DESCRIPTIONS = {
            "The house style: gradient violet-cyan edges over "
                    + "a frosted dark fill.",
            "Flatter, tighter, smaller text — the bar takes "
                    + "less of the game.",
            "Solid near-black with a strong cyan edge and "
                    + "bigger text — reads on bright games.",
            "A wide console deck at the bottom of the screen: "
                    + "CPU tools on the left wing, GPU tools on "
                    + "the right, the clock in the middle, "
                    + "tiles in pages.",
    };

    private PanelStyles() {
    }

    public static int clamp(int style) {
        return style < 0 || style >= COUNT ? GALAXY : style;
    }

    public static String name(int style) {
        return NAMES[clamp(style)];
    }

    public static String description(int style) {
        return DESCRIPTIONS[clamp(style)];
    }

    /** Bar padding as a scale of the Galaxy padding. */
    public static float paddingScale(int style) {
        switch (clamp(style)) {
            case COMPACT: return 0.7f;
            default: return 1f;
        }
    }

    /** Tile label size in sp. */
    public static float tileTextSp(int style) {
        switch (clamp(style)) {
            case COMPACT: return 8.5f;
            case CONTRAST: return 10.5f;
            default: return 9.5f;
        }
    }

    /** Wing-frame glow stroke width in dp — Compact draws
     *  the quietest frame, Contrast the loudest. The Galaxy
     *  value is 3 — the width the wing frame has always
     *  drawn with. */
    public static float wingGlowDp(int style) {
        switch (clamp(style)) {
            case COMPACT: return 1.8f;
            case CONTRAST: return 4.5f;
            case DECK: return 3.5f;
            default: return 3f;
        }
    }

    /** True when picking this style changes the bar's shape
     *  rather than its dress — the overlay builds the deck
     *  instead of the bar/wings. */
    public static boolean isDeck(int style) {
        return clamp(style) == DECK;
    }
}

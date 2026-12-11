package com.cjd.gxgalaxy;

/**
 * Screen modes (v0.11): how the flagship surfaces arrange
 * themselves. Picked in the setup wizard, changeable later
 * in Settings → Lobby theme's neighbourhood (the wizard's
 * screen-mode step writes the same key).
 *
 *   0 CONSOLE — the full flagship layout: the Lobby is a
 *               landscape console with the Gx core, a
 *               cover-art rail and an icon rail.
 *   1 COMPACT — the classic layout: the reactor ring and
 *               the rail in a scrolling column, the way the
 *               Lobby looked before v0.11.
 *
 * Pure logic — names, descriptions and the clamp.
 */
public final class ScreenModes {

    public static final int CONSOLE = 0;
    public static final int COMPACT = 1;
    public static final int COUNT = 2;

    public static final String[] NAMES = {
            "Console", "Compact"};

    public static final String[] DESCRIPTIONS = {
            "The full console: a big glowing core, your games "
                    + "as cover art down the side, everything "
                    + "one glance away. Made for landscape.",
            "The classic layout: the reactor ring and your "
                    + "games in one calm scrolling column. "
                    + "Lighter, quieter, familiar.",
    };

    private ScreenModes() {
    }

    public static int clamp(int mode) {
        return mode < 0 || mode >= COUNT ? CONSOLE : mode;
    }

    public static String name(int mode) {
        return NAMES[clamp(mode)];
    }

    public static String description(int mode) {
        return DESCRIPTIONS[clamp(mode)];
    }
}

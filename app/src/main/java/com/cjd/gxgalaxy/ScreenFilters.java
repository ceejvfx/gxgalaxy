package com.cjd.gxgalaxy;

/**
 * Per-game screen filters (v0.4), in the spirit of the
 * colour modes in Xiaomi's Game Turbo and ROG's Scout mode.
 *
 * Honest framing, also used in the UI: a translucent colour
 * wash over the game can tint what the player sees, but it
 * cannot truly re-grade, invert or sharpen the game's own
 * picture — that needs the game's or the GPU's cooperation.
 * So these are labelled filters, and each one is exactly the
 * wash its name suggests:
 *
 *   None      — no overlay at all.
 *   Bright    — a soft white wash that lifts dark scenes.
 *   Saturated — a warm amber wash that makes colours feel
 *               stronger.
 *   Night     — a deep blue-black wash that dims the scene
 *               for dark rooms.
 *   Scout     — a strong warm contrast wash that helps
 *               movement stand out in murky corners.
 *
 * The intensity (10–80%) scales the wash's alpha. Pure
 * colour maths: desktop-tested.
 */
public final class ScreenFilters {

    public static final int NONE = 0;
    public static final int BRIGHT = 1;
    public static final int SATURATED = 2;
    public static final int NIGHT = 3;
    public static final int SCOUT = 4;

    public static final String[] NAMES = {
            "None", "Bright", "Saturated", "Night", "Scout"};

    public static final int MIN_INTENSITY = 10;
    public static final int MAX_INTENSITY = 80;
    public static final int DEFAULT_INTENSITY = 40;

    private ScreenFilters() {
    }

    public static int clampMode(int mode) {
        return mode < NONE || mode > SCOUT ? NONE : mode;
    }

    public static int clampIntensity(int pct) {
        if (pct < MIN_INTENSITY) return MIN_INTENSITY;
        if (pct > MAX_INTENSITY) return MAX_INTENSITY;
        return pct;
    }

    public static String name(int mode) {
        return NAMES[clampMode(mode)];
    }

    /** The next mode in the cycle the game-bar tile walks. */
    public static int next(int mode) {
        return (clampMode(mode) + 1) % NAMES.length;
    }

    /**
     * The ARGB colour of the wash for a mode at an intensity.
     * NONE (or a fully transparent result) returns 0, meaning
     * "no overlay window needed".
     */
    public static int colorFor(int mode, int intensityPct) {
        float t = clampIntensity(intensityPct) / 100f;
        switch (clampMode(mode)) {
            case BRIGHT:
                return argb(Math.round(90 * t), 255, 255, 255);
            case SATURATED:
                return argb(Math.round(110 * t), 255, 110, 30);
            case NIGHT:
                return argb(Math.round(150 * t), 8, 8, 30);
            case SCOUT:
                return argb(Math.round(120 * t), 255, 170, 0);
            default:
                return 0;
        }
    }

    private static int argb(int a, int r, int g, int b) {
        return (a << 24) | (r << 16) | (g << 8) | b;
    }
}

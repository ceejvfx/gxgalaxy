package com.cjd.gxgalaxy;

/** Appearance choice (v0.15): Light / Dark / System.
 *  Gx Galaxy was dark-only (a deep-space cockpit); Light is
 *  now a real theme for the app's own pages, System follows
 *  the phone. The in-game overlay stays dark in every mode —
 *  it sits over games, where a light panel would glare.
 *  Default stays Dark so existing players keep the look they
 *  know until they pick otherwise. Pure logic: tested. */
public final class Appearance {
    public static final int DARK = 0;
    public static final int LIGHT = 1;
    public static final int SYSTEM = 2;
    public static final String[] NAMES = {"Dark", "Light", "System"};
    private Appearance() {}
    public static int clamp(int mode) {
        return mode < 0 || mode > SYSTEM ? DARK : mode;
    }
    public static String name(int mode) { return NAMES[clamp(mode)]; }
    /** True when the light theme should paint. systemNight is
     *  the phone's own night-mode state (uiMode night mask). */
    public static boolean isLight(int mode, boolean systemNight) {
        switch (clamp(mode)) {
            case LIGHT: return true;
            case SYSTEM: return !systemNight;
            default: return false;
        }
    }
}

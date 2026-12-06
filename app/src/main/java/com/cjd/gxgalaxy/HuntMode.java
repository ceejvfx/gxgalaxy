package com.cjd.gxgalaxy;

/**
 * Hunt Mode (Wave 3): a per-game colour lens applied to the
 * WHOLE display for the length of a session, through the
 * shell helper.
 *
 * The mechanism (from the decompile study, implemented here
 * in our own code): SurfaceFlinger's binder interface takes
 * a 4×4 colour matrix (transaction 1015) and a saturation
 * value (transaction 1022); writing the identity matrix and
 * saturation 1.0 puts the display back exactly as it was.
 * The helper issues the two `service call` lines — see
 * {@link PrivCommands}. There is no capture and no overlay:
 * the panel itself is re-graded, which is why the game
 * page says plainly that the tint covers the whole screen
 * while the game runs, notifications and all.
 *
 * Presets are OUR data: a name, a saturation, and a 3×3
 * colour matrix (the fourth row/column stay identity — the
 * presets bend colour, they do not shift brightness by an
 * offset). Pure, so the desktop proof can check the data
 * and the generated command lines.
 */
public final class HuntMode {

    public static final int OFF = 0;
    public static final int ENEMY_POP = 1;
    public static final int NIGHT_SCOUT = 2;
    public static final int VIVID = 3;

    public static final String[] NAMES = {
            "Off", "Enemy Pop", "Night Scout", "Vivid"};

    /** One preset: a saturation multiplier and the 3×3 part
     *  of its colour matrix, row-major. */
    private static final class Preset {
        final float saturation;
        final float[] m; // 9 values, row-major

        Preset(float saturation, float[] m) {
            this.saturation = saturation;
            this.m = m;
        }
    }

    private static final Preset[] PRESETS = {
            // Off — never applied; present so indexes line up.
            new Preset(1.0f, new float[]{
                    1, 0, 0, 0, 1, 0, 0, 0, 1}),
            // Enemy Pop — saturation up, reds pushed forward
            // and greens/blues pulled slightly back, so enemy
            // outlines (so often red-marked) separate from
            // the scenery.
            new Preset(1.45f, new float[]{
                    1.25f, -0.10f, -0.10f,
                    -0.12f, 1.05f, -0.05f,
                    -0.12f, -0.05f, 1.05f}),
            // Night Scout — a cooler, lifted grade for dark
            // maps: blues and greens gain, reds calm down,
            // saturation a touch lower so shadows stay readable.
            new Preset(0.92f, new float[]{
                    0.92f, 0.02f, 0.06f,
                    0.02f, 1.10f, 0.04f,
                    0.04f, 0.06f, 1.18f}),
            // Vivid — the general pop: strong saturation and a
            // small even gain on every channel.
            new Preset(1.35f, new float[]{
                    1.08f, -0.03f, -0.03f,
                    -0.03f, 1.08f, -0.03f,
                    -0.03f, -0.03f, 1.08f}),
    };

    private HuntMode() {
    }

    /** Any stored value outside the table reads as Off. */
    public static int clampPreset(int preset) {
        return preset < 0 || preset >= PRESETS.length ? OFF : preset;
    }

    public static String name(int preset) {
        return NAMES[clampPreset(preset)];
    }

    public static float saturation(int preset) {
        return PRESETS[clampPreset(preset)].saturation;
    }

    /**
     * The preset's full 4×4 matrix, row-major, 16 values —
     * the shape the SurfaceFlinger transaction takes. The
     * fourth row and column are identity: colour is bent,
     * alpha and offsets are untouched.
     */
    public static float[] matrix16(int preset) {
        float[] m9 = PRESETS[clampPreset(preset)].m;
        return new float[]{
                m9[0], m9[1], m9[2], 0,
                m9[3], m9[4], m9[5], 0,
                m9[6], m9[7], m9[8], 0,
                0, 0, 0, 1};
    }

    /** The identity matrix — what a reset writes. */
    public static float[] identity16() {
        return new float[]{
                1, 0, 0, 0,
                0, 1, 0, 0,
                0, 0, 1, 0,
                0, 0, 0, 1};
    }

    /** True when a 16-value matrix is exactly the identity. */
    public static boolean isIdentity(float[] m) {
        if (m == null || m.length != 16) return false;
        float[] id = identity16();
        for (int i = 0; i < 16; i++) {
            if (m[i] != id[i]) return false;
        }
        return true;
    }
}

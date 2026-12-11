package com.cjd.gxgalaxy;

/**
 * The game bar's open triggers (v0.6) and the pure math of
 * the edge-swipe ones. The user picks how the bar opens in
 * Settings → "Open the game bar with":
 *
 *   0  the floating icon (the G handle — the default);
 *   1  swipe UP from a thin strip on the bottom edge;
 *   2  swipe DOWN from a thin strip on the top edge;
 *   3  swipe LEFT from a thin strip on the right edge;
 *   4  swipe RIGHT from a thin strip on the left edge.
 *
 * A swipe "fires" when the finger has travelled at least
 * the threshold in the named direction and stayed inside a
 * cone around that direction (cross-axis drift at most
 * 3/4 of the main-axis travel) — deliberate, not a graze.
 * Pure (no Android classes) for the desktop proof.
 */
public final class EdgeSwipe {

    public static final int TRIGGER_ICON = 0;
    public static final int TRIGGER_SWIPE_UP = 1;
    public static final int TRIGGER_SWIPE_DOWN = 2;
    public static final int TRIGGER_SWIPE_LEFT = 3;
    public static final int TRIGGER_SWIPE_RIGHT = 4;

    /** How far the finger must travel before a swipe counts. */
    public static final float DEFAULT_THRESHOLD_DP = 48f;

    /** Cross-axis drift allowed, as a fraction of the
     *  main-axis travel: the swipe stays within ~37° of the
     *  named direction. */
    public static final float CONE = 0.75f;

    private EdgeSwipe() {
    }

    /** True for the four swipe triggers (1..4). */
    public static boolean isSwipe(int trigger) {
        return trigger >= TRIGGER_SWIPE_UP && trigger <= TRIGGER_SWIPE_RIGHT;
    }

    /** Clamps any stored value to a real trigger. */
    public static int clamp(int trigger) {
        return trigger < TRIGGER_ICON || trigger > TRIGGER_SWIPE_RIGHT
                ? TRIGGER_ICON : trigger;
    }

    /**
     * Has a gesture from (0,0) to (dx,dy) become this
     * trigger's swipe? dx/dy are the finger's travel in
     * pixels (positive = right / down); thresholdPx is the
     * travel the named direction demands.
     */
    public static boolean fired(int trigger, float dx, float dy,
                                float thresholdPx) {
        if (!isSwipe(trigger) || thresholdPx <= 0) return false;
        float adx = Math.abs(dx), ady = Math.abs(dy);
        switch (trigger) {
            case TRIGGER_SWIPE_UP:
                return dy <= -thresholdPx && adx <= ady * CONE;
            case TRIGGER_SWIPE_DOWN:
                return dy >= thresholdPx && adx <= ady * CONE;
            case TRIGGER_SWIPE_LEFT:
                return dx <= -thresholdPx && ady <= adx * CONE;
            case TRIGGER_SWIPE_RIGHT:
                return dx >= thresholdPx && ady <= adx * CONE;
            default:
                return false;
        }
    }
}

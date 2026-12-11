package com.cjd.gxgalaxy;

/**
 * The pure geometry of floating windows: default freeform
 * bounds, and clamping remembered bounds back into the
 * display they are about to open on. Kept free of Android
 * classes (plain ints, no Rect) so the desktop proof can
 * check the math.
 *
 * Bounds are {left, top, right, bottom} in pixels, the same
 * shape Android's launch-bounds Rect uses.
 */
public final class FloatBounds {

    private FloatBounds() {
    }

    /**
     * The sensible first-float bounds for a real app: about
     * 60% of the display width (inside the 55–65% band), about
     * 62% of the height, against the right edge, vertically
     * centered.
     */
    public static int[] defaultFreeformBounds(int displayW, int displayH) {
        if (displayW <= 0 || displayH <= 0) return new int[]{0, 0, 0, 0};
        int w = Math.round(displayW * 0.60f);
        int h = Math.round(displayH * 0.62f);
        int left = displayW - w;
        int top = Math.max(0, (displayH - h) / 2);
        return new int[]{left, top, left + w, top + h};
    }

    /**
     * Clamps bounds into the display at a minimum size: the
     * window keeps at least minW × minH (or the whole display,
     * when the display is smaller than the minimum), never
     * starts off-screen, and never extends past the right or
     * bottom edge. A degenerate input (empty or inverted)
     * falls back to {@link #defaultFreeformBounds}.
     */
    public static int[] clampBounds(int[] bounds, int displayW, int displayH,
                                    int minW, int minH) {
        if (displayW <= 0 || displayH <= 0) return new int[]{0, 0, 0, 0};
        if (bounds == null || bounds.length < 4
                || bounds[2] <= bounds[0] || bounds[3] <= bounds[1]) {
            return defaultFreeformBounds(displayW, displayH);
        }
        int effMinW = Math.min(Math.max(1, minW), displayW);
        int effMinH = Math.min(Math.max(1, minH), displayH);
        int w = bounds[2] - bounds[0];
        int h = bounds[3] - bounds[1];
        w = Math.max(effMinW, Math.min(w, displayW));
        h = Math.max(effMinH, Math.min(h, displayH));
        int left = bounds[0];
        int top = bounds[1];
        if (left < 0) left = 0;
        if (top < 0) top = 0;
        if (left + w > displayW) left = displayW - w;
        if (top + h > displayH) top = displayH - h;
        return new int[]{left, top, left + w, top + h};
    }

    /**
     * Clamps a free-floating window's position so the whole
     * window stays on the display (a window larger than the
     * display pins to the origin corner).
     */
    public static int[] clampPosition(int x, int y, int w, int h,
                                      int displayW, int displayH) {
        int maxX = Math.max(0, displayW - Math.max(1, w));
        int maxY = Math.max(0, displayH - Math.max(1, h));
        return new int[]{
                Math.max(0, Math.min(x, maxX)),
                Math.max(0, Math.min(y, maxY))};
    }

    /** Clamps a window size between the min and the display. */
    public static int[] clampSize(int w, int h, int displayW, int displayH,
                                  int minW, int minH) {
        int effMinW = Math.min(Math.max(1, minW), Math.max(1, displayW));
        int effMinH = Math.min(Math.max(1, minH), Math.max(1, displayH));
        return new int[]{
                Math.max(effMinW, Math.min(w, Math.max(1, displayW))),
                Math.max(effMinH, Math.min(h, Math.max(1, displayH)))};
    }
}

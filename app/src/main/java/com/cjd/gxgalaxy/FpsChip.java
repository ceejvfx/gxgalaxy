package com.cjd.gxgalaxy;

/**
 * The game bar's first chip — the frame-rate position.
 *
 * The honesty rule: the chip shows a true per-game FPS only
 * when a real source provides one. In this build there is no
 * shell helper, so no source exists and the chip shows the
 * display's real refresh rate, labelled "Hz" — the rate is
 * never dressed up as FPS.
 *
 * The seam: {@link Source} is where a true FPS feed plugs in.
 * When the Shizuku/root bridge lands, a source backed by the
 * (already built and desktop-tested) GfxInfo parser can be
 * installed and the chip upgrades to "FPS n" with no UI
 * change — the label logic below already prefers a true
 * value whenever one is supplied.
 */
public final class FpsChip {

    /** A true per-game FPS source; fps() returns <= 0 when it
     *  has no reading right now. */
    public interface Source {
        int fps();
    }

    /** The no-source state: no helper live, no reading — the
     *  chip falls back to the display's Hz label. */
    public static final Source NO_SOURCE = new Source() {
        @Override
        public int fps() {
            return -1;
        }
    };

    private FpsChip() {
    }

    /**
     * The chip text. A positive true FPS wins and is labelled
     * FPS; otherwise the display refresh rate, labelled Hz;
     * with neither, a plain dash.
     */
    public static String label(int trueFps, float refreshHz) {
        if (trueFps > 0) return "FPS " + trueFps;
        if (refreshHz > 0) return "Hz " + Math.round(refreshHz);
        return "Hz —";
    }

    /** The chip text for a source that may be absent. */
    public static String label(Source source, float refreshHz) {
        int fps = source == null ? -1 : source.fps();
        return label(fps, refreshHz);
    }
}

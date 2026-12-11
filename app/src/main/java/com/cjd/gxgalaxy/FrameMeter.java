package com.cjd.gxgalaxy;

/** Measured display cadence from Choreographer frame times
 *  (v0.15). HONESTY: this measures how often the display
 *  vsync reaches THIS app \u2014 the panel's cadence \u2014 not the
 *  game's own frame rate. A game can render at 30 fps on a
 *  120 Hz panel; only the shell helper's gfxinfo reading is
 *  true game FPS. The overlay labels the two differently
 *  and never dresses this number up as game FPS.
 *  Pure logic: desktop-tested. */
public final class FrameMeter {
    private static final long WINDOW_NS = 1_000_000_000L;
    private static final long GAP_NS = 500_000_000L;
    private final long[] stamps = new long[512];
    private int head;
    private int count;
    private long last;
    public synchronized void reset() { head = 0; count = 0; last = 0; }
    public synchronized void addFrame(long frameTimeNanos) {
        if (frameTimeNanos <= 0) return;
        if (last > 0 && frameTimeNanos - last > GAP_NS) {
            head = 0; count = 0; // a pause is not a frame rate
        }
        last = frameTimeNanos;
        stamps[head] = frameTimeNanos;
        head = (head + 1) % stamps.length;
        if (count < stamps.length) count++;
    }
    /** Frames per second over the last second, or -1 when
     *  there is not enough recent data to say. */
    public synchronized int fps(long nowNanos) {
        if (count < 10 || last == 0) return -1;
        if (nowNanos - last > GAP_NS) return -1;
        int inWindow = 0;
        long oldest = Long.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            long t = stamps[(head - 1 - i + stamps.length * 2)
                    % stamps.length];
            if (nowNanos - t > WINDOW_NS) break;
            inWindow++;
            if (t < oldest) oldest = t;
        }
        if (inWindow < 10 || oldest == Long.MAX_VALUE
                || last <= oldest) return -1;
        double seconds = (last - oldest) / 1_000_000_000.0;
        if (seconds <= 0) return -1;
        return (int) Math.round((inWindow - 1) / seconds);
    }
    /** The overlay line. trueGameFps > 0 only from the
     *  helper's gfxinfo; otherwise the measured cadence is
     *  labelled for exactly what it is. */
    public static String label(int trueGameFps, int measuredVsyncFps,
                               float refreshHz) {
        if (trueGameFps > 0) return "Game FPS " + trueGameFps
                + " (measured, gfxinfo)";
        if (measuredVsyncFps > 0) return "Display " + measuredVsyncFps
                + " fps measured \u00b7 not game FPS";
        if (refreshHz > 0) return "Display " + Math.round(refreshHz)
                + " Hz \u00b7 not game FPS";
        return "FPS \u2014 \u00b7 needs Shizuku/Root for game FPS";
    }
}

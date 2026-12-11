package com.cjd.gxgalaxy;

import android.content.Context;

/**
 * The true-FPS source for the overlay's frame-rate chip
 * (v0.5). While a session runs with a live shell helper,
 * a background thread samples the foreground game's frame
 * times — `dumpsys gfxinfo <pkg> framestats` through the
 * backend, parsed by the already-tested {@link GfxInfo} —
 * and the chip reads the latest value through the existing
 * {@link FpsChip.Source} seam.
 *
 * Honesty rules:
 *   - the value is fresh for 5 seconds; older than that,
 *     fps() answers -1 and the chip falls back to the
 *     display's Hz label — a stale FPS is never shown;
 *   - any backend failure stops the sampler and drops the
 *     value; the session carries on with Hz;
 *   - sampling runs on its own daemon thread, ~2 s cadence —
 *     never on the main thread, never in a ticker.
 */
final class PrivFps implements FpsChip.Source {

    private static final long SAMPLE_MS = 2000;
    private static final long FRESH_MS = 5000;

    private final Context appCtx;
    private volatile String pkg;
    private volatile boolean running;
    private volatile int lastFps = -1;
    private volatile long lastFpsAt;
    private Thread thread;

    // FPS Results (v0.7): alongside the chip's live value, the
    // sampler keeps the session's frame-rate series — one
    // point every FPS_SAMPLE_INTERVAL_MS, capped so an
    // all-day session cannot grow it without bound (the cap
    // is two hours of points; past it the newest points stop
    // being added and the Results page still shows the first
    // two hours, which is the honest shape of the data).
    private static final int SERIES_CAP = 1800;
    private final java.util.List<Integer> series =
            new java.util.ArrayList<>();
    private long lastSeriesAt;

    PrivFps(Context ctx) {
        this.appCtx = ctx.getApplicationContext();
    }

    @Override
    public int fps() {
        if (!running) return -1;
        if (System.currentTimeMillis() - lastFpsAt > FRESH_MS) {
            return -1;
        }
        return lastFps;
    }

    /** Start sampling for the given game package. Safe to
     *  call again with a new package. */
    synchronized void start(String gamePkg) {
        pkg = gamePkg;
        if (running) return;
        running = true;
        synchronized (series) {
            series.clear();
        }
        lastSeriesAt = 0;
        thread = new Thread(this::loop, "gx-fps");
        thread.setDaemon(true);
        thread.start();
    }

    /** The recorded series so far (a copy). The overlay
     *  drains this at session end into the session record. */
    java.util.List<Integer> drainSeries() {
        synchronized (series) {
            java.util.List<Integer> out =
                    new java.util.ArrayList<>(series);
            series.clear();
            return out;
        }
    }

    /** The recorded series so far, without clearing it —
     *  the watcher peeks through here when it closes the
     *  session record (the overlay is still up at that
     *  moment, so the peek sees the whole session). */
    java.util.List<Integer> seriesSnapshot() {
        synchronized (series) {
            return new java.util.ArrayList<>(series);
        }
    }

    synchronized void stop() {
        running = false;
        lastFps = -1;
        Thread t = thread;
        thread = null;
        if (t != null) t.interrupt();
    }

    private void loop() {
        while (running) {
            try {
                String target = pkg;
                String cmd = target == null ? null
                        : PrivCommands.gfxFramestats(target);
                ShellProtocol.Result r = cmd == null ? null
                        : PrivAccess.execOrNull(appCtx, cmd);
                if (r != null && r.exitCode == 0
                        && r.output != null) {
                    GfxInfo.Result parsed = GfxInfo.parse(r.output);
                    if (parsed != null && parsed.hasData
                            && parsed.avgFps > 0) {
                        lastFps = (int) Math.round(parsed.avgFps);
                        lastFpsAt = System.currentTimeMillis();
                        // One series point per interval for
                        // the session's FPS Results record.
                        if (lastFpsAt - lastSeriesAt
                                >= GameStore.FPS_SAMPLE_INTERVAL_MS) {
                            lastSeriesAt = lastFpsAt;
                            synchronized (series) {
                                if (series.size() < SERIES_CAP) {
                                    series.add(lastFps);
                                }
                            }
                        }
                    }
                } else if (r == null) {
                    // Helper gone (denied, stopped, unplugged):
                    // stop sampling; the chip falls back to Hz.
                    running = false;
                    lastFps = -1;
                    break;
                }
            } catch (Throwable ignored) {
                // A bad sample is skipped, never fatal.
            }
            try {
                Thread.sleep(SAMPLE_MS);
            } catch (InterruptedException e) {
                break;
            }
        }
    }
}

package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;

/**
 * The barrage bubble model (v0.8): companion event lines can
 * also drift across the top of the screen as floating
 * bubbles, barrage-style. This class is the traffic control
 * — how many may be on screen, which lane each takes, and
 * how long each lives — kept pure so the overlay only draws.
 *
 * Deliberately cheap: at most {@link #MAX_ACTIVE} bubbles in
 * {@link #LANES} lanes, each a single drawn text view, no
 * physics. A spawn that finds every lane busy is dropped,
 * never queued — a barrage that lags behind its events is
 * worse than one that skips.
 */
public final class Barrage {

    public static final int MAX_ACTIVE = 3;
    public static final int LANES = 2;
    /** Drift time floor/ceiling in ms. */
    public static final long MIN_LIFE_MS = 5000;
    public static final long MAX_LIFE_MS = 9000;

    private static final class Bubble {
        final int lane;
        final long spawnMs;
        final long lifeMs;

        Bubble(int lane, long spawnMs, long lifeMs) {
            this.lane = lane;
            this.spawnMs = spawnMs;
            this.lifeMs = lifeMs;
        }
    }

    private final List<Bubble> active = new ArrayList<>();

    /** How long a bubble of this text drifts: a base drift
     *  plus a little per character, clamped — long lines get
     *  time to be read, short ones do not linger. */
    public static long lifeFor(String text) {
        int len = text == null ? 0 : text.length();
        long life = 4200L + 55L * len;
        if (life < MIN_LIFE_MS) life = MIN_LIFE_MS;
        if (life > MAX_LIFE_MS) life = MAX_LIFE_MS;
        return life;
    }

    /** Drops bubbles whose drift has finished by nowMs. */
    public void sweep(long nowMs) {
        active.removeIf(b -> nowMs - b.spawnMs >= b.lifeMs);
    }

    public int activeCount() {
        return active.size();
    }

    /**
     * Tries to place a bubble for {@code text} at nowMs.
     * Returns the lane (0-based from the top) or -1 when the
     * barrage is full. The lane picked is the one whose
     * current bubble is oldest (or free), so lines stack
     * calmly instead of piling into one row.
     */
    public int trySpawn(long nowMs, String text) {
        sweep(nowMs);
        if (active.size() >= MAX_ACTIVE) return -1;
        int bestLane = -1;
        long bestFreeAt = Long.MAX_VALUE;
        for (int lane = 0; lane < LANES; lane++) {
            long freeAt = 0;
            for (Bubble b : active) {
                if (b.lane == lane) {
                    freeAt = Math.max(freeAt, b.spawnMs + b.lifeMs / 2);
                }
            }
            if (freeAt < bestFreeAt) {
                bestFreeAt = freeAt;
                bestLane = lane;
            }
        }
        if (bestLane < 0) return -1;
        active.add(new Bubble(bestLane, nowMs, lifeFor(text)));
        return bestLane;
    }

    public void clear() {
        active.clear();
    }
}

package com.cjd.gxgalaxy;

/**
 * Two-edge hold detector (v0.7): opens the game bar when
 * the player holds BOTH screen edges at once for
 * {@link #HOLD_MS} — a deliberate two-handed grip, not a
 * stray palm, so it cannot fire by accident mid-game the
 * way a single-edge swipe sometimes does.
 *
 * The Android side feeds every edge touch down/up through
 * {@link #press}; the detector remembers when the two
 * edges first were down together and reports true exactly
 * once, on the first call at or after the hold completes.
 * After firing it stays silent until at least one edge is
 * released (re-arm), and releasing either edge before the
 * hold completes restarts the timer from the next time
 * both are down together.
 *
 * Pure (no Android classes) for the desktop proof; the
 * clock is supplied by the caller so the proof controls it.
 */
public final class DualPress {

    /** How long both edges must be held together. */
    public static final long HOLD_MS = 600;

    private boolean leftDown;
    private boolean rightDown;
    /** When the current both-down stretch began; -1 = the
     *  edges are not both down right now. */
    private long bothSinceMs = -1;
    /** True once the current both-down stretch has fired,
     *  until a release re-arms the detector. */
    private boolean fired;

    /**
     * Feeds one edge event: {@code left} picks the edge,
     * {@code down} says whether this event pressed or
     * released it, {@code nowMs} is the event's clock.
     * Returns true exactly once per both-down stretch, at
     * the moment the stretch reaches {@link #HOLD_MS}.
     */
    public synchronized boolean press(boolean left, boolean down, long nowMs) {
        if (left) {
            leftDown = down;
        } else {
            rightDown = down;
        }
        if (leftDown && rightDown) {
            if (bothSinceMs < 0) bothSinceMs = nowMs;
            if (!fired && nowMs - bothSinceMs >= HOLD_MS) {
                fired = true;
                return true;
            }
            return false;
        }
        // At least one edge is up: the stretch is over, the
        // timer resets and the detector re-arms.
        bothSinceMs = -1;
        fired = false;
        return false;
    }

    /** Forgets every edge and any stretch in progress. */
    public synchronized void reset() {
        leftDown = false;
        rightDown = false;
        bothSinceMs = -1;
        fired = false;
    }
}

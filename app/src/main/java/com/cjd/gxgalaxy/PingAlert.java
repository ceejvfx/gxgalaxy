package com.cjd.gxgalaxy;

/**
 * Ping degradation alert logic for the overlay (v0.4).
 *
 * The overlay already measures ping on its own thread; this
 * class decides when a bad connection is worth ONE small
 * "Connection unstable" pill, so the alert can never spam:
 *
 *   - A spike is ignored: the rolling ping must stay at or
 *     above the user's threshold for a sustained stretch
 *     (five seconds) before anything shows.
 *   - Once fired, the alert does not fire again for the same
 *     episode, however long the connection stays bad.
 *   - Recovering below the threshold ends the episode and
 *     re-arms the alert, but a cooldown after each firing
 *     still applies: a connection flapping around the
 *     threshold produces at most one pill per cooldown.
 *   - A threshold of zero turns the alert off entirely.
 *   - A rolling value below zero means "no answer at all"
 *     (every recent attempt timed out) and counts as bad.
 *
 * Pure logic, fed with timestamps: desktop-tested (spike,
 * sustained-bad, flapping, recovery, cooldown).
 */
public final class PingAlert {

    public static final int NONE = 0;
    public static final int FIRE = 1;

    /** How long the ping must stay bad before the pill. */
    public static final long SUSTAIN_MS = 5_000;
    /** Minimum gap between two pills. */
    public static final long COOLDOWN_MS = 60_000;

    private final long sustainMs;
    private final long cooldownMs;

    private long badSinceMs = -1;
    private boolean firedThisEpisode;
    private long lastFireMs = Long.MIN_VALUE / 4;

    public PingAlert() {
        this(SUSTAIN_MS, COOLDOWN_MS);
    }

    public PingAlert(long sustainMs, long cooldownMs) {
        this.sustainMs = sustainMs;
        this.cooldownMs = cooldownMs;
    }

    /** Forget everything (new session, threshold changed). */
    public void reset() {
        badSinceMs = -1;
        firedThisEpisode = false;
        lastFireMs = Long.MIN_VALUE / 4;
    }

    /**
     * Feed one rolling ping reading. Returns FIRE exactly
     * once at the moment the alert should appear, NONE
     * otherwise.
     *
     * @param nowMs       current time (any monotonic clock)
     * @param rollingMs   the rolling ping; negative means no
     *                    answer (counts as bad)
     * @param thresholdMs the user's threshold; 0 disables
     */
    public int feed(long nowMs, double rollingMs, int thresholdMs) {
        if (thresholdMs <= 0) {
            badSinceMs = -1;
            firedThisEpisode = false;
            return NONE;
        }
        boolean bad = rollingMs < 0 || rollingMs >= thresholdMs;
        if (!bad) {
            // Recovery: the episode is over, the alert is
            // re-armed (the cooldown clock still runs).
            badSinceMs = -1;
            firedThisEpisode = false;
            return NONE;
        }
        if (badSinceMs < 0) badSinceMs = nowMs;
        if (!firedThisEpisode
                && nowMs - badSinceMs >= sustainMs
                && nowMs - lastFireMs >= cooldownMs) {
            firedThisEpisode = true;
            lastFireMs = nowMs;
            return FIRE;
        }
        return NONE;
    }

    /** True while the current readings form a bad episode. */
    public boolean inEpisode() {
        return badSinceMs >= 0;
    }
}

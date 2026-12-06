package com.cjd.gxgalaxy;

/**
 * The last 30 ping samples for the in-game ping readout.
 *
 * Samples live in a ring buffer: once 30 are held, each new
 * sample replaces the oldest, so every figure describes the
 * recent past, not the whole session. A sample with ms < 0 is
 * a timeout: it is held in the ring as a loss marker (so the
 * loss percentage is over the same window as the averages)
 * but never enters avg / min / max.
 *
 * last() is the most recent successful sample, or -1 when no
 * successful sample is in the window yet. avg() is -1, and
 * min() / max() are -1, when the window holds no successful
 * sample — the caller words that as "no data", never as 0 ms.
 *
 * Pure (no Android classes) so the desktop proof can check it.
 */
public final class PingStats {

    public static final int WINDOW = 30;

    private final long[] samples = new long[WINDOW];
    private final boolean[] timeout = new boolean[WINDOW];
    private int head = 0;   // next slot to write
    private int count = 0;  // samples held, up to WINDOW

    public PingStats() {
    }

    /** Adds one sample; ms < 0 records a timeout. */
    public void add(long ms) {
        samples[head] = ms;
        timeout[head] = ms < 0;
        head = (head + 1) % WINDOW;
        if (count < WINDOW) count++;
    }

    /** How many samples (successes + timeouts) are held. */
    public int count() {
        return count;
    }

    /** The most recent successful latency, or -1 if none. */
    public long last() {
        for (int back = 1; back <= count; back++) {
            int idx = (head - back + WINDOW * 2) % WINDOW;
            if (!timeout[idx]) return samples[idx];
        }
        return -1;
    }

    /** Mean of the successful samples, or -1 if none. */
    public double avg() {
        long sum = 0;
        int ok = 0;
        for (int i = 0; i < count; i++) {
            int idx = slot(i);
            if (!timeout[idx]) {
                sum += samples[idx];
                ok++;
            }
        }
        return ok == 0 ? -1 : sum / (double) ok;
    }

    /** Smallest successful sample, or -1 if none. */
    public long min() {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            int idx = slot(i);
            if (!timeout[idx]) best = Math.min(best, samples[idx]);
        }
        return best == Long.MAX_VALUE ? -1 : best;
    }

    /** Largest successful sample, or -1 if none. */
    public long max() {
        long best = -1;
        for (int i = 0; i < count; i++) {
            int idx = slot(i);
            if (!timeout[idx]) best = Math.max(best, samples[idx]);
        }
        return best;
    }

    /** Timeouts as a percentage of the samples in the window;
     *  0 when no samples are held. */
    public double lossPercent() {
        if (count == 0) return 0;
        int lost = 0;
        for (int i = 0; i < count; i++) {
            if (timeout[slot(i)]) lost++;
        }
        return lost * 100.0 / count;
    }

    /** Ring slot of the i-th oldest held sample. */
    private int slot(int i) {
        int oldest = (head - count + WINDOW * 2) % WINDOW;
        return (oldest + i) % WINDOW;
    }
}

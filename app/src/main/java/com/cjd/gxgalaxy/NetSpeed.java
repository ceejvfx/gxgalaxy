package com.cjd.gxgalaxy;

import java.util.Locale;

/**
 * Network speed maths for the game bar's status pill. Pure
 * logic (no Android calls) so the desktop proof can pin it:
 * the pill samples the phone's cumulative byte counters
 * (TrafficStats) and this class turns two samples into a rate
 * and a rate into the short string the pill shows.
 *
 * The figures are the whole phone's traffic through every
 * interface, measured between the two samples — never an
 * estimate and never a single app's claim.
 */
public final class NetSpeed {

    private NetSpeed() {
    }

    /**
     * Bytes per second between two cumulative-counter samples.
     * Returns -1 when the rate cannot be known: no time passed,
     * or the counter went backwards (reboot, counter reset, or
     * an unsupported counter reported as -1 upstream).
     */
    public static long rateBps(long prevBytes, long prevMs,
                               long nowBytes, long nowMs) {
        if (nowBytes < 0 || prevBytes < 0) return -1;
        long dt = nowMs - prevMs;
        if (dt <= 0) return -1;
        long db = nowBytes - prevBytes;
        if (db < 0) return -1;
        return db * 1000L / dt;
    }

    /**
     * The pill's short form: "0 KB/S" at rest, "512 B/S" under
     * a kilobyte, then one-decimal KB/S, MB/S and GB/S.
     * A negative (unknown) rate reads "0 KB/S" only through
     * {@link #formatOrDash}; format itself clamps to zero.
     */
    public static String format(long bytesPerSec) {
        if (bytesPerSec <= 0) return "0 KB/S";
        if (bytesPerSec < 1024) return bytesPerSec + " B/S";
        double kb = bytesPerSec / 1024.0;
        if (kb < 1024) return String.format(Locale.US, "%.1f KB/S", kb);
        double mb = kb / 1024.0;
        if (mb < 1024) return String.format(Locale.US, "%.1f MB/S", mb);
        return String.format(Locale.US, "%.1f GB/S", mb / 1024.0);
    }

    /** The pill's text for a possibly-unknown rate. */
    public static String formatOrDash(long bytesPerSec) {
        if (bytesPerSec < 0) return "net —";
        return format(bytesPerSec);
    }
}

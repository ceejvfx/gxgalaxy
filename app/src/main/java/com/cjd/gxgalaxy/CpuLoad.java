package com.cjd.gxgalaxy;

/**
 * Whole-device CPU load from /proc/stat (v0.7): parse the
 * aggregate "cpu" line and turn two readings into a busy
 * percentage.
 *
 * The aggregate line is the one starting with "cpu " —
 * with the space. The per-core lines ("cpu0", "cpu1", …)
 * must never be mistaken for it: summing cores by accident
 * would still produce a plausible-looking number, which is
 * exactly the kind of quiet lie Gx Galaxy does not ship.
 *
 * A percentage needs TWO readings: the /proc/stat fields
 * are counters since boot, so a single reading says
 * nothing about the load right now. {@link #loadPercent}
 * returns -1 ("no data") whenever a percentage cannot be
 * computed honestly — missing readings, mismatched shapes,
 * or counters that did not advance.
 *
 * Pure (no Android classes) for the desktop proof.
 */
public final class CpuLoad {

    /** Field indexes in the aggregate line, kernel order. */
    private static final int IDLE = 3;
    private static final int IOWAIT = 4;
    private static final int FIELDS = 8;

    private CpuLoad() {
    }

    /**
     * The first 8 numeric fields of the aggregate line —
     * {user, nice, system, idle, iowait, irq, softirq,
     * steal} — or null when the text holds no parseable
     * aggregate line. Extra trailing fields on the line
     * (guest times on newer kernels) are ignored, and any
     * run of spaces between fields is tolerated.
     */
    public static long[] parseAggregate(String statText) {
        if (statText == null) return null;
        for (String line : statText.split("\n")) {
            String t = line.trim();
            if (!t.startsWith("cpu ")) continue;
            String[] parts = t.split("\\s+");
            // parts[0] is "cpu"; the counters follow.
            if (parts.length < FIELDS + 1) return null;
            long[] out = new long[FIELDS];
            try {
                for (int i = 0; i < FIELDS; i++) {
                    out[i] = Long.parseLong(parts[i + 1]);
                }
            } catch (NumberFormatException bad) {
                return null;
            }
            return out;
        }
        return null;
    }

    /**
     * Busy percentage between two aggregate readings:
     * busy = total − (idle + iowait), over the deltas.
     * -1 when either reading is null, the shapes differ or
     * are short, or the total did not advance (two reads of
     * the same counters carry no information). The result
     * is clamped to 0..100 against counter oddities.
     */
    public static int loadPercent(long[] prev, long[] cur) {
        if (prev == null || cur == null) return -1;
        if (prev.length != cur.length || prev.length < FIELDS) return -1;
        long totalDelta = 0;
        for (int i = 0; i < prev.length; i++) {
            totalDelta += cur[i] - prev[i];
        }
        if (totalDelta <= 0) return -1;
        long idleDelta = (cur[IDLE] - prev[IDLE])
                + (cur[IOWAIT] - prev[IOWAIT]);
        long busyDelta = totalDelta - idleDelta;
        int pct = (int) Math.round(100.0 * busyDelta / totalDelta);
        if (pct < 0) pct = 0;
        if (pct > 100) pct = 100;
        return pct;
    }
}

package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The Career page's arithmetic (v0.11): the last seven days
 * of playtime as seven buckets, per-game totals, and the
 * all-time total — all folded from the session log the app
 * already keeps. A session counts on the local day it
 * STARTED, the same rule as every other playtime figure in
 * the app, so the chart and the Lobby never disagree.
 *
 * Pure logic — the bucketing is testable without a phone.
 */
public final class CareerStats {

    private static final long DAY_MS = 86_400_000L;

    /** One game's all-time total. */
    public static final class GameTotal {
        public final String pkg;
        public final long totalMs;
        public final int sessions;

        GameTotal(String pkg, long totalMs, int sessions) {
            this.pkg = pkg;
            this.totalMs = totalMs;
            this.sessions = sessions;
        }
    }

    private CareerStats() {
    }

    /** The local day index of a timestamp. */
    private static long dayIndex(long ms, long tzOffsetMs) {
        return Math.floorDiv(ms + tzOffsetMs, DAY_MS);
    }

    /**
     * Playtime for each of the last 7 local days, oldest
     * first: index 0 is six days ago, index 6 is today.
     * Sessions starting before the window or after "now"
     * (a clock that jumped) are not counted.
     */
    public static long[] last7Days(List<GameStore.Session> sessions,
                                   long nowMs, long tzOffsetMs) {
        long[] out = new long[7];
        if (sessions == null) return out;
        long today = dayIndex(nowMs, tzOffsetMs);
        for (GameStore.Session s : sessions) {
            if (s == null) continue;
            long d = dayIndex(s.startMs, tzOffsetMs);
            int idx = (int) (d - (today - 6));
            if (idx < 0 || idx >= 7) continue;
            out[idx] += GameStore.durationMs(s);
        }
        return out;
    }

    /** All-time totals per game, biggest first. */
    public static List<GameTotal> perGameTotals(
            List<GameStore.Session> sessions) {
        Map<String, long[]> acc = new LinkedHashMap<>();
        if (sessions != null) {
            for (GameStore.Session s : sessions) {
                if (s == null || s.pkg == null || s.pkg.isEmpty()) {
                    continue;
                }
                long[] a = acc.get(s.pkg);
                if (a == null) {
                    a = new long[2];
                    acc.put(s.pkg, a);
                }
                a[0] += GameStore.durationMs(s);
                a[1]++;
            }
        }
        List<GameTotal> out = new ArrayList<>();
        for (Map.Entry<String, long[]> e : acc.entrySet()) {
            out.add(new GameTotal(e.getKey(), e.getValue()[0],
                    (int) e.getValue()[1]));
        }
        out.sort((a, b) -> Long.compare(b.totalMs, a.totalMs));
        return out;
    }

    /** Compact playtime figure for a chart bar top: "45m",
     *  "1.5h", "—" for nothing. Pure, so the desktop suite
     *  can hold it to account; the chart view delegates. */
    public static String shortFigure(long ms) {
        if (ms <= 0) return "—";
        long min = ms / 60_000L;
        if (min < 60) return Math.max(1, min) + "m";
        double hrs = min / 60.0;
        return hrs >= 10
                ? String.format(java.util.Locale.US, "%.0fh", hrs)
                : String.format(java.util.Locale.US, "%.1fh", hrs);
    }

    /** All-time playtime across every game. */
    public static long totalAll(List<GameStore.Session> sessions) {
        long total = 0;
        if (sessions != null) {
            for (GameStore.Session s : sessions) {
                if (s != null) total += GameStore.durationMs(s);
            }
        }
        return total;
    }
}

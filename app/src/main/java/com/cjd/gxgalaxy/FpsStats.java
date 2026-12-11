package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Summary figures over the FPS samples recorded during a
 * session (v0.7): the average, the "1% low" and the peak,
 * plus the CSV export of the raw series.
 *
 * Honesty rules, the same as everywhere else in Gx Galaxy:
 * a sample of 0 (or less) is a reading that never landed,
 * not a frame rate, so it never enters any figure — and
 * when no real sample exists at all, every figure reads
 * -1 ("no data"), never a dressed-up 0.
 *
 * The low figure follows the PC-benchmark "1% low"
 * convention: sort the real samples, average the lowest
 * percent of them. It answers "how bad did the worst
 * moments feel", which the plain average hides.
 *
 * Pure (no Android classes) for the desktop proof.
 */
public final class FpsStats {

    private FpsStats() {
    }

    /** The positive samples only, in their original order. */
    private static List<Integer> positive(List<Integer> samples) {
        List<Integer> out = new ArrayList<>();
        if (samples == null) return out;
        for (Integer s : samples) {
            if (s != null && s > 0) out.add(s);
        }
        return out;
    }

    /** Mean of the positive samples, or -1 when there are none. */
    public static double average(List<Integer> samples) {
        List<Integer> pos = positive(samples);
        if (pos.isEmpty()) return -1;
        long sum = 0;
        for (int s : pos) sum += s;
        return (double) sum / pos.size();
    }

    /**
     * The "percent low": the mean of the lowest
     * ceil(percent% of count) positive samples (at least
     * one), rounded to the nearest int; -1 when there are
     * no positive samples. percent is clamped to 1..50 —
     * a "low" over more than half the series would just be
     * the average wearing a costume.
     */
    public static int lowPercent(List<Integer> samples, int percent) {
        List<Integer> pos = positive(samples);
        if (pos.isEmpty()) return -1;
        int pct = percent;
        if (pct < 1) pct = 1;
        if (pct > 50) pct = 50;
        Collections.sort(pos);
        int take = (int) Math.ceil(pos.size() * pct / 100.0);
        if (take < 1) take = 1;
        if (take > pos.size()) take = pos.size();
        long sum = 0;
        for (int i = 0; i < take; i++) sum += pos.get(i);
        return (int) Math.round((double) sum / take);
    }

    /** The highest positive sample, or -1 when there are none. */
    public static int max(List<Integer> samples) {
        int best = -1;
        if (samples == null) return best;
        for (Integer s : samples) {
            if (s != null && s > 0 && s > best) best = s;
        }
        return best;
    }

    /** The lowest positive sample, or -1 when there are none. */
    public static int min(List<Integer> samples) {
        int best = -1;
        if (samples == null) return best;
        for (Integer s : samples) {
            if (s != null && s > 0 && (best < 0 || s < best)) best = s;
        }
        return best;
    }

    /**
     * The stutter count: how often the frame rate fell off a
     * cliff between one recorded point and the next — a drop
     * of MORE than 20% against the previous point (a drop of
     * exactly 20% does not count). Pairs where either side is
     * not a real reading (0 or less, a gap in the data) are
     * skipped: a missing reading is not a stutter. The
     * comparison is exact integer arithmetic — cur &lt;
     * prev × 0.8 is 5·cur &lt; 4·prev — so the boundary never
     * wobbles with float rounding.
     */
    public static int stutters(List<Integer> samples) {
        if (samples == null) return 0;
        int count = 0;
        int prev = -1;
        for (Integer s : samples) {
            int cur = s == null ? -1 : s;
            if (prev > 0 && cur > 0 && 5L * cur < 4L * prev) count++;
            prev = cur;
        }
        return count;
    }

    /**
     * The raw series as CSV, for sharing a session's FPS
     * history out of the app. Shape:
     *
     *   pkg,start_ms,interval_ms
     *   &lt;pkg&gt;,&lt;startMs&gt;,&lt;intervalMs&gt;
     *   elapsed_s,fps
     *   0,&lt;sample 0&gt;
     *   ...
     *
     * One row per sample, elapsed seconds being the sample's
     * index times the sampling interval. The text ends with
     * a trailing newline, as CSV files are expected to.
     */
    public static String csv(String pkg, long startMs,
                             List<Integer> samples, int intervalMs) {
        StringBuilder sb = new StringBuilder();
        sb.append("pkg,start_ms,interval_ms\n");
        sb.append(pkg == null ? "" : pkg).append(',')
                .append(startMs).append(',')
                .append(intervalMs).append('\n');
        sb.append("elapsed_s,fps\n");
        if (samples != null) {
            for (int i = 0; i < samples.size(); i++) {
                Integer s = samples.get(i);
                sb.append((long) i * intervalMs / 1000).append(',')
                        .append(s == null ? 0 : s).append('\n');
            }
        }
        return sb.toString();
    }
}

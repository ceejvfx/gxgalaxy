package com.cjd.gxgalaxy;

import java.io.BufferedReader;
import java.io.FileReader;

/**
 * The Android side of the CPU-load reading (v0.7): reads
 * /proc/stat — a world-readable kernel file on the phones
 * this runs on — and turns two snapshots into a load percent
 * through the pure {@link CpuLoad} math.
 *
 * Honesty rules, the family pattern:
 *   - a load percent needs TWO snapshots; the first sample
 *     after a reset answers -1 ("no reading yet"), never a
 *     made-up number;
 *   - where /proc/stat cannot be read (some ROMs restrict
 *     it), sample() answers -1 and every surface that would
 *     show the figure shows "—" or leaves the slot out;
 *   - the figure is the whole device's CPU load, and the UI
 *     labels it exactly that — never the game's own load.
 *
 * One shared snapshot pair lives here statically: the
 * overlay's chips ticker and the Lobby gauge both sample
 * through it, so consecutive samples are always a real
 * interval apart, whoever asks.
 */
final class CpuMeter {

    private static long[] lastSnapshot;
    private static int lastLoad = -1;

    private CpuMeter() {
    }

    /** Reads the aggregate counters, or null when the file
     *  cannot be read or parsed on this phone. */
    static long[] readAggregate() {
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader("/proc/stat"));
            StringBuilder sb = new StringBuilder();
            String line;
            // The aggregate line is the first one; read a
            // few lines at most so a surprise file layout
            // can never make this expensive.
            for (int i = 0; i < 8 && (line = br.readLine()) != null; i++) {
                sb.append(line).append('\n');
                if (line.startsWith("cpu ")) break;
            }
            return CpuLoad.parseAggregate(sb.toString());
        } catch (Throwable unreadable) {
            return null;
        } finally {
            if (br != null) {
                try {
                    br.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * Takes a fresh snapshot and returns the load percent
     * since the previous sample() call — or -1 when there is
     * no previous snapshot yet, or the counters cannot be
     * read. Callers space their calls (the chips cadence, a
     * Lobby refresh a second later), so the interval is
     * always meaningful.
     */
    static synchronized int sample() {
        long[] now = readAggregate();
        if (now == null) {
            lastSnapshot = null;
            lastLoad = -1;
            return -1;
        }
        int pct = CpuLoad.loadPercent(lastSnapshot, now);
        lastSnapshot = now;
        if (pct >= 0) lastLoad = pct;
        return pct;
    }

    /** The most recent computed load, without taking a new
     *  snapshot; -1 when none has been computed yet. */
    static synchronized int lastLoad() {
        return lastLoad;
    }

    /** Forget the snapshot pair (a new session starts clean). */
    static synchronized void reset() {
        lastSnapshot = null;
        lastLoad = -1;
    }
}

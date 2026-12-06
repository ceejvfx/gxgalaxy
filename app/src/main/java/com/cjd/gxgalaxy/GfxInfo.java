package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the PROFILEDATA section of `dumpsys gfxinfo <pkg>
 * framestats` — the per-frame timestamps Android itself
 * recorded for the game's recent frames.
 *
 * After the "---PROFILEDATA---" marker, each CSV row is one
 * frame with these columns:
 *
 *   0 Flags                    8 DrawStart
 *   1 IntendedVsync            9 SyncQueued
 *   2 Vsync                   10 SyncStart
 *   3 OldestInputEvent        11 IssueDrawCommandsStart
 *   4 NewestInputEvent        12 SwapBuffers
 *   5 HandleInputStart        13 FrameCompleted
 *   6 AnimationStart          14 DequeueBufferDuration
 *   7 PerformTraversalsStart  15 QueueBufferDuration
 *
 * A frame's duration is FrameCompleted - IntendedVsync, in
 * nanoseconds. Rows whose FrameCompleted is 0 never finished
 * (missed / intended-only rows) and are skipped, as the
 * platform docs suggest. The FPS figure is frames over span:
 * the count of finished frames divided by the time from the
 * first frame's IntendedVsync to the last frame's
 * FrameCompleted. A frame counts as jank when its duration
 * exceeds 34 ms — roughly two missed 60 Hz frames.
 *
 * Pure (no Android classes) so the desktop proof can check it
 * against fabricated framestats text.
 */
public final class GfxInfo {

    /** One frame longer than this (ns) counts as jank. */
    public static final long JANK_THRESHOLD_NS = 34_000_000L;

    private static final int COL_INTENDED_VSYNC = 1;
    private static final int COL_FRAME_COMPLETED = 13;
    private static final int MIN_COLUMNS = COL_FRAME_COMPLETED + 1;

    private GfxInfo() {
    }

    public static final class Result {
        /** True when at least two finished frames were read. */
        public final boolean hasData;
        /** Finished frames over the first-to-last span. */
        public final double avgFps;
        /** How many finished frames were read. */
        public final int frameCount;
        /** Frames whose duration exceeded 34 ms. */
        public final int jankCount;
        /** Mean frame duration in ms; 0 when hasData is false. */
        public final double avgFrameMs;

        Result(boolean hasData, double avgFps, int frameCount,
               int jankCount, double avgFrameMs) {
            this.hasData = hasData;
            this.avgFps = avgFps;
            this.frameCount = frameCount;
            this.jankCount = jankCount;
            this.avgFrameMs = avgFrameMs;
        }
    }

    private static final Result NO_DATA = new Result(false, 0, 0, 0, 0);

    /** Parses framestats text. Null, empty, garbage, a dump
     *  with no PROFILEDATA section, or one with fewer than two
     *  finished frames all read as hasData=false — never as a
     *  made-up FPS figure. */
    public static Result parse(String text) {
        if (text == null || text.isEmpty()) return NO_DATA;

        boolean inProfile = false;
        List<Long> intended = new ArrayList<>();
        List<Long> completed = new ArrayList<>();
        for (String rawLine : text.split("\n")) {
            String line = rawLine.trim();
            if (!inProfile) {
                if (line.contains("---PROFILEDATA---")) inProfile = true;
                continue;
            }
            // The section ends at the next ---...--- marker.
            if (line.startsWith("---") && line.endsWith("---")) break;
            if (line.isEmpty()) continue;
            String[] cols = line.split(",");
            if (cols.length < MIN_COLUMNS) continue;
            long intendedVsync;
            long frameCompleted;
            try {
                intendedVsync = Long.parseLong(cols[COL_INTENDED_VSYNC].trim());
                frameCompleted = Long.parseLong(cols[COL_FRAME_COMPLETED].trim());
            } catch (NumberFormatException ignored) {
                // The column-header row and any other
                // non-numeric line are not frames.
                continue;
            }
            if (frameCompleted == 0) continue;
            if (frameCompleted < intendedVsync) continue;
            intended.add(intendedVsync);
            completed.add(frameCompleted);
        }

        int frames = completed.size();
        if (frames < 2) return NO_DATA;

        long spanNs = completed.get(frames - 1) - intended.get(0);
        if (spanNs <= 0) return NO_DATA;

        int jank = 0;
        long totalDurationNs = 0;
        for (int i = 0; i < frames; i++) {
            long duration = completed.get(i) - intended.get(i);
            totalDurationNs += duration;
            if (duration > JANK_THRESHOLD_NS) jank++;
        }
        double avgFps = frames * 1_000_000_000.0 / spanNs;
        double avgFrameMs = (totalDurationNs / (double) frames) / 1_000_000.0;
        return new Result(true, avgFps, frames, jank, avgFrameMs);
    }
}

package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The launch sequence's script (v0.11): when BOOST &amp; PLAY
 * runs, the console launch theatre shows each real step as
 * it completes — the mode going on, the preload's outcome,
 * the background clean-up, Game Focus, a forced refresh
 * rate — and finishes with the measured result line.
 *
 * This class builds that script from the boost's REAL
 * outcomes. The honesty rules live here, where they can be
 * tested: a step appears only when the thing it names
 * actually ran (a forced refresh line needs a pick AND a
 * live helper, the Focus line needs the profile's Focus on),
 * the clean-up line reports the strongest thing that truly
 * happened (helper force-stops, else stop requests, else
 * "already clear"), and the result line formats the freed
 * figure the boost measured — never a rounder, bigger one.
 *
 * Pure logic.
 */
public final class LaunchSteps {

    /** One line of the sequence: a short headline and the
     *  detail that proves it. */
    public static final class Step {
        public final String title;
        public final String detail;

        public Step(String title, String detail) {
            this.title = title == null ? "" : title;
            this.detail = detail == null ? "" : detail;
        }
    }

    private LaunchSteps() {
    }

    /**
     * Builds the step list in play order.
     *
     * @param modeName     the profile's performance-mode name
     *                     ("Balance", "Performance", …); null
     *                     or empty drops the mode step
     * @param preloadLine  the preload's honest outcome line,
     *                     or null when preload did not run
     * @param forceStopped apps the helper force-stopped
     * @param stopRequests background stop requests the boost
     *                     made (the standard clean)
     * @param gameFocusOn  the profile's Game Focus is on (the
     *                     watcher applies it as the session
     *                     starts — DND + held alerts)
     * @param refreshHz    the per-game refresh pick, or 0
     * @param helperLive   a shell helper is live (a refresh
     *                     pick can only be applied by one)
     */
    public static List<Step> build(String modeName,
                                   String preloadLine,
                                   int forceStopped,
                                   int stopRequests,
                                   boolean gameFocusOn,
                                   int refreshHz,
                                   boolean helperLive) {
        List<Step> out = new ArrayList<>();
        if (modeName != null && !modeName.isEmpty()) {
            out.add(new Step(modeName + " mode on",
                    "the profile for this game"));
        }
        if (preloadLine != null && !preloadLine.isEmpty()) {
            out.add(new Step("Game warmed up", preloadLine));
        }
        if (forceStopped > 0) {
            out.add(new Step("Background apps force-stopped",
                    forceStopped + (forceStopped == 1
                            ? " app closed by the helper"
                            : " apps closed by the helper")));
        } else if (stopRequests > 0) {
            out.add(new Step("Background apps quieted",
                    stopRequests + (stopRequests == 1
                            ? " stop request sent"
                            : " stop requests sent")));
        } else {
            out.add(new Step("Background already clear",
                    "nothing needed closing"));
        }
        if (gameFocusOn) {
            out.add(new Step("Game Focus on",
                    "Do Not Disturb on, popup alerts held back"));
        }
        if (refreshHz > 0 && helperLive) {
            out.add(new Step("Refresh rate locked",
                    refreshHz + " Hz for this session"));
        }
        return out;
    }

    /** The finishing line: the freed figure the boost
     *  measured, in the family's byte format — or the plain
     *  truth when nothing could be freed. */
    public static String resultLine(long freedBytes) {
        if (freedBytes > 0) {
            return formatBytes(freedBytes)
                    + " of memory cleared. Your phone is ready.";
        }
        return "Memory was already clear. Your phone is ready.";
    }

    /** The theatre's percentage: completed steps over the
     *  whole script. An empty script is trivially done. */
    public static int percent(int completedSteps, int totalSteps) {
        if (totalSteps <= 0) return 100;
        int c = Math.max(0, Math.min(completedSteps, totalSteps));
        return c * 100 / totalSteps;
    }

    /** The family's byte format (the same shape as
     *  Friendly.formatBytes, kept here so this class stays
     *  free of Android-side helpers): bytes, then KB/MB/GB
     *  with one decimal once the value reaches 10. */
    public static String formatBytes(long bytes) {
        if (bytes < 0) return "—";
        if (bytes < 1024) return bytes + " B";
        double kb = bytes / 1024.0;
        if (kb < 1024) return trim(kb) + " KB";
        double mb = kb / 1024.0;
        if (mb < 1024) return trim(mb) + " MB";
        return trim(mb / 1024.0) + " GB";
    }

    private static String trim(double v) {
        return v >= 100
                ? String.format(Locale.US, "%.0f", v)
                : String.format(Locale.US, "%.1f", v);
    }
}

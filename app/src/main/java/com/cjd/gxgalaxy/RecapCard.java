package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The session recap (Wave 4): the lines of a session's
 * recap card, built from the session record alone — the
 * same figures the FPS Results page shows (Wave 1), in
 * the same words, plus the boost outcome and the day's
 * total. Pure: the watcher composes the notification from
 * these lines, MainActivity renders them as a card and
 * draws the shareable image from them.
 *
 * Honesty rule, same as everywhere in this app: a figure
 * the session did not measure is simply not a line. A
 * session with no FPS series gets no FPS lines; a session
 * with no parade gets no boost line. Nothing is estimated
 * or invented to fill the card out.
 */
public final class RecapCard {

    private RecapCard() {
    }

    /** "42 min", "1 h", "1 h 5 min" — the recap's duration
     *  wording (the app's other duration text lives in the
     *  UI layer; this one is shared by the notification,
     *  the card and the share text). */
    public static String durationText(long ms) {
        long min = Math.max(0, ms) / 60_000L;
        if (min < 60) return min + " min";
        long h = min / 60;
        long m = min % 60;
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    /**
     * The recap lines for one session, in display order.
     * {@code todayTotalMs} is the game's total play time
     * today INCLUDING this session (0 hides the line).
     */
    public static List<String> lines(GameStore.Session s,
                                     long todayTotalMs) {
        List<String> out = new ArrayList<>();
        if (s == null) return out;
        out.add("Played for " + durationText(GameStore.durationMs(s)));
        if (s.fpsSamples != null && !s.fpsSamples.isEmpty()
                && FpsStats.average(s.fpsSamples) >= 0) {
            out.add(String.format(Locale.US,
                    "Average %.1f FPS · peak %d · lowest %d",
                    FpsStats.average(s.fpsSamples),
                    FpsStats.max(s.fpsSamples),
                    FpsStats.min(s.fpsSamples)));
            out.add(String.format(Locale.US,
                    "1%% low %d FPS · 5%% low %d FPS",
                    FpsStats.lowPercent(s.fpsSamples, 1),
                    FpsStats.lowPercent(s.fpsSamples, 5)));
            out.add("Stutters: " + FpsStats.stutters(s.fpsSamples));
        }
        if (s.maxTempC >= 0) {
            out.add(String.format(Locale.US,
                    "Peak battery temperature: %.1f °C", s.maxTempC));
        }
        if (s.avgPowerW >= 0) {
            out.add(String.format(Locale.US,
                    "Average power draw: about %.1f W", s.avgPowerW));
        }
        if (s.batteryStartPct >= 0 && s.batteryEndPct >= 0) {
            int used = s.batteryStartPct - s.batteryEndPct;
            if (used >= 0) out.add("Battery used: " + used + "%");
        }
        if (s.forceStopped >= 0) {
            out.add(ParadeLogic.resultLine(s.forceStopped,
                    Math.max(0, s.forceSkipped)));
        }
        if (todayTotalMs > GameStore.durationMs(s)) {
            out.add("Total in this game today: "
                    + durationText(todayTotalMs));
        }
        if (s.note != null && !s.note.isEmpty()) {
            out.add(s.note);
        }
        return out;
    }

    /** The recap as one shareable text block. */
    public static String shareText(String label,
                                   GameStore.Session s,
                                   long todayTotalMs) {
        StringBuilder sb = new StringBuilder();
        sb.append("Gx Galaxy — ").append(label == null ? "" : label);
        for (String line : lines(s, todayTotalMs)) {
            sb.append('\n').append(line);
        }
        return sb.toString();
    }
}

package com.cjd.gxgalaxy;

/**
 * Session time reminders (Wave 4): while a session runs,
 * a small pill (and the companion, when she is on) speaks
 * up at the interval the player picked for that game —
 * "You've been playing for 45 minutes." Separate from the
 * daily limit: a reminder never blocks anything, it just
 * says the time out loud.
 *
 * Carl excluded session time reminders from the v0.4 build
 * list; Wave 4 is the fresh yes. The pick is per game, off
 * by default, in minutes.
 *
 * Pure: given the session start, the interval and the
 * current time, this decides how many reminders are due
 * and words the next one.
 */
public final class ReminderSchedule {

    /** The intervals the game page offers, minutes.
     *  0 = off. */
    public static final int[] OPTIONS_MIN = {0, 15, 30, 45, 60, 90, 120};

    private ReminderSchedule() {
    }

    /** A stored value that is not one of the offered
     *  intervals reads as off — a corrupt pick must not
     *  turn into a reminder storm. */
    public static int clampEveryMin(int everyMin) {
        for (int o : OPTIONS_MIN) {
            if (o == everyMin) return o;
        }
        return 0;
    }

    public static String optionName(int everyMin) {
        int v = clampEveryMin(everyMin);
        if (v == 0) return "Off";
        return "Every " + v + " min";
    }

    /** The next pick after {@code everyMin} when the user
     *  taps through the options in order, wrapping from the
     *  longest interval back to Off. */
    public static int nextOption(int everyMin) {
        int cur = clampEveryMin(everyMin);
        for (int i = 0; i < OPTIONS_MIN.length; i++) {
            if (OPTIONS_MIN[i] == cur) {
                return OPTIONS_MIN[(i + 1) % OPTIONS_MIN.length];
            }
        }
        return 0;
    }

    /**
     * How many reminders should have fired by now in a
     * session that started at startMs with an interval of
     * everyMin minutes: one at each whole interval crossed.
     * 0 when reminders are off or the session has not
     * reached the first interval yet.
     */
    public static int dueCount(long startMs, int everyMin, long nowMs) {
        int v = clampEveryMin(everyMin);
        if (v <= 0 || startMs <= 0 || nowMs <= startMs) return 0;
        long interval = v * 60_000L;
        return (int) ((nowMs - startMs) / interval);
    }

    /** The pill/companion words for the n-th reminder
     *  (1-based): how long the session has been running. */
    public static String line(int everyMin, int n) {
        int v = clampEveryMin(everyMin);
        if (v <= 0 || n < 1) return "";
        long playedMin = (long) v * n;
        return "You've been playing for "
                + RecapCard.durationText(playedMin * 60_000L) + ".";
    }
}

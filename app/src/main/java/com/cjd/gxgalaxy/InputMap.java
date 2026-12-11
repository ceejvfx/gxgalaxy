package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.List;

/**
 * The input-mapping family (Wave 4): on-screen trigger
 * buttons that fire taps and macros, and the framework-tier
 * tap injection that runs through the shell helper
 * (`input tap` / `input swipe` / `input keyevent` — the
 * platform's own input tool, driven by {@link PrivCommands}).
 *
 * Two tiers exist in the reference study and only one ships
 * here, in the open:
 *   - Framework injection (this class): taps the helper
 *     sends through Android's input manager. Single-pointer,
 *     one command per tap — real, but coarser than a native
 *     merged stream.
 *   - Native evdev slot leasing (NOT shipped): the reference
 *     app's native writers open the touchscreen's /dev/input
 *     node and lease free multi-touch slots so injected
 *     fingers merge with real ones. That needs a native
 *     input pipeline Gx Galaxy's Java toolchain does not
 *     build, and the Access matrix says so instead of
 *     faking it.
 *
 * Without a helper, the same triggers fire through the
 * accessibility service's gestures — the path macros have
 * always used.
 *
 * Everything here is pure: the trigger model lives in
 * {@link GameStore.Trigger}; this class carries the action
 * vocabulary, the clamping, the shell playback step list
 * and the rapid-fire timing.
 */
public final class InputMap {

    /** Fire a single tap at the trigger's stored point. */
    public static final int ACTION_TAP_POINT = 0;
    /** Play this game's recorded macro. */
    public static final int ACTION_MACRO = 1;
    /** Rapid-fire taps at the stored point while held. */
    public static final int ACTION_RAPID = 2;
    public static final int ACTION_COUNT = 3;

    public static final String[] ACTION_NAMES = {
            "Tap a point", "Play the macro", "Rapid fire"};

    /** Rapid fire is capped at 20 taps a second — the same
     *  ceiling the reference app's shoulder triggers use,
     *  and fast enough that the shell's per-command cost is
     *  the honest limit anyway. */
    public static final int MAX_RAPID_PER_SEC = 20;

    private InputMap() {
    }

    public static int clampAction(int action) {
        return action < 0 || action >= ACTION_COUNT
                ? ACTION_TAP_POINT : action;
    }

    public static String actionName(int action) {
        return ACTION_NAMES[clampAction(action)];
    }

    public static int clampRapid(int perSec) {
        if (perSec < 1) return 1;
        if (perSec > MAX_RAPID_PER_SEC) return MAX_RAPID_PER_SEC;
        return perSec;
    }

    /** Milliseconds between rapid-fire taps at a rate. */
    public static long rapidIntervalMs(int perSec) {
        return 1000L / clampRapid(perSec);
    }

    /**
     * One step of a shell playback: wait delayMs, then run
     * command (a PrivCommands line). A null command means
     * the step could not be built (a point outside the
     * screen) and is skipped by the player.
     */
    public static final class Step {
        public final long delayMs;
        public final String command;

        public Step(long delayMs, String command) {
            this.delayMs = delayMs;
            this.command = command;
        }
    }

    /**
     * The shell playback plan for a macro: the macro's own
     * loop count and interval, expanded into steps — each
     * point becomes one `input tap` at its stored position,
     * preceded by its recorded delay; loops repeat the
     * sequence with the loop interval before each repeat.
     * Points are screen pixels, exactly as recorded; a point
     * with negative coordinates builds no command.
     */
    public static List<Step> shellSteps(GameStore.Macro macro) {
        List<Step> out = new ArrayList<>();
        if (macro == null || macro.points.isEmpty()) return out;
        int loops = macro.loopCount < 1 ? 1 : macro.loopCount;
        if (loops > 20) loops = 20;
        for (int loop = 0; loop < loops; loop++) {
            for (int i = 0; i < macro.points.size(); i++) {
                GameStore.Point p = macro.points.get(i);
                long delay = p.delayMsBefore < 0 ? 0 : p.delayMsBefore;
                if (loop > 0 && i == 0) {
                    delay += macro.intervalMs < 0 ? 0 : macro.intervalMs;
                }
                String cmd = (p.x < 0 || p.y < 0)
                        ? null : PrivCommands.inputTap(p.x, p.y);
                out.add(new Step(delay, cmd));
            }
        }
        return out;
    }

    /** The total wall-clock a shell playback plan takes
     *  (the sum of its delays; the taps themselves are
     *  treated as instant — close enough for a progress
     *  note, and the player reports the plan, not a promise). */
    public static long shellStepsDurationMs(List<Step> steps) {
        long total = 0;
        if (steps != null) {
            for (Step s : steps) total += s.delayMs;
        }
        return total;
    }

    /** How many of a plan's steps actually carry a command. */
    public static int shellStepsRunnable(List<Step> steps) {
        int n = 0;
        if (steps != null) {
            for (Step s : steps) if (s.command != null) n++;
        }
        return n;
    }
}

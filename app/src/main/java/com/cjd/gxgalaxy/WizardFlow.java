package com.cjd.gxgalaxy;

/**
 * The setup wizard's shape (v0.11): the first-run flow that
 * turns Gx Galaxy from an installed app into the player's own
 * console — welcome, honest notes, a player profile, access,
 * permissions, the glass choice, the panel style, the screen
 * mode, and the all-set summary.
 *
 * This class is only the catalogue and the step machine:
 * which steps exist, their titles, and how moving between
 * them works. The Android side renders each step. Two rules
 * the machine enforces by construction: the wizard can be
 * skipped from ANY step (it never traps the player), and a
 * step index from storage always clamps back into range, so
 * a resumed wizard can never land outside the flow.
 *
 * Pure logic — the step machine is testable without a phone.
 */
public final class WizardFlow {

    public static final int WELCOME = 0;
    public static final int BEFORE = 1;
    public static final int PROFILE = 2;
    public static final int ACCESS = 3;
    public static final int PERMISSIONS = 4;
    public static final int GLASS = 5;
    public static final int PANEL = 6;
    public static final int SCREEN_MODE = 7;
    public static final int DONE = 8;
    public static final int COUNT = 9;

    public static final String[] TITLES = {
            "Welcome",
            "Before you start",
            "Your player profile",
            "Connect access",
            "Permissions",
            "Glass effect",
            "In-game panel",
            "Screen mode",
            "You're all set",
    };

    /** One line under each title — what the step is for. */
    public static final String[] SUBTITLES = {
            "Your next session starts here. Setup takes about "
                    + "a minute, and every step can be changed "
                    + "later in Settings.",
            "A few honest notes before anything is switched "
                    + "on — no surprises later.",
            "An offline name and face for your console. It "
                    + "never leaves this phone.",
            "How Gx Galaxy reaches the deep tools — pick the "
                    + "way in that fits this phone.",
            "Each access unlocks something named beside it. "
                    + "Grant what you want; skip the rest.",
            "Frosted panels, or solid ones. Your phone, your "
                    + "call — the trade-off is written out.",
            "The panel that rides over your games. Pick the "
                    + "look that feels like yours.",
            "How the Lobby arranges itself. Console is the "
                    + "full flagship layout.",
            "Everything is ready. Your console, your rules — "
                    + "see you in game.",
    };

    private WizardFlow() {
    }

    public static int clamp(int step) {
        return step < 0 || step >= COUNT ? WELCOME : step;
    }

    public static String title(int step) {
        return TITLES[clamp(step)];
    }

    public static String subtitle(int step) {
        return SUBTITLES[clamp(step)];
    }

    /** Next step, never past the last one. */
    public static int next(int step) {
        int s = clamp(step);
        return s >= DONE ? DONE : s + 1;
    }

    /** Previous step, never before the first one. */
    public static int prev(int step) {
        int s = clamp(step);
        return s <= WELCOME ? WELCOME : s - 1;
    }

    public static boolean isFirst(int step) {
        return clamp(step) == WELCOME;
    }

    public static boolean isLast(int step) {
        return clamp(step) == DONE;
    }

    /** "Step 3 of 9" for the wizard's header. */
    public static String progressText(int step) {
        return "Step " + (clamp(step) + 1) + " of " + COUNT;
    }

    /** Progress as a fraction for the dots row: the current
     *  step counts as reached, so the first step reads 1/9. */
    public static float progressFraction(int step) {
        return (clamp(step) + 1) / (float) COUNT;
    }

    /** The forward button's label for a step: "Start" on
     *  the last step, "Next" everywhere else. */
    public static String forwardLabel(int step) {
        return isLast(step) ? "Start playing" : "Next";
    }
}

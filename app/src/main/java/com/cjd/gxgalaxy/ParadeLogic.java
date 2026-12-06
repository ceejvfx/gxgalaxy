package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The pure decisions of the Performance force-stop parade,
 * kept free of Android classes so the desktop proof can check
 * them. The approach is the family's proven No root mode
 * (K-Task ZJ): Gx Galaxy cannot stop apps directly without a
 * shell helper, so the accessibility helper does what the user
 * would do by hand — open each app's App Info page and tap
 * Force stop, one app at a time.
 *
 * Three pieces live here:
 *
 *   - the button-label matching (OEMs spell and case the
 *     labels differently, so matching is case-insensitive on
 *     the whole label, never on coordinates),
 *   - the per-app {@link Machine}: what to do with what the
 *     App Info page is showing right now,
 *   - the target selection: which recent apps may be stopped
 *     and which are protected, no matter what.
 */
public final class ParadeLogic {

    private ParadeLogic() {
    }

    // ------------------------------------------------------------------
    // Button labels
    // ------------------------------------------------------------------

    /**
     * Normalizes a visible label for comparison: trimmed,
     * lower-cased, runs of whitespace folded to one space, and a
     * trailing "." or "…" dropped (some pages render the button
     * as "Force stop…").
     */
    public static String normalize(String s) {
        if (s == null) return "";
        String t = s.trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        while (t.endsWith(".") || t.endsWith("…")) {
            t = t.substring(0, t.length() - 1).trim();
        }
        return t;
    }

    /** The Force stop button on an app's App Info page, in any
     *  of its casings ("Force stop", "FORCE STOP", "Force Stop"). */
    public static boolean isForceStopLabel(String s) {
        return normalize(s).equals("force stop");
    }

    /** The button that confirms the Force stop question. Stock
     *  Android says "Force stop", some phones say "OK" or "Stop". */
    public static boolean isConfirmLabel(String s) {
        String t = normalize(s);
        return t.equals("ok") || t.equals("force stop") || t.equals("stop");
    }

    // ------------------------------------------------------------------
    // Target selection
    // ------------------------------------------------------------------

    /**
     * System essentials that are never parade targets, whatever
     * the recent-apps list says: the Android system itself,
     * System UI, the phone / telecom stack, the dialers and
     * Settings. The game, Gx Galaxy itself, the launcher and
     * the active keyboard are excluded separately by
     * {@link #selectTargets} because they vary per phone.
     */
    public static final Set<String> SYSTEM_BLOCKLIST = new HashSet<>();

    static {
        SYSTEM_BLOCKLIST.add("android");
        SYSTEM_BLOCKLIST.add("com.android.systemui");
        SYSTEM_BLOCKLIST.add("com.android.phone");
        SYSTEM_BLOCKLIST.add("com.android.server.telecom");
        SYSTEM_BLOCKLIST.add("com.android.incallui");
        SYSTEM_BLOCKLIST.add("com.samsung.android.incallui");
        SYSTEM_BLOCKLIST.add("com.android.dialer");
        SYSTEM_BLOCKLIST.add("com.google.android.dialer");
        SYSTEM_BLOCKLIST.add("com.android.settings");
    }

    /** The outcome of filtering one candidate list. */
    public static final class Selection {
        /** Apps the parade may stop, in candidate order. */
        public final List<String> targets;
        /** Candidates excluded because they are protected: the
         *  game, Gx Galaxy, the launcher, the keyboard, the
         *  Safe list, or the system blocklist. */
        public final int skippedProtected;

        Selection(List<String> targets, int skippedProtected) {
            this.targets = targets;
            this.skippedProtected = skippedProtected;
        }
    }

    /**
     * Filters recent/background candidates into parade targets.
     * Always excluded: the game being played, Gx Galaxy itself,
     * the current launcher, the active keyboard (IME), every
     * Safe list package, and the system blocklist. Duplicates
     * collapse to one target; blank entries are dropped without
     * counting as protected.
     */
    public static Selection selectTargets(List<String> candidates,
                                          String gamePkg, String ownPkg,
                                          String launcherPkg, String imePkg,
                                          Collection<String> safeApps) {
        List<String> targets = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        int skipped = 0;
        if (candidates == null) return new Selection(targets, 0);
        for (String pkg : candidates) {
            if (pkg == null || pkg.isEmpty()) continue;
            if (!seen.add(pkg)) continue;
            if (pkg.equals(gamePkg) || pkg.equals(ownPkg)
                    || pkg.equals(launcherPkg) || pkg.equals(imePkg)
                    || SYSTEM_BLOCKLIST.contains(pkg)
                    || (safeApps != null && safeApps.contains(pkg))) {
                skipped++;
                continue;
            }
            targets.add(pkg);
        }
        return new Selection(targets, skipped);
    }

    /** The honest one-line parade result. */
    public static String resultLine(int stopped, int skippedProtected) {
        return "Force-stopped " + stopped + (stopped == 1 ? " app" : " apps")
                + ", " + skippedProtected + " skipped (protected)";
    }

    // ------------------------------------------------------------------
    // One app's outcome
    // ------------------------------------------------------------------

    public enum Result {
        /** Force stop was tapped and confirmed. */
        STOPPED,
        /** The Force stop button was already greyed out — the
         *  app was not running. Counts as stopped. */
        ALREADY_STOPPED,
        /** The App Info page never appeared at all. */
        PAGE_DID_NOT_OPEN,
        /** An App Info page appeared, but no Force stop button
         *  could be found on it. */
        BUTTON_NOT_FOUND,
        /** Force stop was tapped, but the confirmation question
         *  never appeared (and the button never greyed out). */
        CONFIRM_NOT_FOUND
    }

    /** What the helper should do next, decided by the Machine. */
    public enum Action {
        WAIT,
        TAP_FORCE_STOP,
        TAP_CONFIRM,
        APP_STOPPED,
        APP_ALREADY_STOPPED,
        APP_FAILED
    }

    // ------------------------------------------------------------------
    // The per-app state machine
    // ------------------------------------------------------------------

    /**
     * One app's trip through its App Info page. The helper
     * feeds it what the screen shows; it answers with the next
     * action. Timeouts are the helper's job — it calls
     * {@link #onTimeout} when a phase has waited too long.
     */
    public static final class Machine {

        private static final int FOR_PAGE = 0;
        private static final int FOR_DIALOG = 1;
        private static final int SETTLED = 2;

        private int phase = FOR_PAGE;
        private boolean pageSeen;
        private Result failure;

        public void beginApp() {
            phase = FOR_PAGE;
            pageSeen = false;
            failure = null;
        }

        /** An App Info page for this app is on screen (with or
         *  without its Force stop button). Only remembered —
         *  it is what tells a page that never opened apart from
         *  a page whose button could not be found. */
        public void noteSettingsPage() {
            if (phase == FOR_PAGE) pageSeen = true;
        }

        public boolean pageSeen() {
            return pageSeen;
        }

        /**
         * The Force stop button's state on the page being
         * shown: TRUE enabled, FALSE greyed out, null when no
         * such button is on screen right now.
         */
        public Action onForceStop(Boolean enabled) {
            if (phase == FOR_PAGE) {
                if (enabled == null) return Action.WAIT;
                if (enabled) {
                    phase = FOR_DIALOG;
                    return Action.TAP_FORCE_STOP;
                }
                phase = SETTLED;
                return Action.APP_ALREADY_STOPPED;
            }
            if (phase == FOR_DIALOG && Boolean.FALSE.equals(enabled)) {
                // No confirmation question on this phone: the
                // tap itself greyed the button out, which is the
                // page's own way of saying it worked.
                phase = SETTLED;
                return Action.APP_STOPPED;
            }
            return Action.WAIT;
        }

        /** The confirmation question is on screen. */
        public Action onConfirmFound() {
            if (phase != FOR_DIALOG) return Action.WAIT;
            phase = SETTLED;
            return Action.TAP_CONFIRM;
        }

        /** The current phase waited too long. */
        public Action onTimeout() {
            if (phase == FOR_PAGE) {
                phase = SETTLED;
                failure = pageSeen ? Result.BUTTON_NOT_FOUND : Result.PAGE_DID_NOT_OPEN;
                return Action.APP_FAILED;
            }
            if (phase == FOR_DIALOG) {
                phase = SETTLED;
                failure = Result.CONFIRM_NOT_FOUND;
                return Action.APP_FAILED;
            }
            return Action.WAIT;
        }

        /** The failure behind APP_FAILED (null otherwise). */
        public Result failure() {
            return failure;
        }

        public boolean settled() {
            return phase == SETTLED;
        }

        public boolean waitingForPage() {
            return phase == FOR_PAGE;
        }

        public boolean waitingForDialog() {
            return phase == FOR_DIALOG;
        }
    }

    // ------------------------------------------------------------------
    // The run queue
    // ------------------------------------------------------------------

    /**
     * The apps of one parade, in order. Cancellation is honoured
     * between apps: {@link #advance} refuses to move on once a
     * stop has been asked for, so the app on screen always
     * finishes its trip first.
     */
    public static final class Queue {

        private final List<String> pkgs;
        private int index;
        private boolean cancelRequested;

        public Queue(List<String> pkgs) {
            this.pkgs = new ArrayList<>(pkgs);
        }

        /** The app being worked on, or null when the parade is over. */
        public String current() {
            return index < pkgs.size() ? pkgs.get(index) : null;
        }

        public int total() {
            return pkgs.size();
        }

        /** How many apps are fully done (the one on screen is
         *  number doneCount + 1). */
        public int doneCount() {
            return index;
        }

        /**
         * Moves to the next app. Returns false when there is no
         * next app — or when a stop was asked for, in which case
         * the parade ends here, between apps.
         */
        public boolean advance() {
            if (cancelRequested) return false;
            index++;
            return index < pkgs.size();
        }

        public void requestCancel() {
            cancelRequested = true;
        }

        public boolean cancelRequested() {
            return cancelRequested;
        }

        public boolean finished() {
            return index >= pkgs.size();
        }
    }

    public static boolean isSuccess(Result result) {
        return result == Result.STOPPED || result == Result.ALREADY_STOPPED;
    }
}

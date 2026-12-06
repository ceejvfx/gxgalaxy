package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The shared state of one Performance force-stop parade, held
 * in statics because three hands touch it:
 *
 *   - {@link OverlayService} starts the parade (Performance
 *     switch, or a Performance game's session start) and shows
 *     its floating progress window,
 *   - {@link GxAccessibilityService} drives it, app by app,
 *     through each app's App Info page,
 *   - {@link GameWatcherService} only reads {@link #isActive()}:
 *     it never ends a session while a parade is on screen.
 *
 * The decisions live in {@link ParadeLogic}; this class is
 * only the noticeboard: what is running, how far it got, and
 * the honest counts at the end.
 */
public final class ForceStopRun {

    /** Progress callbacks, delivered on the caller's thread —
     *  listeners re-post to their own handler as needed. */
    public interface Listener {
        void onProgress();
        void onFinished(int stopped, int skippedProtected, boolean stoppedEarly);
    }

    private static ParadeLogic.Queue queue;
    private static Map<String, String> names = new LinkedHashMap<>();
    private static String gamePkg;
    private static int skippedProtected;
    private static int stopped;
    private static int settled;
    private static boolean active;
    private static Listener listener;

    private ForceStopRun() {
    }

    // ------------------------------------------------------------------
    // Starting and stopping
    // ------------------------------------------------------------------

    /**
     * Arms a parade. Returns false when one is already running
     * (a second trigger never stacks a second parade).
     */
    public static synchronized boolean begin(List<String> targets,
                                             Map<String, String> nameMap,
                                             String forGame, int skipped,
                                             Listener l) {
        if (active) return false;
        queue = new ParadeLogic.Queue(targets);
        names = nameMap == null ? new LinkedHashMap<>() : new LinkedHashMap<>(nameMap);
        gamePkg = forGame;
        skippedProtected = skipped;
        stopped = 0;
        settled = 0;
        listener = l;
        active = true;
        return true;
    }

    /** Asks the parade to stop. The app on screen finishes its
     *  trip; the parade ends before the next app starts. */
    public static void requestStop() {
        ParadeLogic.Queue q;
        synchronized (ForceStopRun.class) {
            q = queue;
        }
        if (q != null) q.requestCancel();
    }

    public static synchronized boolean isActive() {
        return active;
    }

    // ------------------------------------------------------------------
    // Progress, for the driver and the progress window
    // ------------------------------------------------------------------

    public static synchronized ParadeLogic.Queue queue() {
        return queue;
    }

    public static synchronized String gamePkg() {
        return gamePkg;
    }

    public static synchronized String nameOf(String pkg) {
        String n = names.get(pkg);
        return n != null ? n : pkg;
    }

    public static synchronized int total() {
        return queue == null ? 0 : queue.total();
    }

    public static synchronized int doneCount() {
        return settled;
    }

    public static synchronized int skippedProtected() {
        return skippedProtected;
    }

    public static synchronized String currentName() {
        if (queue == null || queue.current() == null) return "";
        return nameOf(queue.current());
    }

    /** "Force-stopping 3 of 9 — Facebook". */
    public static synchronized String progressLine() {
        if (queue == null) return "";
        int n = Math.min(settled + 1, queue.total());
        return "Force-stopping " + n + " of " + queue.total()
                + " — " + currentName();
    }

    /** The result line for the bar / toast / session record. */
    public static synchronized String resultLine() {
        return ParadeLogic.resultLine(stopped, skippedProtected);
    }

    // ------------------------------------------------------------------
    // Recording results
    // ------------------------------------------------------------------

    /** One app settled. Stopped and already-stopped both count
     *  as stopped (the app is not running either way). */
    public static void recordResult(ParadeLogic.Result result) {
        Listener l;
        synchronized (ForceStopRun.class) {
            settled++;
            if (ParadeLogic.isSuccess(result)) stopped++;
            l = listener;
        }
        if (l != null) l.onProgress();
    }

    /** The parade is over — counts are final. Notifies the
     *  listener exactly once. */
    public static void finish() {
        Listener l;
        int s;
        int skipped;
        boolean early;
        synchronized (ForceStopRun.class) {
            if (!active) return;
            active = false;
            l = listener;
            listener = null;
            s = stopped;
            skipped = skippedProtected;
            early = queue != null && settled < queue.total();
        }
        if (l != null) l.onFinished(s, skipped, early);
    }

    /** Snapshot for tests and late readers. */
    public static synchronized int[] counts() {
        return new int[]{stopped, skippedProtected, settled};
    }

    /** Test-only reset (the desktop proof runs in another
     *  package, hence public). */
    public static synchronized void resetForTest() {
        queue = null;
        names = new LinkedHashMap<>();
        gamePkg = null;
        skippedProtected = 0;
        stopped = 0;
        settled = 0;
        active = false;
        listener = null;
    }
}

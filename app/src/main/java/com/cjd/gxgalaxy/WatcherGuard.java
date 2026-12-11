package com.cjd.gxgalaxy;

/**
 * The game watcher's crash-loop guard, as pure logic over a
 * tiny store so the desktop proof can drive it.
 *
 * Why this exists: in v0.1/v0.2 the watcher switch saved
 * "watcher on" first and the Lobby and Settings pages then
 * re-started the watcher service on every page build. When
 * starting the service crashed the process (on Android 14+
 * the watcher is a dataSync foreground service but the app
 * never declared the FOREGROUND_SERVICE_DATA_SYNC permission,
 * so startForeground() threw SecurityException), every later
 * launch re-entered the same crash before the user could
 * reach the switch — the app would not open at all.
 *
 * The guard breaks that loop with a "starting" marker:
 *
 *   - Whoever asks the system to start the watcher sets the
 *     marker FIRST (markStarting).
 *   - The watcher service clears it only once it is really
 *     running (markRunning, after startForeground succeeds).
 *   - At app launch, BEFORE anything auto-starts the watcher,
 *     onLaunch is consulted. A marker still set at launch
 *     means the previous start never completed — the process
 *     died during it. The launch then forces the watcher OFF,
 *     leaves a one-line notice for the user, and startup
 *     proceeds with the watcher off. The app always opens.
 *
 * The store is backed by synchronous (commit) preferences on
 * the Android side, so the marker survives the process death
 * it exists to detect.
 */
public final class WatcherGuard {

    /** What app startup should do about the watcher. */
    public enum Launch {
        /** Watcher is off; nothing to do. */
        IDLE,
        /** Watcher is on and no crashed start is recorded;
         *  start it (after the UI is up). */
        START,
        /** A previous start never completed: force the watcher
         *  off, show the notice, and open normally. */
        FORCE_OFF
    }

    /** The one line shown after a forced-off launch. */
    public static final String CRASH_NOTICE =
            "The game watcher could not start on this phone, so it "
                    + "was switched off. Everything else in Gx Galaxy "
                    + "still works.";

    /** The storage the guard needs. The Android side is
     *  GxStore, backed by commit() preferences. */
    public interface Store {
        boolean startingMarker();
        void startingMarker(boolean set);
        /** The pending one-line notice, or null. Setting null
         *  clears it. */
        String notice();
        void notice(String text);
    }

    private WatcherGuard() {
    }

    /** Records that a watcher start has been requested and
     *  has not completed yet. */
    public static void markStarting(Store store) {
        if (store != null) store.startingMarker(true);
    }

    /** Records that the watcher is really running (or was
     *  stopped on purpose): no crashed start is outstanding. */
    public static void markRunning(Store store) {
        if (store != null) store.startingMarker(false);
    }

    /**
     * The launch decision. Call once, early in startup,
     * before the watcher is auto-started anywhere. On
     * FORCE_OFF the caller must also persist "watcher off";
     * the marker is already cleared and the notice already
     * stored here, so the next launch is a clean IDLE.
     */
    public static Launch onLaunch(Store store, boolean watcherOn) {
        if (store != null && store.startingMarker()) {
            store.startingMarker(false);
            store.notice(CRASH_NOTICE);
            return Launch.FORCE_OFF;
        }
        return watcherOn ? Launch.START : Launch.IDLE;
    }

    /** Reads and clears the pending notice, if any. */
    public static String consumeNotice(Store store) {
        if (store == null) return null;
        String n = store.notice();
        if (n != null) store.notice(null);
        return n;
    }
}

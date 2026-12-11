package com.cjd.gxgalaxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.IBinder;

import java.util.HashSet;
import java.util.Set;

/**
 * The game watcher: while it is on, it polls usage stats every
 * two seconds for a library game coming to the front. When one
 * does, it starts a session — the game's saved profile is
 * applied (overlay, Do Not Disturb, notification holding,
 * network guard, all per profile and what the phone allows) —
 * and when the game leaves, the session is logged and
 * everything is put back.
 *
 * It also guards the user's own daily playtime limits: when a
 * limited game has used up today's minutes, the launch blocker
 * (LimitActivity) is shown with the user's own message.
 *
 * v0.3 hardening (the v0.1 watcher crashed phones — see the
 * README's fix note):
 *
 *   - Polling runs on this service's own background thread,
 *     never the main thread: usage-stats queries and the
 *     PackageManager library scan are Binder-heavy and were
 *     starving the UI thread into "not responding".
 *   - Every platform call is guarded. A failure degrades the
 *     watcher to a paused state instead of killing the
 *     process; three failures in a row stop the polling.
 *   - Without usage access the watcher reports a plain
 *     "needs access" state instead of polling silently
 *     forever.
 *   - The foreground-service start is attempted exactly
 *     once, inside a guard: if the platform refuses it, the
 *     watcher switches itself OFF, leaves the guard notice,
 *     and stops — the app still opens (see WatcherGuard).
 */
public class GameWatcherService extends Service {

    private static final String CHANNEL = "gx_watcher";
    private static final int NOTIF_ID = 41;
    private static final int FALLBACK_NOTIF_ID = 42;
    /** The session recap's notification (Wave 4). */
    private static final int RECAP_NOTIF_ID = 43;
    private static final long POLL_MS = 2000;
    /** The library scan (PackageManager) is the expensive
     *  part; the library does not change every two seconds. */
    private static final long LIBRARY_REFRESH_MS = 30_000;
    private static final int MAX_FAILURES = 3;

    public static final String STATE_OFF = "off";
    public static final String STATE_WATCHING = "watching";
    public static final String STATE_NEEDS_ACCESS = "needs-access";
    public static final String STATE_PAUSED = "paused";

    /** Detection modes (v0.9): the helper PUSHES game
     *  changes the moment they happen, or the watcher polls
     *  usage stats every two seconds. The Access page shows
     *  which one is live — never a blend, never a guess. */
    public static final String DETECTION_EVENTS = "events";
    public static final String DETECTION_POLLING = "polling";

    private static volatile boolean running;
    private static volatile String currentGame = "";
    private static volatile String state = STATE_OFF;
    private static volatile String detection = DETECTION_POLLING;

    public static boolean isRunning() {
        return running;
    }

    public static String currentGame() {
        return currentGame;
    }

    /** One of the STATE_ values: what the watcher is doing
     *  right now, for the switch notes in Lobby / Settings. */
    public static String state() {
        return state;
    }

    /** How game changes are being detected right now:
     *  DETECTION_EVENTS when the helper's process observer
     *  is registered and streaming, DETECTION_POLLING
     *  otherwise (the fallback, and the only mode without
     *  a helper). */
    public static String detection() {
        return detection;
    }

    // Thermal Advance signals (v0.9): the watcher owns the
    // temperature sampling, the overlay owns the screen —
    // these statics are the hand-off (same process). The
    // overlay toasts the event line once per timestamp and
    // performs a pending mode drop for its game.
    static volatile String thermalEventLine;
    static volatile long thermalEventAtMs;
    static volatile String thermalDropPkg;

    public static int batteryPct(Context ctx) {
        Intent i = ctx.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return -1;
        int level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
        int scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
        if (level < 0 || scale <= 0) return -1;
        return level * 100 / scale;
    }

    public static float batteryTempC(Context ctx) {
        Intent i = ctx.registerReceiver(null,
                new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (i == null) return -1;
        int tenths = i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, -1);
        return tenths < 0 ? -1 : tenths / 10f;
    }

    private HandlerThread thread;
    private Handler worker;
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (pollOnce()) {
                worker.postDelayed(this, POLL_MS);
            }
        }
    };

    private int failures;
    private Set<String> libraryCache;
    private long libraryCacheMs;

    private long sessionStartMs;
    private int sessionBatteryStart;
    private int prevInterruptionFilter = -1;
    private boolean dndApplied;
    private boolean limitShownForSession;

    // Event-driven detection (v0.9): a dedicated helper
    // connection streaming pushed foreground/died events.
    // eventLive is the whole truth about which detection is
    // running; the poll below stays as the fallback and
    // retries the stream about once a minute while it is
    // down.
    private volatile boolean eventLive;
    private volatile boolean eventConnecting;
    private EventClient eventClient;
    private long lastEventTryMs;

    // Thermal Advance (v0.9): one stage machine per
    // session, plus the note the session record will carry.
    private ThermalAdvance thermal;
    private boolean thermalArmed;
    private final StringBuilder thermalNote = new StringBuilder();

    // FPS Results power + temperature (v0.7, from the
    // decompile study's data model): sampled on the poll
    // while a session runs. Power is current × voltage from
    // BatteryManager — no helper needed — but many phones
    // report no usable current at all; then powerSamples
    // stays 0 and the record honestly carries no figure.
    private double powerSumW;
    private int powerSamples;
    private float sessionMaxTempC;

    /** Game Focus is live for the current session (set at
     *  session start from the game's profile, cleared at
     *  session end). Read by the overlay for its status chip. */
    private static volatile boolean focusOn;

    /** Whether Game Focus is active for the running session. */
    public static boolean focusActive() {
        return focusOn;
    }

    /** Whether the phone has granted Do Not Disturb policy
     *  access — Game Focus can hold notifications without it,
     *  but cannot move the DND filter itself. */
    public static boolean dndAccessGranted(Context ctx) {
        try {
            NotificationManager nm = (NotificationManager)
                    ctx.getSystemService(NOTIFICATION_SERVICE);
            return nm != null && nm.isNotificationPolicyAccessGranted();
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        GxStore store = GxStore.of(this);
        NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            try {
                nm.createNotificationChannel(new NotificationChannel(
                        CHANNEL, "Game watcher",
                        NotificationManager.IMPORTANCE_LOW));
            } catch (Throwable ignored) {
            }
        }
        Notification n = new Notification.Builder(this, CHANNEL)
                .setContentTitle("Gx Galaxy is watching for games")
                .setContentText("Open a game and its profile applies itself.")
                .setSmallIcon(R.drawable.ic_tab_games)
                .build();
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
        } catch (Throwable refused) {
            // The platform refused the foreground start (the
            // v0.1 crash: a missing foreground-service type
            // permission threw SecurityException here and took
            // the whole app down with it). Degrade instead:
            // watcher OFF, the guard notice left for the user,
            // and this service stops. The app still opens.
            try {
                store.setWatcherOn(false);
                store.notice(WatcherGuard.CRASH_NOTICE);
                WatcherGuard.markRunning(store);
            } catch (Throwable ignored) {
            }
            state = STATE_OFF;
            stopSelf();
            return;
        }
        // Really running now: the launch guard's starting
        // marker has done its job.
        WatcherGuard.markRunning(store);
        running = true;
        state = GameData.hasUsageAccess(this)
                ? STATE_WATCHING : STATE_NEEDS_ACCESS;

        thread = new HandlerThread("gx-watcher");
        thread.start();
        worker = new Handler(thread.getLooper());
        worker.post(tick);

        // Hunt Mode restore (v0.9): if a previous session
        // died with the lens on, put the display back now.
        HuntJournal.restoreIfLeftOn(this);

        // Event-driven detection (v0.9): try the helper's
        // event stream; polling (already running above) is
        // the fallback when it cannot be had.
        startEventWatch();
    }

    // ---------------------------------------------------------------
    // Event-driven detection (v0.9)
    //
    // The helper's process observer pushes foreground and
    // died events over a dedicated connection (EventClient).
    // Events are posted onto the watcher thread, so session
    // transitions stay serialized with the poll's — the two
    // drivers can never interleave a start and an end. When
    // the stream is live the poll stops querying usage stats
    // for transitions (it still samples the session's power
    // and temperature and watches the playtime limit); when
    // the stream dies, polling resumes in full and the
    // stream is retried about once a minute.
    // ---------------------------------------------------------------

    private void startEventWatch() {
        if (eventLive || eventConnecting) return;
        if (PrivAccess.MODE_NOROOT.equals(PrivAccess.mode(this))) return;
        eventConnecting = true;
        lastEventTryMs = System.currentTimeMillis();
        new Thread(() -> {
            EventClient ec = null;
            try {
                ec = PrivAccess.openEvents(this);
            } catch (Throwable ignored) {
                ec = null;
            }
            eventConnecting = false;
            if (ec == null || !running) {
                if (ec != null) ec.close();
                return;
            }
            eventClient = ec;
            eventLive = true;
            detection = DETECTION_EVENTS;
            if (state == STATE_NEEDS_ACCESS) state = STATE_WATCHING;
            try {
                while (running && eventLive) {
                    final EventClient.Event e = ec.readEvent();
                    Handler w = worker;
                    if (w == null) break;
                    w.post(() -> handleEvent(e));
                }
            } catch (Throwable streamGone) {
                // The helper stopped answering: polling
                // (still running) takes over, and the poll
                // retries the stream on its minute timer.
            }
            eventLive = false;
            detection = DETECTION_POLLING;
            try { ec.close(); } catch (Throwable ignored) { }
            if (eventClient == ec) eventClient = null;
        }, "gx-events").start();
    }

    /** One pushed event, on the watcher thread. */
    private void handleEvent(EventClient.Event e) {
        if (e == null || !running) return;
        if (ForceStopRun.isActive()) return;
        if (e.died) {
            String pkg = ProcessNames.packageOf(e.name);
            if (pkg != null && pkg.equals(currentGame)) {
                endSession();
            }
            return;
        }
        if (!e.foreground) return;
        String pkg = ProcessNames.packageOf(e.name);
        if (pkg == null) {
            // The name did not resolve (a system process, an
            // unreadable cmdline): one targeted usage-stats
            // look settles what is in front — a single query
            // per such event, not a polling loop.
            pkg = GameData.foregroundPackage(this);
        }
        if (pkg == null) return;
        if (pkg.equals(getPackageName())) return;
        handleForeground(pkg);
    }

    /** The session transition for "pkg is now in front" —
     *  shared by the poll and the event stream. Watcher
     *  thread only. */
    private void handleForeground(String fg) {
        boolean inLibrary = libraryPackages().contains(fg);
        if (inLibrary && !fg.equals(currentGame)) {
            if (!currentGame.isEmpty()) endSession();
            startSession(fg);
        } else if (!inLibrary && !currentGame.isEmpty()) {
            endSession();
        } else if (inLibrary) {
            checkLimitDuring(fg);
        }
    }

    /** One poll. Returns false when polling should stop (the
     *  watcher degraded to paused after repeated failures). */
    private boolean pollOnce() {
        try {
            poll();
            failures = 0;
            return true;
        } catch (Throwable t) {
            failures++;
            if (failures >= MAX_FAILURES) {
                // Degrade, never crash: the watcher stays
                // foreground-alive but stops polling, and the
                // switch notes can say it paused itself.
                state = STATE_PAUSED;
                return false;
            }
            return true;
        }
    }

    private void poll() {
        boolean usage = GameData.hasUsageAccess(this);
        if (!usage && !eventLive) {
            state = STATE_NEEDS_ACCESS;
            return;
        }
        state = STATE_WATCHING;
        // While a session runs, keep its power/temperature
        // sample going (cheap battery reads on this thread).
        if (!currentGame.isEmpty() && sessionStartMs > 0) {
            samplePowerTemp();
        }
        // Event-stream retry: while the stream is down the
        // poll is the detection, and about once a minute it
        // tries to hand detection back to the helper.
        if (!eventLive && !eventConnecting
                && System.currentTimeMillis() - lastEventTryMs > 60_000) {
            startEventWatch();
        }
        // A force-stop parade owns the screen (it is walking
        // App Info pages): starting or ending a session now
        // would tear the session down mid-parade, so session
        // transitions simply wait until the parade is done.
        if (ForceStopRun.isActive()) return;
        if (eventLive) {
            // Events drive transitions; the poll only keeps
            // the running session's limit under watch.
            if (!currentGame.isEmpty()) checkLimitDuring(currentGame);
            return;
        }
        String fg = GameData.foregroundPackage(this);
        if (fg == null) return;
        if (fg.equals(getPackageName())) return; // our own UI: leave session alone
        handleForeground(fg);
    }

    private Set<String> libraryPackages() {
        long now = System.currentTimeMillis();
        if (libraryCache != null
                && now - libraryCacheMs < LIBRARY_REFRESH_MS) {
            return libraryCache;
        }
        Set<String> pkgs = GameData.detectGamePackages(this);
        GxStore store = GxStore.of(this);
        pkgs.addAll(store.manualGames());
        pkgs.removeAll(store.hidden());
        libraryCache = new HashSet<>(pkgs);
        libraryCacheMs = now;
        return libraryCache;
    }

    /**
     * One power/temperature sample for the running session.
     * Temperature comes from the battery broadcast (tenths of
     * a degree); power is |current| × voltage. The current
     * property is the flaky one — unsupported phones answer
     * 0 or the minimum int — so a sample only counts when
     * both halves are real and the product is in a sane band
     * for a phone (under 100 W). Everything is guarded: a
     * battery read must never disturb the watcher.
     */
    private void samplePowerTemp() {
        try {
            Intent i = registerReceiver(null,
                    new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (i == null) return;
            int tenths = i.getIntExtra(
                    BatteryManager.EXTRA_TEMPERATURE, -1);
            if (tenths > 0) {
                float c = tenths / 10f;
                if (c > sessionMaxTempC) sessionMaxTempC = c;
                feedThermal(c);
            }
            int voltageMv = i.getIntExtra(
                    BatteryManager.EXTRA_VOLTAGE, -1);
            BatteryManager bm = (BatteryManager)
                    getSystemService(BATTERY_SERVICE);
            if (bm == null || voltageMv <= 0) return;
            int currentUa = bm.getIntProperty(
                    BatteryManager.BATTERY_PROPERTY_CURRENT_NOW);
            if (currentUa == 0
                    || currentUa == Integer.MIN_VALUE) return;
            double w = Math.abs((double) currentUa) * voltageMv / 1e9;
            if (w > 0 && w < 100) {
                powerSumW += w;
                powerSamples++;
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Thermal Advance (v0.9): one temperature reading for
     * the running session. The stage machine decides; this
     * is where its events become words (the overlay toasts
     * them through the statics above) and, at CRITICAL, the
     * one automatic action: the mode drops to Balance —
     * written into the stored profile here, and performed
     * on screen by the overlay through thermalDropPkg.
     * Armed when the game opted in, and ALWAYS armed in
     * Max+ (the cut-off there is mandatory, as the mode
     * page says). Nothing is armed in Battery saving or
     * Balance unless the game opted in — and a CRITICAL in
     * Balance has nothing left to drop, which its line
     * says honestly.
     */
    private void feedThermal(float tempC) {
        if (thermal == null || !thermalArmed) return;
        ThermalAdvance.Event ev = thermal.feed(tempC);
        if (ev == ThermalAdvance.Event.NONE) return;
        String pkg = currentGame;
        if (pkg.isEmpty()) return;
        if (ev == ThermalAdvance.Event.CRITICAL) {
            GxStore store = GxStore.of(this);
            GameStore.Profile now;
            try {
                now = GameStore.loadProfile(store, pkg);
            } catch (Throwable bad) {
                now = new GameStore.Profile();
            }
            String line;
            if (now.perfMode == GameStore.PERF_PERFORMANCE
                    || now.perfMode == GameStore.PERF_MAXPLUS) {
                now.perfMode = GameStore.PERF_BALANCE;
                try {
                    GameStore.saveProfile(store, pkg, now);
                } catch (Throwable ignored) {
                }
                thermalDropPkg = pkg;
                line = ThermalAdvance.lineFor(ev, tempC);
            } else {
                line = "Thermal Advance: " + Math.round(tempC)
                        + " °C — already at Balance, nothing "
                        + "left to drop.";
            }
            appendThermalNote(line);
            thermalEventLine = line;
            thermalEventAtMs = System.currentTimeMillis();
            return;
        }
        String line = ThermalAdvance.lineFor(ev, tempC);
        appendThermalNote(line);
        thermalEventLine = line;
        thermalEventAtMs = System.currentTimeMillis();
    }

    private void appendThermalNote(String line) {
        if (thermalNote.length() > 0) thermalNote.append(' ');
        thermalNote.append(line);
    }

    private void startSession(String pkg) {
        currentGame = pkg;
        sessionStartMs = System.currentTimeMillis();
        sessionBatteryStart = batteryPct(this);
        powerSumW = 0;
        powerSamples = 0;
        sessionMaxTempC = -1;
        limitShownForSession = false;
        CrashLog.sessionNote = "watcher session start: " + pkg;
        GxStore store = GxStore.of(this);
        GameStore.Profile profile;
        try {
            profile = GameStore.loadProfile(store, pkg);
        } catch (Throwable bad) {
            CrashLog.recordCaught(this, "watcher profile load", bad);
            profile = new GameStore.Profile();
        }
        // Thermal Advance arms for this session (see
        // feedThermal): the game's opt-in, or Max+'s
        // mandatory cut-off.
        thermal = new ThermalAdvance();
        thermalNote.setLength(0);
        thermalArmed = profile.thermalOn
                || profile.perfMode == GameStore.PERF_MAXPLUS;

        if (checkLimit(pkg)) return; // blocked; overlay not applied

        // Game Focus for this session (the profile's bundled
        // Do Not Disturb + notification holding). The state is
        // published before the overlay starts so the game bar's
        // first build already shows its "Game Focus on" chip.
        focusOn = profile.gameFocus;

        // Overlay for this game — unless its profile says no
        // game bar on launch (v0.15); DND/focus below still
        // apply either way. A refused start must not take
        // the watcher (or the app) down with it.
        if (profile.overlayOnLaunch) {
            try {
                Intent ov = new Intent(this, OverlayService.class);
                ov.setAction(OverlayService.ACTION_SHOW);
                ov.putExtra(OverlayService.EXTRA_PKG, pkg);
                startService(ov);
            } catch (Throwable refused) {
                CrashLog.recordCaught(this, "watcher overlay start",
                        refused);
            }
        }
        // The lawful fallback when the overlay never comes up
        // (its foreground start refused from the background):
        // after a short wait, post a tap-to-open notification.
        // Tapping it brings MainActivity to the front, and the
        // Activity — now lawfully in the foreground — starts
        // the overlay itself. Checked on the watcher thread;
        // posted at most once per session.
        if (worker != null) {
            final String watched = pkg;
            final boolean overlayWanted = profile.overlayOnLaunch;
            worker.postDelayed(() -> {
                try {
                    if (overlayWanted
                            && watched.equals(currentGame)
                            && !OverlayService.sessionShown) {
                        postOverlayFallback(watched);
                    }
                } catch (Throwable ignored) {
                }
            }, 2000);
        }

        // Game Focus, part 1: Do Not Disturb. applyDnd saves
        // the current filter first; restoreDnd at session end
        // puts exactly that state back.
        if (profile.gameFocus) applyDnd();

        // Game Focus, part 2: hold notifications (needs the
        // listener, which the bar also uses; holding without it
        // simply does nothing — Game Focus still applies DND).
        if (profile.gameFocus && GxNotificationListener.connected()) {
            GxNotificationListener.resetHeld();
            GxNotificationListener.holding = true;
        }

        // App Templates (v0.7): close this session's template
        // close-list apps. On a side thread — the pass talks
        // to the shell helper — and the honest result line is
        // kept for the Templates page.
        final String closeFor = pkg;
        new Thread(() -> {
            try {
                String line = Boost.closeBlacklist(
                        GameWatcherService.this, closeFor);
                if (line != null) {
                    GxStore.of(GameWatcherService.this)
                            .setTemplateCloseResult(line);
                }
            } catch (Throwable bad) {
                CrashLog.recordCaught(GameWatcherService.this,
                        "template close pass", bad);
            }
        }, "gx-templates").start();

        // The network guard is NOT started here: it needs the
        // system's VPN consent flow, so it is opt-in from the
        // game bar only.
    }

    /**
     * The tap-to-open fallback (v0.5): the overlay's start was
     * refused from the background, so the session runs without
     * the bar until the user taps. The notification opens
     * MainActivity with the game package; the Activity (now
     * in the foreground) starts the overlay lawfully and
     * returns the user to their game.
     */
    private void postOverlayFallback(String pkg) {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            Intent open = new Intent(this, MainActivity.class);
            open.setAction(Intent.ACTION_MAIN);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra(MainActivity.EXTRA_SHOW_OVERLAY, pkg);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getActivity(this, 42,
                            open, android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent.FLAG_IMMUTABLE);
            Notification n = new Notification.Builder(this, CHANNEL)
                    .setContentTitle("The game bar could not open by itself")
                    .setContentText("Android blocked it from the background. "
                            + "Tap here, and Gx Galaxy opens it for "
                            + GameData.labelOf(this, pkg) + ".")
                    .setSmallIcon(R.drawable.ic_tab_games)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(FALLBACK_NOTIF_ID, n);
        } catch (Throwable ignored) {
        }
    }

    private void endSession() {
        String pkg = currentGame;
        currentGame = "";
        focusOn = false;
        CrashLog.sessionNote = "watcher idle";
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.cancel(FALLBACK_NOTIF_ID);
        } catch (Throwable ignored) {
        }
        long now = System.currentTimeMillis();
        if (sessionStartMs > 0 && now - sessionStartMs > 10_000) {
            try {
                GxStore store = GxStore.of(this);
                // Attach this session's force-stop parade, if
                // one ran at its start (its stamp lands within
                // seconds of the session start).
                int stopped = -1;
                int skipped = -1;
                long[] parade = store.pendingParade();
                if (parade != null
                        && parade[2] >= sessionStartMs - 5_000
                        && parade[2] <= now) {
                    stopped = (int) parade[0];
                    skipped = (int) parade[1];
                    store.clearPendingParade();
                }
                // FPS Results (v0.7): the overlay is still up
                // at this moment (it is hidden below), so its
                // sampler still holds the whole session's
                // frame-rate series — peek it into the record.
                // Fewer than two points is not a series; the
                // record then simply has no FPS data, and the
                // Results page says so.
                java.util.List<Integer> fps =
                        OverlayService.fpsSeriesSnapshot();
                if (fps == null || fps.size() < 2) {
                    fps = java.util.Collections.emptyList();
                }
                // Power + peak temperature for the record:
                // -1 each when nothing usable was sampled.
                double avgPowerW = powerSamples > 0
                        ? powerSumW / powerSamples : -1;
                GameStore.Session recorded = new GameStore.Session(
                        pkg, sessionStartMs, now,
                        sessionBatteryStart, batteryPct(this),
                        stopped, skipped, fps,
                        GameStore.FPS_SAMPLE_INTERVAL_MS,
                        avgPowerW, sessionMaxTempC,
                        thermalNote.toString());
                GameStore.addSession(store, recorded);
                // Achievements (v0.11): the new session may
                // have crossed a tier — fold it in now; the
                // celebration itself happens where the player
                // can see it (a companion line next session,
                // toasts when the app resumes).
                try {
                    AchievementCenter.refresh(this);
                } catch (Throwable ignored) {
                }
                // Session recap (Wave 4): a notification the
                // player can open into the recap card. Only
                // for a session long enough to be a session
                // (a minute), and only when the recap is on.
                if (store.recapOn()
                        && GameStore.durationMs(recorded) >= 60_000) {
                    postRecap(pkg, recorded);
                }
            } catch (Throwable ignored) {
            }
        }
        sessionStartMs = 0;
        thermal = null;
        thermalArmed = false;
        thermalNote.setLength(0);
        if (pkg.equals(thermalDropPkg)) thermalDropPkg = null;

        try {
            Intent ov = new Intent(this, OverlayService.class);
            ov.setAction(OverlayService.ACTION_HIDE);
            startService(ov);
        } catch (Throwable ignored) {
        }

        restoreDnd();
        GxNotificationListener.holding = false;
        try {
            if (GxVpnService.isRunning()) {
                Intent v = new Intent(this, GxVpnService.class);
                v.setAction(GxVpnService.ACTION_STOP);
                startService(v);
            }
        } catch (Throwable ignored) {
        }
    }

    /** The session recap notification (Wave 4): the
     *  headline figures in the text; tapping opens the full
     *  recap card in the app. */
    private void postRecap(String pkg, GameStore.Session s) {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm == null) return;
            Intent open = new Intent(this, MainActivity.class);
            open.setAction(Intent.ACTION_MAIN);
            open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            open.putExtra(MainActivity.EXTRA_RECAP, pkg);
            android.app.PendingIntent pi =
                    android.app.PendingIntent.getActivity(this, 43,
                            open, android.app.PendingIntent.FLAG_UPDATE_CURRENT
                                    | android.app.PendingIntent.FLAG_IMMUTABLE);
            java.util.List<GameStore.Session> all =
                    GameStore.loadSessions(GxStore.of(this));
            long todayMs = 0;
            for (GameStore.Session x : all) {
                if (x.pkg.equals(pkg)
                        && x.startMs >= GameData.dayStartMs()) {
                    todayMs += GameStore.durationMs(x);
                }
            }
            java.util.List<String> lines = RecapCard.lines(s, todayMs);
            StringBuilder body = new StringBuilder();
            for (int i = 0; i < lines.size() && i < 3; i++) {
                if (i > 0) body.append(" · ");
                body.append(lines.get(i));
            }
            Notification n = new Notification.Builder(this, CHANNEL)
                    .setContentTitle("Session recap — "
                            + GameData.labelOf(this, pkg))
                    .setContentText(body.toString())
                    .setSmallIcon(R.drawable.ic_tab_games)
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .build();
            nm.notify(RECAP_NOTIF_ID, n);
        } catch (Throwable ignored) {
        }
    }

    /** True when the game is over its daily limit and the
     *  blocker was shown. */
    private boolean checkLimit(String pkg) {
        GxStore store = GxStore.of(this);
        GameStore.Profile profile = GameStore.loadProfile(store, pkg);
        if (profile.dailyLimitMinutes <= 0) return false;
        // The limit is per game: count this game's sessions
        // that started today.
        long mineMs = 0;
        for (GameStore.Session s : GameStore.loadSessions(store)) {
            if (s.pkg.equals(pkg) && s.startMs >= GameData.dayStartMs()) {
                mineMs += GameStore.durationMs(s);
            }
        }
        if (mineMs >= profile.dailyLimitMinutes * 60_000L) {
            showLimit(pkg);
            return true;
        }
        return false;
    }

    private void checkLimitDuring(String pkg) {
        if (limitShownForSession) return;
        GxStore store = GxStore.of(this);
        GameStore.Profile profile = GameStore.loadProfile(store, pkg);
        if (profile.dailyLimitMinutes <= 0 || sessionStartMs == 0) return;
        long mineMs = 0;
        for (GameStore.Session s : GameStore.loadSessions(store)) {
            if (s.pkg.equals(pkg) && s.startMs >= GameData.dayStartMs()) {
                mineMs += GameStore.durationMs(s);
            }
        }
        mineMs += System.currentTimeMillis() - sessionStartMs;
        if (mineMs >= profile.dailyLimitMinutes * 60_000L) {
            limitShownForSession = true;
            showLimit(pkg);
        }
    }

    private void showLimit(String pkg) {
        try {
            Intent i = new Intent(this, LimitActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            i.putExtra(LimitActivity.EXTRA_PKG, pkg);
            startActivity(i);
        } catch (Throwable ignored) {
            // Background activity starts are the system's call;
            // a refusal is not worth the watcher's life.
        }
    }

    private void applyDnd() {
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm == null || !nm.isNotificationPolicyAccessGranted()) return;
            prevInterruptionFilter = nm.getCurrentInterruptionFilter();
            nm.setInterruptionFilter(
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY);
            dndApplied = true;
        } catch (Throwable ignored) {
        }
    }

    private void restoreDnd() {
        if (!dndApplied) return;
        dndApplied = false;
        try {
            NotificationManager nm = (NotificationManager)
                    getSystemService(NOTIFICATION_SERVICE);
            if (nm == null || !nm.isNotificationPolicyAccessGranted()) return;
            nm.setInterruptionFilter(prevInterruptionFilter > 0
                    ? prevInterruptionFilter
                    : NotificationManager.INTERRUPTION_FILTER_ALL);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        if (worker != null) worker.removeCallbacks(tick);
        if (!currentGame.isEmpty()) {
            try {
                endSession();
            } catch (Throwable ignored) {
            }
        }
        running = false;
        state = STATE_OFF;
        detection = DETECTION_POLLING;
        eventLive = false;
        EventClient ec = eventClient;
        eventClient = null;
        if (ec != null) {
            try { ec.close(); } catch (Throwable ignored) { }
        }
        if (thread != null) thread.quitSafely();
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

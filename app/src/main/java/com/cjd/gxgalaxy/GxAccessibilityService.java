package com.cjd.gxgalaxy;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.graphics.Path;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The macro player's and key mapper's hands — and, since v0.3,
 * the hands of the Performance force-stop parade. The user
 * turns this service on by hand in the system Accessibility
 * settings, after the in-app warning screen.
 *
 * What it can do:
 * - Play back tap points the user recorded for a game
 *   (GameStore.Macro), with their delays and loop count.
 * - Turn the volume keys into "play this game's taps" while
 *   that game's macro is armed in the game bar.
 * - Drive a force-stop parade the user triggered (Performance
 *   mode): for each target app it opens the app's own App Info
 *   page, taps Force stop and the confirmation — the family's
 *   proven No root mechanism from K-Task ZJ. The decisions
 *   live in {@link ParadeLogic}; this class only looks at the
 *   screen and taps, by label text, never by coordinates.
 *
 * Window content is read ONLY while a parade is running, and
 * only to find the Force stop / confirmation labels on App
 * Info pages. At every other time the service ignores events
 * entirely, and it only gestures during a playback or parade
 * the user started.
 */
public class GxAccessibilityService extends AccessibilityService {

    private static volatile GxAccessibilityService instance;

    public static GxAccessibilityService instance() {
        return instance;
    }

    public static boolean connected() {
        return instance != null;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean playing;
    private volatile boolean stopRequested;

    @Override
    protected void onServiceConnected() {
        instance = this;
    }

    @Override
    public void onDestroy() {
        if (instance == this) instance = null;
        if (paradeRunning) endParade();
        super.onDestroy();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Outside a parade, events are not used; key filtering
        // and gestures are the whole job.
        if (paradeRunning) onParadeEvent(event);
    }

    @Override
    public void onInterrupt() {
        stopPlayback();
    }

    public boolean isPlaying() {
        return playing;
    }

    public void stopPlayback() {
        stopRequested = true;
    }

    /** Plays a recorded macro. Returns false when the macro has
     *  no points. Playback runs on the main thread in steps so
     *  Stop lands between taps. */
    public boolean playMacro(final GameStore.Macro macro) {
        if (macro == null || macro.points.isEmpty() || playing) return false;
        playing = true;
        stopRequested = false;
        final int loops = Math.max(1, macro.loopCount);
        ui.post(() -> playLoop(macro, 0, loops));
        return true;
    }

    private void playLoop(final GameStore.Macro macro, final int loop,
                          final int loops) {
        if (stopRequested || loop >= loops) {
            playing = false;
            return;
        }
        playPoint(macro, 0, () -> {
            long gap = macro.intervalMs;
            ui.postDelayed(() -> playLoop(macro, loop + 1, loops), gap);
        });
    }

    private void playPoint(final GameStore.Macro macro, final int idx,
                           final Runnable done) {
        if (stopRequested || idx >= macro.points.size()) {
            done.run();
            return;
        }
        GameStore.Point p = macro.points.get(idx);
        ui.postDelayed(() -> {
            if (stopRequested) {
                done.run();
                return;
            }
            tap(p.x, p.y);
            playPoint(macro, idx + 1, done);
        }, Math.max(0, p.delayMsBefore));
    }

    private void tap(int x, int y) {
        Path path = new Path();
        path.moveTo(x, y);
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(path, 0, 60))
                .build();
        dispatchGesture(gesture, null, null);
    }

    /** One tap, right now (Wave 4): the trigger buttons' and
     *  the AI Trigger's no-helper path — the same gesture a
     *  macro point makes, fired singly. */
    public void tapOnce(int x, int y) {
        tap(x, y);
    }

    /** Records taps for a new macro: while recording is armed,
     *  the overlay's full-screen tap catcher (not this service)
     *  collects the points — accessibility cannot see raw touch
     *  coordinates, and this service does not pretend it can. */

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return false;
        int code = event.getKeyCode();
        if (code != KeyEvent.KEYCODE_VOLUME_UP
                && code != KeyEvent.KEYCODE_VOLUME_DOWN) return false;
        GxStore store = GxStore.of(this);
        int mode = store.volumeKeyMode();
        if (mode == 0) return false;
        boolean up = code == KeyEvent.KEYCODE_VOLUME_UP;
        if (mode == 1 && !up) return false;
        if (mode == 2 && up) return false;
        String pkg = store.volumeKeyPkg();
        if (pkg == null || pkg.isEmpty()) return false;
        // Only swallow the key while the mapped game is in front.
        String fg = GameData.foregroundPackage(this);
        if (!pkg.equals(fg)) return false;
        GameStore.Macro macro = GameStore.loadMacro(store, pkg);
        if (macro.points.isEmpty()) return false;
        if (playing) stopPlayback();
        else playMacro(macro);
        return true;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        if (instance == this) instance = null;
        if (paradeRunning) endParade();
        return super.onUnbind(intent);
    }

    // ------------------------------------------------------------------
    // The force-stop parade (Performance mode)
    //
    // The family's proven No root mechanism, driven exactly the
    // way K-Task ZJ's No root mode drives it: open each target's
    // App Info page, tap Force stop, tap the confirmation, back
    // out, next app. All decisions come from ParadeLogic; this
    // is only eyes and fingers. It runs ONLY while ForceStopRun
    // says a parade the user triggered is active.
    // ------------------------------------------------------------------

    private static final long PARADE_PAGE_TIMEOUT_MS = 7000;
    private static final long PARADE_DIALOG_TIMEOUT_MS = 4500;
    private static final long PARADE_SETTLE_DELAY_MS = 650;
    private static final long PARADE_NEXT_APP_DELAY_MS = 550;
    private static final long PARADE_TICK_MS = 300;
    private static final int MAX_NODES = 1500;
    private static final int MAX_DEPTH = 40;

    /** Packages whose windows count as "a settings page opened"
     *  even before any button is found (OEMs vary; the app-name
     *  and Force-stop checks cover the rest). */
    private static final Set<String> SETTINGS_PACKAGES = new HashSet<>(Arrays.asList(
            "com.android.settings",
            "com.miui.securitycenter",
            "com.miui.securityadd",
            "com.oplus.settings",
            "com.samsung.android.settings"));

    private final ParadeLogic.Machine paradeMachine = new ParadeLogic.Machine();
    private boolean paradeRunning;
    private int paradePhaseToken;
    private long paradeLaunchUptime;
    private boolean paradeFreshWindowSeen;
    private boolean paradePageShown;
    private boolean paradeScanPosted;

    /**
     * Starts driving the parade {@link ForceStopRun} already
     * holds. Returns false when the helper is not connected
     * (the user has not turned it on, or it has not bound yet)
     * — the caller falls back and tells the user instead of
     * pretending.
     */
    public static boolean kickParade() {
        GxAccessibilityService s = instance;
        if (s == null) return false;
        s.startParade();
        return true;
    }

    private void startParade() {
        if (paradeRunning) return;
        ParadeLogic.Queue q = ForceStopRun.queue();
        if (q == null || q.current() == null) {
            ForceStopRun.finish();
            return;
        }
        paradeRunning = true;
        ui.post(paradeTick);
        beginParadeApp();
    }

    private void beginParadeApp() {
        if (!paradeRunning) return;
        ParadeLogic.Queue q = ForceStopRun.queue();
        if (q == null || q.current() == null || q.cancelRequested()) {
            endParade();
            return;
        }
        paradeMachine.beginApp();
        paradePageShown = false;
        paradeFreshWindowSeen = false;
        paradeLaunchUptime = SystemClock.uptimeMillis();
        String pkg = q.current();
        try {
            Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
            i.setData(Uri.parse("package:" + pkg));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception e) {
            // No settings page is coming for this one.
            settleParade(ParadeLogic.Result.PAGE_DID_NOT_OPEN);
            return;
        }
        armParadeTimeout(PARADE_PAGE_TIMEOUT_MS);
    }

    /** Watches for a stop request while an app is still being
     *  waited for: stopping is honoured between apps, and also
     *  here, before anything has been tapped for this app. */
    private final Runnable paradeTick = new Runnable() {
        @Override
        public void run() {
            if (!paradeRunning) return;
            ParadeLogic.Queue q = ForceStopRun.queue();
            if (q != null && q.cancelRequested() && paradeMachine.waitingForPage()) {
                endParade();
                return;
            }
            ui.postDelayed(this, PARADE_TICK_MS);
        }
    };

    private void armParadeTimeout(long ms) {
        final int token = ++paradePhaseToken;
        ui.postDelayed(() -> {
            if (!paradeRunning || token != paradePhaseToken) return;
            if (paradeMachine.onTimeout() == ParadeLogic.Action.APP_FAILED) {
                settleParade(paradeMachine.failure());
            }
        }, ms);
    }

    private void settleParade(ParadeLogic.Result result) {
        if (!paradeRunning) return;
        paradePhaseToken++; // every armed timeout for this app is stale now
        ParadeLogic.Queue q = ForceStopRun.queue();
        if (q == null || q.current() == null) {
            endParade();
            return;
        }
        ForceStopRun.recordResult(result);
        boolean more = q.advance();
        if (paradePageShown) {
            try { performGlobalAction(GLOBAL_ACTION_BACK); } catch (Exception ignored) { }
        }
        if (!more) {
            ui.postDelayed(this::endParade, 400);
        } else {
            ui.postDelayed(this::beginParadeApp, PARADE_NEXT_APP_DELAY_MS);
        }
    }

    private void endParade() {
        if (!paradeRunning) return;
        paradeRunning = false;
        paradePhaseToken++;
        ui.removeCallbacks(paradeTick);
        if (paradePageShown) {
            try { performGlobalAction(GLOBAL_ACTION_BACK); } catch (Exception ignored) { }
            paradePageShown = false;
        }
        String game = ForceStopRun.gamePkg();
        ForceStopRun.finish();
        // Hand the screen back to the game the parade was run
        // for. If the phone refuses the launch, the overlay
        // handle is still on screen and the result line has
        // already been delivered.
        if (game != null && !game.isEmpty()) {
            try {
                Intent open = getPackageManager().getLaunchIntentForPackage(game);
                if (open != null) {
                    open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(open);
                }
            } catch (Exception ignored) { }
        }
    }

    private void onParadeEvent(AccessibilityEvent event) {
        if (!paradeRunning || event == null) return;
        if (event.getEventType() == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED
                && event.getEventTime() >= paradeLaunchUptime) {
            // The settings page we just asked for is arriving;
            // only scans after this count (anything older may be
            // the previous app's page still on screen).
            paradeFreshWindowSeen = true;
        }
        if (paradeScanPosted) return;
        paradeScanPosted = true;
        ui.postDelayed(() -> {
            paradeScanPosted = false;
            scanParade();
        }, 60);
    }

    private void scanParade() {
        if (!paradeRunning || !paradeFreshWindowSeen) return;
        ParadeLogic.Queue q = ForceStopRun.queue();
        if (q == null || q.current() == null) return;
        if (paradeMachine.settled()) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (paradeMachine.waitingForDialog()) {
            scanParadeForConfirm(root);
        } else if (paradeMachine.waitingForPage()) {
            scanParadePage(root, q.current());
        }
    }

    private void scanParadePage(AccessibilityNodeInfo root, String pkg) {
        if (root == null) return;
        if (getPackageName().equals(String.valueOf(root.getPackageName()))) return;
        boolean settingsPage = SETTINGS_PACKAGES.contains(
                String.valueOf(root.getPackageName()));
        boolean nameHere = findParadeText(root, ForceStopRun.nameOf(pkg)) != null;
        FoundButton forceStop = findParadeLabeled(root, true);
        if (settingsPage || nameHere || forceStop != null) {
            paradeMachine.noteSettingsPage();
            paradePageShown = true;
        }
        ParadeLogic.Action action = paradeMachine.onForceStop(
                forceStop == null ? null : forceStop.enabled);
        if (action == ParadeLogic.Action.TAP_FORCE_STOP && forceStop != null) {
            clickParade(forceStop);
            armParadeTimeout(PARADE_DIALOG_TIMEOUT_MS);
        } else if (action == ParadeLogic.Action.APP_ALREADY_STOPPED) {
            settleParade(ParadeLogic.Result.ALREADY_STOPPED);
        }
    }

    private void scanParadeForConfirm(AccessibilityNodeInfo root) {
        FoundButton confirm = findParadeLabeled(root, false);
        if (confirm == null) {
            // The question may live in its own window.
            List<AccessibilityWindowInfo> windows = getWindows();
            if (windows != null) {
                for (AccessibilityWindowInfo w : windows) {
                    AccessibilityNodeInfo r = w.getRoot();
                    if (r == null || r == root) continue;
                    confirm = findParadeLabeled(r, false);
                    if (confirm != null) break;
                }
            }
        }
        if (confirm != null) {
            if (paradeMachine.onConfirmFound() == ParadeLogic.Action.TAP_CONFIRM) {
                clickParade(confirm);
                final int token = ++paradePhaseToken;
                ui.postDelayed(() -> {
                    if (paradeRunning && token == paradePhaseToken) {
                        settleParade(ParadeLogic.Result.STOPPED);
                    }
                }, PARADE_SETTLE_DELAY_MS);
            }
            return;
        }
        // No question appeared. Some phones stop the app the
        // moment Force stop is tapped — the greyed-out button
        // back on the page is the proof.
        if (root != null) {
            FoundButton forceStop = findParadeLabeled(root, true);
            if (forceStop != null && !forceStop.enabled) {
                if (paradeMachine.onForceStop(Boolean.FALSE)
                        == ParadeLogic.Action.APP_STOPPED) {
                    settleParade(ParadeLogic.Result.STOPPED);
                }
            }
        }
    }

    // Node hunting — labels and descriptions only, never geometry

    private static final class FoundButton {
        AccessibilityNodeInfo labelNode;
        boolean enabled;
    }

    private interface ParadeLabelMatcher {
        boolean matches(String s);
    }

    /**
     * Finds the node carrying a wanted label (as its text or its
     * content description). A Button-class node wins over a
     * plain text one; {@code enabled} is read from the clickable
     * ancestor that a tap would land on.
     */
    private FoundButton findParadeLabeled(AccessibilityNodeInfo root, boolean forceStop) {
        if (root == null) return null;
        if (getPackageName().equals(String.valueOf(root.getPackageName()))) return null;
        ParadeLabelMatcher matcher = forceStop
                ? ParadeLogic::isForceStopLabel
                : ParadeLogic::isConfirmLabel;
        FoundButton first = null;
        FoundButton button = null;
        Deque<AccessibilityNodeInfo> stack = new ArrayDeque<>();
        Deque<Integer> depths = new ArrayDeque<>();
        stack.push(root);
        depths.push(0);
        int visited = 0;
        while (!stack.isEmpty() && visited < MAX_NODES) {
            AccessibilityNodeInfo node = stack.pop();
            int depth = depths.pop();
            visited++;
            CharSequence text = node.getText();
            CharSequence desc = node.getContentDescription();
            if (matcher.matches(text == null ? null : text.toString())
                    || matcher.matches(desc == null ? null : desc.toString())) {
                FoundButton f = new FoundButton();
                f.labelNode = node;
                AccessibilityNodeInfo clickable = paradeClickableAncestor(node);
                f.enabled = clickable != null ? clickable.isEnabled() : node.isEnabled();
                String cls = node.getClassName() == null
                        ? "" : node.getClassName().toString();
                if (cls.contains("Button")) {
                    button = f;
                    break;
                }
                if (first == null) first = f;
            }
            if (depth < MAX_DEPTH) {
                for (int i = node.getChildCount() - 1; i >= 0; i--) {
                    AccessibilityNodeInfo child = node.getChild(i);
                    if (child != null) {
                        stack.push(child);
                        depths.push(depth + 1);
                    }
                }
            }
        }
        return button != null ? button : first;
    }

    /** A node whose visible text is exactly {@code wanted}. */
    private AccessibilityNodeInfo findParadeText(AccessibilityNodeInfo root, String wanted) {
        if (root == null || wanted == null || wanted.isEmpty()) return null;
        Deque<AccessibilityNodeInfo> stack = new ArrayDeque<>();
        Deque<Integer> depths = new ArrayDeque<>();
        stack.push(root);
        depths.push(0);
        int visited = 0;
        while (!stack.isEmpty() && visited < MAX_NODES) {
            AccessibilityNodeInfo node = stack.pop();
            int depth = depths.pop();
            visited++;
            CharSequence text = node.getText();
            if (text != null && wanted.equalsIgnoreCase(text.toString().trim())) {
                return node;
            }
            if (depth < MAX_DEPTH) {
                for (int i = node.getChildCount() - 1; i >= 0; i--) {
                    AccessibilityNodeInfo child = node.getChild(i);
                    if (child != null) {
                        stack.push(child);
                        depths.push(depth + 1);
                    }
                }
            }
        }
        return null;
    }

    private static AccessibilityNodeInfo paradeClickableAncestor(AccessibilityNodeInfo node) {
        AccessibilityNodeInfo n = node;
        int hops = 0;
        while (n != null && hops < 6) {
            if (n.isClickable()) return n;
            n = n.getParent();
            hops++;
        }
        return null;
    }

    private void clickParade(FoundButton found) {
        AccessibilityNodeInfo target = paradeClickableAncestor(found.labelNode);
        if (target == null) target = found.labelNode;
        target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}

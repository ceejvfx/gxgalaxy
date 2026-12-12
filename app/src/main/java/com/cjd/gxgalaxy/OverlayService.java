package com.cjd.gxgalaxy;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.media.AudioManager;
import android.media.MediaMetadataRetriever;
import android.net.TrafficStats;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.DisplayMetrics;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.webkit.WebView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.pm.ResolveInfo;

import java.io.File;
import java.io.FileOutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Owns every window that floats over a game: the edge handle,
 * the game bar, the performance chips, the crosshair, the mini
 * windows (Notes, Calculator, Timer, Browser), the magnifier,
 * the eye-care wash and the mistouch guards. Windows are added
 * and removed as the watcher starts and ends a game session;
 * the bar's tiles drive the other services (capture, VPN,
 * accessibility macros).
 *
 * The chips never invent a figure: without a shell helper this
 * build cannot read another game's frame rate, so the chip
 * shows the display's refresh rate labelled "Hz", the ping
 * measured by timing a real socket connection, the battery
 * temperature from the battery broadcast, and the battery drain
 * estimated from the battery level over time — each labelled
 * as what it is.
 */
public class OverlayService extends Service {

    public static final String ACTION_SHOW =
            "com.cjd.gxgalaxy.overlay.SHOW";
    public static final String ACTION_HIDE =
            "com.cjd.gxgalaxy.overlay.HIDE";
    public static final String ACTION_MANUAL =
            "com.cjd.gxgalaxy.overlay.MANUAL";
    public static final String ACTION_RECORD_TAPS =
            "com.cjd.gxgalaxy.overlay.RECORD_TAPS";
    public static final String EXTRA_PKG = "pkg";
    /** The session was launched through the console launch
     *  theatre (v0.11): the theatre WAS the welcome, so the
     *  little drawn launch animation stays out of its way. */
    public static final String EXTRA_FROM_THEATRE = "from_theatre";

    private static final String CHANNEL = "gx_overlay";
    private static final int NOTIF_ID = 43;
    private static final int VIOLET = 0xFF8B5CF6;
    private static final int CYAN = 0xFF22D3EE;
    private static final int PANEL = 0xE6111526;
    private static final int TEXT = 0xFFF4F4F8;
    private static final int MUTED = 0xFF9BA3B8;

    private WindowManager wm;
    private int screenW, screenH;
    private float density;
    private String gamePkg = "";
    private GameStore.Profile profile;
    private boolean manualMode;
    /** This session came through the launch theatre (v0.11). */
    private boolean fromTheatre;

    private FrameLayout handleView;
    private WindowManager.LayoutParams handleParams;
    private View triggerStrip;
    // Dual Press Launch (v0.7): the two edge strips whose
    // simultaneous hold opens the bar, and their detector.
    private View dualStripLeft;
    private View dualStripRight;
    private final DualPress dualPress = new DualPress();
    // Wi-Fi low-latency lock (v0.7): held for the session
    // when the game's profile asks for it.
    private android.net.wifi.WifiManager.WifiLock wifiLock;
    // Whole-device CPU load % for the chips (v0.7): sampled
    // on the ping thread, -1 = no reading on this phone.
    private volatile int cpuLoadPct = -1;
    private LinearLayout barView;
    private FrameLayout wingView;
    // The Console Deck (v0.11): the deck lives in barView
    // (so close/rebuild treat it as the bar), with its own
    // clock line and its tile-page state kept here.
    private TextView deckClock;
    private int deckPageIdx;
    private LinearLayout deckCpuWing;
    private LinearLayout deckGpuWing;
    private TextView deckDots;
    private boolean deckTicking;
    private int deckGen;
    private TextView pillView;
    private TextView wingStatusLine;
    private TextView wingMusicLabel;
    private GaugeView gaugeTemp;
    private GaugeView gaugeHz;
    private GaugeView gaugeRam;
    private boolean pillTicking;
    private int pillGen;
    private long pillPrevBytes = -1;
    private long pillPrevMs;
    private int pillTicks;
    private TextView chipsView;
    // FPS overlay pill (v0.15): per-game switch; true game
    // FPS from the helper when live, otherwise the measured
    // display cadence from Choreographer, labelled honestly.
    private TextView fpsPillView;
    private final FrameMeter frameMeter = new FrameMeter();
    private boolean fpsPillRunning;
    private final android.view.Choreographer.FrameCallback
            fpsFrameCallback = new android.view.Choreographer
                    .FrameCallback() {
                @Override
                public void doFrame(long frameTimeNanos) {
                    if (!fpsPillRunning) return;
                    frameMeter.addFrame(frameTimeNanos);
                    android.view.Choreographer.getInstance()
                            .postFrameCallback(this);
                }
            };
    private final Runnable fpsPillTick = new Runnable() {
        @Override
        public void run() {
            if (!fpsPillRunning || fpsPillView == null) return;
            int trueFps = fpsSource == null ? -1 : fpsSource.fps();
            int measured = frameMeter.fps(System.nanoTime());
            fpsPillView.setText(FrameMeter.label(trueFps,
                    measured, refreshRate));
            ui.postDelayed(this, 1000);
        }
    };
    private WindowManager.LayoutParams chipsParams;
    private CrosshairView crosshairView;
    private View eyeCareView;
    private WindowManager.LayoutParams eyeCareParams;
    // v0.4: the per-game screen filter wash (ScreenFilters).
    private View filterView;
    // v0.4: the ping degradation alert (PingAlert + its pill).
    private final PingAlert pingAlert = new PingAlert();
    private TextView pingPillView;
    private final Runnable pingPillHide = () -> {
        removeView(pingPillView);
        pingPillView = null;
    };
    // v0.4: ability range circles (RangeCircleView windows).
    private final List<RangeCircleView> circleViews = new ArrayList<>();
    private final List<WindowManager.LayoutParams> circleParams =
            new ArrayList<>();
    private boolean circleEditing;
    // v0.4: floating stopwatch chips.
    private final List<WatchChip> watches = new ArrayList<>();
    private boolean watchTicking;
    private final Runnable watchTicker = new Runnable() {
        @Override
        public void run() {
            if (!watchTicking) return;
            long now = System.currentTimeMillis();
            boolean anyRunning = false;
            for (WatchChip w : watches) {
                w.render(now);
                if (w.running) anyRunning = true;
            }
            // Nothing running: the ticker parks itself; a tap
            // on a chip restarts it.
            if (!anyRunning) {
                watchTicking = false;
                return;
            }
            ui.postDelayed(this, 100);
        }
    };
    // v0.4: AFK screen-off cover + its wake lock.
    private FrameLayout afkView;
    private TextView afkClock;
    private PowerManager.WakeLock afkLock;
    private Runnable afkShift;
    // v0.4: the capture watermark window, up while recording.
    private TextView markView;
    private final List<View> guardViews = new ArrayList<>();
    private final List<MiniWindow> minis = new ArrayList<>();
    private TextView statusLine;
    private TextView musicLabel;
    private TextView recordTileLabel;
    private Switch dndSwitch;

    /** The bar's first chip (frame-rate position) and the
     *  Game Focus state chip, in whichever bar is on screen. */
    private TextView fpsChipView;
    private TextView focusChipView;
    private TextView focusChipWing;

    /** The true-FPS seam: with the shell helper live (v0.5),
     *  a PrivFps sampler feeds real frame rates in here at
     *  session start; otherwise NO_SOURCE and the first chip
     *  shows the display's Hz via FpsChip — never dressed up
     *  as FPS. */
    static volatile FpsChip.Source fpsSource = FpsChip.NO_SOURCE;

    /** The live FPS sampler for this session, if any. */
    private PrivFps fpsSampler;

    /** Set true once a session's windows are up; the watcher
     *  checks this after starting the service and falls back
     *  to a tap-to-open notification when the bar never came
     *  up (e.g. the platform refused the start). */
    static volatile boolean sessionShown;
    static volatile long sessionShownAt;
    /** The live service instance (v0.7): the watcher peeks
     *  the FPS sampler's recorded series through here when it
     *  closes a session record. Same process, no binder. */
    private static volatile OverlayService liveInstance;

    /** The force-stop parade's floating progress window. */
    private LinearLayout paradeView;
    private TextView paradeText;

    // Companion + barrage (v0.8) -----------------------------------
    private ImageView companionView;
    private WindowManager.LayoutParams companionParams;
    private TextView bubbleView;
    private final Runnable bubbleHide = this::hideBubble;
    private final int[] companionRotation =
            new int[CompanionLines.EVENT_COUNT];
    private volatile boolean lowBattSaid;
    private final Barrage barrageModel = new Barrage();
    private FrameLayout barrageView;
    private final List<View> barrageBubbles = new ArrayList<>();

    // Launch animation (v0.8) --------------------------------------
    private FrameLayout launchView;
    private final Runnable launchHide = this::hideLaunchAnim;

    // Music playlist player (v0.8) ---------------------------------
    private android.media.MediaPlayer player;
    private int playerIndex = -1;
    private TextView playlistNowLabel;
    private TextView playlistPlayBtn;

    // Input triggers + AI Trigger + reminders (Wave 4) ------------
    /** Start the in-game template-capture UI for a game
     *  (started by MainActivity; the overlay owns the screen
     *  while it runs). */
    public static final String ACTION_CAPTURE_TEMPLATE =
            "com.cjd.gxgalaxy.overlay.CAPTURE_TEMPLATE";
    /** Start the one-tap point picker for a stored trigger. */
    public static final String ACTION_PICK_POINT =
            "com.cjd.gxgalaxy.overlay.PICK_POINT";
    public static final String EXTRA_TRIGGER_INDEX = "trigger_index";

    private final List<View> triggerViews = new ArrayList<>();
    private final List<WindowManager.LayoutParams> triggerParams =
            new ArrayList<>();
    private final List<Handler> triggerRapid = new ArrayList<>();
    private int reminderFiredCount;
    private TextView reminderPillView;
    private final Runnable reminderPillHide = () -> {
        removeView(reminderPillView);
        reminderPillView = null;
    };
    /** The AI Trigger watch thread (null = not watching). */
    private volatile Thread aiThread;
    private volatile boolean aiStop;
    private TemplateMatch.Watch aiWatch;
    /** The template at working size: pixels + dimensions. */
    private int[] aiTplPx;
    private int aiTplW;
    private int aiTplH;
    private volatile boolean aiFrameBusy;
    /** What the next "frame" result broadcast is for:
     *  0 = nothing, 1 = template capture (crop the rect),
     *  2 = AI watch match. */
    private volatile int framePurpose;
    private View tplRectView;
    private View tplBarView;
    private int tplSizeDp = 140;
    private String tplPkg;
    private View pointCatchView;

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final PingStats pingStats = new PingStats();
    private volatile boolean ticking;
    private int battStartPct = -1;
    private long battStartMs;
    private float refreshRate = 60f;
    private BroadcastReceiver resultReceiver;

    private static final class MiniWindow {
        FrameLayout root;
        WindowManager.LayoutParams params;
        String kind;
        LinearLayout bodyBox;
        float opacity = 1f;
        /** A picker / dialog window (v0.6): always fully
         *  opaque, no opacity control — see createMini. */
        boolean dialog;
    }

    /** One floating stopwatch chip (v0.4): tap toggles
     *  start/stop, long-press resets (or removes at zero),
     *  drag moves it. Elapsed time lives here, so chips keep
     *  counting while the bar is closed. */
    private static final class WatchChip {
        TextView view;
        WindowManager.LayoutParams params;
        long baseMs;        // elapsed banked while stopped
        long startedAtMs;   // wall time of the current run
        boolean running;

        long elapsed(long now) {
            return baseMs + (running ? now - startedAtMs : 0);
        }

        void render(long now) {
            if (view != null) view.setText(formatWatch(elapsed(now)));
        }
    }

    /** M:SS.t formatting for the stopwatch chips. */
    private static String formatWatch(long ms) {
        long tenths = ms / 100;
        long s = tenths / 10;
        return (s / 60) + ":" + String.format(java.util.Locale.US,
                "%02d", s % 60) + "." + (tenths % 10);
    }

    @Override
    public void onCreate() {
        super.onCreate();
        liveInstance = this;
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        DisplayMetrics dm = getResources().getDisplayMetrics();
        screenW = dm.widthPixels;
        screenH = dm.heightPixels;
        density = dm.density;
        android.view.Display display = wm.getDefaultDisplay();
        if (display != null) refreshRate = display.getRefreshRate();
        NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm != null) {
            try {
                nm.createNotificationChannel(new NotificationChannel(
                        CHANNEL, getString(R.string.overlay_channel_name),
                        NotificationManager.IMPORTANCE_LOW));
            } catch (Throwable ignored) {
            }
        }
        resultReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ctx, Intent intent) {
                String kind = intent.getStringExtra(CaptureService.EXTRA_KIND);
                String error = intent.getStringExtra(CaptureService.EXTRA_ERROR);
                String path = intent.getStringExtra(CaptureService.EXTRA_PATH);
                String text = intent.getStringExtra(CaptureService.EXTRA_TEXT);
                if (error != null) {
                    toast(error);
                    return;
                }
                if ("shot".equals(kind) && path != null) {
                    toast("Screenshot saved");
                    Intent crop = new Intent(OverlayService.this, CropActivity.class);
                    crop.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    crop.putExtra(CropActivity.EXTRA_PATH, path);
                    startActivity(crop);
                } else if ("record".equals(kind)) {
                    refreshRecordTile();
                    updateMarkWindow();
                } else if ("recordstop".equals(kind)) {
                    toast("Recording saved to Movies/GxGalaxy");
                    refreshRecordTile();
                    updateMarkWindow();
                } else if ("ocr".equals(kind) && text != null) {
                    showTextWindow(text);
                } else if ("frame".equals(kind)) {
                    onFrameCaptured();
                }
            }
        };
        // Android 14+ (this app targets 34) refuses to register
        // a receiver for a non-system action without an export
        // flag — the unflagged call throws SecurityException
        // and kills the process the first time this service is
        // created, which is exactly session start. The action
        // is ours alone, so NOT_EXPORTED is the right flag.
        try {
            if (Build.VERSION.SDK_INT >= 33) {
                registerReceiver(resultReceiver,
                        new IntentFilter(CaptureService.RESULT_ACTION),
                        Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(resultReceiver,
                        new IntentFilter(CaptureService.RESULT_ACTION));
            }
        } catch (Throwable refused) {
            CrashLog.recordCaught(this, "overlay receiver", refused);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent == null) return START_STICKY;
        if (ACTION_SHOW.equals(intent.getAction())
                || ACTION_MANUAL.equals(intent.getAction())) {
            manualMode = ACTION_MANUAL.equals(intent.getAction());
            fromTheatre = intent.getBooleanExtra(
                    EXTRA_FROM_THEATRE, false);
            String pkg = intent.getStringExtra(EXTRA_PKG);
            if (pkg != null) gamePkg = pkg;
            // Session start must be failure-proof (v0.5 audit):
            // every step is guarded on its own, so one bad step
            // degrades that one feature — never the process.
            try {
                profile = GameStore.loadProfile(GxStore.of(this), gamePkg);
            } catch (Throwable bad) {
                CrashLog.recordCaught(this, "session profile load", bad);
                profile = new GameStore.Profile();
            }
            CrashLog.sessionNote = "session start: " + gamePkg;
            if (!startForegroundGuarded()) {
                // The platform refused the foreground start
                // (the background watcher path on newer
                // Android). Stop quietly — the process lives,
                // and the watcher posts its tap-to-open
                // fallback because sessionShown stays false.
                stopSelf();
                return START_NOT_STICKY;
            }
            showAll();
        } else if (ACTION_HIDE.equals(intent.getAction())) {
            hideAll();
            clearShellExtras();
            try {
                stopForeground(true);
            } catch (Throwable ignored) {
            }
            stopSelf();
        } else if (ACTION_RECORD_TAPS.equals(intent.getAction())) {
            String pkg = intent.getStringExtra(EXTRA_PKG);
            if (pkg != null) gamePkg = pkg;
            if (!startForegroundGuarded()) {
                stopSelf();
                return START_NOT_STICKY;
            }
            startTapRecording();
        } else if (ACTION_CAPTURE_TEMPLATE.equals(intent.getAction())) {
            String pkg = intent.getStringExtra(EXTRA_PKG);
            if (pkg != null) tplPkg = pkg;
            if (!startForegroundGuarded()) {
                stopSelf();
                return START_NOT_STICKY;
            }
            showTemplateCapture();
        } else if (ACTION_PICK_POINT.equals(intent.getAction())) {
            String pkg = intent.getStringExtra(EXTRA_PKG);
            if (pkg != null) tplPkg = pkg;
            if (!startForegroundGuarded()) {
                stopSelf();
                return START_NOT_STICKY;
            }
            showPointPicker(intent.getIntExtra(EXTRA_TRIGGER_INDEX, -1));
        }
        return START_STICKY;
    }

    /**
     * startForeground, guarded: on Android 14+ the specialUse
     * type must be passed explicitly (the 3-arg form), and
     * ANY refusal — background-start rules, a missing type
     * permission, a platform quirk — returns false instead
     * of throwing the process away. The caller stops the
     * service quietly and the session degrades.
     */
    private boolean startForegroundGuarded() {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, buildNotif(),
                        android.content.pm.ServiceInfo
                                .FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, buildNotif());
            }
            return true;
        } catch (Throwable refused) {
            CrashLog.recordCaught(this, "overlay startForeground",
                    refused);
            return false;
        }
    }

    // Tap recording (macro studio) -----------------------------------

    private View tapCatcher;
    private LinearLayout tapBar;
    private TextView tapCountLabel;
    private final List<GameStore.Point> tapPoints = new ArrayList<>();
    private long tapLastMs;

    private void startTapRecording() {
        stopTapRecording(false);
        tapPoints.clear();
        tapLastMs = System.currentTimeMillis();
        tapCatcher = new View(this);
        tapCatcher.setBackgroundColor(Color.argb(36, 139, 92, 246));
        WindowManager.LayoutParams cp = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT, 0);
        tapCatcher.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_UP) {
                long now = System.currentTimeMillis();
                long delay = tapPoints.isEmpty() ? 0 : now - tapLastMs;
                tapLastMs = now;
                tapPoints.add(new GameStore.Point(
                        (int) e.getRawX(), (int) e.getRawY(), delay));
                if (tapCountLabel != null) {
                    tapCountLabel.setText("Recording taps — "
                            + tapPoints.size() + " so far");
                }
            }
            return true;
        });
        addView(tapCatcher, cp);

        tapBar = new LinearLayout(this);
        tapBar.setOrientation(LinearLayout.HORIZONTAL);
        tapBar.setGravity(Gravity.CENTER_VERTICAL);
        tapBar.setBackgroundResource(popupBgRes());
        tapBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        tapCountLabel = new TextView(this);
        tapCountLabel.setText("Recording taps — 0 so far");
        tapCountLabel.setTextColor(TEXT);
        tapCountLabel.setTextSize(13);
        tapBar.addView(tapCountLabel, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        Button stop = new Button(this);
        stop.setText("Stop");
        stop.setOnClickListener(v -> stopTapRecording(true));
        tapBar.addView(stop);
        WindowManager.LayoutParams bp = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT, 0);
        bp.gravity = Gravity.TOP;
        addView(tapBar, bp);
        Runnable cancelRecording = () -> {
            stopTapRecording(false);
            toast("Tap recording cancelled \u2014 nothing saved");
        };
        backKey(tapCatcher, cancelRecording);
        backKey(tapBar, cancelRecording);
    }

    private void stopTapRecording(boolean save) {
        removeView(tapCatcher);
        tapCatcher = null;
        removeView(tapBar);
        tapBar = null;
        tapCountLabel = null;
        if (save && !gamePkg.isEmpty()) {
            GxStore store = GxStore.of(this);
            GameStore.Macro macro = GameStore.loadMacro(store, gamePkg);
            macro.points.clear();
            macro.points.addAll(tapPoints);
            GameStore.saveMacro(store, gamePkg, macro);
            toast("Saved " + tapPoints.size()
                    + " tap points — see them in the Macro studio");
        }
        tapPoints.clear();
    }

    private Notification buildNotif() {
        return new Notification.Builder(this, CHANNEL)
                .setContentTitle(getString(R.string.overlay_service_notification_title))
                .setContentText(getString(R.string.overlay_service_notification_text))
                .setSmallIcon(R.drawable.ic_stat_gx)
                .build();
    }

    // Window plumbing ----------------------------------------------

    private WindowManager.LayoutParams overlayParams(int w, int h, int flags) {
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                w, h,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                flags, PixelFormat.TRANSLUCENT);
        // Full-bleed (v0.6): without a cutout mode, the system
        // insets an overlay window away from a punch-hole /
        // notch, so the wings sat inside dead margins instead
        // of flush against the screen edges. ALWAYS (API 30+)
        // lets a window draw into the cutout zone on every
        // edge; SHORT_EDGES (28/29) is the best those versions
        // offer. Panel SURFACES go full-bleed this way; the
        // content inside them keeps its distance through
        // safeInsets() padding instead.
        if (Build.VERSION.SDK_INT >= 30) {
            p.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams
                            .LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        } else if (Build.VERSION.SDK_INT >= 28) {
            p.layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams
                            .LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return p;
    }

    /** The punch-hole / notch safe insets of the current
     *  display, {left, top, right, bottom} in pixels — the
     *  distances CONTENT keeps from the edges while panel
     *  surfaces draw underneath. All zero on phones without
     *  a cutout and on API < 28. */
    private int[] safeInsets() {
        int[] zero = {0, 0, 0, 0};
        if (Build.VERSION.SDK_INT < 28) return zero;
        try {
            android.view.Display d = wm.getDefaultDisplay();
            android.view.DisplayCutout cut = d == null ? null : d.getCutout();
            if (cut == null) return zero;
            return new int[]{
                    cut.getSafeInsetLeft(), cut.getSafeInsetTop(),
                    cut.getSafeInsetRight(), cut.getSafeInsetBottom()};
        } catch (Exception ignored) {
            return zero;
        }
    }

    private void addView(View v, WindowManager.LayoutParams p) {
        try {
            wm.addView(v, p);
        } catch (Exception ignored) {
        }
    }

    private void removeView(View v) {
        if (v == null) return;
        try {
            wm.removeView(v);
        } catch (Exception ignored) {
        }
    }

    /**
     * The phone Back button inside a modal overlay window
     * (v0.18): the game bar, the wings, every mini window
     * and the full-screen covers close on Back, and the
     * press never reaches the game underneath — Back
     * closes our layer, it does not exit the game or the
     * app. The window must be focusable (no
     * FLAG_NOT_FOCUSABLE) for keys to arrive at all; the
     * modal windows already were, they just never
     * listened. Passive windows (handle, chips,
     * crosshair, guards) stay not-focusable on purpose:
     * with nothing modal open, Back belongs to the game.
     * A text field inside keeps its own keys; an
     * unhandled Back bubbles up to this listener.
     */
    private void backKey(View root, Runnable action) {
        root.setFocusable(true);
        root.setFocusableInTouchMode(true);
        root.setOnKeyListener((v, keyCode, event) -> {
            if (keyCode != KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) {
                action.run();
            }
            return true;
        });
        root.post(root::requestFocus);
    }

    private int dp(float v) {
        return (int) (v * density + 0.5f);
    }

    // Panel styles (v0.8) ------------------------------------------
    // The picked style (Settings → Game bar style) mapped to
    // the surface drawables every overlay window uses, so the
    // bar, the wings and every picker wear the same look.

    private int panelStyle() {
        return GxStore.of(this).panelStyle();
    }

    private int popupBgRes() {
        // The glass choice (v0.11): with glass off, every
        // popup surface goes solid — the flat dress — because
        // translucency is the work the player chose to skip.
        // (Dialog windows stay fully opaque in every style,
        // the v0.6 rule; this only trades frosted for flat.)
        if (!GxStore.of(this).glassOn()) {
            return panelStyle() == PanelStyles.CONTRAST
                    ? R.drawable.popup_bg_contrast
                    : R.drawable.popup_bg_min;
        }
        switch (panelStyle()) {
            case PanelStyles.COMPACT: return R.drawable.popup_bg_min;
            case PanelStyles.CONTRAST: return R.drawable.popup_bg_contrast;
            default: return R.drawable.popup_bg;
        }
    }

    private int tileBgRes() {
        switch (panelStyle()) {
            case PanelStyles.COMPACT: return R.drawable.tile_bg_min;
            case PanelStyles.CONTRAST: return R.drawable.tile_bg_contrast;
            default: return R.drawable.tile_bg;
        }
    }

    private void toast(String msg) {
        ui.post(() -> Toast.makeText(this, msg, Toast.LENGTH_LONG).show());
    }

    // Show / hide ------------------------------------------------------

    /** One guarded session-start step: a failure is recorded
     *  and that one feature degrades — the session and the
     *  process carry on (the v0.5 failure-proof rule). */
    private void step(String name, Runnable r) {
        try {
            r.run();
        } catch (Throwable bad) {
            CrashLog.recordCaught(this, "session step: " + name, bad);
        }
    }

    private void showAll() {
        sessionShown = false;
        step("reset previous", this::hideAll);
        battStartPct = GameWatcherService.batteryPct(this);
        battStartMs = System.currentTimeMillis();
        pingAlert.reset();
        lowBattSaid = false;
        barrageModel.clear();
        step("launch animation", this::showLaunchAnim);
        step("bar trigger", this::showBarTrigger);
        if (profile != null && profile.chipsOn) {
            step("chips", this::showChips);
        }
        if (profile != null && profile.fpsOverlayOn) {
            step("fps overlay", this::showFpsPill);
        }
        step("companion", this::showCompanion);
        step("input triggers", this::showTriggers);
        step("ai trigger watch", this::startAiWatch);
        if (profile != null && profile.crosshairOn) {
            step("crosshair", this::showCrosshair);
        }
        if (profile != null && profile.eyeCare) {
            step("eye care", () -> showEyeCare(0.35f));
        }
        if (profile != null) {
            step("screen filter", this::applyFilter);
        }
        step("range circles", this::showCircles);
        if (profile != null && profile.mistouch) {
            step("mistouch guards", this::showGuards);
        }
        if (profile != null && profile.keepAwake) {
            // Keep-awake is realised by the chips window flag when
            // chips are on; on its own it uses the handle window.
            if (handleParams != null) {
                handleParams.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
                try {
                    wm.updateViewLayout(handleView, handleParams);
                } catch (Exception ignored) {
                }
            }
        }
        step("brightness", this::applyBrightness);
        step("tickers", this::startTicks);
        step("fps sampler", this::startFpsSampler);
        // A lens left on by a session that died is restored
        // before this session applies its own extras.
        step("hunt restore", () -> HuntJournal.restoreIfLeftOn(this));
        step("shell extras", this::applyShellExtras);
        step("wifi lock", this::applyWifiLock);
        step("dual press", this::showDualPress);
        // Session-start trigger for the Performance force-stop
        // parade: a game whose profile is Performance (or
        // Max+, v0.9) gets its parade as its session begins
        // (Boost & Play arrives here too — it starts this
        // same service). Manual mode (bar opened from the
        // app, no session) never parades.
        if (!manualMode && profile != null
                && (profile.perfMode == GameStore.PERF_PERFORMANCE
                        || profile.perfMode == GameStore.PERF_MAXPLUS)
                && !gamePkg.isEmpty()) {
            step("parade trigger", this::maybeStartParade);
        }
        sessionShown = true;
        sessionShownAt = System.currentTimeMillis();
        GxTileService.refresh(this);
        CrashLog.sessionNote = "in session: " + gamePkg
                + (manualMode ? " (bar opened from the app)"
                        : " (watcher/boost session)");
    }

    private long lastThermalEventSeen;

    /**
     * Thermal Advance hand-off (v0.9): the watcher samples
     * the temperature and stages its responses; this is
     * where they reach the screen — the event line as a
     * toast, and a pending critical drop performed on this
     * game's live profile (the watcher already wrote the
     * stored profile; the overlay's copy follows here so
     * the two never disagree). Runs on the ping thread.
     */
    private void checkThermalSignals() {
        long at = GameWatcherService.thermalEventAtMs;
        if (at > 0 && at != lastThermalEventSeen) {
            lastThermalEventSeen = at;
            final String line = GameWatcherService.thermalEventLine;
            if (line != null && !line.isEmpty()) {
                ui.post(() -> toast(line));
            }
        }
        String drop = GameWatcherService.thermalDropPkg;
        if (drop != null && drop.equals(gamePkg) && profile != null
                && profile.perfMode != GameStore.PERF_BALANCE) {
            GameWatcherService.thermalDropPkg = null;
            ui.post(() -> {
                if (profile == null) return;
                profile.perfMode = GameStore.PERF_BALANCE;
                applyPerfMode();
                rebuildBarSoon();
            });
        }
    }

    /** Feed the FPS chip from the shell helper when one is
     *  live; otherwise the chip keeps the Hz label. Runs its
     *  own thread; a dead helper simply stops the samples. */
    private void startFpsSampler() {
        stopFpsSampler();
        if (gamePkg == null || gamePkg.isEmpty()) return;
        if (!PrivCaps.shellLive(PrivAccess.liveTier(this))) return;
        fpsSampler = new PrivFps(this);
        fpsSource = fpsSampler;
        fpsSampler.start(gamePkg);
    }

    /** The running session's recorded FPS series (v0.7), for
     *  the watcher closing the session record: the sampler
     *  lives in this service (same process), so the watcher
     *  peeks here before the overlay comes down. Empty when
     *  no sampler is running. */
    static java.util.List<Integer> fpsSeriesSnapshot() {
        PrivFps s = null;
        // The sampler is an instance field; the watcher reads
        // it through the live service instance.
        OverlayService self = liveInstance;
        if (self != null) s = self.fpsSampler;
        return s == null ? java.util.Collections.emptyList()
                : s.seriesSnapshot();
    }

    private void stopFpsSampler() {
        if (fpsSampler != null) {
            fpsSampler.stop();
            fpsSampler = null;
        }
        if (fpsSource != FpsChip.NO_SOURCE) {
            fpsSource = FpsChip.NO_SOURCE;
        }
    }

    private static int storeInt(String s) {
        if (s == null) return 0;
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable e) {
            return 0;
        }
    }

    // What this session's shell extras actually applied —
    // the clear path puts back exactly this, nothing more.
    private boolean extrasHzApplied;
    private boolean extrasDpiApplied;
    private boolean huntAppliedHere;
    private boolean govAppliedHere;

    /** The fastest refresh rate this display reports, in
     *  whole Hz — what Max+ forces when the game has no
     *  pick of its own. 0 when it cannot be read. */
    private int maxDisplayHz() {
        try {
            android.view.Display d = wm.getDefaultDisplay();
            if (d == null) return 0;
            float best = 0;
            for (android.view.Display.Mode m : d.getSupportedModes()) {
                if (m.getRefreshRate() > best) best = m.getRefreshRate();
            }
            return Math.round(best);
        } catch (Throwable ignored) {
            return 0;
        }
    }

    /** Apply this game's shell picks (refresh rate / DPI),
     *  its Hunt Mode lens, and Max+'s governor — through
     *  the live helper, on a side thread. Guarded as a
     *  showAll step; any failure just means the picks do
     *  not apply this session. */
    private void applyShellExtras() {
        if (manualMode || gamePkg == null || gamePkg.isEmpty()) return;
        if (!PrivCaps.shellLive(PrivAccess.liveTier(this))) return;
        GxStore store = GxStore.of(this);
        int hzPick = storeInt(store.get("hz_" + gamePkg));
        final int dpi = storeInt(store.get("dpi_" + gamePkg));
        final boolean maxPlus = profile != null
                && profile.perfMode == GameStore.PERF_MAXPLUS;
        // Max+ forces the panel's best rate when the game
        // has no pick of its own ("refresh max").
        final int hz = hzPick > 0 ? hzPick
                : (maxPlus ? maxDisplayHz() : 0);
        // Hunt Mode: the game's preset; in Max+ an unset
        // preset defaults to Vivid (Hunt is part of the
        // tier). Root or Shizuku — the transactions are the
        // shell's either way.
        int huntPick = profile == null ? 0 : profile.huntPreset;
        if (maxPlus && huntPick == HuntMode.OFF) huntPick = HuntMode.VIVID;
        final int hunt = huntPick;
        final boolean wantGov = maxPlus
                && PrivAccess.liveTier(this) == PrivCaps.Tier.ROOT;
        if (hz <= 0 && dpi <= 0 && hunt == HuntMode.OFF && !wantGov) return;
        final String pkg = gamePkg;
        new Thread(() -> {
            try {
                PrivBackend b = PrivAccess.backend(this);
                if (hz > 0) {
                    String[] cmds = PrivCommands.refreshRateSet(hz);
                    if (cmds != null) {
                        boolean ok = true;
                        for (String c : cmds) {
                            ShellProtocol.Result r = b.exec(c);
                            if (r == null || r.exitCode != 0) ok = false;
                        }
                        if (ok) extrasHzApplied = true;
                    }
                }
                if (dpi > 0) {
                    String c = PrivCommands.densitySet(dpi);
                    if (c != null) {
                        ShellProtocol.Result r = b.exec(c);
                        if (r != null && r.exitCode == 0) {
                            extrasDpiApplied = true;
                        }
                    }
                }
                if (hunt != HuntMode.OFF) {
                    String[] lines = PrivCommands.huntApply(hunt);
                    if (lines != null) {
                        boolean ok = true;
                        for (String c : lines) {
                            ShellProtocol.Result r = b.exec(c);
                            if (r == null || r.exitCode != 0) ok = false;
                        }
                        if (ok) {
                            huntAppliedHere = true;
                            HuntJournal.markApplied(this, pkg);
                        }
                    }
                }
                if (wantGov) {
                    govAppliedHere =
                            ShellTweaks.applyPerformanceGovernor(this) > 0;
                }
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
        }, "gx-extras").start();
    }

    /** Put the shell extras back at session end (the
     *  ACTION_HIDE path): exactly what this session applied
     *  — the display picks, the Hunt lens (identity +
     *  saturation 1.0, and the journal cleared), Max+'s
     *  governor. Best-effort, side thread; the Hunt journal
     *  stays marked when the reset cannot run, so the next
     *  launch restores it (see HuntJournal). */
    private void clearShellExtras() {
        if (gamePkg == null || gamePkg.isEmpty()) return;
        GxStore store = GxStore.of(this);
        final boolean hadHz = extrasHzApplied
                || storeInt(store.get("hz_" + gamePkg)) > 0;
        final boolean hadDpi = extrasDpiApplied
                || storeInt(store.get("dpi_" + gamePkg)) > 0;
        final boolean hadHunt = huntAppliedHere
                || gamePkg.equals(HuntJournal.leftOnPkg(this));
        final boolean hadGov = govAppliedHere;
        extrasHzApplied = false;
        extrasDpiApplied = false;
        huntAppliedHere = false;
        govAppliedHere = false;
        if (!hadHz && !hadDpi && !hadHunt && !hadGov) return;
        if (!PrivCaps.shellLive(PrivAccess.liveTier(this))) return;
        new Thread(() -> {
            try {
                PrivBackend b = PrivAccess.backend(this);
                if (hadHz) {
                    for (String c : PrivCommands.refreshRateClear()) {
                        b.exec(c);
                    }
                }
                if (hadDpi) b.exec(PrivCommands.densityReset());
                if (hadHunt) {
                    String[] lines = PrivCommands.huntReset();
                    boolean ok = lines != null;
                    if (lines != null) {
                        for (String c : lines) {
                            ShellProtocol.Result r = b.exec(c);
                            if (r == null || r.exitCode != 0) ok = false;
                        }
                    }
                    if (ok) HuntJournal.markCleared(this);
                }
                if (hadGov) ShellTweaks.restoreGovernor(this);
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
        }, "gx-extras-clear").start();
    }

    private void hideAll() {
        sessionShown = false;
        stopFpsSampler();
        hideFpsPill();
        GxTileService.refresh(this);
        releaseWifiLock();
        ticking = false;
        removeView(handleView);
        handleView = null;
        removeView(triggerStrip);
        triggerStrip = null;
        removeView(dualStripLeft);
        dualStripLeft = null;
        removeView(dualStripRight);
        dualStripRight = null;
        dualPress.reset();
        closeBars();
        removeView(chipsView);
        chipsView = null;
        removeView(crosshairView);
        crosshairView = null;
        removeView(eyeCareView);
        eyeCareView = null;
        removeView(filterView);
        filterView = null;
        ui.removeCallbacks(pingPillHide);
        removeView(pingPillView);
        pingPillView = null;
        hideCircles();
        circleEditing = false;
        for (WatchChip w : new ArrayList<>(watches)) removeWatch(w);
        watchTicking = false;
        exitAfk();
        removeView(markView);
        markView = null;
        for (View g : guardViews) removeView(g);
        guardViews.clear();
        for (MiniWindow m : new ArrayList<>(minis)) closeMini(m);
        removeView(paradeView);
        paradeView = null;
        paradeText = null;
        hideLaunchAnim();
        hideBubble();
        removeView(companionView);
        companionView = null;
        companionParams = null;
        for (View b : barrageBubbles) {
            try {
                b.animate().cancel();
            } catch (Exception ignored) {
            }
        }
        barrageBubbles.clear();
        removeView(barrageView);
        barrageView = null;
        stopPlayer();
        playlistNowLabel = null;
        playlistPlayBtn = null;
        hideTriggers();
        stopAiWatch();
        ui.removeCallbacks(reminderPillHide);
        removeView(reminderPillView);
        reminderPillView = null;
        reminderFiredCount = 0;
        cancelTemplateCapture();
        cancelPointPicker();
    }

    // Launch animation (v0.8) ---------------------------------------
    // A short drawn welcome when a real session starts: the
    // lobby's own starfield and reactor ring over the game,
    // about a second, then gone. A tap dismisses it at once.
    // Skipped for manual bar opens (nothing launched), in
    // Battery saving mode (nothing decorative runs there),
    // and when the user turns it off in Settings.

    private void showLaunchAnim() {
        if (manualMode) return;
        // The launch theatre (v0.11) already gave this
        // session its welcome in the app — not twice.
        if (fromTheatre) return;
        if (profile != null
                && profile.perfMode == GameStore.PERF_BATTERY_SAVING) return;
        GxStore store = GxStore.of(this);
        if (!store.launchAnim()) return;
        hideLaunchAnim();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xE605060F);
        StarfieldView stars = new StarfieldView(this,
                LobbyTheme.theme(store.lobbyTheme()));
        root.addView(stars, new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT));
        LinearLayout centre = new LinearLayout(this);
        centre.setOrientation(LinearLayout.VERTICAL);
        centre.setGravity(Gravity.CENTER);
        ReactorRingView ring = new ReactorRingView(this);
        ring.setAccent(LobbyTheme.ACCENTS[
                        LobbyTheme.accentIndex(store.lobbyAccent())],
                LobbyTheme.secondaryFor(store.lobbyAccent()));
        LinearLayout.LayoutParams ringLp = new LinearLayout.LayoutParams(
                dp(150), dp(150));
        ringLp.gravity = Gravity.CENTER_HORIZONTAL;
        centre.addView(ring, ringLp);
        TextView word = new TextView(this);
        word.setText("GX GALAXY");
        word.setTextColor(TEXT);
        word.setTextSize(17);
        word.setTypeface(Typeface.DEFAULT_BOLD);
        word.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wordLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        wordLp.topMargin = dp(14);
        wordLp.gravity = Gravity.CENTER_HORIZONTAL;
        centre.addView(word, wordLp);
        FrameLayout.LayoutParams centreLp = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        centreLp.gravity = Gravity.CENTER;
        root.addView(centre, centreLp);
        root.setOnClickListener(v -> hideLaunchAnim());
        WindowManager.LayoutParams p = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        launchView = root;
        addView(root, p);
        root.setAlpha(0f);
        root.animate().alpha(1f).setDuration(140).start();
        ui.postDelayed(() -> {
            if (launchView == root) {
                root.animate().alpha(0f).setDuration(260)
                        .withEndAction(this::hideLaunchAnim).start();
            }
        }, 900);
        ui.removeCallbacks(launchHide);
        ui.postDelayed(launchHide, 1500);
    }

    private void hideLaunchAnim() {
        ui.removeCallbacks(launchHide);
        if (launchView != null) {
            try {
                launchView.animate().cancel();
            } catch (Exception ignored) {
            }
            removeView(launchView);
            launchView = null;
        }
    }

    // Mini companion (v0.8) ------------------------------------------
    // The active character's mini form, small and draggable at
    // the screen's edge during sessions. She speaks in little
    // bubbles on game moments (the lines are ours — the active
    // pack may bring its own), and a tap on her opens the bar.
    // Sessions only: a manual bar open from the app is not a
    // game session, so she stays out of it.

    private void showCompanion() {
        if (manualMode) return;
        if (profile == null || !profile.companionOn) return;
        GxStore store = GxStore.of(this);
        if (!store.companionGlobal()) return;
        CharPack.Pack pack = CharacterStore.activePack(this);
        Bitmap art = CharacterStore.loadArt(
                this, pack, CharPack.FORM_MINI, 192);
        if (art == null) return;
        companionView = new ImageView(this);
        companionView.setImageBitmap(art);
        companionView.setContentDescription(pack.name);
        int size = dp(64);
        companionParams = overlayParams(size, size,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        companionParams.gravity = Gravity.TOP | Gravity.START;
        companionParams.x = (int) (store.companionX()
                * Math.max(1, screenW - size));
        companionParams.y = (int) (store.companionY()
                * Math.max(1, screenH - dp(120)));
        companionView.setOnTouchListener(new View.OnTouchListener() {
            private float startX, startY;
            private int startPx, startPy;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                if (companionParams == null) return false;
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = e.getRawX();
                        startY = e.getRawY();
                        startPx = companionParams.x;
                        startPy = companionParams.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - startX) > dp(6)
                                || Math.abs(e.getRawY() - startY) > dp(6)) {
                            moved = true;
                        }
                        companionParams.x = Math.max(0, Math.min(
                                screenW - size,
                                startPx + (int) (e.getRawX() - startX)));
                        companionParams.y = Math.max(0, Math.min(
                                screenH - dp(80),
                                startPy + (int) (e.getRawY() - startY)));
                        try {
                            wm.updateViewLayout(companionView, companionParams);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            toggleBar();
                        } else {
                            GxStore.of(OverlayService.this).setCompanionPos(
                                    companionParams.x
                                            / (float) Math.max(1, screenW - size),
                                    companionParams.y
                                            / (float) Math.max(1, screenH - dp(120)));
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        addView(companionView, companionParams);
        ui.postDelayed(() -> companionSay(CompanionLines.SESSION_START),
                1300);
        // An achievement earned since last session gets its
        // celebration a beat after the greeting (v0.11) —
        // one at a time; the rest wait for the app, where
        // they toast on resume.
        ui.postDelayed(() -> {
            try {
                String label =
                        AchievementCenter.takeFirstPendingLabel(this);
                if (label != null) {
                    companionSayText("Achievement unlocked: " + label + "!");
                }
            } catch (Throwable ignored) {
            }
        }, 4600);
    }

    /** The companion speaks: the active pack's own line for
     *  the event when it has one, else our built-in pool —
     *  rotated per event so she does not repeat herself back
     *  to back. With the game's barrage toggle on, the same
     *  line also drifts across the top as a bubble. */
    private void companionSay(int event) {
        if (companionView == null) return;
        CharPack.Pack pack = CharacterStore.activePack(this);
        int rotation = companionRotation[event]++;
        String line = pack.lineFor(CompanionLines.keyFor(event), rotation);
        if (line == null || line.isEmpty()) {
            // Session start greets the player BY NAME when a
            // profile exists (v0.11) — the wizard's name is
            // who she is talking to.
            line = event == CompanionLines.SESSION_START
                    ? CompanionLines.greeting(
                            GxStore.of(this).playerName(), rotation)
                    : CompanionLines.pick(event, rotation);
        }
        if (line == null || line.isEmpty()) return;
        showBubble(line);
        if (profile != null && profile.barrageOn) {
            spawnBarrage(line);
        }
    }

    /** The companion speaks a line composed elsewhere — an
     *  achievement celebration (v0.11). Same bubble, same
     *  barrage rule; no rotation, the line is the message. */
    private void companionSayText(String line) {
        if (companionView == null) return;
        if (line == null || line.isEmpty()) return;
        showBubble(line);
        if (profile != null && profile.barrageOn) {
            spawnBarrage(line);
        }
    }

    private void showBubble(String line) {
        hideBubble();
        TextView b = new TextView(this);
        b.setText(line);
        b.setTextColor(0xFF1B1440);
        b.setTextSize(12.5f);
        b.setPadding(dp(10), dp(6), dp(10), dp(6));
        b.setBackgroundResource(R.drawable.bubble_bg);
        b.setMaxWidth(dp(190));
        WindowManager.LayoutParams p = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        p.gravity = Gravity.TOP | Gravity.START;
        int cx = companionParams != null ? companionParams.x : 0;
        int cy = companionParams != null ? companionParams.y : dp(200);
        p.x = Math.max(0, Math.min(screenW - dp(190), cx - dp(30)));
        p.y = Math.max(0, cy - dp(56));
        bubbleView = b;
        addView(b, p);
        ui.removeCallbacks(bubbleHide);
        ui.postDelayed(bubbleHide, 3600);
    }

    private void hideBubble() {
        ui.removeCallbacks(bubbleHide);
        removeView(bubbleView);
        bubbleView = null;
    }

    // Barrage bubbles (v0.8) -----------------------------------------
    // The companion's lines can also drift across the top of
    // the game as barrage bubbles. Deliberately cheap: one
    // container window, at most Barrage.MAX_ACTIVE plain text
    // views, each a single translation animation — the pure
    // Barrage model decides capacity and lanes.

    private void spawnBarrage(String line) {
        if (barrageView == null) {
            barrageView = new FrameLayout(this);
            WindowManager.LayoutParams p = overlayParams(
                    WindowManager.LayoutParams.MATCH_PARENT, dp(110),
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            p.gravity = Gravity.TOP | Gravity.START;
            p.y = dp(26);
            addView(barrageView, p);
        }
        long now = System.currentTimeMillis();
        barrageModel.sweep(now);
        int lane = barrageModel.trySpawn(now, line);
        if (lane < 0) return;
        TextView b = new TextView(this);
        b.setText(line);
        b.setTextColor(TEXT);
        b.setTextSize(12.5f);
        b.setPadding(dp(10), dp(5), dp(10), dp(5));
        b.setBackgroundResource(R.drawable.barrage_bg);
        b.setSingleLine(true);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.topMargin = dp(4 + lane * 38);
        barrageView.addView(b, lp);
        barrageBubbles.add(b);
        long life = Barrage.lifeFor(line);
        b.post(() -> {
            if (barrageView == null) return;
            b.setTranslationX(screenW);
            b.animate()
                    .translationX(-b.getWidth() - dp(16))
                    .setDuration(life)
                    .setInterpolator(new android.view.animation
                            .LinearInterpolator())
                    .withEndAction(() -> {
                        if (barrageView != null) {
                            barrageView.removeView(b);
                        }
                        barrageBubbles.remove(b);
                    })
                    .start();
        });
    }

    // Music playlist (v0.8) ------------------------------------------
    // The bar's own player for the songs picked in Settings →
    // Music playlist. The media-session row (other apps'
    // music) stays as it was; when a playlist exists, the
    // Music tile opens this player instead.

    private void onMusicTile() {
        Playlist pl = Playlist.load(GxStore.of(this));
        if (pl.isEmpty()) {
            showMusicRow();
        } else {
            showPlaylistMini();
        }
    }

    private void showPlaylistMini() {
        MiniWindow m = createMini(true, "playlist", "Playlist");
        LinearLayout body = miniBody(m);
        playlistNowLabel = new TextView(this);
        playlistNowLabel.setTextColor(TEXT);
        playlistNowLabel.setTextSize(13.5f);
        playlistNowLabel.setTypeface(Typeface.DEFAULT_BOLD);
        body.addView(playlistNowLabel);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.setGravity(Gravity.CENTER);
        playlistPlayBtn = playlistButton("Play", v -> playlistToggle());
        controls.addView(playlistButton("Prev", v -> playlistStep(-1)));
        controls.addView(playlistPlayBtn);
        controls.addView(playlistButton("Next", v -> playlistStep(1)));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        cp.topMargin = dp(8);
        body.addView(controls, cp);

        ScrollView sv = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, dp(190));
        svLp.topMargin = dp(8);
        body.addView(sv, svLp);
        Playlist pl = Playlist.load(GxStore.of(this));
        for (int i = 0; i < pl.items().size(); i++) {
            final int idx = i;
            Playlist.Entry e = pl.items().get(i);
            TextView row = new TextView(this);
            row.setText((idx == pl.index() ? "› " : "   ")
                    + (e.title.isEmpty() ? "Track " + (idx + 1) : e.title));
            row.setTextColor(idx == pl.index() ? TEXT : MUTED);
            row.setTextSize(12.5f);
            row.setPadding(dp(6), dp(7), dp(6), dp(7));
            row.setOnClickListener(v -> {
                Playlist p2 = Playlist.load(GxStore.of(this));
                p2.setIndex(idx);
                p2.save(GxStore.of(this));
                playCurrent(true);
                refreshPlaylistMini(m);
            });
            list.addView(row);
        }
        TextView note = new TextView(this);
        note.setText("Songs are picked in Gx Galaxy → Settings → "
                + "Music playlist. Other apps' music still answers "
                + "to the music line in the bar.");
        note.setTextColor(MUTED);
        note.setTextSize(11f);
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        np.topMargin = dp(8);
        body.addView(note, np);
        refreshPlaylistMini(m);
    }

    private TextView playlistButton(String label,
                                    View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(TEXT);
        b.setTextSize(12.5f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(14), dp(8), dp(14), dp(8));
        b.setBackgroundResource(tileBgRes());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(4), dp(2), dp(4), dp(2));
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            GxSounds.tileTap(this);
            click.onClick(v);
        });
        return b;
    }

    private void refreshPlaylistMini(MiniWindow m) {
        Playlist pl = Playlist.load(GxStore.of(this));
        if (playlistNowLabel != null) {
            Playlist.Entry cur = pl.current();
            playlistNowLabel.setText(cur == null ? "Nothing picked"
                    : (cur.title.isEmpty()
                            ? "Track " + (pl.index() + 1) : cur.title));
        }
        if (playlistPlayBtn != null) {
            playlistPlayBtn.setText(player != null && playerIndex >= 0
                    && isPlayerPlaying() ? "Pause" : "Play");
        }
    }

    private boolean isPlayerPlaying() {
        try {
            return player != null && player.isPlaying();
        } catch (Throwable bad) {
            return false;
        }
    }

    private void playlistToggle() {
        if (player != null && playerIndex >= 0) {
            try {
                if (player.isPlaying()) {
                    player.pause();
                } else {
                    player.start();
                }
            } catch (Throwable ignored) {
            }
            refreshPlaylistMini(null);
            return;
        }
        playCurrent(true);
    }

    private void playlistStep(int dir) {
        Playlist pl = Playlist.load(GxStore.of(this));
        if (pl.isEmpty()) return;
        if (dir > 0) {
            pl.next();
        } else {
            pl.prev();
        }
        pl.save(GxStore.of(this));
        playCurrent(true);
    }

    /** Loads the playlist's current track into the player
     *  and (when asked) starts it. A track whose permission
     *  or file is gone fails quietly into the next one —
     *  after one full pass it gives up and says so. */
    private void playCurrent(boolean start) {
        Playlist pl = Playlist.load(GxStore.of(this));
        Playlist.Entry cur = pl.current();
        if (cur == null) return;
        try {
            if (player == null) {
                player = new android.media.MediaPlayer();
                player.setAudioStreamType(AudioManager.STREAM_MUSIC);
                player.setOnCompletionListener(mp -> playlistStep(1));
                player.setOnErrorListener((mp, what, extra) -> {
                    stopPlayer();
                    toast("That song could not be played — "
                            + "it may have been moved or deleted.");
                    return true;
                });
            }
            player.reset();
            player.setDataSource(this, Uri.parse(cur.uri));
            playerIndex = pl.index();
            player.prepare();
            if (start) player.start();
        } catch (Throwable bad) {
            stopPlayer();
            toast("That song could not be played — "
                    + "it may have been moved or deleted.");
        }
        refreshPlaylistMini(null);
    }

    private void stopPlayer() {
        if (player != null) {
            try {
                player.release();
            } catch (Throwable ignored) {
            }
            player = null;
        }
        playerIndex = -1;
    }

    // Wi-Fi low-latency lock (v0.7) --------------------------------

    /**
     * Holds the Wi-Fi radio in its low-latency mode for this
     * session when the game's profile asks for it. Public
     * WifiManager API — no helper needed — but the platform
     * and the driver decide what the mode really does, so the
     * outcome is written to the store as a plain state line
     * ("held" / "refused") that the game page shows. Released
     * in hideAll, always.
     */
    private void applyWifiLock() {
        GxStore store = GxStore.of(this);
        if (manualMode || profile == null || !profile.wifiLock) {
            store.setWifiLockState("");
            return;
        }
        try {
            android.net.wifi.WifiManager wfm =
                    (android.net.wifi.WifiManager)
                            getApplicationContext().getSystemService(
                                    Context.WIFI_SERVICE);
            if (wfm == null) {
                store.setWifiLockState("refused");
                return;
            }
            int mode = Build.VERSION.SDK_INT >= 29
                    ? android.net.wifi.WifiManager
                            .WIFI_MODE_FULL_LOW_LATENCY
                    : android.net.wifi.WifiManager.WIFI_MODE_FULL;
            wifiLock = wfm.createWifiLock(mode, "gxgalaxy:session");
            wifiLock.setReferenceCounted(false);
            wifiLock.acquire();
            store.setWifiLockState(wifiLock.isHeld() ? "held" : "refused");
        } catch (Throwable refused) {
            store.setWifiLockState("refused");
            wifiLock = null;
        }
    }

    private void releaseWifiLock() {
        if (wifiLock != null) {
            try {
                if (wifiLock.isHeld()) wifiLock.release();
            } catch (Throwable ignored) {
            }
            wifiLock = null;
        }
    }

    // Dual Press Launch (v0.7) --------------------------------------

    /**
     * Two thin invisible strips, one on each side edge.
     * Holding BOTH for about half a second (the pure
     * DualPress detector decides) opens the bar — the
     * two-handed way in, on top of the picked trigger. The
     * same platform rule as the swipe strip applies: touches
     * landing inside these thin strips are the strips', so
     * they hug the edges and stay 22 dp thin.
     */
    private void showDualPress() {
        if (!GxStore.of(this).dualPress()) return;
        dualStripLeft = dualStrip(true);
        dualStripRight = dualStrip(false);
    }

    private View dualStrip(final boolean left) {
        View strip = new View(this);
        strip.setBackgroundColor(Color.TRANSPARENT);
        WindowManager.LayoutParams p = overlayParams(dp(22),
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        p.gravity = left ? Gravity.START : Gravity.END;
        strip.setOnTouchListener((v, e) -> {
            boolean down = e.getAction() == MotionEvent.ACTION_DOWN
                    || e.getAction() == MotionEvent.ACTION_MOVE;
            if (e.getAction() == MotionEvent.ACTION_UP
                    || e.getAction() == MotionEvent.ACTION_CANCEL) {
                down = false;
            } else if (e.getAction() != MotionEvent.ACTION_DOWN
                    && e.getAction() != MotionEvent.ACTION_MOVE) {
                return false;
            }
            if (dualPress.press(left, down,
                    System.currentTimeMillis())) {
                toggleBar();
            }
            return true;
        });
        addView(strip, p);
        return strip;
    }

    private void applyBrightness() {
        // Brightness lives on the bar window when it opens; with
        // no bar open, a profile brightness is applied to the
        // chips/handle window brightness (per-window, never the
        // system setting). Battery saving with no explicit
        // profile brightness applies its dimmer default (0.35)
        // the same way — an explicit slider choice always wins.
        if (profile == null) return;
        float b;
        if (profile.brightnessMode >= 0) {
            b = profile.brightnessMode / 255f;
        } else if (profile.perfMode == GameStore.PERF_BATTERY_SAVING) {
            b = 0.35f;
        } else {
            return;
        }
        if (chipsParams != null) {
            chipsParams.screenBrightness = b;
            if (chipsView != null) {
                try {
                    wm.updateViewLayout(chipsView, chipsParams);
                } catch (Exception ignored) {
                }
            }
        }
    }

    // Edge handle -------------------------------------------------------

    private void showHandle() {
        GxStore store = GxStore.of(this);
        handleView = new FrameLayout(this);
        TextView dot = new TextView(this);
        dot.setText("G");
        dot.setTextColor(Color.WHITE);
        dot.setTextSize(13);
        dot.setTypeface(Typeface.DEFAULT_BOLD);
        dot.setGravity(Gravity.CENTER);
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(VIOLET);
        dot.setBackground(bg);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(34), dp(34));
        handleView.addView(dot, lp);
        handleParams = overlayParams(dp(34), dp(34),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        handleParams.gravity = Gravity.TOP | Gravity.START;
        float fx = store.handleX();
        float fy = store.handleY();
        handleParams.x = (int) (fx * (screenW - dp(34)));
        handleParams.y = (int) (fy * (screenH - dp(120)));
        handleView.setOnTouchListener(new View.OnTouchListener() {
            private float startX, startY;
            private int startPx, startPy;
            private boolean moved;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = e.getRawX();
                        startY = e.getRawY();
                        startPx = handleParams.x;
                        startPy = handleParams.y;
                        moved = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        int nx = startPx + (int) (e.getRawX() - startX);
                        int ny = startPy + (int) (e.getRawY() - startY);
                        if (Math.abs(e.getRawX() - startX) > dp(6)
                                || Math.abs(e.getRawY() - startY) > dp(6)) {
                            moved = true;
                        }
                        handleParams.x = Math.max(0, Math.min(screenW - dp(34), nx));
                        handleParams.y = Math.max(0, Math.min(screenH - dp(80), ny));
                        try {
                            wm.updateViewLayout(handleView, handleParams);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        if (!moved) {
                            toggleBar();
                        } else {
                            GxStore.of(OverlayService.this).setHandlePos(
                                    handleParams.x / (float) Math.max(1, screenW - dp(34)),
                                    handleParams.y / (float) Math.max(1, screenH - dp(120)));
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        addView(handleView, handleParams);
    }

    /**
     * The way into the bar for this session (v0.6, Settings →
     * "Open the game bar with"): the floating icon, an edge
     * swipe strip, or — when the user asked for both — the
     * strip AND the icon, so a swipe that clashes with the
     * phone's own gestures can never lock anyone out of the
     * bar. (The watcher's tap-to-open notification remains a
     * third safety net when a session starts from the
     * background.)
     */
    private void showBarTrigger() {
        GxStore store = GxStore.of(this);
        int trigger = store.barTrigger();
        if (!EdgeSwipe.isSwipe(trigger) || store.barTriggerIconToo()) {
            showHandle();
        }
        if (EdgeSwipe.isSwipe(trigger)) {
            showTriggerStrip(trigger);
        }
    }

    /**
     * The invisible edge strip a swipe trigger watches: about
     * 22 dp thick along the one chosen edge, nothing drawn.
     * A touch that becomes the named swipe (EdgeSwipe's pure
     * classifier: ~48 dp of travel, inside the cone) opens
     * the bar. Overlay windows cannot hand a touch back to
     * the game once it lands in them, so touches that start
     * inside this thin strip are the strip's — that is the
     * platform's rule, and it is why the strip stays thin
     * and hugs a single edge.
     */
    private void showTriggerStrip(final int trigger) {
        triggerStrip = new View(this);
        triggerStrip.setBackgroundColor(Color.TRANSPARENT);
        int thick = dp(22);
        WindowManager.LayoutParams p;
        switch (trigger) {
            case EdgeSwipe.TRIGGER_SWIPE_DOWN:
                p = overlayParams(WindowManager.LayoutParams.MATCH_PARENT,
                        thick, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
                p.gravity = Gravity.TOP;
                break;
            case EdgeSwipe.TRIGGER_SWIPE_LEFT:
                p = overlayParams(thick,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
                p.gravity = Gravity.END;
                break;
            case EdgeSwipe.TRIGGER_SWIPE_RIGHT:
                p = overlayParams(thick,
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
                p.gravity = Gravity.START;
                break;
            case EdgeSwipe.TRIGGER_SWIPE_UP:
            default:
                p = overlayParams(WindowManager.LayoutParams.MATCH_PARENT,
                        thick, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
                p.gravity = Gravity.BOTTOM;
                break;
        }
        final float threshold = dp(EdgeSwipe.DEFAULT_THRESHOLD_DP);
        triggerStrip.setOnTouchListener(new View.OnTouchListener() {
            private float startX, startY;
            private boolean fired;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = e.getRawX();
                        startY = e.getRawY();
                        fired = false;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (!fired && EdgeSwipe.fired(trigger,
                                e.getRawX() - startX, e.getRawY() - startY,
                                threshold)) {
                            fired = true;
                            toggleBar();
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        return true;
                    default:
                        return false;
                }
            }
        });
        addView(triggerStrip, p);
    }

    // FPS overlay (v0.15) ------------------------------------------------
    // Choreographer frame times measure the DISPLAY's cadence
    // as it reaches this app — never the game's own frame
    // rate. FrameMeter.label keeps the two apart in words:
    // "Game FPS n (measured, gfxinfo)" only when the shell
    // helper feeds a true reading, otherwise "Display n fps
    // measured · not game FPS".

    private void showFpsPill() {
        hideFpsPill();
        fpsPillView = new TextView(this);
        fpsPillView.setTextColor(TEXT);
        fpsPillView.setTextSize(11.5f);
        fpsPillView.setTypeface(Typeface.DEFAULT_BOLD);
        fpsPillView.setPadding(dp(10), dp(5), dp(10), dp(5));
        fpsPillView.setBackgroundResource(R.drawable.chip_bg);
        fpsPillView.setText(FrameMeter.label(-1, -1, refreshRate));
        WindowManager.LayoutParams lp = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        lp.gravity = Gravity.TOP | Gravity.START;
        lp.x = dp(10);
        lp.y = dp(44);
        addView(fpsPillView, lp);
        frameMeter.reset();
        fpsPillRunning = true;
        android.view.Choreographer.getInstance()
                .postFrameCallback(fpsFrameCallback);
        ui.post(fpsPillTick);
    }

    private void hideFpsPill() {
        fpsPillRunning = false;
        ui.removeCallbacks(fpsPillTick);
        try {
            android.view.Choreographer.getInstance()
                    .removeFrameCallback(fpsFrameCallback);
        } catch (Throwable ignored) {
        }
        removeView(fpsPillView);
        fpsPillView = null;
    }

    // Chips -------------------------------------------------------------

    private void showChips() {
        chipsView = new TextView(this);
        chipsView.setTextColor(TEXT);
        chipsView.setTextSize(11.5f);
        chipsView.setTypeface(Typeface.DEFAULT_BOLD);
        chipsView.setPadding(dp(10), dp(5), dp(10), dp(5));
        chipsView.setBackgroundResource(R.drawable.chip_bg);
        chipsParams = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                        | (profile != null && profile.keepAwake
                        ? WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON : 0));
        chipsParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        chipsParams.y = dp(10);
        addView(chipsView, chipsParams);
        updateChipsText();
    }

    private void updateChipsText() {
        if (chipsView == null) return;
        StringBuilder sb = new StringBuilder();
        // First position is the frame-rate slot: a true FPS
        // when a source exists, otherwise the display's real
        // refresh rate labelled Hz — never dressed up as FPS.
        sb.append(FpsChip.label(fpsSource, refreshRate));
        // Whole-device CPU load (v0.7) — the phone's, not the
        // game's, and absent where it cannot be read.
        if (cpuLoadPct >= 0) sb.append("  ·  CPU ").append(cpuLoadPct).append("%");
        long ping = pingStats.last();
        sb.append(ping >= 0 ? "  ·  " + ping + " ms" : "  ·  ping …");
        float temp = GameWatcherService.batteryTempC(this);
        if (temp >= 0) sb.append(String.format(java.util.Locale.US, "  ·  %.0f°C batt", temp));
        int pct = GameWatcherService.batteryPct(this);
        if (pct >= 0) sb.append("  ·  ").append(pct).append("%");
        if (battStartPct > 0 && pct >= 0 && battStartMs > 0) {
            long mins = (System.currentTimeMillis() - battStartMs) / 60000;
            if (mins >= 5 && battStartPct > pct) {
                double perHour = (battStartPct - pct) * 60.0 / mins;
                sb.append(String.format(java.util.Locale.US, "  ·  −%.0f%%/h", perHour));
            }
        }
        chipsView.setText(sb.toString());
    }

    private void startTicks() {
        if (ticking) return;
        ticking = true;
        // Both cadences follow the live performance mode
        // (Battery saving slowest, Performance fastest) and are
        // re-read every cycle, so switching modes mid-session
        // changes the pace without a restart.
        new Thread(() -> {
            while (ticking) {
                long t0 = System.currentTimeMillis();
                long ms = measurePing();
                pingStats.add(ms);
                // Whole-device CPU load for the chips (v0.7):
                // sampled here on the background thread; -1 on
                // phones where /proc/stat cannot be read, and
                // the chips then simply leave the slot out.
                cpuLoadPct = CpuMeter.sample();
                // Ping degradation alert (v0.4): the pure
                // PingAlert decides; this thread only feeds it
                // the rolling average and the game's threshold.
                if (profile != null) {
                    double avg = pingStats.avg();
                    int ev = pingAlert.feed(t0, avg, profile.pingWarnMs);
                    if (ev == PingAlert.FIRE) {
                        final long shownMs = pingStats.last();
                        ui.post(() -> showPingPill(shownMs));
                    }
                }
                ui.post(this::updateChipsText);
                checkThermalSignals();
                // The companion's low-battery line (v0.8):
                // once per downward crossing of 20%, re-armed
                // above 25%, so a long low session is not
                // nagged every cycle.
                int battNow = GameWatcherService.batteryPct(this);
                if (battNow >= 0 && battNow <= 20 && !lowBattSaid) {
                    lowBattSaid = true;
                    ui.post(() -> companionSay(
                            CompanionLines.LOW_BATTERY));
                } else if (battNow > 25) {
                    lowBattSaid = false;
                }
                // Session time reminders (Wave 4): the pure
                // schedule says how many were due by now; a
                // newly due one speaks through the companion
                // and a pill. Separate from the daily limits.
                if (profile != null && profile.reminderEveryMin > 0) {
                    int due = ReminderSchedule.dueCount(
                            battStartMs, profile.reminderEveryMin, t0);
                    if (due > reminderFiredCount) {
                        reminderFiredCount = due;
                        final String line = ReminderSchedule.line(
                                profile.reminderEveryMin, due);
                        ui.post(() -> {
                            showReminderPill(line);
                            companionSay(CompanionLines.REMINDER);
                        });
                    }
                }
                long wait = GameStore.pingIntervalMs(
                        profile == null ? GameStore.PERF_BALANCE : profile.perfMode)
                        - (System.currentTimeMillis() - t0);
                try {
                    Thread.sleep(Math.max(500, wait));
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "gx-ping").start();
        ui.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (!ticking) return;
                updateChipsText();
                ui.postDelayed(this, GameStore.chipsRefreshMs(
                        profile == null ? GameStore.PERF_BALANCE : profile.perfMode));
            }
        }, GameStore.chipsRefreshMs(
                profile == null ? GameStore.PERF_BALANCE : profile.perfMode));
    }

    /** Times a TCP connection to a public DNS host. The figure
     *  is labelled "ms" next to the word ping — a connection
     *  time, close to but not identical with an ICMP echo. */
    private long measurePing() {
        Socket s = new Socket();
        try {
            long t0 = System.currentTimeMillis();
            s.connect(new InetSocketAddress("1.1.1.1", 443), 1500);
            long dt = System.currentTimeMillis() - t0;
            s.close();
            return dt;
        } catch (Exception e) {
            try {
                s.close();
            } catch (Exception ignored) {
            }
            return -1;
        }
    }

    // Crosshair -----------------------------------------------------------

    private void showCrosshair() {
        crosshairView = new CrosshairView(this);
        int size = dp(140);
        WindowManager.LayoutParams p = overlayParams(size, size,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        p.gravity = Gravity.CENTER;
        p.x = profile != null ? profile.crosshairOffsetX : 0;
        p.y = profile != null ? profile.crosshairOffsetY : 0;
        if (profile != null) {
            crosshairView.setCrosshair(profile.crosshairStyle,
                    profile.crosshairColor, profile.crosshairSize);
        }
        addView(crosshairView, p);
    }

    // Eye-care + mistouch --------------------------------------------------

    private void showEyeCare(float intensity) {
        removeView(eyeCareView);
        eyeCareView = new View(this);
        int alpha = (int) (Math.max(0f, Math.min(0.7f, intensity)) * 255);
        eyeCareView.setBackgroundColor(Color.argb(alpha, 255, 166, 66));
        eyeCareParams = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        addView(eyeCareView, eyeCareParams);
    }

    // Ping alert (v0.4) ------------------------------------------------------

    /** The one small pill the PingAlert allows per episode.
     *  Tapping it dismisses; it also fades on its own. */
    private void showPingPill(long lastMs) {
        if (pingPillView != null) return;
        pingPillView = new TextView(this);
        pingPillView.setText(lastMs >= 0
                ? "Connection unstable — ping " + lastMs + " ms"
                : "Connection unstable — no answer");
        pingPillView.setTextColor(TEXT);
        pingPillView.setTextSize(12);
        pingPillView.setTypeface(Typeface.DEFAULT_BOLD);
        pingPillView.setPadding(dp(12), dp(6), dp(12), dp(6));
        pingPillView.setBackgroundResource(R.drawable.chip_bg);
        WindowManager.LayoutParams p = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(52);
        pingPillView.setOnClickListener(v -> {
            ui.removeCallbacks(pingPillHide);
            pingPillHide.run();
        });
        addView(pingPillView, p);
        ui.removeCallbacks(pingPillHide);
        ui.postDelayed(pingPillHide, 6000);
        companionSay(CompanionLines.PING_BAD);
    }

    // Screen filter (v0.4) -----------------------------------------------------

    /** (Re)applies the profile's screen filter wash. A filter
     *  is a translucent colour over the game — it tints, it
     *  cannot re-grade the game's own picture. */
    private void applyFilter() {
        removeView(filterView);
        filterView = null;
        if (profile == null) return;
        int color = ScreenFilters.colorFor(
                profile.filterMode, profile.filterIntensity);
        if (color == 0) return;
        filterView = new View(this);
        filterView.setBackgroundColor(color);
        addView(filterView, overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE));
    }

    private void cycleFilter() {
        if (profile == null) return;
        profile.filterMode = ScreenFilters.next(profile.filterMode);
        saveProfile();
        applyFilter();
        toast(profile.filterMode == ScreenFilters.NONE
                ? "Screen filter off"
                : "Screen filter: " + ScreenFilters.name(profile.filterMode)
                + " (a colour wash over the game)");
    }

    // Range circles (v0.4) -------------------------------------------------------

    private void showCircles() {
        hideCircles();
        if (profile == null) return;
        for (int i = 0; i < profile.rangeCircles.size(); i++) {
            GameStore.RangeCircle c = profile.rangeCircles.get(i);
            if (!c.on) continue;
            RangeCircleView v = new RangeCircleView(this);
            v.setColor(c.color);
            v.setEditing(circleEditing);
            int size = dp(c.clampedRadius() * 2);
            WindowManager.LayoutParams p = overlayParams(size, size,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | (circleEditing ? 0
                            : WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE));
            p.gravity = Gravity.TOP | Gravity.START;
            p.x = Math.round(c.clampedX() / 1000f * screenW) - size / 2;
            p.y = Math.round(c.clampedY() / 1000f * screenH) - size / 2;
            if (circleEditing) attachCircleDrag(v, p, i);
            addView(v, p);
            circleViews.add(v);
            circleParams.add(p);
        }
    }

    private void hideCircles() {
        for (View v : circleViews) removeView(v);
        circleViews.clear();
        circleParams.clear();
    }

    /** Dragging a circle in edit mode: the centre follows the
     *  finger and is written back as screen permille. */
    private void attachCircleDrag(final RangeCircleView v,
                                  final WindowManager.LayoutParams p,
                                  final int idx) {
        v.setOnTouchListener(new View.OnTouchListener() {
            private float sx, sy;
            private int px, py;

            @Override
            public boolean onTouch(View view, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        px = p.x;
                        py = p.y;
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int half = p.width / 2;
                        p.x = Math.max(-half, Math.min(screenW - half,
                                px + (int) (e.getRawX() - sx)));
                        p.y = Math.max(-half, Math.min(screenH - half,
                                py + (int) (e.getRawY() - sy)));
                        try {
                            wm.updateViewLayout(v, p);
                        } catch (Exception ignored) {
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL: {
                        if (profile != null && idx < profile.rangeCircles.size()) {
                            GameStore.RangeCircle c =
                                    profile.rangeCircles.get(idx);
                            int half = p.width / 2;
                            c.xPermille = Math.round(
                                    (p.x + half) * 1000f / Math.max(1, screenW));
                            c.yPermille = Math.round(
                                    (p.y + half) * 1000f / Math.max(1, screenH));
                            saveProfile();
                        }
                        return true;
                    }
                    default:
                        return false;
                }
            }
        });
    }

    /** The Range circles editor: per circle an on switch, a
     *  radius slider and the family colours; the rings
     *  themselves are dragged on the game behind it. */
    private void openCircleEditor() {
        if (profile == null) return;
        circleEditing = true;
        showCircles();
        MiniWindow m = createMini(true, "circles", "Range circles");
        LinearLayout body = miniBody(m);
        TextView help = new TextView(this);
        help.setText("Drag each ring on the screen to place it around "
                + "your character, set its size here, then tap Done to lock.");
        help.setTextColor(MUTED);
        help.setTextSize(11.5f);
        body.addView(help);
        for (int i = 0; i < profile.rangeCircles.size(); i++) {
            final int idx = i;
            final GameStore.RangeCircle c = profile.rangeCircles.get(i);
            LinearLayout head = new LinearLayout(this);
            head.setOrientation(LinearLayout.HORIZONTAL);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = new TextView(this);
            name.setText("Circle " + (idx + 1));
            name.setTextColor(TEXT);
            name.setTextSize(13);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            head.addView(name, new LinearLayout.LayoutParams(
                    0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
            Switch sw = new Switch(this);
            styleSwitch(sw);
            sw.setChecked(c.on);
            sw.setOnCheckedChangeListener((b, on) -> {
                c.on = on;
                saveProfile();
                showCircles();
            });
            head.addView(sw);
            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
            hlp.topMargin = dp(8);
            body.addView(head, hlp);

            TextView radiusLabel = new TextView(this);
            radiusLabel.setText("Radius: " + c.clampedRadius() + " dp");
            radiusLabel.setTextColor(MUTED);
            radiusLabel.setTextSize(11.5f);
            body.addView(radiusLabel);
            SeekBar seek = new SeekBar(this);
            seek.setMax(260); // 40..300 dp
            seek.setProgress(c.clampedRadius() - 40);
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar s, int progress,
                                              boolean fromUser) {
                    if (!fromUser) return;
                    c.radiusDp = progress + 40;
                    radiusLabel.setText("Radius: " + c.radiusDp + " dp");
                    saveProfile();
                    showCircles();
                }

                @Override
                public void onStartTrackingTouch(SeekBar s) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar s) {
                }
            });
            body.addView(seek);

            LinearLayout colors = new LinearLayout(this);
            colors.setOrientation(LinearLayout.HORIZONTAL);
            for (int col : GameStore.RANGE_COLORS) {
                TextView dot = new TextView(this);
                android.graphics.drawable.GradientDrawable g =
                        new android.graphics.drawable.GradientDrawable();
                g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
                g.setColor(col);
                dot.setBackground(g);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        dp(26), dp(26));
                dlp.rightMargin = dp(8);
                dot.setOnClickListener(v -> {
                    c.color = col;
                    saveProfile();
                    showCircles();
                });
                colors.addView(dot, dlp);
            }
            body.addView(colors);
        }
        Button done = new Button(this);
        done.setText("Done — lock the circles");
        done.setOnClickListener(v -> {
            circleEditing = false;
            showCircles();
            closeMini(m);
        });
        body.addView(done);
        closeBars();
    }

    // Stopwatch chips (v0.4) ------------------------------------------------------

    /** The Timer tile's chooser: the existing countdown timer
     *  window, or a new floating stopwatch chip. */
    private void openWatchChooser() {
        MiniWindow m = createMini(true, "watches", "Timer & stopwatches");
        LinearLayout body = miniBody(m);
        buildWatchChooser(m, body);
        closeBars();
    }

    private void buildWatchChooser(final MiniWindow m,
                                   final LinearLayout body) {
        body.removeAllViews();
        Button timer = new Button(this);
        timer.setText("Countdown timer (respawn presets)");
        timer.setOnClickListener(v -> {
            closeMini(m);
            openMini("timer");
        });
        body.addView(timer);
        Button add = new Button(this);
        add.setText(watches.size() >= 4
                ? "Stopwatches full (4)"
                : "Add a stopwatch chip");
        add.setEnabled(watches.size() < 4);
        add.setOnClickListener(v -> {
            addWatch();
            buildWatchChooser(m, body);
        });
        body.addView(add);
        for (final WatchChip w : new ArrayList<>(watches)) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView t = new TextView(this);
            t.setText("Stopwatch — " + formatWatch(
                    w.elapsed(System.currentTimeMillis())));
            t.setTextColor(MUTED);
            t.setTextSize(12);
            row.addView(t, new LinearLayout.LayoutParams(
                    0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
            Button rm = new Button(this);
            rm.setText("Remove");
            rm.setOnClickListener(v -> {
                removeWatch(w);
                buildWatchChooser(m, body);
            });
            row.addView(rm);
            body.addView(row);
        }
        TextView help = new TextView(this);
        help.setText("Chips float over the game and keep counting while "
                + "the bar is closed. Tap a chip to start or stop it, "
                + "drag to move it, long-press to reset it (long-press "
                + "at zero removes it).");
        help.setTextColor(MUTED);
        help.setTextSize(11.5f);
        body.addView(help);
    }

    private void addWatch() {
        if (watches.size() >= 4) {
            toast("Four stopwatches is the limit");
            return;
        }
        final WatchChip w = new WatchChip();
        TextView chip = new TextView(this);
        chip.setText("0:00.0");
        chip.setTextColor(TEXT);
        chip.setTextSize(13);
        chip.setTypeface(Typeface.DEFAULT_BOLD);
        chip.setPadding(dp(10), dp(5), dp(10), dp(5));
        chip.setBackgroundResource(R.drawable.chip_bg);
        w.view = chip;
        w.params = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        w.params.gravity = Gravity.TOP | Gravity.START;
        w.params.x = dp(20) + watches.size() * dp(18);
        w.params.y = dp(150) + watches.size() * dp(46);
        chip.setOnTouchListener(new View.OnTouchListener() {
            private float sx, sy;
            private int px, py;
            private boolean moved;
            private long downAt;
            private final Runnable longPress = () -> {
                if (moved) return;
                long now = System.currentTimeMillis();
                if (w.elapsed(now) > 0) {
                    w.running = false;
                    w.baseMs = 0;
                    w.render(now);
                    toast("Stopwatch reset");
                } else {
                    removeWatch(w);
                    toast("Stopwatch removed");
                }
            };

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        px = w.params.x;
                        py = w.params.y;
                        moved = false;
                        downAt = System.currentTimeMillis();
                        ui.postDelayed(longPress, 600);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (Math.abs(e.getRawX() - sx) > dp(8)
                                || Math.abs(e.getRawY() - sy) > dp(8)) {
                            moved = true;
                            ui.removeCallbacks(longPress);
                        }
                        if (moved) {
                            w.params.x = Math.max(0, Math.min(
                                    screenW - dp(60),
                                    px + (int) (e.getRawX() - sx)));
                            w.params.y = Math.max(0, Math.min(
                                    screenH - dp(60),
                                    py + (int) (e.getRawY() - sy)));
                            try {
                                wm.updateViewLayout(chip, w.params);
                            } catch (Exception ignored) {
                            }
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        ui.removeCallbacks(longPress);
                        if (!moved
                                && System.currentTimeMillis() - downAt < 600) {
                            long now = System.currentTimeMillis();
                            if (w.running) {
                                w.baseMs = w.elapsed(now);
                                w.running = false;
                            } else {
                                w.startedAtMs = now;
                                w.running = true;
                                ensureWatchTicker();
                            }
                            w.render(now);
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        watches.add(w);
        addView(chip, w.params);
    }

    private void removeWatch(WatchChip w) {
        watches.remove(w);
        removeView(w.view);
    }

    private void ensureWatchTicker() {
        if (watchTicking) return;
        watchTicking = true;
        ui.post(watchTicker);
    }

    // AFK screen off (v0.4) ---------------------------------------------------------

    /** The AFK tile's help first: what the mode does, the
     *  honest LCD note, then the start button. */
    private void openAfkHelp() {
        MiniWindow m = createMini(true, "afk", "AFK screen off");
        LinearLayout body = miniBody(m);
        TextView note = new TextView(this);
        note.setText("Covers the screen with true black and keeps the "
                + "phone awake, so the game keeps running while you are "
                + "away — made for idle and farming games. On OLED "
                + "screens the black pixels are truly off; on LCD "
                + "screens the panel still glows slightly. The game "
                + "keeps running because the device does not sleep.\n\n"
                + "To wake: touch and hold the black screen for about "
                + "a second.");
        note.setTextColor(MUTED);
        note.setTextSize(12);
        body.addView(note);
        Button start = new Button(this);
        start.setText("Start AFK screen off");
        start.setOnClickListener(v -> {
            closeMini(m);
            closeBars();
            enterAfk();
        });
        body.addView(start);
        closeBars();
    }

    private void enterAfk() {
        if (afkView != null) return;
        afkView = new FrameLayout(this);
        afkView.setBackgroundColor(Color.BLACK);
        afkClock = new TextView(this);
        afkClock.setTextColor(0xFF3A3F55);
        afkClock.setTextSize(16);
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.TOP | Gravity.START;
        afkView.addView(afkClock, clp);
        final TextView hint = new TextView(this);
        hint.setText("Keep holding to wake…");
        hint.setTextColor(0xFF565D78);
        hint.setTextSize(12);
        hint.setVisibility(View.GONE);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        hlp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hlp.bottomMargin = dp(48);
        afkView.addView(hint, hlp);
        WindowManager.LayoutParams p = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT, 0);
        p.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
        final Runnable wake = () -> {
            hint.setVisibility(View.GONE);
            exitAfk();
        };
        afkView.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                hint.setVisibility(View.VISIBLE);
                ui.postDelayed(wake, 1000);
            } else if (e.getAction() == MotionEvent.ACTION_UP
                    || e.getAction() == MotionEvent.ACTION_CANCEL) {
                ui.removeCallbacks(wake);
                hint.setVisibility(View.GONE);
            }
            return true;
        });
        addView(afkView, p);
        backKey(afkView, this::exitAfk);
        try {
            PowerManager pm = (PowerManager)
                    getSystemService(POWER_SERVICE);
            if (pm != null) {
                afkLock = pm.newWakeLock(
                        PowerManager.PARTIAL_WAKE_LOCK, "gxgalaxy:afk");
                afkLock.setReferenceCounted(false);
                afkLock.acquire(4 * 60 * 60 * 1000L);
            }
        } catch (Exception ignored) {
            afkLock = null;
        }
        // The tiny clock drifts between a few spots so no
        // pixel sits lit in one place (burn-in care).
        final int[][] spots = {
                {30, 60}, {160, 200}, {60, 420}, {220, 90}, {120, 300}};
        final int[] spot = {0};
        afkShift = new Runnable() {
            @Override
            public void run() {
                if (afkView == null || afkClock == null) return;
                afkClock.setText(new SimpleDateFormat("HH:mm",
                        java.util.Locale.US).format(new Date()));
                FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams)
                        afkClock.getLayoutParams();
                lp.leftMargin = dp(spots[spot[0] % spots.length][0]);
                lp.topMargin = dp(spots[spot[0] % spots.length][1]);
                spot[0]++;
                afkClock.setLayoutParams(lp);
                ui.postDelayed(this, 50_000);
            }
        };
        afkShift.run();
    }

    private void exitAfk() {
        if (afkShift != null) {
            ui.removeCallbacks(afkShift);
            afkShift = null;
        }
        if (afkLock != null) {
            try {
                if (afkLock.isHeld()) afkLock.release();
            } catch (Exception ignored) {
            }
            afkLock = null;
        }
        removeView(afkView);
        afkView = null;
        afkClock = null;
    }

    // GIF maker (v0.4) ---------------------------------------------------------------

    private File gxMoviesDir() {
        return new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_MOVIES), "GxGalaxy");
    }

    private File gxPicturesDir() {
        return new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES), "GxGalaxy");
    }

    /** Pick a recording, trim a piece of it, get an animated
     *  GIF (480 px wide, 10 fps) in Pictures/GxGalaxy. */
    private void openGifMaker() {
        MiniWindow m = createMini(true, "gif", "GIF maker");
        LinearLayout body = miniBody(m);
        TextView help = new TextView(this);
        help.setText("Turn a piece of a screen recording into a small "
                + "animated GIF — 480 px wide, 10 frames a second, "
                + "saved to Pictures/GxGalaxy.");
        help.setTextColor(MUTED);
        help.setTextSize(11.5f);
        body.addView(help);
        File dir = gxMoviesDir();
        File[] files = dir.listFiles((d, name) ->
                name.toLowerCase(java.util.Locale.US).endsWith(".mp4"));
        if (files == null || files.length == 0) {
            TextView none = new TextView(this);
            none.setText("No recordings yet. Record from the bar first "
                    + "(the Record tile), then come back.");
            none.setTextColor(MUTED);
            none.setTextSize(12);
            body.addView(none);
            closeBars();
            return;
        }
        java.util.Arrays.sort(files, (a, b) ->
                Long.compare(b.lastModified(), a.lastModified()));
        for (final File f : files) {
            Button b = new Button(this);
            b.setText(f.getName() + "  ·  "
                    + (f.length() / 1024) + " KB");
            b.setAllCaps(false);
            b.setOnClickListener(v -> buildGifTrim(body, f));
            body.addView(b);
        }
        closeBars();
    }

    private void buildGifTrim(final LinearLayout body, final File file) {
        long durMs = recordingDurationMs(file);
        body.removeAllViews();
        Button back = new Button(this);
        back.setText("‹ Pick another recording");
        back.setAllCaps(false);
        back.setOnClickListener(v -> {
            body.removeAllViews();
            // Rebuild the picker in place.
            TextView help = new TextView(this);
            help.setText("Pick a recording:");
            help.setTextColor(MUTED);
            help.setTextSize(11.5f);
            body.addView(help);
            File[] files = gxMoviesDir().listFiles((d, name) ->
                    name.toLowerCase(java.util.Locale.US).endsWith(".mp4"));
            if (files != null) {
                java.util.Arrays.sort(files, (a, b) ->
                        Long.compare(b.lastModified(), a.lastModified()));
                for (final File f : files) {
                    Button rb = new Button(this);
                    rb.setText(f.getName() + "  ·  "
                            + (f.length() / 1024) + " KB");
                    rb.setAllCaps(false);
                    rb.setOnClickListener(v2 -> buildGifTrim(body, f));
                    body.addView(rb);
                }
            }
        });
        body.addView(back);
        TextView name = new TextView(this);
        name.setText(file.getName() + (durMs > 0
                ? "  ·  " + (durMs / 1000) + "s" : ""));
        name.setTextColor(TEXT);
        name.setTextSize(12.5f);
        body.addView(name);
        if (durMs <= 0) {
            TextView bad = new TextView(this);
            bad.setText("This recording's length could not be read.");
            bad.setTextColor(MUTED);
            bad.setTextSize(12);
            body.addView(bad);
            return;
        }
        final int durUnits = (int) (durMs / 100); // 100 ms steps
        final int[] startU = {0};
        final int[] lenU = {Math.min(30, durUnits)};
        final TextView startLabel = new TextView(this);
        startLabel.setTextColor(MUTED);
        startLabel.setTextSize(11.5f);
        body.addView(startLabel);
        SeekBar startSeek = new SeekBar(this);
        startSeek.setMax(Math.max(0, durUnits - 10));
        body.addView(startSeek);
        final TextView lenLabel = new TextView(this);
        lenLabel.setTextColor(MUTED);
        lenLabel.setTextSize(11.5f);
        body.addView(lenLabel);
        SeekBar lenSeek = new SeekBar(this);
        lenSeek.setMax(40); // +10 → 1.0..5.0 s
        lenSeek.setProgress(Math.max(0, lenU[0] - 10));
        body.addView(lenSeek);
        final Runnable labels = () -> {
            startLabel.setText(String.format(java.util.Locale.US,
                    "Start: %.1f s", startU[0] / 10f));
            lenLabel.setText(String.format(java.util.Locale.US,
                    "Length: %.1f s (up to 5)", lenU[0] / 10f));
        };
        labels.run();
        startSeek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar s, int progress,
                                                  boolean fromUser) {
                        if (!fromUser) return;
                        startU[0] = progress;
                        int maxLen = Math.min(50, durUnits - startU[0]);
                        if (lenU[0] > maxLen) {
                            lenU[0] = Math.max(10, maxLen);
                            lenSeek.setProgress(lenU[0] - 10);
                        }
                        labels.run();
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {
                    }
                });
        lenSeek.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar s, int progress,
                                                  boolean fromUser) {
                        if (!fromUser) return;
                        lenU[0] = Math.min(progress + 10,
                                Math.min(50, durUnits - startU[0]));
                        labels.run();
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {
                    }
                });
        final TextView status = new TextView(this);
        status.setTextColor(MUTED);
        status.setTextSize(12);
        body.addView(status);
        final Button share = new Button(this);
        share.setText("Share GIF");
        share.setVisibility(View.GONE);
        body.addView(share);
        Button make = new Button(this);
        make.setText("Make GIF");
        make.setOnClickListener(v -> {
            share.setVisibility(View.GONE);
            makeGif(file, startU[0] * 100L, lenU[0] * 100L,
                    status, share);
        });
        body.addView(make);
    }

    private long recordingDurationMs(File f) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(f.getAbsolutePath());
            String d = mmr.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DURATION);
            return d == null ? -1 : Long.parseLong(d);
        } catch (Exception e) {
            return -1;
        } finally {
            try {
                mmr.release();
            } catch (Exception ignored) {
            }
        }
    }

    /** Frame-grab + encode on a background thread; the status
     *  label counts frames as they land. */
    private void makeGif(final File src, final long startMs,
                         final long lenMs, final TextView status,
                         final Button share) {
        status.setText("Making GIF…");
        new Thread(() -> {
            MediaMetadataRetriever mmr = new MediaMetadataRetriever();
            File outFile = null;
            try {
                mmr.setDataSource(src.getAbsolutePath());
                File dir = gxPicturesDir();
                if (!dir.exists()) dir.mkdirs();
                outFile = new File(dir, "GX_" + new SimpleDateFormat(
                        "yyyyMMdd_HHmmss", java.util.Locale.US)
                        .format(new Date()) + ".gif");
                int frames = (int) Math.max(1, lenMs / 100);
                GifEncoder enc = null;
                FileOutputStream fos = null;
                int encW = 0;
                int encH = 0;
                for (int f = 0; f < frames; f++) {
                    long tUs = (startMs + f * 100L) * 1000L;
                    Bitmap bmp = mmr.getFrameAtTime(tUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    if (bmp == null) continue;
                    if (enc == null) {
                        encW = 480;
                        encH = Math.max(2, Math.round(
                                bmp.getHeight() * 480f / bmp.getWidth()));
                        fos = new FileOutputStream(outFile);
                        enc = new GifEncoder(fos, encW, encH);
                    }
                    Bitmap scaled = Bitmap.createScaledBitmap(
                            bmp, encW, encH, true);
                    int[] px = new int[encW * encH];
                    scaled.getPixels(px, 0, encW, 0, 0, encW, encH);
                    enc.addFrame(px, 100);
                    if (scaled != bmp) scaled.recycle();
                    bmp.recycle();
                    final int done = f + 1;
                    final int total = frames;
                    ui.post(() -> status.setText(
                            "Making GIF… frame " + done + "/" + total));
                }
                if (enc == null) {
                    ui.post(() -> status.setText(
                            "No frames could be read from that part."));
                    return;
                }
                enc.finish();
                if (fos != null) fos.close();
                final File doneFile = outFile;
                try {
                    android.media.MediaScannerConnection.scanFile(
                            OverlayService.this,
                            new String[]{doneFile.getAbsolutePath()},
                            new String[]{"image/gif"}, null);
                } catch (Exception ignored) {
                }
                ui.post(() -> {
                    status.setText("GIF saved: " + doneFile.getName()
                            + " (" + (doneFile.length() / 1024) + " KB)");
                    share.setVisibility(View.VISIBLE);
                    share.setOnClickListener(v -> shareGif(doneFile));
                });
            } catch (Exception e) {
                final String msg = e.getMessage();
                ui.post(() -> status.setText(
                        "GIF failed: " + (msg == null ? e.toString() : msg)));
            } finally {
                try {
                    mmr.release();
                } catch (Exception ignored) {
                }
            }
        }, "gx-gif").start();
    }

    private void shareGif(File f) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("image/gif");
            send.putExtra(Intent.EXTRA_STREAM,
                    ShareProvider.uriFor(this, f));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            Intent chooser = Intent.createChooser(send, "Share GIF");
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(chooser);
        } catch (Exception e) {
            toast("No app could take the GIF");
        }
    }

    // Capture watermark (v0.4) ---------------------------------------------------------

    /** While a recording runs with the watermark setting on, a
     *  small wordmark window sits over the game — the recorder
     *  captures the screen, so the mark is part of the video.
     *  (Screenshots get the same mark drawn in, in
     *  CaptureService.) */
    private void updateMarkWindow() {
        boolean want = CaptureService.isRecording()
                && GxStore.of(this).watermark();
        if (want && markView == null) {
            markView = new TextView(this);
            markView.setText("Gx Galaxy");
            markView.setTextColor(0xB3FFFFFF);
            markView.setTextSize(12);
            markView.setTypeface(Typeface.DEFAULT_BOLD);
            markView.setShadowLayer(3, 0, 1, 0x99000000);
            WindowManager.LayoutParams p = overlayParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                            | WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            p.gravity = Gravity.BOTTOM | Gravity.END;
            p.x = dp(10);
            p.y = dp(10);
            addView(markView, p);
        } else if (!want && markView != null) {
            removeView(markView);
            markView = null;
        }
    }

    private void showGuards() {
        for (View g : guardViews) removeView(g);
        guardViews.clear();
        int[][] edges = {
                {Gravity.START, dp(14), WindowManager.LayoutParams.MATCH_PARENT},
                {Gravity.END, dp(14), WindowManager.LayoutParams.MATCH_PARENT},
        };
        for (int[] e : edges) {
            View strip = new View(this);
            strip.setBackgroundColor(Color.TRANSPARENT);
            WindowManager.LayoutParams p = overlayParams(e[1], e[2],
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            p.gravity = Gravity.TOP | e[0];
            strip.setOnTouchListener((v, ev) -> true); // swallow
            addView(strip, p);
            guardViews.add(strip);
        }
    }

    // Game bar ----------------------------------------------------------------

    /**
     * Opens or closes the game bar. In portrait it is the v0.1
     * panel; in landscape it is the wing layout (see buildWings).
     * Closing removes every bar window and stops the status
     * pill — nothing of the bar survives, exactly as in v0.1.
     */
    private void toggleBar() {
        if (barView != null || wingView != null) {
            closeBars();
        } else {
            GxSounds.barOpen(this);
            if (PanelStyles.isDeck(panelStyle())) {
                // The Console Deck (v0.11) is one shape in
                // both orientations — no wings, no panel.
                buildDeck();
            } else if (isLandscape()) {
                buildWings();
            } else {
                buildBar();
            }
        }
    }

    private void closeBars() {
        pillTicking = false;
        pillGen++;
        deckTicking = false;
        deckGen++;
        deckClock = null;
        deckCpuWing = null;
        deckGpuWing = null;
        deckDots = null;
        pillView = null;
        wingStatusLine = null;
        wingMusicLabel = null;
        gaugeTemp = null;
        gaugeHz = null;
        gaugeRam = null;
        statusLine = null;
        fpsChipView = null;
        focusChipView = null;
        focusChipWing = null;
        if (barView != null) {
            removeView(barView);
            barView = null;
        }
        if (wingView != null) {
            removeView(wingView);
            wingView = null;
        }
    }

    /** Refreshes the live screen size (rotation changes it)
     *  and reports whether the game is in landscape. */
    private boolean isLandscape() {
        android.view.Display d = wm.getDefaultDisplay();
        if (d != null) {
            DisplayMetrics dm = new DisplayMetrics();
            d.getRealMetrics(dm);
            screenW = dm.widthPixels;
            screenH = dm.heightPixels;
            refreshRate = d.getRefreshRate();
        }
        return screenW > screenH;
    }

    /**
     * The felt half of a tap (v0.6): a tile dips to 94% under
     * the finger and springs back on release — together with
     * tile_bg's pressed state, a tap is never in doubt. The
     * listener returns false throughout, so clicks and
     * scrolls run exactly as before. Battery saving keeps
     * its calm: no motion there, the pressed colours still
     * answer.
     */
    private void addPressFx(View v) {
        v.setOnTouchListener((view, e) -> {
            if (profile != null
                    && profile.perfMode == GameStore.PERF_BATTERY_SAVING) {
                return false;
            }
            switch (e.getAction()) {
                case MotionEvent.ACTION_DOWN:
                    view.animate().scaleX(0.94f).scaleY(0.94f)
                            .setDuration(80).start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    view.animate().scaleX(1f).scaleY(1f)
                            .setDuration(140).start();
                    break;
                default:
                    break;
            }
            return false;
        });
    }

    /** The family's switch dress for overlay switches: the
     *  violet-to-cyan gradient track when on, a muted track
     *  when off — a state nobody has to guess at. */
    private void styleSwitch(Switch sw) {
        try {
            sw.setTrackResource(R.drawable.switch_track);
            sw.setThumbResource(R.drawable.switch_thumb);
        } catch (Exception ignored) {
        }
    }

    private View makeTile(int icon, String label, View.OnClickListener click) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        float padScale = PanelStyles.paddingScale(panelStyle());
        col.setPadding(dp(2), dp(8 * padScale), dp(2), dp(8 * padScale));
        col.setBackgroundResource(tileBgRes());
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(TEXT);
        col.addView(iv, new LinearLayout.LayoutParams(dp(24), dp(24)));
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(MUTED);
        tv.setTextSize(PanelStyles.tileTextSp(panelStyle()));
        tv.setGravity(Gravity.CENTER);
        col.addView(tv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(70), dp(68));
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        col.setLayoutParams(lp);
        col.setOnClickListener(v -> {
            GxSounds.tileTap(this);
            GxHaptics.tap(v);
            if (click != null) click.onClick(v);
        });
        addPressFx(col);
        return col;
    }

    private void buildBar() {
        if (profile == null) {
            profile = GameStore.loadProfile(GxStore.of(this), gamePkg);
        }
        barView = new LinearLayout(this);
        barView.setOrientation(LinearLayout.VERTICAL);
        barView.setBackgroundResource(popupBgRes());
        float padScale = PanelStyles.paddingScale(panelStyle());
        barView.setPadding(dp(14 * padScale), dp(12 * padScale),
                dp(14 * padScale), dp(12 * padScale));

        // Header
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(gamePkg.isEmpty() ? "Gx Galaxy"
                : GameData.labelOf(this, gamePkg));
        title.setTextColor(TEXT);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(MUTED);
        close.setTextSize(16);
        close.setPadding(dp(10), dp(2), dp(4), dp(2));
        close.setOnClickListener(v -> toggleBar());
        head.addView(close);
        barView.addView(head);

        // Status row: the frame-rate chip holds first position
        // (true FPS when a source exists; the display's Hz in
        // this build — see FpsChip), then the text status.
        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        fpsChipView = new TextView(this);
        fpsChipView.setTextColor(TEXT);
        fpsChipView.setTextSize(11.5f);
        fpsChipView.setTypeface(Typeface.DEFAULT_BOLD);
        fpsChipView.setPadding(dp(8), dp(3), dp(8), dp(3));
        fpsChipView.setBackgroundResource(R.drawable.chip_violet_bg);
        statusRow.addView(fpsChipView);
        statusLine = new TextView(this);
        statusLine.setTextColor(MUTED);
        statusLine.setTextSize(11.5f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1);
        slp.leftMargin = dp(8);
        statusRow.addView(statusLine, slp);
        barView.addView(statusRow);

        // Game Focus state chip: visible only while a session's
        // Game Focus is live (refreshFocusChips fills it in).
        focusChipView = new TextView(this);
        focusChipView.setTextColor(TEXT);
        focusChipView.setTextSize(11.5f);
        focusChipView.setPadding(dp(8), dp(4), dp(8), dp(4));
        focusChipView.setBackgroundResource(R.drawable.chip_violet_bg);
        focusChipView.setVisibility(View.GONE);
        focusChipView.setOnClickListener(v -> openAccessMode());
        LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        flp.topMargin = dp(6);
        barView.addView(focusChipView, flp);
        refreshStatus();

        // Performance segmented control (+ its honest note)
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = dp(10);
        barView.addView(perfSegment(), segLp);

        // Tiles: two scrollable rows
        LinearLayout row1 = new LinearLayout(this);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        row1.addView(makeTile(R.drawable.ic_record,
                CaptureService.isRecording() ? "Stop rec" : "Record",
                v -> toggleRecord()));
        row1.addView(makeTile(R.drawable.ic_screenshot, "Shot",
                v -> sendCapture(CaptureService.ACTION_SHOT)));
        row1.addView(makeTile(R.drawable.ic_floatapps, "Float apps",
                v -> showFloatingApps()));
        row1.addView(makeTile(R.drawable.ic_crosshair, "Crosshair",
                v -> {
                    profile.crosshairOn = !profile.crosshairOn;
                    saveProfile();
                    removeView(crosshairView);
                    crosshairView = null;
                    if (profile.crosshairOn) showCrosshair();
                    toast(profile.crosshairOn ? "Crosshair on" : "Crosshair off");
                }));
        row1.addView(makeTile(R.drawable.ic_timer, "Timer",
                v -> openWatchChooser()));
        row1.addView(makeTile(R.drawable.ic_notes, "Notes",
                v -> openMini("notes")));
        row1.addView(makeTile(R.drawable.ic_range, "Range",
                v -> openCircleEditor()));
        row1.addView(makeTile(R.drawable.ic_moon, "AFK off",
                v -> openAfkHelp()));
        HorizontalScrollView hs1 = new HorizontalScrollView(this);
        hs1.addView(row1);
        LinearLayout.LayoutParams hsLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        hsLp.topMargin = dp(10);
        barView.addView(hs1, hsLp);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        row2.addView(makeTile(R.drawable.ic_music, "Music",
                v -> onMusicTile()));
        row2.addView(makeTile(R.drawable.ic_magnifier, "Magnifier",
                v -> toggleMagnifier()));
        row2.addView(makeTile(R.drawable.ic_calculator, "Calculator",
                v -> openMini("calc")));
        row2.addView(makeTile(R.drawable.ic_browser, "Browser",
                v -> openMini("browser")));
        row2.addView(makeTile(R.drawable.ic_switch, "Switch game",
                v -> showGameSwitcher()));
        row2.addView(makeTile(R.drawable.ic_translate, "Read text",
                v -> sendCapture(CaptureService.ACTION_OCR)));
        row2.addView(makeTile(R.drawable.ic_macro, "Macro",
                v -> showMacroRow()));
        row2.addView(makeTile(R.drawable.ic_filter, "Filter",
                v -> cycleFilter()));
        row2.addView(makeTile(R.drawable.ic_gif, "GIF",
                v -> openGifMaker()));
        HorizontalScrollView hs2 = new HorizontalScrollView(this);
        hs2.addView(row2);
        barView.addView(hs2, hsLp);

        // Toggles row: Game Focus, network guard, mistouch, eye-care
        barView.addView(toggleRow("Game Focus (Do Not Disturb + held alerts)",
                profile.gameFocus, on -> {
                    profile.gameFocus = on;
                    saveProfile();
                    toast(on ? "Game Focus will apply from the watcher"
                            : "Game Focus off for this game");
                }));
        barView.addView(toggleRow("Network guard (uses the VPN slot)",
                GxVpnService.isRunning(), on -> toggleNetGuard(on)));
        barView.addView(toggleRow("Mistouch guard (edge strips)",
                profile.mistouch, on -> {
                    profile.mistouch = on;
                    saveProfile();
                    if (on) showGuards();
                    else {
                        for (View g : guardViews) removeView(g);
                        guardViews.clear();
                    }
                }));
        barView.addView(toggleRow("Eye-care wash",
                profile.eyeCare, on -> {
                    profile.eyeCare = on;
                    saveProfile();
                    if (on) showEyeCare(0.35f);
                    else {
                        removeView(eyeCareView);
                        eyeCareView = null;
                    }
                }));

        // Sliders: volume + brightness (this window)
        barView.addView(sliderRow("Volume", currentVolumePct(),
                pct -> setVolume(pct)));
        barView.addView(sliderRow("Brightness (this overlay)",
                currentBrightnessPct(), pct -> setBarBrightness(pct)));

        // Music line (filled when the Music tile is tapped)
        musicLabel = new TextView(this);
        musicLabel.setTextColor(MUTED);
        musicLabel.setTextSize(11.5f);
        barView.addView(musicLabel);

        // Quick reply: notifications that carry a reply action,
        // answered through the notification's own action.
        GxNotificationListener listener = GxNotificationListener.instance();
        if (listener != null) {
            List<GxNotificationListener.Replyable> replies = listener.replyables();
            if (!replies.isEmpty()) {
                TextView rh = new TextView(this);
                rh.setText("Quick reply");
                rh.setTextColor(TEXT);
                rh.setTypeface(Typeface.DEFAULT_BOLD);
                rh.setTextSize(12.5f);
                LinearLayout.LayoutParams rhp = new LinearLayout.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.WRAP_CONTENT);
                rhp.topMargin = dp(8);
                barView.addView(rh, rhp);
                for (GxNotificationListener.Replyable r : replies) {
                    LinearLayout rr = new LinearLayout(this);
                    rr.setOrientation(LinearLayout.VERTICAL);
                    TextView rt = new TextView(this);
                    rt.setText(r.title + ": " + r.text);
                    rt.setTextColor(MUTED);
                    rt.setTextSize(12);
                    rr.addView(rt);
                    LinearLayout sendRow = new LinearLayout(this);
                    sendRow.setOrientation(LinearLayout.HORIZONTAL);
                    EditText et = new EditText(this);
                    et.setHint("Reply…");
                    et.setTextColor(TEXT);
                    et.setHintTextColor(MUTED);
                    et.setTextSize(13);
                    sendRow.addView(et, new LinearLayout.LayoutParams(
                            0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
                    Button send = new Button(this);
                    send.setText("Send");
                    send.setOnClickListener(v -> {
                        String msg = et.getText().toString().trim();
                        if (msg.isEmpty()) return;
                        boolean ok = listener.sendReply(r, msg);
                        toast(ok ? "Reply sent" : "That reply could not be sent");
                        if (ok) rebuildBarSoon();
                    });
                    sendRow.addView(send);
                    rr.addView(sendRow);
                    barView.addView(rr);
                }
            }
        }

        WindowManager.LayoutParams p = overlayParams(
                Math.min(screenW - dp(24), dp(430)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(56);
        // Battery saving's dimmer default, on the bar window
        // itself (an explicit brightness choice always wins).
        if (profile != null && profile.brightnessMode < 0
                && profile.perfMode == GameStore.PERF_BATTERY_SAVING) {
            p.screenBrightness = 0.35f;
        }
        final WindowManager.LayoutParams fp = p;
        barView.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_OUTSIDE) {
                toggleBar();
                return true;
            }
            return false;
        });
        addView(barView, fp);
        backKey(barView, this::closeBars);
    }

    // The Console Deck (v0.11) ----------------------------------
    // The fourth panel style is a shape, not a skin: a wide
    // console slab docked at the bottom centre of the screen.
    // CPU tools on the left wing, GPU tools on the right, the
    // brand + clock + battery in the middle console, the mode
    // segment under everything, and the tiles in pages (tap
    // the dots to turn the page). It lives in barView, so
    // closing, rebuilding and the outside-tap rule are the
    // bar's own. Every tile is the bar's tile — same actions,
    // same handlers; only the furniture moved.

    private static final int DECK_PER_WING = 6;
    /** deckTiles() builds exactly this many tiles. */
    private static final int DECK_TILE_COUNT = 17;

    private void buildDeck() {
        if (profile == null) {
            profile = GameStore.loadProfile(GxStore.of(this), gamePkg);
        }
        barView = new LinearLayout(this);
        barView.setOrientation(LinearLayout.VERTICAL);
        barView.setBackground(new DeckDrawable());
        barView.setPadding(dp(16), dp(12), dp(16), dp(12));

        // Header: the game, and the way out.
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(gamePkg.isEmpty() ? "Gx Galaxy"
                : GameData.labelOf(this, gamePkg));
        title.setTextColor(TEXT);
        title.setTextSize(14);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(title, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        TextView close = new TextView(this);
        close.setText("✕");
        close.setTextColor(MUTED);
        close.setTextSize(16);
        close.setPadding(dp(10), dp(2), dp(4), dp(2));
        close.setOnClickListener(v -> toggleBar());
        head.addView(close);
        barView.addView(head);

        // The console row: CPU wing — centre — GPU wing.
        LinearLayout console = new LinearLayout(this);
        console.setOrientation(LinearLayout.HORIZONTAL);
        console.setGravity(Gravity.TOP);

        LinearLayout cpuCol = new LinearLayout(this);
        cpuCol.setOrientation(LinearLayout.VERTICAL);
        cpuCol.addView(deckWingLabel("CPU"));
        deckCpuWing = new LinearLayout(this);
        deckCpuWing.setOrientation(LinearLayout.VERTICAL);
        cpuCol.addView(deckCpuWing);
        console.addView(cpuCol, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));

        LinearLayout centre = new LinearLayout(this);
        centre.setOrientation(LinearLayout.VERTICAL);
        centre.setGravity(Gravity.CENTER_HORIZONTAL);
        TextView brand = new TextView(this);
        brand.setText("GX GALAXY");
        brand.setTextColor(TEXT);
        brand.setTextSize(13);
        brand.setTypeface(Typeface.DEFAULT_BOLD);
        brand.setGravity(Gravity.CENTER);
        centre.addView(brand);
        deckClock = new TextView(this);
        deckClock.setTextColor(CYAN);
        deckClock.setTextSize(21);
        deckClock.setTypeface(Typeface.DEFAULT_BOLD);
        deckClock.setGravity(Gravity.CENTER);
        centre.addView(deckClock);
        final TextView deckBatt = new TextView(this);
        deckBatt.setTextColor(MUTED);
        deckBatt.setTextSize(11.5f);
        deckBatt.setGravity(Gravity.CENTER);
        centre.addView(deckBatt);
        fpsChipView = new TextView(this);
        fpsChipView.setTextColor(TEXT);
        fpsChipView.setTextSize(11.5f);
        fpsChipView.setTypeface(Typeface.DEFAULT_BOLD);
        fpsChipView.setPadding(dp(8), dp(3), dp(8), dp(3));
        fpsChipView.setBackgroundResource(R.drawable.chip_violet_bg);
        LinearLayout.LayoutParams fclp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        fclp.topMargin = dp(6);
        fclp.gravity = Gravity.CENTER_HORIZONTAL;
        centre.addView(fpsChipView, fclp);
        statusLine = new TextView(this);
        statusLine.setTextColor(MUTED);
        statusLine.setTextSize(11f);
        statusLine.setGravity(Gravity.CENTER);
        centre.addView(statusLine);
        LinearLayout.LayoutParams centreLp = new LinearLayout.LayoutParams(
                dp(168), WindowManager.LayoutParams.WRAP_CONTENT);
        centreLp.leftMargin = dp(8);
        centreLp.rightMargin = dp(8);
        console.addView(centre, centreLp);

        LinearLayout gpuCol = new LinearLayout(this);
        gpuCol.setOrientation(LinearLayout.VERTICAL);
        gpuCol.addView(deckWingLabel("GPU"));
        deckGpuWing = new LinearLayout(this);
        deckGpuWing.setOrientation(LinearLayout.VERTICAL);
        gpuCol.addView(deckGpuWing);
        console.addView(gpuCol, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        barView.addView(console);

        // Page dots: tap to turn the tile page.
        deckDots = new TextView(this);
        deckDots.setTextColor(CYAN);
        deckDots.setTextSize(13);
        deckDots.setGravity(Gravity.CENTER);
        deckDots.setPadding(dp(10), dp(2), dp(10), dp(2));
        deckDots.setOnClickListener(v -> {
            deckPageIdx = (deckPageIdx + 1) % deckPageCount();
            fillDeckPage();
        });
        LinearLayout.LayoutParams dotLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        barView.addView(deckDots, dotLp);
        deckPageIdx = 0;
        fillDeckPage();

        // Game Focus state chip (shared with the bar).
        focusChipView = new TextView(this);
        focusChipView.setTextColor(TEXT);
        focusChipView.setTextSize(11.5f);
        focusChipView.setPadding(dp(8), dp(4), dp(8), dp(4));
        focusChipView.setBackgroundResource(R.drawable.chip_violet_bg);
        focusChipView.setVisibility(View.GONE);
        focusChipView.setOnClickListener(v -> openAccessMode());
        barView.addView(focusChipView);
        refreshStatus();

        // The mode segment, full width under the console.
        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = dp(6);
        barView.addView(perfSegment(), segLp);

        // Toggles in two columns — the bar's own rows.
        LinearLayout toggles = new LinearLayout(this);
        toggles.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout tColA = new LinearLayout(this);
        tColA.setOrientation(LinearLayout.VERTICAL);
        tColA.addView(toggleRow("Game Focus", profile.gameFocus, on -> {
            profile.gameFocus = on;
            saveProfile();
            toast(on ? "Game Focus will apply from the watcher"
                    : "Game Focus off for this game");
        }));
        tColA.addView(toggleRow("Mistouch guard", profile.mistouch, on -> {
            profile.mistouch = on;
            saveProfile();
            if (on) showGuards();
            else {
                for (View g : guardViews) removeView(g);
                guardViews.clear();
            }
        }));
        LinearLayout tColB = new LinearLayout(this);
        tColB.setOrientation(LinearLayout.VERTICAL);
        tColB.addView(toggleRow("Network guard",
                GxVpnService.isRunning(), on -> toggleNetGuard(on)));
        tColB.addView(toggleRow("Eye-care wash", profile.eyeCare, on -> {
            profile.eyeCare = on;
            saveProfile();
            if (on) showEyeCare(0.35f);
            else {
                removeView(eyeCareView);
                eyeCareView = null;
            }
        }));
        toggles.addView(tColA, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout.LayoutParams tbLp = new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1);
        tbLp.leftMargin = dp(14);
        toggles.addView(tColB, tbLp);
        barView.addView(toggles);

        barView.addView(sliderRow("Volume", currentVolumePct(),
                pct -> setVolume(pct)));
        barView.addView(sliderRow("Brightness (this overlay)",
                currentBrightnessPct(), pct -> setBarBrightness(pct)));
        musicLabel = new TextView(this);
        musicLabel.setTextColor(MUTED);
        musicLabel.setTextSize(11.5f);
        barView.addView(musicLabel);

        WindowManager.LayoutParams p = overlayParams(
                Math.min(screenW - dp(16), dp(900)),
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH);
        p.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        p.y = dp(10);
        if (profile != null && profile.brightnessMode < 0
                && profile.perfMode == GameStore.PERF_BATTERY_SAVING) {
            p.screenBrightness = 0.35f;
        }
        barView.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_OUTSIDE) {
                toggleBar();
                return true;
            }
            return false;
        });
        addView(barView, p);
        backKey(barView, this::closeBars);

        // The centre clock + battery, ticking while the deck
        // is up and parked the moment it closes.
        deckTicking = true;
        final int gen = ++deckGen;
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (!deckTicking || gen != deckGen) return;
            if (deckClock != null) {
                deckClock.setText(Friendly.formatClock(
                        System.currentTimeMillis()));
                int pct = GameWatcherService.batteryPct(this);
                deckBatt.setText(pct >= 0 ? "Battery " + pct + "%" : "");
            }
            ui.postDelayed(tick[0], 1000);
        };
        tick[0].run();
    }

    private TextView deckWingLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(CYAN);
        t.setTextSize(12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding(0, dp(2), 0, dp(4));
        return t;
    }

    private int deckPageCount() {
        int per = DECK_PER_WING * 2;
        return Math.max(1,
                (DECK_TILE_COUNT + per - 1) / per);
    }

    /** Fills both wings with the current page of tiles and
     *  repaints the dots. Tiles are rebuilt per page — the
     *  same views the classic bar builds, in deck order. */
    private void fillDeckPage() {
        if (deckCpuWing == null || deckGpuWing == null) return;
        List<View> tiles = deckTiles();
        int per = DECK_PER_WING * 2;
        int pages = Math.max(1, (tiles.size() + per - 1) / per);
        if (deckPageIdx >= pages) deckPageIdx = 0;
        int from = deckPageIdx * per;
        deckCpuWing.removeAllViews();
        deckGpuWing.removeAllViews();
        fillDeckWing(deckCpuWing, tiles, from, DECK_PER_WING);
        fillDeckWing(deckGpuWing, tiles, from + DECK_PER_WING,
                DECK_PER_WING);
        if (deckDots != null) {
            StringBuilder dots = new StringBuilder();
            for (int i = 0; i < pages; i++) {
                if (i > 0) dots.append("  ");
                dots.append(i == deckPageIdx ? "●" : "○");
            }
            deckDots.setText(dots.toString());
            deckDots.setVisibility(pages > 1 ? View.VISIBLE : View.GONE);
        }
    }

    private void fillDeckWing(LinearLayout wing, List<View> tiles,
                              int from, int count) {
        for (int r = 0; r < count / 3; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER);
            for (int c = 0; c < 3; c++) {
                int idx = from + r * 3 + c;
                if (idx < tiles.size()) row.addView(tiles.get(idx));
            }
            wing.addView(row);
        }
    }

    /** The deck's tiles, in console order — the first half
     *  reads as the CPU wing's tools (capture, overlays,
     *  session craft), the second as the GPU wing's (display
     *  and media). Same tiles, same actions as the bar. */
    private List<View> deckTiles() {
        List<View> tiles = new ArrayList<>();
        tiles.add(makeTile(R.drawable.ic_record,
                CaptureService.isRecording() ? "Stop rec" : "Record",
                v -> toggleRecord()));
        tiles.add(makeTile(R.drawable.ic_screenshot, "Shot",
                v -> sendCapture(CaptureService.ACTION_SHOT)));
        tiles.add(makeTile(R.drawable.ic_crosshair, "Crosshair",
                v -> {
                    profile.crosshairOn = !profile.crosshairOn;
                    saveProfile();
                    removeView(crosshairView);
                    crosshairView = null;
                    if (profile.crosshairOn) showCrosshair();
                    toast(profile.crosshairOn ? "Crosshair on" : "Crosshair off");
                }));
        tiles.add(makeTile(R.drawable.ic_floatapps, "Float apps",
                v -> showFloatingApps()));
        tiles.add(makeTile(R.drawable.ic_timer, "Timer",
                v -> openWatchChooser()));
        tiles.add(makeTile(R.drawable.ic_range, "Range",
                v -> openCircleEditor()));
        tiles.add(makeTile(R.drawable.ic_filter, "Filter",
                v -> cycleFilter()));
        tiles.add(makeTile(R.drawable.ic_magnifier, "Magnifier",
                v -> toggleMagnifier()));
        tiles.add(makeTile(R.drawable.ic_music, "Music",
                v -> onMusicTile()));
        tiles.add(makeTile(R.drawable.ic_notes, "Notes",
                v -> openMini("notes")));
        tiles.add(makeTile(R.drawable.ic_calculator, "Calculator",
                v -> openMini("calc")));
        tiles.add(makeTile(R.drawable.ic_browser, "Browser",
                v -> openMini("browser")));
        tiles.add(makeTile(R.drawable.ic_switch, "Switch game",
                v -> showGameSwitcher()));
        tiles.add(makeTile(R.drawable.ic_translate, "Read text",
                v -> sendCapture(CaptureService.ACTION_OCR)));
        tiles.add(makeTile(R.drawable.ic_macro, "Macro",
                v -> showMacroRow()));
        tiles.add(makeTile(R.drawable.ic_moon, "AFK off",
                v -> openAfkHelp()));
        tiles.add(makeTile(R.drawable.ic_gif, "GIF",
                v -> openGifMaker()));
        return tiles;
    }

    /** The performance-mode segmented control and the plain
     *  note under it — shared by the portrait bar and the
     *  landscape wings so both tell the same truth. */
    private LinearLayout perfSegment() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        LinearLayout seg = new LinearLayout(this);
        seg.setOrientation(LinearLayout.HORIZONTAL);
        seg.setBackgroundResource(R.drawable.seg_track);
        seg.setPadding(dp(3), dp(3), dp(3), dp(3));
        for (int i = 0; i < 4; i++) {
            final int mode = i;
            TextView t = new TextView(this);
            // Four modes since v0.9 (Max+ joined): the
            // segment wears the short tags so all four fit.
            t.setText(GameStore.perfModeShortTag(i));
            t.setTextSize(12);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(6), dp(8), dp(6), dp(8));
            boolean selected = profile.perfMode == i;
            t.setTextColor(selected ? Color.WHITE : MUTED);
            if (selected) t.setBackgroundResource(R.drawable.seg_selected);
            else t.setBackgroundResource(R.drawable.seg_item_bg);
            addPressFx(t);
            t.setOnClickListener(v -> {
                profile.perfMode = mode;
                saveProfile();
                applyPerfMode();
                rebuildBarSoon();
                if (mode == GameStore.PERF_MAXPLUS) {
                    // The heat warning also lives here, in
                    // short form (the game's page carries
                    // the full gate dialog).
                    toast("Max+ runs the phone at its hottest. "
                            + "Thermal Advance will drop this "
                            + "game to Balance by itself at "
                            + "48 °C — that cut-off stays on "
                            + "in Max+.");
                }
                // Switching to Performance (or Max+) is a
                // parade trigger.
                if (mode == GameStore.PERF_PERFORMANCE
                        || mode == GameStore.PERF_MAXPLUS) {
                    maybeStartParade();
                }
            });
            seg.addView(t, new LinearLayout.LayoutParams(
                    0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        }
        wrap.addView(seg);
        TextView perfNote = new TextView(this);
        perfNote.setText(perfNoteText());
        perfNote.setTextColor(MUTED);
        perfNote.setTextSize(10.5f);
        wrap.addView(perfNote);
        return wrap;
    }

    private void rebuildBarSoon() {
        ui.post(() -> {
            if (wingView != null) {
                closeBars();
                buildWings();
            } else if (barView != null) {
                removeView(barView);
                barView = null;
                if (PanelStyles.isDeck(panelStyle())) {
                    buildDeck();
                } else {
                    buildBar();
                }
            }
        });
    }

    private LinearLayout toggleRow(String label, boolean initial,
                                   java.util.function.Consumer<Boolean> onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(5), 0, dp(5));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(TEXT);
        t.setTextSize(12.5f);
        row.addView(t, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(this);
        styleSwitch(sw);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, checked) -> onChange.accept(checked));
        row.addView(sw);
        return row;
    }

    private LinearLayout sliderRow(String label, int initialPct,
                                   java.util.function.Consumer<Integer> onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(3), 0, dp(3));
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(TEXT);
        t.setTextSize(12.5f);
        row.addView(t, new LinearLayout.LayoutParams(dp(140),
                WindowManager.LayoutParams.WRAP_CONTENT));
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(initialPct);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (fromUser) onChange.accept(progress);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        row.addView(sb, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        return row;
    }

    private void refreshStatus() {
        if (fpsChipView != null) {
            fpsChipView.setText(FpsChip.label(fpsSource, refreshRate));
        }
        refreshFocusChips();
        if (statusLine == null) return;
        StringBuilder sb = new StringBuilder();
        long ping = pingStats.last();
        if (ping >= 0) sb.append("ping ").append(ping).append(" ms");
        int held = GxNotificationListener.heldCount();
        if (held > 0) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append(held).append(" alerts held");
        }
        if (CaptureService.isRecording()) {
            if (sb.length() > 0) sb.append(" · ");
            sb.append("recording");
        }
        if (sb.length() == 0) sb.append("In game");
        statusLine.setText(sb.toString());
    }

    /**
     * The "Game Focus on" chip, in whichever bar is on screen.
     * While Game Focus is live the chip shows; when Do Not
     * Disturb access is missing it says Game Focus is holding
     * notifications but DND itself needs the access — tapping
     * the chip opens the Access mode page.
     */
    private void refreshFocusChips() {
        boolean on = GameWatcherService.focusActive();
        String text = null;
        if (on) {
            text = GameWatcherService.dndAccessGranted(this)
                    ? "Game Focus on — Do Not Disturb + alerts held"
                    : "Game Focus on — alerts held; DND itself needs "
                    + "Do Not Disturb access (tap to open Access mode)";
        }
        if (focusChipView != null) {
            focusChipView.setVisibility(on ? View.VISIBLE : View.GONE);
            if (on) focusChipView.setText(text);
        }
        if (focusChipWing != null) {
            focusChipWing.setVisibility(on ? View.VISIBLE : View.GONE);
            if (on) focusChipWing.setText(text);
        }
    }

    /** Opens the app on its Access mode page (the deep link the
     *  Game Focus note and the parade fallback point at). */
    private void openAccessMode() {
        try {
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra(MainActivity.EXTRA_OPEN_ACCESS, true);
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private String perfNoteText() {
        switch (profile.perfMode) {
            case GameStore.PERF_BATTERY_SAVING:
                return "Battery saving: slowest chip refresh, calmer overlay, dimmer by default, and a conservative boost. Gx Galaxy cannot slow the processor itself on this phone.";
            case GameStore.PERF_PERFORMANCE:
                return "Performance: fastest chip refresh, screen kept awake, Game Focus on, and background apps force-stopped at session start — through the shell helper when one is live, else the Accessibility parade.";
            case GameStore.PERF_MAXPLUS:
                return "Max+: everything Performance does, at the fastest cadence, plus the performance governor (Root), the panel's best refresh rate and the Hunt lens. It runs the phone at its hottest — Thermal Advance watches the temperature and drops this game to Balance by itself at 48 °C. That cut-off cannot be switched off in Max+.";
            default:
                return "Balance: the standard cadence and your profile, nothing forced.";
        }
    }

    private void applyPerfMode() {
        // Real, honest effects only. Performance (and Max+,
        // v0.9) turn the screen-awake default and Game Focus
        // on (both stay user-switchable afterwards); the
        // window flags and brightness follow immediately,
        // mid-session.
        if (profile.perfMode == GameStore.PERF_PERFORMANCE
                || profile.perfMode == GameStore.PERF_MAXPLUS) {
            profile.keepAwake = true;
            profile.gameFocus = true;
        }
        saveProfile();
        applyKeepAwakeFlags();
        applyBrightness();
    }

    /** Pushes the profile's keep-awake choice into the live
     *  window flags (chips + handle), so a mode switch takes
     *  effect without waiting for the next session. */
    private void applyKeepAwakeFlags() {
        if (profile == null) return;
        if (chipsParams != null) {
            if (profile.keepAwake) {
                chipsParams.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            } else {
                chipsParams.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            }
            if (chipsView != null) {
                try {
                    wm.updateViewLayout(chipsView, chipsParams);
                } catch (Exception ignored) {
                }
            }
        }
        if (handleParams != null) {
            if (profile.keepAwake) {
                handleParams.flags |= WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            } else {
                handleParams.flags &= ~WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON;
            }
            if (handleView != null) {
                try {
                    wm.updateViewLayout(handleView, handleParams);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void saveProfile() {
        GameStore.saveProfile(GxStore.of(this), gamePkg, profile);
    }

    // Force-stop parade (Performance, part of Game Focus) --------
    //
    // Triggers: switching this bar to Performance, and a session
    // starting for a Performance-profile game (showAll). With
    // the accessibility helper on, the parade walks each target
    // app's App Info page and taps Force stop (ParadeLogic
    // decides, GxAccessibilityService taps). Without it, the
    // fallback is the measured killBackgroundProcesses pass
    // plus a plain note deep-linking to Access mode.

    private final ForceStopRun.Listener paradeListener = new ForceStopRun.Listener() {
        @Override
        public void onProgress() {
            ui.post(() -> {
                if (paradeText != null) {
                    paradeText.setText(ForceStopRun.progressLine());
                }
            });
        }

        @Override
        public void onFinished(int stopped, int skipped, boolean stoppedEarly) {
            ui.post(() -> {
                hideParadeWindow();
                GxStore.of(OverlayService.this).setPendingParade(
                        stopped, skipped, System.currentTimeMillis());
                toast((stoppedEarly ? "Parade stopped — " : "")
                        + ParadeLogic.resultLine(stopped, skipped));
                companionSay(CompanionLines.BOOST_DONE);
            });
        }
    };

    private void maybeStartParade() {
        if (profile == null
                || (profile.perfMode != GameStore.PERF_PERFORMANCE
                        && profile.perfMode != GameStore.PERF_MAXPLUS)) return;
        if (gamePkg == null || gamePkg.isEmpty()) return;
        if (ForceStopRun.isActive()) return;
        // With the shell helper live (v0.5), the Performance
        // trigger takes the instant path: Boost's helper pass
        // force-stops in the background — no App Info parade,
        // no accessibility needed. The result surfaces as a
        // parade note, same as the other paths.
        if (PrivCaps.shellLive(PrivAccess.liveTier(this))) {
            paradeFallback(false);
            return;
        }
        if (!GxAccessibilityService.connected()) {
            paradeFallback(false);
            return;
        }
        if (!GameData.hasUsageAccess(this)) {
            paradeFallback(true);
            return;
        }
        new Thread(() -> {
            List<String> recent = recentPackages();
            GxStore store = GxStore.of(this);
            ParadeLogic.Selection sel = ParadeLogic.selectTargets(
                    recent, gamePkg, getPackageName(),
                    launcherPackage(), imePackage(), store.protectedApps());
            Map<String, String> names = new HashMap<>();
            for (String pkg : sel.targets) {
                names.put(pkg, GameData.labelOf(this, pkg));
            }
            ui.post(() -> {
                if (ForceStopRun.isActive()) return;
                if (sel.targets.isEmpty()) {
                    store.setPendingParade(0, sel.skippedProtected,
                            System.currentTimeMillis());
                    toast(ParadeLogic.resultLine(0, sel.skippedProtected));
                    return;
                }
                if (ForceStopRun.begin(sel.targets, names, gamePkg,
                        sel.skippedProtected, paradeListener)) {
                    showParadeWindow();
                    if (!GxAccessibilityService.kickParade()) {
                        // The helper unbound between the check
                        // and the kick: close the run out honestly.
                        ForceStopRun.finish();
                    }
                }
            });
        }, "gx-parade-pick").start();
    }

    /**
     * The no-helper path: the measured kill pass Boost uses,
     * plus a plain note that full force-stop needs the
     * Accessibility switch, with a tap-through to Access mode.
     */
    private void paradeFallback(boolean usageMissing) {
        new Thread(() -> {
            Boost.Result r = null;
            try {
                r = Boost.run(this, gamePkg);
            } catch (Throwable ignored) {
            }
            final int killed = r == null ? 0 : r.killRequested;
            final int forced = r == null ? 0 : r.forceStopped;
            final String tier = r == null ? "" : r.tier;
            ui.post(() -> companionSay(CompanionLines.BOOST_DONE));
            ui.post(() -> showParadeNote(
                    forced > 0
                            ? "Force-stopped " + forced
                                    + " background app(s) through the "
                                    + "shell helper (" + tier + ")."
                            : (usageMissing
                                    ? "The parade also needs usage access to see recent apps. "
                                    : "")
                                    + "Full force-stop needs the Accessibility helper — "
                                    + "this time Gx Galaxy stopped the "
                                    + killed + " background app(s) Android allows. "
                                    + "Turn the helper on in Access mode for the full parade.",
                    true));
        }, "gx-parade-fallback").start();
    }

    /** Recent packages, most recent first, from usage stats
     *  (getRunningAppProcesses only reports our own processes
     *  on modern Android). Empty when access is missing or the
     *  query fails — the caller degrades, never crashes. */
    private List<String> recentPackages() {
        List<String> out = new ArrayList<>();
        try {
            UsageStatsManager usm = (UsageStatsManager)
                    getSystemService(USAGE_STATS_SERVICE);
            if (usm == null) return out;
            long now = System.currentTimeMillis();
            List<UsageStats> stats = usm.queryUsageStats(
                    UsageStatsManager.INTERVAL_DAILY, now - 12 * 3600_000L, now);
            if (stats == null) return out;
            List<UsageStats> live = new ArrayList<>();
            for (UsageStats s : stats) {
                if (s.getLastTimeUsed() > 0 && s.getTotalTimeInForeground() > 0) {
                    live.add(s);
                }
            }
            Collections.sort(live, (a, b) ->
                    Long.compare(b.getLastTimeUsed(), a.getLastTimeUsed()));
            Set<String> seen = new HashSet<>();
            for (UsageStats s : live) {
                if (seen.add(s.getPackageName())) out.add(s.getPackageName());
                if (out.size() >= 40) break;
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    /** The current home launcher's package, or null. */
    private String launcherPackage() {
        try {
            Intent home = new Intent(Intent.ACTION_MAIN);
            home.addCategory(Intent.CATEGORY_HOME);
            ResolveInfo ri = getPackageManager().resolveActivity(
                    home, android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            return ri == null || ri.activityInfo == null
                    ? null : ri.activityInfo.packageName;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** The active keyboard's (IME's) package, or null. */
    private String imePackage() {
        try {
            String id = Settings.Secure.getString(
                    getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
            if (id == null) return null;
            int slash = id.indexOf('/');
            return slash > 0 ? id.substring(0, slash) : id;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private void showParadeWindow() {
        hideParadeWindow();
        paradeView = new LinearLayout(this);
        paradeView.setOrientation(LinearLayout.VERTICAL);
        paradeView.setBackgroundResource(popupBgRes());
        paradeView.setPadding(dp(14), dp(10), dp(14), dp(12));
        TextView title = new TextView(this);
        title.setText("Performance — Game Focus parade");
        title.setTextColor(TEXT);
        title.setTextSize(13);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        paradeView.addView(title);
        paradeText = new TextView(this);
        paradeText.setText(ForceStopRun.progressLine());
        paradeText.setTextColor(MUTED);
        paradeText.setTextSize(12.5f);
        paradeView.addView(paradeText);
        Button stop = new Button(this);
        stop.setText("Stop");
        stop.setAllCaps(false);
        stop.setOnClickListener(v -> {
            ForceStopRun.requestStop();
            toast("Stopping after this app…");
        });
        paradeView.addView(stop);
        WindowManager.LayoutParams p = overlayParams(
                Math.min(screenW - dp(32), dp(360)),
                WindowManager.LayoutParams.WRAP_CONTENT, 0);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(64);
        addView(paradeView, p);
        // Back hides this window only; the parade itself
        // keeps its Stop button here and in the note.
        backKey(paradeView, this::hideParadeWindow);
    }

    private void hideParadeWindow() {
        removeView(paradeView);
        paradeView = null;
        paradeText = null;
    }

    /** A transient note window (the parade fallback's plain
     *  message), optionally with the Access mode tap-through. */
    private void showParadeNote(String text, boolean withAccessButton) {
        final LinearLayout note = new LinearLayout(this);
        note.setOrientation(LinearLayout.VERTICAL);
        note.setBackgroundResource(popupBgRes());
        note.setPadding(dp(14), dp(10), dp(14), dp(12));
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(TEXT);
        t.setTextSize(12.5f);
        note.addView(t);
        if (withAccessButton) {
            Button open = new Button(this);
            open.setText("Open Access mode");
            open.setAllCaps(false);
            open.setOnClickListener(v -> {
                removeView(note);
                openAccessMode();
            });
            note.addView(open);
        }
        WindowManager.LayoutParams p = overlayParams(
                Math.min(screenW - dp(32), dp(380)),
                WindowManager.LayoutParams.WRAP_CONTENT, 0);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(64);
        addView(note, p);
        backKey(note, () -> removeView(note));
        ui.postDelayed(() -> removeView(note), 9000);
    }

    // Landscape wings -----------------------------------------------------------
    //
    // In landscape the bar becomes two angled side wings in
    // Gx Galaxy's own art (deep-space black, violet + cyan,
    // drawn frames — an original take on the game-space wing
    // idea, nothing copied): the game stays visible in the
    // centre, the left wing carries the performance gauges,
    // the mode switch and two per-game quick cards, the right
    // wing the tool grid. A status pill at the bottom centre
    // shows the time, the battery and the phone's real network
    // speed from TrafficStats deltas. Tapping the centre closes
    // the wings; closeBars() removes every wing window.

    private static final String[] CROSSHAIR_STYLE_NAMES =
            {"Cross", "Dot", "Circle + dot", "X"};

    private void buildWings() {
        if (profile == null) {
            profile = GameStore.loadProfile(GxStore.of(this), gamePkg);
        }
        WingFrameView.glowWidthDp = PanelStyles.wingGlowDp(panelStyle());
        int wingW = Math.min(dp(330), (int) (screenW * 0.36f));
        wingView = new FrameLayout(this);

        View centre = new View(this);
        centre.setOnClickListener(v -> closeBars());
        FrameLayout.LayoutParams cp = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT);
        cp.leftMargin = wingW;
        cp.rightMargin = wingW;
        wingView.addView(centre, cp);

        FrameLayout leftWing = buildLeftWing();
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                wingW, WindowManager.LayoutParams.MATCH_PARENT);
        lp.gravity = Gravity.START;
        wingView.addView(leftWing, lp);

        FrameLayout rightWing = buildRightWing();
        FrameLayout.LayoutParams rp = new FrameLayout.LayoutParams(
                wingW, WindowManager.LayoutParams.MATCH_PARENT);
        rp.gravity = Gravity.END;
        wingView.addView(rightWing, rp);

        // The wing SURFACES are full-bleed (the window draws
        // into the cutout zone — see overlayParams); the
        // floating CONTENT keeps the punch-hole's distance.
        int[] safe = safeInsets();
        LinearLayout shortcuts = buildShortcuts();
        FrameLayout.LayoutParams sp = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        sp.gravity = Gravity.TOP | Gravity.START;
        sp.leftMargin = dp(10) + safe[0];
        sp.topMargin = dp(10) + safe[1];
        wingView.addView(shortcuts, sp);

        pillView = new TextView(this);
        pillView.setTextColor(TEXT);
        pillView.setTextSize(12);
        pillView.setTypeface(Typeface.DEFAULT_BOLD);
        pillView.setPadding(dp(14), dp(6), dp(14), dp(6));
        pillView.setBackgroundResource(R.drawable.chip_bg);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        pp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        pp.bottomMargin = dp(14) + safe[3];
        wingView.addView(pillView, pp);

        // Game Focus state chip, above the pill (same chip as
        // the portrait bar; refreshFocusChips fills it in).
        focusChipWing = new TextView(this);
        focusChipWing.setTextColor(TEXT);
        focusChipWing.setTextSize(11.5f);
        focusChipWing.setPadding(dp(10), dp(4), dp(10), dp(4));
        focusChipWing.setBackgroundResource(R.drawable.chip_violet_bg);
        focusChipWing.setVisibility(View.GONE);
        focusChipWing.setOnClickListener(v -> openAccessMode());
        FrameLayout.LayoutParams fp2 = new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        fp2.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        fp2.bottomMargin = dp(52) + safe[3];
        wingView.addView(focusChipWing, fp2);
        refreshFocusChips();

        WindowManager.LayoutParams p = overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT, 0);
        addView(wingView, p);
        backKey(wingView, this::closeBars);

        leftWing.setTranslationX(-wingW);
        rightWing.setTranslationX(wingW);
        // Battery saving calms the overlay: no entrance motion.
        long animMs = profile != null
                && profile.perfMode == GameStore.PERF_BATTERY_SAVING ? 0 : 240;
        DecelerateInterpolator ease = new DecelerateInterpolator();
        leftWing.animate().translationX(0).setDuration(animMs)
                .setInterpolator(ease).start();
        rightWing.animate().translationX(0).setDuration(animMs)
                .setInterpolator(ease).start();
        shortcuts.setAlpha(0f);
        shortcuts.animate().alpha(1f).setDuration(animMs).start();
        pillView.setAlpha(0f);
        pillView.animate().alpha(1f).setDuration(animMs).start();
        refreshGauges();
        startPill();
    }

    private TextView wingSectionLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(CYAN);
        t.setTextSize(12);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setLetterSpacing(0.12f);
        return t;
    }

    private FrameLayout buildLeftWing() {
        FrameLayout wing = new FrameLayout(this);
        wing.addView(new WingFrameView(this, true),
                new FrameLayout.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        // The panel surface is flush with the screen edge;
        // the content keeps the cutout's safe distance on the
        // edge the hole lives on.
        content.setPadding(dp(16) + safeInsets()[0], dp(58), dp(34), dp(14));
        ScrollView sv = new ScrollView(this);
        sv.addView(content);
        wing.addView(sv, new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT));

        content.addView(wingSectionLabel(getString(R.string.wing_performance)));

        LinearLayout gauges = new LinearLayout(this);
        gauges.setOrientation(LinearLayout.HORIZONTAL);
        gaugeTemp = new GaugeView(this, getString(R.string.wing_gauge_temp));
        gaugeHz = new GaugeView(this, getString(R.string.wing_gauge_hz));
        gaugeRam = new GaugeView(this, getString(R.string.wing_gauge_ram));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                0, dp(88), 1);
        gauges.addView(gaugeTemp, glp);
        gauges.addView(gaugeHz, glp);
        gauges.addView(gaugeRam, glp);
        LinearLayout.LayoutParams gaugesLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        gaugesLp.topMargin = dp(8);
        content.addView(gauges, gaugesLp);

        LinearLayout.LayoutParams segLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        segLp.topMargin = dp(10);
        content.addView(perfSegment(), segLp);

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = dp(10);
        content.addView(crosshairCard(), cardLp);
        content.addView(noDisturbCard(), cardLp);
        return wing;
    }

    private FrameLayout buildRightWing() {
        FrameLayout wing = new FrameLayout(this);
        wing.addView(new WingFrameView(this, false),
                new FrameLayout.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT,
                        WindowManager.LayoutParams.MATCH_PARENT));
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(34), dp(16), dp(16) + safeInsets()[2], dp(14));
        ScrollView sv = new ScrollView(this);
        sv.addView(content);
        wing.addView(sv, new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT));

        content.addView(wingSectionLabel(getString(R.string.wing_tools)));

        wingStatusLine = new TextView(this);
        wingStatusLine.setTextColor(MUTED);
        wingStatusLine.setTextSize(11.5f);
        content.addView(wingStatusLine);

        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams gridLp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        gridLp.topMargin = dp(8);
        content.addView(grid, gridLp);
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_gauge,
                        String.format(java.util.Locale.US, "%.0f Hz", refreshRate),
                        v -> toggleChipsFromWing()),
                makeWingTile(R.drawable.ic_wifi, "WiFi",
                        v -> openWifiPanel())));
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_record,
                        CaptureService.isRecording() ? "Stop rec" : "Record",
                        v -> toggleRecord()),
                makeWingTile(R.drawable.ic_screenshot, "Shot",
                        v -> sendCapture(CaptureService.ACTION_SHOT))));
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_lock_rotation, "Lock rotation",
                        v -> toggleRotationLock()),
                makeWingTile(R.drawable.ic_optimize, "Optimize",
                        v -> runWingOptimize())));
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_touch, "Touch",
                        v -> showMacroRow()),
                makeWingTile(R.drawable.ic_floatapps, "Float apps",
                        v -> showFloatingApps())));
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_timer, "Timer",
                        v -> openWatchChooser()),
                makeWingTile(R.drawable.ic_music, "Music",
                        v -> onMusicTile())));
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_notes, "Notes",
                        v -> openMini("notes")),
                makeWingTile(R.drawable.ic_calculator, "Calculator",
                        v -> openMini("calc"))));
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_filter, "Filter",
                        v -> cycleFilter()),
                makeWingTile(R.drawable.ic_range, "Range",
                        v -> openCircleEditor())));
        grid.addView(wingRow(
                makeWingTile(R.drawable.ic_moon, "AFK off",
                        v -> openAfkHelp()),
                makeWingTile(R.drawable.ic_gif, "GIF",
                        v -> openGifMaker())));

        wingMusicLabel = new TextView(this);
        wingMusicLabel.setTextColor(MUTED);
        wingMusicLabel.setTextSize(11.5f);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        mlp.topMargin = dp(6);
        content.addView(wingMusicLabel, mlp);
        return wing;
    }

    private LinearLayout wingRow(View a, View b) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(a);
        row.addView(b);
        return row;
    }

    private View makeWingTile(int icon, String label, View.OnClickListener click) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER);
        float padScale = PanelStyles.paddingScale(panelStyle());
        col.setPadding(dp(2), dp(7 * padScale), dp(2), dp(7 * padScale));
        col.setBackgroundResource(tileBgRes());
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(TEXT);
        col.addView(iv, new LinearLayout.LayoutParams(dp(23), dp(23)));
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(MUTED);
        tv.setTextSize(PanelStyles.tileTextSp(panelStyle()));
        tv.setGravity(Gravity.CENTER);
        col.addView(tv);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, dp(62), 1);
        lp.setMargins(dp(3), dp(3), dp(3), dp(3));
        col.setLayoutParams(lp);
        col.setOnClickListener(v -> {
            GxSounds.tileTap(this);
            if (click != null) click.onClick(v);
        });
        addPressFx(col);
        return col;
    }

    // Left-wing quick cards ------------------------------------------------

    private View crosshairCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(popupBgRes());
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(getString(R.string.wing_card_crosshair));
        t.setTextColor(TEXT);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        head.addView(t, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(this);
            styleSwitch(sw);
        sw.setChecked(profile.crosshairOn);
        sw.setOnCheckedChangeListener((b, on) -> {
            profile.crosshairOn = on;
            saveProfile();
            removeView(crosshairView);
            crosshairView = null;
            if (on) showCrosshair();
            toast(on ? "Crosshair on" : "Crosshair off");
        });
        head.addView(sw);
        card.addView(head);
        TextView styleBtn = new TextView(this);
        styleBtn.setText("Style: " + CROSSHAIR_STYLE_NAMES[
                Math.max(0, Math.min(3, profile.crosshairStyle))]);
        styleBtn.setTextColor(TEXT);
        styleBtn.setTextSize(12);
        styleBtn.setGravity(Gravity.CENTER);
        styleBtn.setPadding(dp(6), dp(7), dp(6), dp(7));
        styleBtn.setBackgroundResource(tileBgRes());
        addPressFx(styleBtn);
        styleBtn.setOnClickListener(v -> {
            profile.crosshairStyle = (profile.crosshairStyle + 1) % 4;
            saveProfile();
            styleBtn.setText("Style: "
                    + CROSSHAIR_STYLE_NAMES[profile.crosshairStyle]);
            if (profile.crosshairOn) {
                removeView(crosshairView);
                crosshairView = null;
                showCrosshair();
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        card.addView(styleBtn, slp);
        return card;
    }

    private View noDisturbCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackgroundResource(popupBgRes());
        card.setPadding(dp(12), dp(10), dp(12), dp(10));
        TextView t = new TextView(this);
        t.setText(getString(R.string.wing_card_no_disturb));
        t.setTextColor(TEXT);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        card.addView(t, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(this);
            styleSwitch(sw);
        sw.setChecked(profile.gameFocus);
        sw.setOnCheckedChangeListener((b, on) -> {
            profile.gameFocus = on;
            saveProfile();
            toast(on ? "Game Focus will apply from the watcher"
                    : "Game Focus off for this game");
        });
        card.addView(sw);
        return card;
    }

    // Wing gauges + status pill ----------------------------------------------

    private void refreshGauges() {
        if (gaugeTemp == null || gaugeHz == null || gaugeRam == null) return;
        float temp = GameWatcherService.batteryTempC(this);
        gaugeTemp.setGauge(temp < 0 ? 0f : Math.min(1f, temp / 60f),
                temp < 0 ? "—" : String.format(
                        java.util.Locale.US, "%.0f°", temp), CYAN);
        gaugeHz.setGauge(Math.min(1f, refreshRate / 165f),
                String.format(java.util.Locale.US, "%.0f", refreshRate), VIOLET);
        long free = Boost.freeRam(this);
        long total = Boost.totalRam(this);
        gaugeRam.setGauge(total > 0 && free >= 0
                        ? (float) free / (float) total : 0f,
                free < 0 ? "—" : formatRam(free), CYAN);
    }

    private String formatRam(long bytes) {
        double gb = bytes / 1073741824.0;
        if (gb >= 1) {
            return String.format(java.util.Locale.US, "%.1fG", gb);
        }
        return String.format(java.util.Locale.US, "%.0fM", bytes / 1048576.0);
    }

    private void startPill() {
        pillPrevBytes = TrafficStats.getTotalRxBytes()
                + TrafficStats.getTotalTxBytes();
        pillPrevMs = System.currentTimeMillis();
        pillTicks = 0;
        pillTicking = true;
        final int gen = ++pillGen;
        ui.post(new Runnable() {
            @Override
            public void run() {
                if (!pillTicking || gen != pillGen || pillView == null) return;
                updatePill();
                if (++pillTicks % 2 == 0) refreshGauges();
                ui.postDelayed(this, 1000);
            }
        });
    }

    private void updatePill() {
        if (pillView == null) return;
        long nowBytes = TrafficStats.getTotalRxBytes()
                + TrafficStats.getTotalTxBytes();
        long nowMs = System.currentTimeMillis();
        long rate = NetSpeed.rateBps(pillPrevBytes, pillPrevMs, nowBytes, nowMs);
        pillPrevBytes = nowBytes;
        pillPrevMs = nowMs;
        String time = new SimpleDateFormat("HH:mm",
                java.util.Locale.US).format(new Date());
        int pct = GameWatcherService.batteryPct(this);
        // First position is the frame-rate slot, same as the
        // portrait bar: true FPS when a source exists, else the
        // display's Hz — labelled, never dressed up.
        pillView.setText(FpsChip.label(fpsSource, refreshRate) + "  ·  "
                + time + "  ·  "
                + (pct >= 0 ? pct + "% batt" : "batt —") + "  ·  "
                + NetSpeed.formatOrDash(rate));
    }

    // Wing tile actions ---------------------------------------------------------

    private void toggleChipsFromWing() {
        profile.chipsOn = !profile.chipsOn;
        saveProfile();
        if (profile.chipsOn) {
            showChips();
        } else {
            removeView(chipsView);
            chipsView = null;
        }
        toast(profile.chipsOn ? "Chips on" : "Chips off");
    }

    private void openWifiPanel() {
        try {
            Intent i = Build.VERSION.SDK_INT >= 29
                    ? new Intent(Settings.Panel.ACTION_WIFI)
                    : new Intent(Settings.ACTION_WIFI_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
            closeBars();
        } catch (Exception e) {
            toast("WiFi settings could not be opened.");
        }
    }

    private void toggleRotationLock() {
        if (Settings.System.canWrite(this)) {
            try {
                int cur = Settings.System.getInt(getContentResolver(),
                        Settings.System.ACCELEROMETER_ROTATION, 1);
                int next = cur == 1 ? 0 : 1;
                boolean ok = Settings.System.putInt(getContentResolver(),
                        Settings.System.ACCELEROMETER_ROTATION, next);
                if (ok) {
                    wingStatus(next == 0
                            ? "Rotation locked — the screen stays as it is."
                            : "Rotation unlocked — the screen can turn again.");
                    return;
                }
            } catch (Exception ignored) {
            }
        }
        wingStatus("This phone will not let Gx Galaxy write that setting — "
                + "opening Display settings so you can flip it there.");
        try {
            Intent i = new Intent(Settings.ACTION_DISPLAY_SETTINGS);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Exception ignored) {
        }
    }

    private void runWingOptimize() {
        wingStatus("Optimizing…");
        new Thread(() -> {
            Boost.Result r = null;
            try {
                r = Boost.run(OverlayService.this, gamePkg);
            } catch (Throwable ignored) {
            }
            final Boost.Result done = r;
            ui.post(() -> {
                if (done == null) {
                    wingStatus("Optimize could not run this time.");
                    return;
                }
                String extra = done.forceStopped > 0
                        ? ", force-stopped " + done.forceStopped
                                + " app(s) through the shell helper"
                        : ", " + done.killRequested + " stop requests";
                wingStatus("Optimize done — free RAM "
                        + Friendly.formatBytes(done.freeBefore) + " → "
                        + Friendly.formatBytes(done.freeAfter)
                        + extra + ". (" + done.tier + ")");
                companionSay(CompanionLines.BOOST_DONE);
            });
        }, "gx-wing-boost").start();
    }

    private void wingStatus(String msg) {
        if (wingStatusLine != null) wingStatusLine.setText(msg);
    }

    // Top-left shortcuts -----------------------------------------------------------

    private LinearLayout buildShortcuts() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(roundShortcut(R.drawable.ic_tab_lobby, v -> {
            closeBars();
            openMain(-1);
        }));
        row.addView(roundShortcut(R.drawable.ic_notes, v -> openMini("notes")));
        row.addView(roundShortcut(R.drawable.ic_tab_games, v -> {
            closeBars();
            openMain(1);
        }));
        row.addView(roundShortcut(R.drawable.ic_tab_settings, v -> {
            closeBars();
            openMain(2);
        }));
        return row;
    }

    private View roundShortcut(int icon, View.OnClickListener click) {
        FrameLayout f = new FrameLayout(this);
        android.graphics.drawable.GradientDrawable bg =
                new android.graphics.drawable.GradientDrawable();
        bg.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        bg.setColor(0xD9111526);
        bg.setStroke(dp(1), VIOLET);
        f.setBackground(bg);
        ImageView iv = new ImageView(this);
        iv.setImageResource(icon);
        iv.setColorFilter(TEXT);
        FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(dp(20), dp(20));
        ilp.gravity = Gravity.CENTER;
        f.addView(iv, ilp);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
        lp.rightMargin = dp(8);
        f.setLayoutParams(lp);
        f.setOnClickListener(click);
        addPressFx(f);
        return f;
    }

    private void openMain(int tab) {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (tab >= 0) i.putExtra(MainActivity.EXTRA_TAB, tab);
        startActivity(i);
    }

    /** The angled wing frame: deep-space gradient panel, a
     *  glowing slanted inner edge and chevron light strips
     *  along it — drawn, in Gx Galaxy's violet + cyan. */
    private static final class WingFrameView extends View {
        /** The picked panel style's glow width (v0.8), set by
         *  buildWings before the frames are created; 3dp is
         *  the width the wings have always drawn with. */
        static float glowWidthDp = 3f;

        private final boolean left;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint chev = new Paint(Paint.ANTI_ALIAS_FLAG);

        WingFrameView(Context ctx, boolean left) {
            super(ctx);
            this.left = left;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0) return;
            float dens = getResources().getDisplayMetrics().density;
            float slant = Math.min(w * 0.16f, h * 0.10f);
            Path panel = new Path();
            if (left) {
                panel.moveTo(0, 0);
                panel.lineTo(w - slant, 0);
                panel.lineTo(w, h);
                panel.lineTo(0, h);
            } else {
                panel.moveTo(slant, 0);
                panel.lineTo(w, 0);
                panel.lineTo(w, h);
                panel.lineTo(0, h);
            }
            panel.close();
            fill.setShader(new LinearGradient(0, 0, w, h,
                    0xF20A0D1F, 0xF2161040, Shader.TileMode.CLAMP));
            canvas.drawPath(panel, fill);

            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(glowWidthDp * dens);
            glow.setShader(new LinearGradient(0, 0, 0, h,
                    0xFF8B5CF6, 0xFF22D3EE, Shader.TileMode.CLAMP));
            Path edge = new Path();
            if (left) {
                edge.moveTo(w - slant, 0);
                edge.lineTo(w, h);
            } else {
                edge.moveTo(slant, 0);
                edge.lineTo(0, h);
            }
            canvas.drawPath(edge, glow);

            chev.setStyle(Paint.Style.FILL);
            int n = 9;
            float inset = 8f * dens;
            float thick = 5f * dens;
            for (int i = 0; i < n; i++) {
                float t0 = (i + 0.45f) / n;
                float t1 = (i + 0.75f) / n;
                float x0, x1;
                if (left) {
                    x0 = (w - slant) + slant * t0 - inset;
                    x1 = (w - slant) + slant * t1 - inset;
                } else {
                    x0 = slant - slant * t0 + inset;
                    x1 = slant - slant * t1 + inset;
                }
                float y0 = h * t0, y1 = h * t1;
                Path c = new Path();
                if (left) {
                    c.moveTo(x0, y0);
                    c.lineTo(x1, y1);
                    c.lineTo(x1 - thick, y1);
                    c.lineTo(x0 - thick, y0);
                } else {
                    c.moveTo(x0, y0);
                    c.lineTo(x1, y1);
                    c.lineTo(x1 + thick, y1);
                    c.lineTo(x0 + thick, y0);
                }
                c.close();
                chev.setColor(i % 2 == 0 ? 0xB322D3EE : 0xB38B5CF6);
                canvas.drawPath(c, chev);
            }
        }
    }

    /** A small ring gauge: dim full ring, coloured arc for
     *  the fraction, the value in the middle, the label under
     *  the ring. Only ever fed measured values. */
    private static final class GaugeView extends View {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint val = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint lab = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final String label;
        private float fraction;
        private String value = "—";

        GaugeView(Context ctx, String label) {
            super(ctx);
            this.label = label;
            ring.setStyle(Paint.Style.STROKE);
            ring.setColor(0xFF2A2F45);
            arc.setStyle(Paint.Style.STROKE);
            arc.setStrokeCap(Paint.Cap.ROUND);
            val.setColor(0xFFF4F4F8);
            val.setTypeface(Typeface.DEFAULT_BOLD);
            val.setTextAlign(Paint.Align.CENTER);
            lab.setColor(0xFF9BA3B8);
            lab.setTextAlign(Paint.Align.CENTER);
        }

        void setGauge(float f, String v, int color) {
            fraction = Math.max(0f, Math.min(1f, f));
            value = v;
            arc.setColor(color);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float dens = getResources().getDisplayMetrics().density;
            float w = getWidth(), h = getHeight();
            float stroke = 5f * dens;
            ring.setStrokeWidth(stroke);
            arc.setStrokeWidth(stroke);
            float r = Math.min(w, h) * 0.33f;
            float cx = w / 2f, cy = h * 0.42f;
            android.graphics.RectF oval = new android.graphics.RectF(
                    cx - r, cy - r, cx + r, cy + r);
            canvas.drawArc(oval, 0, 360, false, ring);
            canvas.drawArc(oval, -90, fraction * 360f, false, arc);
            val.setTextSize(15f * dens);
            canvas.drawText(value, cx, cy + 5.5f * dens, val);
            lab.setTextSize(8.5f * dens);
            canvas.drawText(label, cx, cy + r + 12f * dens, lab);
        }
    }

    // Tiles' actions ---------------------------------------------------------

    private void ensureCaptureReady(Runnable then) {
        if (CaptureService.ready()) {
            then.run();
        } else {
            toast("Allow screen capture once: open Gx Galaxy → a game → Play, and accept the system prompt.");
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra(MainActivity.EXTRA_PREPARE_CAPTURE, gamePkg);
            startActivity(i);
        }
    }

    private void sendCapture(String action) {
        ensureCaptureReady(() -> {
            Intent i = new Intent(this, CaptureService.class);
            i.setAction(action);
            startService(i);
            toggleBar();
        });
    }

    private void toggleRecord() {
        if (CaptureService.isRecording()) {
            Intent i = new Intent(this, CaptureService.class);
            i.setAction(CaptureService.ACTION_STOP_RECORD);
            startService(i);
            refreshRecordTile();
            return;
        }
        ensureCaptureReady(() -> {
            MiniWindow m = createMini(true, "record", "Record");
            LinearLayout body = miniBody(m);
            Button plain = new Button(this);
            plain.setText("Screen only");
            plain.setOnClickListener(v -> {
                startRecordWith(false);
                closeMini(m);
            });
            body.addView(plain);
            Button face = new Button(this);
            face.setText("Screen + face camera");
            face.setOnClickListener(v -> {
                startRecordWith(true);
                closeMini(m);
            });
            body.addView(face);
            TextView note = new TextView(this);
            note.setText("Sound comes from the microphone. The face camera needs the camera permission (Setup).");
            note.setTextColor(MUTED);
            note.setTextSize(11.5f);
            body.addView(note);
            closeBars();
        });
    }

    private void startRecordWith(boolean facecam) {
        Intent i = new Intent(this, CaptureService.class);
        i.setAction(CaptureService.ACTION_RECORD);
        i.putExtra(CaptureService.EXTRA_FACECAM, facecam);
        // The game's profile carries the recorder's pro
        // settings (v0.7) — CaptureService reads them itself.
        i.putExtra(CaptureService.EXTRA_PKG, gamePkg);
        startService(i);
    }

    private void refreshRecordTile() {
        ui.post(() -> {
            refreshStatus();
            rebuildBarSoon();
        });
    }

    private void toggleNetGuard(boolean on) {
        if (!on) {
            Intent v = new Intent(this, GxVpnService.class);
            v.setAction(GxVpnService.ACTION_STOP);
            startService(v);
            toast("Network guard off");
            return;
        }
        if (gamePkg.isEmpty()) {
            toast("Open the bar from a game to guard it.");
            return;
        }
        Intent prep = VpnServicePrepareIntent();
        if (prep != null) {
            prep.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(prep);
            toast("Allow the VPN, then tap the guard again.");
            return;
        }
        Intent v = new Intent(this, GxVpnService.class);
        v.setAction(GxVpnService.ACTION_START);
        v.putExtra(GxVpnService.EXTRA_GAME, gamePkg);
        v.putExtra(GxVpnService.EXTRA_ALLOWED,
                GxStore.listToJson(profile.floatingAppsAllowed));
        startService(v);
        toast("Network guard on — only this game can use the network");
    }

    private Intent VpnServicePrepareIntent() {
        return android.net.VpnService.prepare(this);
    }

    private int currentVolumePct() {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return 50;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int cur = am.getStreamVolume(AudioManager.STREAM_MUSIC);
        return max == 0 ? 0 : cur * 100 / max;
    }

    private void setVolume(int pct) {
        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        if (am == null) return;
        int max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        am.setStreamVolume(AudioManager.STREAM_MUSIC,
                Math.round(max * pct / 100f), 0);
    }

    private int currentBrightnessPct() {
        return 70;
    }

    private void setBarBrightness(int pct) {
        if (barView == null) return;
        WindowManager.LayoutParams p =
                (WindowManager.LayoutParams) barView.getLayoutParams();
        p.screenBrightness = pct / 100f;
        try {
            wm.updateViewLayout(barView, p);
        } catch (Exception ignored) {
        }
        if (profile != null) {
            profile.brightnessMode = Math.round(255 * pct / 100f);
            saveProfile();
        }
    }

    // Music row ----------------------------------------------------------------

    private void showMusicRow() {
        // The portrait bar and the landscape wings each have a
        // music line; write to whichever is on screen.
        TextView target = wingView != null ? wingMusicLabel : musicLabel;
        GxNotificationListener l = GxNotificationListener.instance();
        if (l == null) {
            toast("Music controls need notification access — see Setup in Gx Galaxy.");
            return;
        }
        if (target == null) return;
        GxNotificationListener.MusicState s = l.musicState();
        if (!s.hasSession) {
            target.setText("No music is playing right now.");
            return;
        }
        target.setText((s.title.isEmpty() ? "Music" : s.title)
                + (s.artist.isEmpty() ? "" : " — " + s.artist)
                + "   [Prev] [Play/Pause] [Next] — tap again to use");
        // Simple transport: tapping the label cycles play/pause;
        // long-press goes next.
        target.setOnClickListener(v -> {
            l.musicPlayPause();
            ui.postDelayed(this::showMusicRow, 400);
        });
        target.setOnLongClickListener(v -> {
            l.musicNext();
            ui.postDelayed(this::showMusicRow, 400);
            return true;
        });
    }

    // Floating apps ---------------------------------------------------------------

    /**
     * The Floating apps picker: a grid of the user's float
     * list (Settings → Floating apps) plus our own mini tools.
     * Tapping an app floats it (freeform where the phone
     * allows); tapping a mini tool opens that window.
     */
    private void showFloatingApps() {
        MiniWindow m = createMini(true, "floats", "Floating apps");
        LinearLayout body = miniBody(m);
        TextView help = new TextView(this);
        help.setText(PrivCaps.shellLive(PrivAccess.liveTier(this))
                ? "Tap an app to float it over the game. Your "
                        + "Shizuku/root helper opens it in a small "
                        + "window at the size you last left it; the "
                        + "window's own handles then move and resize it."
                : "Tap an app to float it over the game. On phones with "
                        + "freeform windows, the system's own window handles then "
                        + "let you move and resize it.");
        help.setTextColor(MUTED);
        help.setTextSize(11.5f);
        body.addView(help);

        ScrollView sv = new ScrollView(this);
        sv.setTag("stretch");
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        sv.addView(list);
        body.addView(sv, new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, dp(300)));

        // Mini tools first (they always work, on every phone).
        list.addView(floatSectionLabel("Mini tools"));
        LinearLayout toolRow = null;
        String[][] tools = {
                {"notes", "Notes", String.valueOf(R.drawable.ic_notes)},
                {"calc", "Calculator", String.valueOf(R.drawable.ic_calculator)},
                {"timer", "Timer", String.valueOf(R.drawable.ic_timer)},
                {"browser", "Browser", String.valueOf(R.drawable.ic_browser)},
                {"magnifier", "Magnifier", String.valueOf(R.drawable.ic_magnifier)},
        };
        for (int i = 0; i < tools.length; i++) {
            if (i % 3 == 0) {
                toolRow = floatRow();
                list.addView(toolRow);
            }
            final String kind = tools[i][0];
            toolRow.addView(floatCell(Integer.parseInt(tools[i][2]), tools[i][1],
                    () -> {
                        if ("magnifier".equals(kind)) toggleMagnifier();
                        else openMini(kind);
                        closeMini(m);
                    }));
        }
        while (toolRow != null && toolRow.getChildCount() < 3) {
            toolRow.addView(floatSpacer());
        }

        // The user's float list.
        list.addView(floatSectionLabel("Your float list"));
        final LinearLayout appsBox = new LinearLayout(this);
        appsBox.setOrientation(LinearLayout.VERTICAL);
        list.addView(appsBox);
        new Thread(() -> {
            GxStore store = GxStore.of(this);
            List<String> picked = GameStore.floatList(store);
            List<String> launchable = new ArrayList<>();
            for (String pkg : picked) {
                try {
                    if (getPackageManager().getLaunchIntentForPackage(pkg) != null) {
                        launchable.add(pkg);
                    }
                } catch (Throwable ignored) {
                }
            }
            ui.post(() -> fillFloatGrid(appsBox, launchable, m));
        }, "gx-float-pick").start();

        Button edit = new Button(this);
        edit.setText("Edit list");
        edit.setAllCaps(false);
        edit.setOnClickListener(v -> {
            closeMini(m);
            closeBars();
            try {
                Intent i = new Intent(this, MainActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                i.putExtra(MainActivity.EXTRA_OPEN_FLOATS, true);
                startActivity(i);
            } catch (Exception ignored) {
            }
        });
        body.addView(edit);
    }

    private TextView floatSectionLabel(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(CYAN);
        t.setTextSize(11.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding(0, dp(10), 0, dp(4));
        return t;
    }

    private LinearLayout floatRow() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        return row;
    }

    private View floatSpacer() {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        return v;
    }

    /** One picker cell: icon over a small label. */
    private View floatCell(int iconRes, String label, Runnable tap) {
        LinearLayout cell = new LinearLayout(this);
        cell.setOrientation(LinearLayout.VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setPadding(dp(4), dp(8), dp(4), dp(8));
        cell.setBackgroundResource(tileBgRes());
        addPressFx(cell);
        ImageView iv = new ImageView(this);
        iv.setImageResource(iconRes);
        iv.setColorFilter(TEXT);
        cell.addView(iv, new LinearLayout.LayoutParams(dp(26), dp(26)));
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextColor(TEXT);
        tv.setTextSize(10.5f);
        tv.setGravity(Gravity.CENTER);
        tv.setMaxLines(1);
        cell.addView(tv);
        cell.setOnClickListener(v -> tap.run());
        LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1);
        cellLp.setMargins(dp(3), dp(3), dp(3), dp(3));
        cell.setLayoutParams(cellLp);
        return cell;
    }

    private void fillFloatGrid(LinearLayout box, List<String> pkgs,
                               MiniWindow picker) {
        if (pkgs.isEmpty()) {
            TextView t = new TextView(this);
            t.setText("No apps on your float list yet — tap Edit list to pick some.");
            t.setTextColor(MUTED);
            t.setTextSize(12f);
            t.setPadding(0, dp(4), 0, dp(4));
            box.addView(t);
            return;
        }
        LinearLayout row = null;
        for (int i = 0; i < pkgs.size(); i++) {
            if (i % 3 == 0) {
                row = floatRow();
                box.addView(row);
            }
            final String pkg = pkgs.get(i);
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(dp(4), dp(8), dp(4), dp(8));
            cell.setBackgroundResource(tileBgRes());
            addPressFx(cell);
            ImageView iv = new ImageView(this);
            try {
                iv.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
            } catch (Throwable ignored) {
                iv.setImageResource(R.drawable.ic_floatapps);
            }
            cell.addView(iv, new LinearLayout.LayoutParams(dp(30), dp(30)));
            TextView tv = new TextView(this);
            tv.setText(GameData.labelOf(this, pkg));
            tv.setTextColor(TEXT);
            tv.setTextSize(10.5f);
            tv.setGravity(Gravity.CENTER);
            tv.setMaxLines(1);
            cell.addView(tv);
            cell.setOnClickListener(v -> {
                launchFloating(pkg);
                closeMini(picker);
                closeBars();
            });
            LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(
                    0, WindowManager.LayoutParams.WRAP_CONTENT, 1);
            cellLp.setMargins(dp(3), dp(3), dp(3), dp(3));
            cell.setLayoutParams(cellLp);
            row.addView(cell);
        }
        while (row != null && row.getChildCount() < 3) row.addView(floatSpacer());
    }

    /**
     * Launches an app in a freeform window where the phone
     * supports it; otherwise launches it normally and says so.
     * Bounds: the package's remembered bounds when there are
     * any, else the sensible default (about 60% wide, right
     * side, vertically centered) — clamped into this display
     * either way, and what was launched with is remembered for
     * the next float.
     *
     * Two routes (v0.6). With a Shizuku/root helper live, the
     * helper does it properly (shellLaunchFloating): it
     * switches the system's freeform support on and starts
     * the app with windowing mode FREEFORM, so the app opens
     * SMALL over the game — the plain intent route below
     * cannot promise that on phones whose freeform support
     * is off, and there it degrades to a full-screen open.
     * Without a helper, the intent route runs as before.
     */
    private void launchFloating(final String pkg) {
        if (PrivCaps.shellLive(PrivAccess.liveTier(this))) {
            new Thread(() -> shellLaunchFloating(pkg),
                    "gx-float-shell").start();
        } else {
            launchFloatingLocal(pkg);
        }
    }

    /** The remembered-or-default float bounds for a package,
     *  clamped into the current display. */
    private int[] floatBoundsFor(String pkg) {
        GxStore store = GxStore.of(this);
        int[] stored = GameStore.freeformBounds(store, pkg);
        return FloatBounds.clampBounds(
                stored != null ? stored
                        : FloatBounds.defaultFreeformBounds(screenW, screenH),
                screenW, screenH, dp(180), dp(240));
    }

    /**
     * The helper route (v0.6), on its own thread (backend
     * calls block): switch freeform support on through the
     * helper — remembering each setting's prior value the
     * first time, so nothing is changed unrecorded — then
     * `am start` the launcher activity in freeform mode and
     * best-effort resize its task to the remembered bounds.
     * Any failure falls back to the normal launch and says
     * so in one line — never silently.
     */
    private void shellLaunchFloating(final String pkg) {
        String cls = null;
        try {
            Intent launch = getPackageManager()
                    .getLaunchIntentForPackage(pkg);
            if (launch != null && launch.getComponent() != null) {
                cls = launch.getComponent().getClassName();
            }
        } catch (Throwable ignored) {
        }
        String startCmd = PrivCommands.startFreeform(pkg, cls);
        if (startCmd == null) {
            ui.post(() -> launchFloatingLocal(pkg));
            return;
        }
        final int[] b = floatBoundsFor(pkg);
        try {
            PrivBackend backend = PrivAccess.backend(this);
            ensureFreeformSupport(backend);
            ShellProtocol.Result r = backend.exec(startCmd);
            if (!FreeformLaunch.launchOk(r)) {
                ui.post(() -> {
                    launchFloatingLocal(pkg);
                    toast("Opened normally — the helper could not float it");
                });
                return;
            }
            GameStore.setFreeformBounds(GxStore.of(this), pkg, b);
            toast("Opened floating — its window handles can move and resize it");
            // Best-effort: put the window at the remembered
            // bounds. The recents dump's shape varies by
            // phone; when it does not name the task, the
            // window keeps the system's freeform size.
            try {
                ShellProtocol.Result dump = backend.exec(
                        PrivCommands.recentsDump());
                int taskId = dump == null ? -1
                        : FreeformLaunch.parseTaskId(dump.output, pkg);
                if (taskId > 0) {
                    String able = PrivCommands.taskResizeable(taskId);
                    if (able != null) backend.exec(able);
                    String size = PrivCommands.taskResize(
                            taskId, b[0], b[1], b[2], b[3]);
                    if (size != null) backend.exec(size);
                }
            } catch (Throwable ignored) {
            }
        } catch (Throwable failed) {
            PrivAccess.invalidate();
            ui.post(() -> {
                launchFloatingLocal(pkg);
                toast("Opened normally — the helper stopped answering");
            });
        }
    }

    /**
     * Switches the system's freeform support on through the
     * helper (the two global settings Taskbar-style
     * launchers use). Each key's prior value is read and
     * remembered in the store the FIRST time only — a later
     * restore can then put back exactly what was there
     * (including "was never set"). Best-effort: a key that
     * refuses simply leaves its setting as it was.
     */
    private void ensureFreeformSupport(PrivBackend backend) {
        GxStore store = GxStore.of(this);
        String[] keys = {
                FreeformLaunch.KEY_FREEFORM_SUPPORT,
                FreeformLaunch.KEY_FORCE_RESIZABLE};
        for (String key : keys) {
            try {
                if (store.get("ff_prior_" + key) == null
                        && store.get("ff_prior_set_" + key) == null) {
                    ShellProtocol.Result got = backend.exec(
                            PrivCommands.settingsGetGlobal(key));
                    String prior = got == null ? null
                            : FreeformLaunch.settingValue(got.output);
                    store.put("ff_prior_" + key,
                            prior == null ? "" : prior);
                    store.put("ff_prior_set_" + key,
                            prior == null ? "0" : "1");
                }
                ShellProtocol.Result cur = backend.exec(
                        PrivCommands.settingsGetGlobal(key));
                String now = cur == null ? null
                        : FreeformLaunch.settingValue(cur.output);
                if (FreeformLaunch.needsEnable(now)) {
                    backend.exec(PrivCommands.settingsPutGlobal(key, "1"));
                }
            } catch (Throwable ignored) {
            }
        }
        store.put("ff_support_applied", "1");
    }

    /** The plain intent route: freeform requested through
     *  ActivityOptions where the phone allows it. */
    private void launchFloatingLocal(String pkg) {
        try {
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch == null) {
                toast("That app cannot be opened.");
                return;
            }
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            GxStore store = GxStore.of(this);
            int[] b = floatBoundsFor(pkg);
            android.app.ActivityOptions opts =
                    android.app.ActivityOptions.makeBasic();
            boolean freeformSet = false;
            try {
                java.lang.reflect.Method m = android.app.ActivityOptions.class
                        .getMethod("setLaunchWindowingMode", int.class);
                m.invoke(opts, 5); // WINDOWING_MODE_FREEFORM
                opts.setLaunchBounds(new android.graphics.Rect(b[0], b[1], b[2], b[3]));
                freeformSet = true;
            } catch (Exception ignored) {
            }
            try {
                startActivity(launch, opts.toBundle());
                if (freeformSet) {
                    GameStore.setFreeformBounds(store, pkg, b);
                    toast("Opened floating — its window handles can move and resize it");
                }
            } catch (Exception e) {
                startActivity(launch);
                toast("Opened normally — this phone would not float it");
            }
        } catch (Exception e) {
            toast("That app could not be opened.");
        }
    }

    private void showGameSwitcher() {
        MiniWindow m = createMini(true, "apps", "Switch game");
        LinearLayout body = miniBody(m);
        ScrollView sv = new ScrollView(this);
        sv.setTag("stretch");
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        new Thread(() -> {
            List<GameData.GameInfo> games = GameData.library(this);
            ui.post(() -> {
                for (GameData.GameInfo g : games) {
                    TextView t = new TextView(this);
                    t.setText(g.label);
                    t.setTextColor(TEXT);
                    t.setTextSize(13.5f);
                    t.setPadding(dp(6), dp(9), dp(6), dp(9));
                    t.setOnClickListener(v -> {
                        Intent launch = getPackageManager()
                                .getLaunchIntentForPackage(g.pkg);
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(launch);
                        }
                        closeMini(m);
                    });
                    list.addView(t);
                }
            });
        }).start();
        sv.addView(list);
        body.addView(sv, new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, dp(280)));
    }

    // Macro row ---------------------------------------------------------------------

    private void showMacroRow() {
        if (!GxStore.of(this).macroWarningAccepted()) {
            toast("Set up macros in Gx Galaxy first — the warning screen lives there.");
            Intent i = new Intent(this, MainActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            i.putExtra(MainActivity.EXTRA_OPEN_MACROS, gamePkg);
            startActivity(i);
            return;
        }
        GxAccessibilityService acc = GxAccessibilityService.instance();
        if (acc == null) {
            toast("Macros need the accessibility helper on — see Setup in Gx Galaxy.");
            return;
        }
        GameStore.Macro macro = GameStore.loadMacro(GxStore.of(this), gamePkg);
        if (macro.points.isEmpty()) {
            toast("No macro recorded for this game yet — record one in Gx Galaxy.");
            return;
        }
        if (acc.isPlaying()) {
            acc.stopPlayback();
            toast("Macro stopped");
        } else {
            acc.playMacro(macro);
            toast("Macro playing — open the bar again to stop it");
            toggleBar();
        }
    }

    // Magnifier ------------------------------------------------------------------------

    private boolean magnifierOpen;

    private void toggleMagnifier() {
        if (magnifierOpen) {
            magnifierOpen = false;
            for (MiniWindow m : new ArrayList<>(minis)) {
                if ("magnifier".equals(m.kind)) closeMini(m);
            }
            Intent i = new Intent(this, CaptureService.class);
            i.setAction(CaptureService.ACTION_MAGNIFIER);
            i.putExtra(CaptureService.EXTRA_ON, false);
            startService(i);
            return;
        }
        ensureCaptureReady(() -> {
            magnifierOpen = true;
            Intent i = new Intent(this, CaptureService.class);
            i.setAction(CaptureService.ACTION_MAGNIFIER);
            i.putExtra(CaptureService.EXTRA_ON, true);
            startService(i);
            MiniWindow m = createMini(false, "magnifier", "Magnifier (slightly delayed)");
            LinearLayout body = miniBody(m);
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            body.addView(iv, new LinearLayout.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT, dp(220)));
            // Crop the centre of the latest frame, zoomed.
            ui.post(new Runnable() {
                @Override
                public void run() {
                    if (!minis.contains(m)) return;
                    android.graphics.Bitmap f = CaptureService.magnifierFrame();
                    if (f != null) {
                        int w = f.getWidth(), h = f.getHeight();
                        android.graphics.Bitmap crop = android.graphics.Bitmap
                                .createBitmap(f, w / 4, h / 4, w / 2, h / 2);
                        iv.setImageBitmap(crop);
                    }
                    ui.postDelayed(this, 220);
                }
            });
            toast("The magnifier shows the screen a moment behind — it is a capture, not a live lens.");
        });
    }

    // Text window (OCR result + on-device translator) --------------------------------

    private void showTextWindow(String text) {
        MiniWindow m = createMini(true, "text", getString(R.string.translator_title));
        LinearLayout body = miniBody(m);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(TEXT);
        t.setTextSize(13);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        body.addView(sv, new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, dp(150)));
        Button copy = new Button(this);
        copy.setText("Copy text");
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("gx text", text));
            toast("Copied");
        });
        body.addView(copy);

        // Translate, on the phone: pick the pair, tap Translate.
        // The pack state line says exactly what is happening —
        // checking, downloading (once), ready, or failed.
        TextView th = new TextView(this);
        th.setText("Translate on this phone");
        th.setTextColor(TEXT);
        th.setTypeface(Typeface.DEFAULT_BOLD);
        th.setTextSize(12.5f);
        LinearLayout.LayoutParams thp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        thp.topMargin = dp(10);
        body.addView(th, thp);

        GxStore store = GxStore.of(this);
        LinearLayout langRow = new LinearLayout(this);
        langRow.setOrientation(LinearLayout.HORIZONTAL);
        langRow.setGravity(Gravity.CENTER_VERTICAL);
        Spinner fromSpin = langSpinner(store.translateFrom());
        Spinner toSpin = langSpinner(store.translateTo());
        langRow.addView(fromSpin, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        TextView arrow = new TextView(this);
        arrow.setText(" → ");
        arrow.setTextColor(MUTED);
        langRow.addView(arrow);
        langRow.addView(toSpin, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        body.addView(langRow);

        TextView state = new TextView(this);
        state.setTextColor(MUTED);
        state.setTextSize(11.5f);
        TextView result = new TextView(this);
        result.setTextColor(TEXT);
        result.setTextSize(13);
        ScrollView rsv = new ScrollView(this);
        rsv.addView(result);
        Button go = new Button(this);
        go.setText(getString(R.string.translator_translate));
        go.setOnClickListener(v -> {
            int from = fromSpin.getSelectedItemPosition();
            int to = toSpin.getSelectedItemPosition();
            GxStore.of(this).setTranslateLangs(from, to);
            state.setText(getString(R.string.translator_checking_pack));
            result.setText("");
            OcrHolder.translate(this, text,
                    OcrHolder.LANG_CODES[from], OcrHolder.LANG_CODES[to],
                    new OcrHolder.TranslateCallback() {
                        @Override
                        public void onState(int s) {
                            if (!minis.contains(m)) return;
                            state.setText(getString(
                                    s == OcrHolder.STATE_DOWNLOADING
                                            ? R.string.translator_downloading_pack
                                            : s == OcrHolder.STATE_READY
                                            ? R.string.translator_pack_ready
                                            : R.string.translator_checking_pack));
                        }

                        @Override
                        public void onTranslated(String translated) {
                            if (!minis.contains(m)) return;
                            result.setText(translated);
                        }

                        @Override
                        public void onError(String kind) {
                            if (!minis.contains(m)) return;
                            state.setText(getString(R.string.translator_failed));
                        }
                    });
        });
        body.addView(go);
        body.addView(state);
        body.addView(rsv, new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, dp(110)));
    }

    private Spinner langSpinner(int selected) {
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, OcrHolder.LANG_NAMES);
        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);
        sp.setAdapter(adapter);
        sp.setBackgroundResource(tileBgRes());
        if (selected >= 0 && selected < OcrHolder.LANG_NAMES.length) {
            sp.setSelection(selected);
        }
        return sp;
    }

    // Mini windows -------------------------------------------------------------------------

    /**
     * One of our own floating windows. Adjustable since v0.3:
     * drag by the header, resize by the corner handle, opacity
     * from the header menu — and size, position and opacity
     * are remembered per tool (GameStore.WindowState) and
     * clamped back into the display on reopen.
     *
     * Two families since v0.6. TOOL windows (notes, calc,
     * timer, browser, magnifier) keep the remembered opacity
     * — a see-through calculator over the game is a feature.
     * DIALOG windows (the float picker, the timer/stopwatch
     * chooser, the range editor, the GIF picker, AFK help,
     * the record chooser, the game switcher, the text
     * reader) are pickers you must be able to READ: they are
     * pinned to full opacity, show no opacity control, and
     * ignore any opacity an earlier version remembered for
     * them. (In v0.5 the shared machinery applied a saved
     * ~half opacity to the float picker and it rendered
     * see-through over the wings — the bug Carl reported.)
     * Every mini's surface is popup_bg: hardcoded opaque
     * colours (never a theme attr) with a gradient edge, and
     * the card carries an elevation shadow.
     */
    private MiniWindow createMini(boolean dialog, String kind, String title) {
        final MiniWindow m = new MiniWindow();
        m.kind = kind;
        m.dialog = dialog;
        m.root = new FrameLayout(this);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(popupBgRes());
        card.setElevation(dp(14));
        card.setPadding(dp(12), dp(8), dp(12), dp(12));
        m.root.addView(card, new FrameLayout.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT));
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextColor(TEXT);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextSize(13.5f);
        head.addView(t, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));

        // Header menu: the opacity slider lives here. Dialog
        // windows get no menu at all — full opacity, always.
        final LinearLayout opacityRow = new LinearLayout(this);
        opacityRow.setOrientation(LinearLayout.HORIZONTAL);
        opacityRow.setGravity(Gravity.CENTER_VERTICAL);
        opacityRow.setVisibility(View.GONE);
        if (!dialog) {
            TextView menuBtn = new TextView(this);
            menuBtn.setText("•••");
            menuBtn.setTextColor(MUTED);
            menuBtn.setTextSize(15);
            menuBtn.setPadding(dp(8), dp(2), dp(4), dp(2));
            menuBtn.setOnClickListener(v -> opacityRow.setVisibility(
                    opacityRow.getVisibility() == View.VISIBLE
                            ? View.GONE : View.VISIBLE));
            head.addView(menuBtn);
        }
        TextView x = new TextView(this);
        x.setText("✕");
        x.setTextColor(MUTED);
        x.setTextSize(15);
        x.setPadding(dp(8), dp(2), dp(2), dp(2));
        x.setOnClickListener(v -> closeMini(m));
        head.addView(x);
        card.addView(head);

        TextView opLabel = new TextView(this);
        opLabel.setText("Opacity");
        opLabel.setTextColor(MUTED);
        opLabel.setTextSize(11.5f);
        opacityRow.addView(opLabel, new LinearLayout.LayoutParams(
                dp(64), WindowManager.LayoutParams.WRAP_CONTENT));
        SeekBar opSeek = new SeekBar(this);
        opSeek.setMax(65); // 35..100 percent
        opacityRow.addView(opSeek, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        card.addView(opacityRow);

        LinearLayout bodyBox = new LinearLayout(this);
        bodyBox.setOrientation(LinearLayout.VERTICAL);
        bodyBox.setTag("body");
        // v0.19: the body scrolls inside a capped area (58%
        // of the screen height) under the pinned header, so
        // a long help/picker body can never push its buttons
        // off-screen or clip them unreachable — the header
        // title and its close mark always stay visible.
        ScrollView bodyScroll = new ScrollView(this) {
            @Override
            protected void onMeasure(int widthSpec,
                                     int heightSpec) {
                int maxH = (int) (getResources()
                        .getDisplayMetrics().heightPixels
                        * 0.58f);
                int mode = MeasureSpec.getMode(heightSpec);
                if (mode != MeasureSpec.UNSPECIFIED) {
                    maxH = Math.min(maxH,
                            MeasureSpec.getSize(heightSpec));
                }
                super.onMeasure(widthSpec, MeasureSpec
                        .makeMeasureSpec(maxH,
                                MeasureSpec.AT_MOST));
            }
        };
        bodyScroll.setFillViewport(false);
        bodyScroll.setVerticalScrollBarEnabled(true);
        bodyScroll.addView(bodyBox, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        // Dialog windows get the capped scroll; tool windows
        // (notes, browser, calc...) keep their resizable
        // stretch bodies exactly as before.
        if (dialog) {
            card.addView(bodyScroll);
        } else {
            bodyScroll.removeView(bodyBox);
            card.addView(bodyBox);
        }
        m.bodyBox = bodyBox;

        // Remembered geometry for this tool. A dialog window
        // ignores the remembered opacity outright (and its
        // next save writes 100 back, healing the stored
        // value); a tool window honours it.
        GxStore store = GxStore.of(this);
        GameStore.WindowState saved = GameStore.loadWindowState(store, kind);
        m.opacity = dialog ? 1f : saved.opacityPct / 100f;
        m.root.setAlpha(m.opacity);
        opSeek.setProgress(saved.opacityPct - 35);
        opSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                if (!fromUser) return;
                m.opacity = (progress + 35) / 100f;
                m.root.setAlpha(m.opacity);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
                saveMiniState(m);
            }
        });

        int defW = Math.min(screenW - dp(32), dp(360));
        m.params = overlayParams(defW,
                WindowManager.LayoutParams.WRAP_CONTENT, 0);
        if (saved.widthPx > 0) {
            m.params.width = FloatBounds.clampSize(saved.widthPx, 1,
                    screenW, screenH, dp(200), 1)[0];
        }
        if (saved.heightPx > 0) {
            m.params.height = FloatBounds.clampSize(1, saved.heightPx,
                    screenW, screenH, 1, dp(160))[1];
        }
        m.params.gravity = Gravity.TOP | Gravity.START;
        if (saved.xPx != Integer.MIN_VALUE) {
            int effW = m.params.width > 0 ? m.params.width : defW;
            int effH = m.params.height > 0 ? m.params.height : dp(300);
            int[] pos = FloatBounds.clampPosition(
                    saved.xPx, saved.yPx, effW, effH, screenW, screenH);
            m.params.x = pos[0];
            m.params.y = pos[1];
        } else {
            m.params.x = dp(16);
            m.params.y = dp(120) + minis.size() * dp(24);
        }
        // Drag by the header; the resting place is remembered.
        head.setOnTouchListener(new View.OnTouchListener() {
            private float sx, sy;
            private int px, py;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        px = m.params.x;
                        py = m.params.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        m.params.x = px + (int) (e.getRawX() - sx);
                        m.params.y = Math.max(0, py + (int) (e.getRawY() - sy));
                        try {
                            wm.updateViewLayout(m.root, m.params);
                        } catch (Exception ignored) {
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        saveMiniState(m);
                        return true;
                    default:
                        return false;
                }
            }
        });
        // Corner resize handle (drawn grip, bottom-right).
        View handle = new ResizeGripView(this);
        FrameLayout.LayoutParams hlp = new FrameLayout.LayoutParams(dp(30), dp(30));
        hlp.gravity = Gravity.BOTTOM | Gravity.END;
        m.root.addView(handle, hlp);
        handle.setOnTouchListener(new View.OnTouchListener() {
            private float sx, sy;
            private int pw, ph;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        sx = e.getRawX();
                        sy = e.getRawY();
                        pw = m.params.width > 0 ? m.params.width : m.root.getWidth();
                        ph = m.params.height > 0 ? m.params.height : m.root.getHeight();
                        return true;
                    case MotionEvent.ACTION_MOVE: {
                        int[] sz = FloatBounds.clampSize(
                                pw + (int) (e.getRawX() - sx),
                                ph + (int) (e.getRawY() - sy),
                                screenW, screenH, dp(200), dp(160));
                        m.params.width = sz[0];
                        m.params.height = sz[1];
                        stretchBodies(m);
                        try {
                            wm.updateViewLayout(m.root, m.params);
                        } catch (Exception ignored) {
                        }
                        return true;
                    }
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        saveMiniState(m);
                        return true;
                    default:
                        return false;
                }
            }
        });
        addView(m.root, m.params);
        backKey(m.root, () -> closeMini(m));
        if (m.params.height > 0) stretchBodies(m);
        minis.add(m);
        // A window sized in portrait can stand taller than a
        // landscape screen (the float picker's list alone is
        // 300 dp); pull it back inside the display once it
        // has measured itself, so no part of a popup ever
        // opens off-screen.
        ui.post(() -> fitMiniToScreen(m));
        return m;
    }

    /** Clamps a mini window's height and vertical position
     *  into the current display (see createMini). */
    private void fitMiniToScreen(MiniWindow m) {
        if (m.root == null || m.params == null
                || !minis.contains(m)) {
            return;
        }
        int maxH = screenH - dp(16);
        int h = m.root.getHeight();
        boolean changed = false;
        if (h > maxH && maxH > dp(160)) {
            m.params.height = maxH;
            stretchBodies(m);
            changed = true;
            h = maxH;
        }
        int effH = m.params.height > 0 ? m.params.height : h;
        if (effH > 0 && m.params.y + effH > screenH) {
            m.params.y = Math.max(0, screenH - effH);
            changed = true;
        }
        if (changed) {
            try {
                wm.updateViewLayout(m.root, m.params);
            } catch (Exception ignored) {
            }
        }
    }

    /** The drawn corner grip of a mini window's resize handle:
     *  two short diagonal strokes, no image asset needed. */
    private final class ResizeGripView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        ResizeGripView(Context ctx) {
            super(ctx);
            paint.setColor(MUTED);
            paint.setStrokeWidth(dp(2));
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            int h = getHeight();
            canvas.drawLine(w - dp(6), h - dp(14), w - dp(14), h - dp(6), paint);
            canvas.drawLine(w - dp(6), h - dp(20), w - dp(20), h - dp(6), paint);
        }
    }

    /** After a resize (or a sized reopen), the body's
     *  stretchable children (tagged "stretch": lists, the
     *  browser, the notes pad) take the window's inner height. */
    private void stretchBodies(MiniWindow m) {
        if (m.bodyBox == null || m.params.height <= 0) return;
        int target = Math.max(dp(100), m.params.height - dp(84));
        for (int i = 0; i < m.bodyBox.getChildCount(); i++) {
            View c = m.bodyBox.getChildAt(i);
            if ("stretch".equals(c.getTag())) {
                ViewGroup.LayoutParams lp = c.getLayoutParams();
                lp.height = target;
                c.setLayoutParams(lp);
            }
        }
    }

    /** Persists a mini window's size, position and opacity. */
    private void saveMiniState(MiniWindow m) {
        GameStore.WindowState ws = new GameStore.WindowState();
        ws.widthPx = m.params.width > 0 ? m.params.width : 0;
        ws.heightPx = m.params.height > 0 ? m.params.height : 0;
        ws.xPx = m.params.x;
        ws.yPx = m.params.y;
        ws.opacityPct = Math.round(m.opacity * 100);
        GameStore.saveWindowState(GxStore.of(this), m.kind, ws);
    }

    private LinearLayout miniBody(MiniWindow m) {
        return m.bodyBox;
    }

    private void closeMini(MiniWindow m) {
        minis.remove(m);
        removeView(m.root);
        if ("circles".equals(m.kind) && circleEditing) {
            // Closed by the window's own ✕ instead of Done:
            // the rings lock again either way.
            circleEditing = false;
            showCircles();
        }
        if ("magnifier".equals(m.kind) && magnifierOpen) {
            magnifierOpen = false;
            Intent i = new Intent(this, CaptureService.class);
            i.setAction(CaptureService.ACTION_MAGNIFIER);
            i.putExtra(CaptureService.EXTRA_ON, false);
            startService(i);
        }
    }

    private void openMini(String kind) {
        switch (kind) {
            case "notes": {
                MiniWindow m = createMini(false, "notes", "Notes");
                LinearLayout body = miniBody(m);
                EditText et = new EditText(this);
                et.setTag("stretch");
                et.setText(GxStore.of(this).notesText());
                et.setTextColor(TEXT);
                et.setHintTextColor(MUTED);
                et.setHint("Type anything…");
                et.setTextSize(13.5f);
                et.setMinLines(4);
                body.addView(et, new LinearLayout.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT, dp(130)));
                Button save = new Button(this);
                save.setText("Save");
                save.setOnClickListener(v -> {
                    GxStore.of(this).setNotesText(et.getText().toString());
                    toast("Notes saved");
                });
                body.addView(save);
                break;
            }
            case "calc": {
                MiniWindow m = createMini(false, "calc", "Calculator");
                LinearLayout body = miniBody(m);
                body.addView(buildCalculator());
                break;
            }
            case "timer": {
                MiniWindow m = createMini(false, "timer", "Timer");
                LinearLayout body = miniBody(m);
                body.addView(buildTimer());
                break;
            }
            case "browser": {
                MiniWindow m = createMini(false, "browser",
                        "Mini browser — online only");
                LinearLayout body = miniBody(m);
                TextView note = new TextView(this);
                note.setText("Online only — the mini browser "
                        + "needs the internet. The rest of the "
                        + "game bar works offline.");
                note.setTextColor(MUTED);
                note.setTextSize(11.5f);
                body.addView(note);
                WebView wv = new WebView(this);
                wv.setTag("stretch");
                wv.getSettings().setJavaScriptEnabled(true);
                wv.setWebViewClient(new android.webkit
                        .WebViewClient() {
                    @Override
                    public void onReceivedError(WebView view,
                            android.webkit.WebResourceRequest req,
                            android.webkit.WebResourceError err) {
                        if (req != null && req.isForMainFrame()) {
                            view.loadData("<body style='background:"
                                    + "#111526;color:#F4F4F8;"
                                    + "font-family:sans-serif;"
                                    + "padding:16px'>"
                                    + "<h3>You are offline</h3>"
                                    + "<p>The mini browser is "
                                    + "online only. Close it and "
                                    + "keep playing — the game bar, "
                                    + "boost and tools all work "
                                    + "offline.</p></body>",
                                    "text/html", "UTF-8");
                        }
                    }
                });
                wv.loadUrl("https://duckduckgo.com/html/");
                body.addView(wv, new LinearLayout.LayoutParams(
                        WindowManager.LayoutParams.MATCH_PARENT, dp(320)));
                break;
            }
            default:
                break;
        }
        closeBars();
    }

    // Calculator ---------------------------------------------------------------------

    private View buildCalculator() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView display = new TextView(this);
        display.setText("0");
        display.setTextColor(TEXT);
        display.setTextSize(22);
        display.setGravity(Gravity.END);
        display.setPadding(dp(4), dp(6), dp(4), dp(6));
        root.addView(display);
        final StringBuilder expr = new StringBuilder();
        String[][] keys = {
                {"7", "8", "9", "÷"},
                {"4", "5", "6", "×"},
                {"1", "2", "3", "−"},
                {"C", "0", "=", "+"},
        };
        for (String[] rowKeys : keys) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (String k : rowKeys) {
                Button b = new Button(this);
                b.setText(k);
                b.setOnClickListener(v -> {
                    if ("C".equals(k)) {
                        expr.setLength(0);
                        display.setText("0");
                    } else if ("=".equals(k)) {
                        double val = evalExpr(expr.toString());
                        display.setText(trimNum(val));
                        expr.setLength(0);
                        expr.append(trimNum(val));
                    } else {
                        expr.append(k);
                        display.setText(expr.toString());
                    }
                });
                row.addView(b, new LinearLayout.LayoutParams(
                        0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
            }
            root.addView(row);
        }
        return root;
    }

    private String trimNum(double v) {
        if (v == Math.floor(v) && !Double.isInfinite(v)) {
            return String.valueOf((long) v);
        }
        return String.valueOf(v);
    }

    /** Tiny two-operand evaluator (left-to-right, no precedence
     *  beyond that) — enough for quick game maths. */
    private double evalExpr(String s) {
        try {
            s = s.replace("÷", "/").replace("×", "*").replace("−", "-");
            double acc = 0;
            char op = '+';
            StringBuilder num = new StringBuilder();
            for (int i = 0; i <= s.length(); i++) {
                char c = i < s.length() ? s.charAt(i) : 0;
                if (i == s.length() || "+-*/".indexOf(c) >= 0) {
                    double v = num.length() == 0 ? 0 : Double.parseDouble(num.toString());
                    switch (op) {
                        case '+': acc += v; break;
                        case '-': acc -= v; break;
                        case '*': acc *= v; break;
                        case '/': acc = v == 0 ? 0 : acc / v; break;
                    }
                    num.setLength(0);
                    op = c;
                } else {
                    num.append(c);
                }
            }
            return acc;
        } catch (Exception e) {
            return 0;
        }
    }

    // Timer ---------------------------------------------------------------------------

    private View buildTimer() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        TextView display = new TextView(this);
        display.setText("0:00");
        display.setTextColor(TEXT);
        display.setTextSize(26);
        display.setGravity(Gravity.CENTER);
        root.addView(display);
        final long[] remaining = {0};
        final boolean[] running = {false};
        final Runnable[] ticker = new Runnable[1];
        ticker[0] = () -> {
            if (!running[0]) return;
            remaining[0] -= 1000;
            if (remaining[0] <= 0) {
                remaining[0] = 0;
                running[0] = false;
                display.setText("Time!");
                try {
                    android.media.RingtoneManager.getRingtone(this,
                            android.media.RingtoneManager
                                    .getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION))
                            .play();
                } catch (Exception ignored) {
                }
                return;
            }
            display.setText(formatMs(remaining[0]));
            ui.postDelayed(ticker[0], 1000);
        };
        LinearLayout presets = new LinearLayout(this);
        presets.setOrientation(LinearLayout.HORIZONTAL);
        int[] secs = {5, 10, 15, 30, 60};
        for (int s : secs) {
            Button b = new Button(this);
            b.setText(s + "s");
            b.setOnClickListener(v -> {
                remaining[0] = s * 1000L;
                display.setText(formatMs(remaining[0]));
            });
            presets.addView(b, new LinearLayout.LayoutParams(
                    0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        }
        root.addView(presets);
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        Button start = new Button(this);
        start.setText("Start");
        start.setOnClickListener(v -> {
            if (remaining[0] <= 0) return;
            running[0] = true;
            ui.postDelayed(ticker[0], 1000);
        });
        Button stop = new Button(this);
        stop.setText("Stop");
        stop.setOnClickListener(v -> running[0] = false);
        controls.addView(start, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        controls.addView(stop, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        root.addView(controls);
        TextView swLabel = new TextView(this);
        swLabel.setText("Stopwatch");
        swLabel.setTextColor(MUTED);
        swLabel.setTextSize(11.5f);
        root.addView(swLabel);
        TextView sw = new TextView(this);
        sw.setText("0.0s");
        sw.setTextColor(TEXT);
        sw.setTextSize(18);
        root.addView(sw);
        final long[] swStart = {0};
        final boolean[] swRun = {false};
        final Runnable[] swTick = new Runnable[1];
        swTick[0] = () -> {
            if (!swRun[0]) return;
            sw.setText(String.format(java.util.Locale.US, "%.1fs",
                    (System.currentTimeMillis() - swStart[0]) / 1000.0));
            ui.postDelayed(swTick[0], 100);
        };
        LinearLayout swControls = new LinearLayout(this);
        swControls.setOrientation(LinearLayout.HORIZONTAL);
        Button swStartBtn = new Button(this);
        swStartBtn.setText("Start");
        swStartBtn.setOnClickListener(v -> {
            swStart[0] = System.currentTimeMillis();
            swRun[0] = true;
            ui.post(swTick[0]);
        });
        Button swStop = new Button(this);
        swStop.setText("Stop");
        swStop.setOnClickListener(v -> swRun[0] = false);
        swControls.addView(swStartBtn, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        swControls.addView(swStop, new LinearLayout.LayoutParams(
                0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        root.addView(swControls);
        return root;
    }

    // Session time reminders (Wave 4) --------------------------------

    /** The reminder pill: same small centred pill as the
     *  ping warning, gone after a few seconds or on tap. */
    private void showReminderPill(String line) {
        ui.removeCallbacks(reminderPillHide);
        reminderPillHide.run();
        TextView t = new TextView(this);
        t.setText(line);
        t.setTextColor(TEXT);
        t.setTextSize(12.5f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(14), dp(7), dp(14), dp(7));
        t.setBackgroundResource(popupBgRes());
        WindowManager.LayoutParams p = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(52);
        t.setOnClickListener(v -> {
            ui.removeCallbacks(reminderPillHide);
            reminderPillHide.run();
        });
        reminderPillView = t;
        addView(t, p);
        ui.postDelayed(reminderPillHide, 6000);
    }

    // Input triggers (Wave 4) ------------------------------------------
    // The input mapping family, framework tier: small
    // floating buttons the player positions over the game.
    // Tapping one fires its action — a tap at a stored point,
    // the game's macro, or rapid fire while held. The taps
    // themselves ride the live helper's input tool when one
    // is live (real injected taps through the platform's own
    // command), and the accessibility service's gestures
    // otherwise. The native evdev tier some other apps use
    // is NOT shipped (see the Access page) — nothing here
    // pretends to be it. Everything in this section sits
    // behind the same ban-risk warning gate as the macros:
    // the buttons only appear when the warning was accepted.

    private boolean helperLive() {
        return PrivAccess.liveTier(this) != PrivCaps.Tier.NONE;
    }

    private void showTriggers() {
        hideTriggers();
        if (profile == null || !profile.triggersOn) return;
        if (!GxStore.of(this).macroWarningAccepted()) return;
        List<GameStore.Trigger> triggers =
                GameStore.loadTriggers(GxStore.of(this), gamePkg);
        if (triggers.isEmpty()) return;
        int size = dp(52);
        for (int i = 0; i < triggers.size(); i++) {
            final GameStore.Trigger tr = triggers.get(i);
            final int idx = i;
            TextView b = new TextView(this);
            b.setText(triggerGlyph(tr.action));
            b.setTextColor(0xFFFFFFFF);
            b.setTextSize(17f);
            b.setGravity(Gravity.CENTER);
            b.setBackgroundResource(R.drawable.bubble_bg);
            WindowManager.LayoutParams p = overlayParams(size, size,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
            p.gravity = Gravity.TOP | Gravity.START;
            p.x = (int) (tr.xPermille / 1000f
                    * Math.max(1, screenW - size));
            p.y = (int) (tr.yPermille / 1000f
                    * Math.max(1, screenH - size));
            b.setOnTouchListener(new View.OnTouchListener() {
                private float startX, startY;
                private int startPx, startPy;
                private boolean moved;

                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    WindowManager.LayoutParams lp =
                            triggerParams.get(idx);
                    if (lp == null) return false;
                    switch (e.getAction()) {
                        case MotionEvent.ACTION_DOWN:
                            startX = e.getRawX();
                            startY = e.getRawY();
                            startPx = lp.x;
                            startPy = lp.y;
                            moved = false;
                            if (tr.action == InputMap.ACTION_RAPID) {
                                startRapid(idx, tr);
                            }
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            if (Math.abs(e.getRawX() - startX) > dp(8)
                                    || Math.abs(e.getRawY() - startY)
                                            > dp(8)) {
                                moved = true;
                                stopRapid(idx);
                            }
                            if (moved) {
                                lp.x = Math.max(0, Math.min(
                                        screenW - size,
                                        startPx + (int) (e.getRawX()
                                                - startX)));
                                lp.y = Math.max(0, Math.min(
                                        screenH - size,
                                        startPy + (int) (e.getRawY()
                                                - startY)));
                                try {
                                    wm.updateViewLayout(v, lp);
                                } catch (Exception ignored) {
                                }
                            }
                            return true;
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            stopRapid(idx);
                            if (moved) {
                                List<GameStore.Trigger> cur =
                                        GameStore.loadTriggers(
                                                GxStore.of(
                                                        OverlayService.this),
                                                gamePkg);
                                if (idx < cur.size()) {
                                    cur.get(idx).xPermille =
                                            (int) (lp.x * 1000f
                                                    / Math.max(1,
                                                            screenW - size));
                                    cur.get(idx).yPermille =
                                            (int) (lp.y * 1000f
                                                    / Math.max(1,
                                                            screenH - size));
                                    GameStore.saveTriggers(GxStore.of(
                                                    OverlayService.this),
                                            gamePkg, cur);
                                }
                            } else if (tr.action
                                    != InputMap.ACTION_RAPID) {
                                fireTrigger(tr);
                            }
                            return true;
                        default:
                            return false;
                    }
                }
            });
            triggerViews.add(b);
            triggerParams.add(p);
            triggerRapid.add(new Handler(Looper.getMainLooper()));
            addView(b, p);
        }
    }

    private String triggerGlyph(int action) {
        switch (InputMap.clampAction(action)) {
            case InputMap.ACTION_MACRO:
                return "M";
            case InputMap.ACTION_RAPID:
                return "R";
            default:
                return "T";
        }
    }

    private void hideTriggers() {
        for (int i = 0; i < triggerViews.size(); i++) {
            stopRapid(i);
            removeView(triggerViews.get(i));
        }
        triggerViews.clear();
        triggerParams.clear();
        triggerRapid.clear();
    }

    private void startRapid(final int idx,
                            final GameStore.Trigger tr) {
        stopRapid(idx);
        Handler h = triggerRapid.get(idx);
        final long interval = InputMap.rapidIntervalMs(tr.rapidPerSec);
        final Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            fireTapAt(tr.tapXPermille, tr.tapYPermille);
            h.postDelayed(tick[0], interval);
        };
        h.post(tick[0]);
    }

    private void stopRapid(int idx) {
        if (idx < 0 || idx >= triggerRapid.size()) return;
        triggerRapid.get(idx).removeCallbacksAndMessages(null);
    }

    /** Fires a trigger's action (tap / macro). Rapid fire is
     *  driven by startRapid instead. */
    private void fireTrigger(GameStore.Trigger tr) {
        if (tr == null) return;
        if (tr.action == InputMap.ACTION_MACRO) {
            fireMacroNow();
        } else {
            fireTapAt(tr.tapXPermille, tr.tapYPermille);
        }
    }

    /** One tap at a screen-permille point: through the live
     *  helper's input tool when one is live, else the
     *  accessibility service's gesture. */
    private void fireTapAt(int xPermille, int yPermille) {
        final int x = (int) (xPermille / 1000f * Math.max(1, screenW));
        final int y = (int) (yPermille / 1000f * Math.max(1, screenH));
        if (helperLive()) {
            new Thread(() -> PrivAccess.execOrNull(
                    OverlayService.this, PrivCommands.inputTap(x, y)),
                    "gx-trigger-tap").start();
        } else {
            GxAccessibilityService svc = GxAccessibilityService.instance();
            if (svc != null) svc.tapOnce(x, y);
        }
    }

    /** Plays the current game's macro once: as injected taps
     *  through the helper when one is live (the macro's own
     *  delays become the sequence's), else through the
     *  accessibility player. */
    private void fireMacroNow() {
        final GameStore.Macro macro =
                GameStore.loadMacro(GxStore.of(this), gamePkg);
        if (macro == null || macro.points.isEmpty()) {
            toast("No macro recorded for this game yet");
            return;
        }
        if (helperLive()) {
            final List<InputMap.Step> steps =
                    InputMap.shellSteps(macro);
            new Thread(() -> {
                for (InputMap.Step s : steps) {
                    if (s.delayMs > 0) {
                        try {
                            Thread.sleep(s.delayMs);
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    if (s.command != null) {
                        PrivAccess.execOrNull(
                                OverlayService.this, s.command);
                    }
                }
            }, "gx-macro-shell").start();
        } else {
            GxAccessibilityService svc = GxAccessibilityService.instance();
            if (svc != null) {
                svc.playMacro(macro);
            } else {
                toast("Turn on the Gx accessibility service to play macros");
            }
        }
    }

    // AI Trigger (Wave 4) ----------------------------------------------
    // Simple template matching, described as such in the app:
    // the user's captured template is compared against
    // downscaled frames on a slow cadence; a score at or
    // above the game's threshold fires the picked action
    // (tap the match / play the macro), with a cooldown so
    // one on-screen button cannot machine-gun. Automation —
    // the ban-risk warning gate applies, same as macros.

    private void startAiWatch() {
        stopAiWatch();
        if (profile == null || !profile.aiTriggerOn) return;
        if (!GxStore.of(this).macroWarningAccepted()) return;
        File f = templateFile(gamePkg);
        if (f == null || !f.isFile()) return;
        Bitmap tpl = BitmapFactory.decodeFile(f.getAbsolutePath());
        if (tpl == null) return;
        // The template at working size: frames are sampled
        // down to TemplateMatch.WORK_WIDTH across, so the
        // template (a full-screen crop) scales by the same
        // factor the frame will.
        int workW = Math.min(TemplateMatch.WORK_WIDTH,
                Math.max(1, screenW));
        double scale = (double) workW / Math.max(1, screenW);
        aiTplW = Math.max(1, (int) Math.round(tpl.getWidth() * scale));
        aiTplH = Math.max(1, (int) Math.round(tpl.getHeight() * scale));
        aiTplPx = samplePixels(tpl, aiTplW, aiTplH);
        tpl.recycle();
        if (aiTplPx == null) return;
        aiWatch = new TemplateMatch.Watch();
        aiStop = false;
        aiThread = new Thread(() -> {
            while (!aiStop) {
                try {
                    Thread.sleep(500);
                } catch (InterruptedException e) {
                    return;
                }
                if (aiStop || profile == null || aiWatch == null) {
                    return;
                }
                if (!CaptureService.ready()) continue;
                if (aiFrameBusy) continue;
                if (!aiWatch.checkDue(System.currentTimeMillis())) {
                    continue;
                }
                aiFrameBusy = true;
                framePurpose = 2;
                Intent i = new Intent(OverlayService.this,
                        CaptureService.class);
                i.setAction(CaptureService.ACTION_FRAME);
                try {
                    startService(i);
                } catch (Exception refused) {
                    aiFrameBusy = false;
                }
            }
        }, "gx-ai-watch");
        aiThread.start();
    }

    /** Nearest-neighbour sampling of a bitmap into a target
     *  size, as a raw ARGB pixel array (the matcher's input
     *  shape — the same sampling TemplateMatch.downscale
     *  applies to frames). */
    private static int[] samplePixels(Bitmap bmp, int tw, int th) {
        if (bmp == null || tw <= 0 || th <= 0) return null;
        int sw = bmp.getWidth();
        int sh = bmp.getHeight();
        int[] src = new int[sw * sh];
        bmp.getPixels(src, 0, sw, 0, 0, sw, sh);
        int[] out = new int[tw * th];
        for (int y = 0; y < th; y++) {
            int sy = (int) ((long) y * sh / th);
            for (int x = 0; x < tw; x++) {
                int sx = (int) ((long) x * sw / tw);
                out[y * tw + x] = src[sy * sw + sx];
            }
        }
        return out;
    }

    private void stopAiWatch() {
        aiStop = true;
        Thread t = aiThread;
        aiThread = null;
        if (t != null) t.interrupt();
        if (framePurpose == 2) framePurpose = 0;
        aiFrameBusy = false;
        aiWatch = null;
        aiTplPx = null;
        aiTplW = 0;
        aiTplH = 0;
    }

    /** A captured frame arrived (CaptureService "frame"
     *  result): route it to whoever asked — the template
     *  capture crop or the AI watch match. */
    private void onFrameCaptured() {
        final Bitmap frame = CaptureService.frameResult();
        int purpose = framePurpose;
        framePurpose = 0;
        if (purpose == 1) {
            saveTemplateCrop(frame);
        } else if (purpose == 2) {
            aiFrameBusy = false;
            runAiMatch(frame);
        }
    }

    private void runAiMatch(final Bitmap frame) {
        if (frame == null || aiTplPx == null
                || aiWatch == null || profile == null) return;
        final int threshold = profile.aiThreshold;
        final TemplateMatch.Watch watch = aiWatch;
        final int[] tplPx = aiTplPx;
        final int tplW = aiTplW;
        final int tplH = aiTplH;
        new Thread(() -> {
            int fw = frame.getWidth();
            int fh = frame.getHeight();
            int[] src = new int[fw * fh];
            frame.getPixels(src, 0, fw, 0, 0, fw, fh);
            int[] wh = new int[2];
            int[] work = TemplateMatch.downscale(src, fw, fh, wh);
            if (work.length == 0) return;
            TemplateMatch.Hit hit = TemplateMatch.bestMatch(
                    work, wh[0], wh[1], tplPx, tplW, tplH);
            long now = System.currentTimeMillis();
            if (TemplateMatch.fires(hit, threshold)
                    && watch.fireAllowed(now)) {
                if (profile.aiAction == InputMap.ACTION_MACRO) {
                    fireMacroNow();
                } else {
                    int[] centre = TemplateMatch.hitCenterFull(
                            hit, tplW, tplH, wh[0], fw, fh);
                    if (centre != null) {
                        fireTapAt(centre[0] * 1000 / Math.max(1, fw),
                                centre[1] * 1000 / Math.max(1, fh));
                    }
                }
            }
        }, "gx-ai-match").start();
    }

    // Template capture + point picking (Wave 4) -------------------------
    // Both run while the game is in front: MainActivity
    // starts this service with the action, then launches the
    // game. The capture UI is a draggable square plus a
    // small bottom bar; Capture hides everything, takes one
    // frame through CaptureService and crops the square's
    // region out of it.

    static File templateFile(Context ctx, String pkg) {
        if (ctx == null || pkg == null) return null;
        File dir = new File(ctx.getFilesDir(), "ai_templates");
        if (!dir.isDirectory()) dir.mkdirs();
        return new File(dir, pkg + ".png");
    }

    private File templateFile(String pkg) {
        return templateFile(this, pkg);
    }

    private void showTemplateCapture() {
        cancelTemplateCapture();
        if (tplPkg == null) tplPkg = gamePkg;
        final int size = dp(tplSizeDp);
        RangeCircleView rect = new RangeCircleView(this);
        rect.setColor(0xFF22D3EE);
        WindowManager.LayoutParams rp = overlayParams(size, size,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);
        rp.gravity = Gravity.TOP | Gravity.START;
        rp.x = (screenW - size) / 2;
        rp.y = (screenH - size) / 3;
        rect.setOnTouchListener(new View.OnTouchListener() {
            private float startX, startY;
            private int startPx, startPy;

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                WindowManager.LayoutParams lp =
                        (WindowManager.LayoutParams) v.getLayoutParams();
                switch (e.getAction()) {
                    case MotionEvent.ACTION_DOWN:
                        startX = e.getRawX();
                        startY = e.getRawY();
                        startPx = lp.x;
                        startPy = lp.y;
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        lp.x = Math.max(0, Math.min(screenW - size,
                                startPx + (int) (e.getRawX() - startX)));
                        lp.y = Math.max(0, Math.min(screenH - size,
                                startPy + (int) (e.getRawY() - startY)));
                        try {
                            wm.updateViewLayout(v, lp);
                        } catch (Exception ignored) {
                        }
                        return true;
                    default:
                        return false;
                }
            }
        });
        tplRectView = rect;
        addView(rect, rp);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(dp(10), dp(8), dp(10), dp(8));
        bar.setBackgroundResource(popupBgRes());
        TextView title = new TextView(this);
        title.setText("Put the square over the button to watch for");
        title.setTextColor(TEXT);
        title.setTextSize(12.5f);
        bar.addView(title);
        TextView smaller = tplBarButton("−", v -> {
            tplSizeDp = Math.max(60, tplSizeDp - 30);
            resizeTplRect();
        });
        bar.addView(smaller);
        TextView bigger = tplBarButton("+", v -> {
            tplSizeDp = Math.min(480, tplSizeDp + 30);
            resizeTplRect();
        });
        bar.addView(bigger);
        TextView capture = tplBarButton("Capture", v -> captureTemplate());
        bar.addView(capture);
        TextView cancel = tplBarButton("Cancel", v -> {
            cancelTemplateCapture();
            toast("Template capture cancelled");
        });
        bar.addView(cancel);
        // Focusable (v0.18) so Back cancels the capture
        // instead of reaching the app underneath.
        WindowManager.LayoutParams bp = overlayParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT, 0);
        bp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        bp.y = dp(24);
        tplBarView = bar;
        addView(bar, bp);
        backKey(bar, () -> {
            cancelTemplateCapture();
            toast("Template capture cancelled");
        });
        toast("Drag the square over the on-screen button, then tap Capture");
    }

    private TextView tplBarButton(String label,
                                  View.OnClickListener click) {
        TextView b = new TextView(this);
        b.setText(label);
        b.setTextColor(TEXT);
        b.setTextSize(13f);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(12), dp(8), dp(12), dp(8));
        b.setBackgroundResource(tileBgRes());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(6), 0, 0, 0);
        b.setLayoutParams(lp);
        b.setOnClickListener(click);
        return b;
    }

    private void resizeTplRect() {
        if (tplRectView == null) return;
        WindowManager.LayoutParams lp =
                (WindowManager.LayoutParams) tplRectView.getLayoutParams();
        int size = dp(tplSizeDp);
        lp.width = size;
        lp.height = size;
        lp.x = Math.max(0, Math.min(screenW - size, lp.x));
        lp.y = Math.max(0, Math.min(screenH - size, lp.y));
        try {
            wm.updateViewLayout(tplRectView, lp);
        } catch (Exception ignored) {
        }
    }

    private void captureTemplate() {
        if (!CaptureService.ready()) {
            toast("Allow screen capture first (the Start gate lists it)");
            cancelTemplateCapture();
            return;
        }
        // Hide our own UI first so the frame is the game's;
        // the square's last position rides along for the
        // crop (view pixels, top-left + size).
        if (tplRectView != null) {
            WindowManager.LayoutParams lp =
                    (WindowManager.LayoutParams)
                            tplRectView.getLayoutParams();
            tplLastRect = new int[]{lp.x, lp.y, lp.width, lp.height};
        }
        removeView(tplRectView);
        tplRectView = null;
        removeView(tplBarView);
        tplBarView = null;
        framePurpose = 1;
        ui.postDelayed(() -> {
            Intent i = new Intent(OverlayService.this,
                    CaptureService.class);
            i.setAction(CaptureService.ACTION_FRAME);
            try {
                startService(i);
            } catch (Exception refused) {
                framePurpose = 0;
                toast("Capture is not running");
            }
        }, 350);
    }

    private void saveTemplateCrop(Bitmap frame) {
        // tplLastRect holds the square's last position (view
        // pixels), read at Capture time before it hid.
        if (frame == null || tplPkg == null) {
            toast("No frame came back — template not saved");
            return;
        }
        int[] rect = tplLastRect;
        if (rect == null) {
            toast("Template not saved");
            return;
        }
        try {
            float sx = frame.getWidth() / (float) Math.max(1, screenW);
            float sy = frame.getHeight() / (float) Math.max(1, screenH);
            int x = Math.max(0, (int) (rect[0] * sx));
            int y = Math.max(0, (int) (rect[1] * sy));
            int w = Math.min(frame.getWidth() - x,
                    (int) (rect[2] * sx));
            int h = Math.min(frame.getHeight() - y,
                    (int) (rect[3] * sy));
            if (w <= 4 || h <= 4) {
                toast("That square is too small to match");
                return;
            }
            Bitmap crop = Bitmap.createBitmap(frame, x, y, w, h);
            File out = templateFile(tplPkg);
            FileOutputStream fos = new FileOutputStream(out);
            crop.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
            crop.recycle();
            GameStore.Profile p =
                    GameStore.loadProfile(GxStore.of(this), tplPkg);
            p.aiTemplate = out.getAbsolutePath();
            GameStore.saveProfile(GxStore.of(this), tplPkg, p);
            if (tplPkg.equals(gamePkg) && profile != null) {
                profile.aiTemplate = p.aiTemplate;
            }
            toast("Template saved — turn on the AI Trigger for this game");
        } catch (Exception failed) {
            CrashLog.recordCaught(this, "template crop", failed);
            toast("Template could not be saved");
        }
    }

    private int[] tplLastRect;

    private void cancelTemplateCapture() {
        if (framePurpose == 1) framePurpose = 0;
        removeView(tplRectView);
        tplRectView = null;
        removeView(tplBarView);
        tplBarView = null;
    }

    /** One full-screen tap catcher that writes the tapped
     *  point into a stored trigger, then removes itself. */
    private void showPointPicker(final int triggerIndex) {
        cancelPointPicker();
        if (tplPkg == null) tplPkg = gamePkg;
        View catcher = new View(this);
        catcher.setBackgroundColor(0x22000000);
        catcher.setOnTouchListener((v, e) -> {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                int px = (int) (e.getRawX() * 1000f
                        / Math.max(1, screenW));
                int py = (int) (e.getRawY() * 1000f
                        / Math.max(1, screenH));
                List<GameStore.Trigger> list = GameStore.loadTriggers(
                        GxStore.of(OverlayService.this), tplPkg);
                if (triggerIndex >= 0 && triggerIndex < list.size()) {
                    GameStore.Trigger tr = list.get(triggerIndex);
                    tr.tapXPermille = px;
                    tr.tapYPermille = py;
                    GameStore.saveTriggers(GxStore.of(
                            OverlayService.this), tplPkg, list);
                    toast("Tap point set");
                } else {
                    toast("That trigger no longer exists");
                }
                cancelPointPicker();
            }
            return true;
        });
        pointCatchView = catcher;
        // Focusable (v0.18) so Back cancels the pick
        // instead of reaching the app underneath.
        addView(catcher, overlayParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT, 0));
        backKey(catcher, () -> {
            cancelPointPicker();
            toast("Tap point pick cancelled");
        });
        toast("Tap the exact spot this trigger should tap");
    }

    private void cancelPointPicker() {
        removeView(pointCatchView);
        pointCatchView = null;
    }

    private String formatMs(long ms) {
        long s = ms / 1000;
        return (s / 60) + ":" + String.format(java.util.Locale.US, "%02d", s % 60);
    }

    @Override
    public void onDestroy() {
        ticking = false;
        hideAll();
        if (liveInstance == this) liveInstance = null;
        if (resultReceiver != null) {
            try {
                unregisterReceiver(resultReceiver);
            } catch (Exception ignored) {
            }
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}

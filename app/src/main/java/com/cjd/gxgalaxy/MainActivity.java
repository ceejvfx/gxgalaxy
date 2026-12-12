package com.cjd.gxgalaxy;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.MediaMetadataRetriever;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.view.TextureView;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Gx Galaxy: a game space in the family style, dark-first by
 * design — a Lobby with the featured game and live gauges, a
 * Games library with per-game profiles, macros and stats, and
 * Settings with the ways in. Pages (game detail, setup, macro
 * studio, stats) live in the same column as the tabs with a
 * "‹ Back" row, the family way.
 */
public class MainActivity extends Activity {

    public static final String EXTRA_PREPARE_CAPTURE = "prepare_capture";
    public static final String EXTRA_OPEN_MACROS = "open_macros";
    /** Open straight on the Access mode page (the game bar's
     *  Game Focus note and parade fallback deep-link here). */
    public static final String EXTRA_OPEN_ACCESS = "open_access";
    /** Open straight on the Floating apps list editor (the
     *  in-game picker's Edit list row deep-links here). */
    public static final String EXTRA_OPEN_FLOATS = "open_floats";
    /** Which tab to open on: 0 Lobby, 1 Games, 2 Settings.
     *  Used by the game bar's wing shortcuts. */
    public static final String EXTRA_TAB = "tab";
    /** Show the overlay for this game package, from the
     *  foreground: the watcher's tap-to-open fallback lands
     *  here when Android refused the background start. */
    public static final String EXTRA_SHOW_OVERLAY = "show_overlay";
    /** Open the session recap for this game package (the
     *  watcher's end-of-session recap notification, Wave 4). */
    public static final String EXTRA_RECAP = "recap";

    // Palette (v0.15): resolved once in onCreate from the
    // Appearance choice (Light/Dark/System) and the accent
    // pick, before any view is built. CYAN is the accent
    // slot — tabs, links and highlights wear the accent.
    static int VIOLET = 0xFF8B5CF6;
    static int CYAN = 0xFF22D3EE;
    static int BG = 0xFF05060F;
    static int CARD = 0xFF111526;
    static int TEXT = 0xFFF4F4F8;
    static int MUTED = 0xFF9BA3B8;
    static int DANGER = 0xFFF87171;
    static boolean lightMode = false;

    /** Resolve appearance + accent into the palette and the
     *  window theme. Called first in onCreate; changing the
     *  choice recreates the activity so every page repaints
     *  honestly. The in-game overlay keeps its dark palette
     *  in every mode. */
    private void applyAppearance() {
        GxStore store = GxStore.of(this);
        boolean night = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        lightMode = Appearance.isLight(store.appearance(), night);
        int accent = LobbyTheme.accent(store.lobbyAccent());
        UiAnim.userEnabled = store.animationsOn();
        if (lightMode) {
            setTheme(R.style.Theme_GxGalaxy_Light);
            BG = 0xFFF4F5FB;
            CARD = 0xFFFFFFFF;
            TEXT = 0xFF14172B;
            MUTED = 0xFF5A6284;
            DANGER = 0xFFE11D48;
            // Darken bright accents so text stays readable
            // on white (cyan/amber/emerald need it most).
            CYAN = shade(accent, 0.62f);
            VIOLET = shade(accent, 0.8f);
        } else {
            setTheme(R.style.Theme_GxGalaxy);
            BG = 0xFF05060F;
            CARD = 0xFF111526;
            TEXT = 0xFFF4F4F8;
            MUTED = 0xFF9BA3B8;
            DANGER = 0xFFF87171;
            CYAN = accent;
            VIOLET = 0xFF8B5CF6;
        }
    }

    private static int shade(int argb, float f) {
        int r = (int) (((argb >> 16) & 0xFF) * f);
        int g = (int) (((argb >> 8) & 0xFF) * f);
        int b = (int) ((argb & 0xFF) * f);
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** True when the phone has a usable internet connection
     *  right now. Only the clearly-labelled online features
     *  (AI Chat, mini browser, update check, ping) care —
     *  everything else works offline and never asks. */
    private boolean isOnline() {
        try {
            android.net.ConnectivityManager cm =
                    (android.net.ConnectivityManager)
                            getSystemService(CONNECTIVITY_SERVICE);
            if (cm == null) return false;
            android.net.Network net = cm.getActiveNetwork();
            if (net == null) return false;
            android.net.NetworkCapabilities caps =
                    cm.getNetworkCapabilities(net);
            return caps != null && caps.hasCapability(
                    android.net.NetworkCapabilities
                            .NET_CAPABILITY_INTERNET);
        } catch (Throwable e) {
            return false;
        }
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private FrameLayout pageHost;
    private LinearLayout tabBar;
    private int currentTab = 0; // 0 Lobby, 1 Games, 2 Settings
    private String detailPkg;   // non-null while a sub-page is open
    private String pendingCapturePkg;
    private String pendingGameAfterPerms;
    /** Start gate (v0.7): a boost that is waiting for the
     *  user to finish Setup; onResume starts it by itself
     *  once every gate item is green. */
    private String pendingGatePkg;
    /** The game whose cover image is being picked (v0.7). */
    private String pendingCoverPkg;

    private static final int REQ_PROJECTION = 7001;
    private static final int REQ_SHIZUKU = 7002;
    private static final int REQ_COVER = 7003;
    private static final int REQ_TEMPLATE_IMPORT = 7004;
    private static final int REQ_CHARPACK_IMPORT = 7005;
    private static final int REQ_BACKUP_IMPORT = 7006;
    private static final int REQ_PLAYLIST_PICK = 7007;
    private static final int REQ_WALLPAPER = 7008;
    private static final int REQ_AVATAR = 7009;

    // Presentation wave (v0.11) state ------------------------------
    /** The wizard step currently on screen (mirrors the
     *  stored step so a re-open resumes where it stopped). */
    private int wizardStepIdx = 0;
    /** The wizard's name field, read when the profile step
     *  is left. Null whenever the step is not showing. */
    private EditText wizardNameField;
    /** True while the launch theatre is on screen — the
     *  boost it belongs to owns the flow until it ends. */
    private boolean theatreRunning = false;
    /** The next launchGame() call comes from the theatre:
     *  the overlay skips its own little welcome for it. */
    private boolean theatreLaunch = false;
    /** Tour targets on the Lobby (null when the surface
     *  that carries them is not built). */
    private View tourBoostView;
    private View tourRailView;
    private View tourCharView;
    private View tourCareerView;
    private View tourSettingsView;
    /** The tour overlay while it is up. */
    private TourView tourView;
    /** The current sub-page's own back action — the exact
     *  runnable its on-screen back row runs (v0.18). The
     *  hardware Back key runs it too, so the two can
     *  never disagree about where "back" goes. Null on a
     *  tab page. */
    private Runnable pageBackAction;
    /** The Games tab search field while that page is up,
     *  so Back can clear a search before anything else. */
    private EditText gamesSearchField;
    /** When Back was last pressed at the root (Lobby,
     *  nothing open): a second press inside BackNav's
     *  window exits; one press only shows the hint. */
    private long lastRootBackMs;

    /** Shizuku's answer to our permission request: refresh
     *  the Access page if it is showing. Denial is a state
     *  the page shows — never an error path. */
    private final rikka.shizuku.Shizuku.OnRequestPermissionResultListener
            shizukuListener = (requestCode, grantResult) -> {
                if (requestCode != REQ_SHIZUKU) return;
                PrivAccess.shizukuStatus(this);
                ui.post(() -> {
                    if ("access".equals(detailPkg)) {
                        openPage(accessModePage());
                    }
                    toast(grantResult
                                    == android.content.pm.PackageManager
                                            .PERMISSION_GRANTED
                            ? "Shizuku allowed Gx Galaxy — pick "
                                    + "“Use Shizuku” on the Access page."
                            : "Shizuku did not allow Gx Galaxy. "
                                    + "No root mode keeps working.");
                });
            };
    private static final int REQ_PERMS = 7002;

    // ---------------------------------------------------------------

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        applyAppearance();
        super.onCreate(savedInstanceState);
        Window w = getWindow();
        w.setStatusBarColor(BG);
        w.setNavigationBarColor(BG);
        if (lightMode) {
            w.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
                            | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        }

        // The watcher crash-loop guard comes FIRST (see
        // WatcherGuard): if a previous watcher start never
        // completed — the process died during it, as the
        // v0.1/v0.2 startForeground crash did — the watcher
        // is forced off here and the app opens normally. The
        // watcher must never be able to lock the app shut.
        // The auto-start itself is posted only after the UI
        // is up, below.
        try {
            rikka.shizuku.Shizuku.addRequestPermissionResultListener(
                    shizukuListener);
        } catch (Throwable ignored) {
        }
        GxStore guardStore = GxStore.of(this);
        final WatcherGuard.Launch watcherDecision =
                WatcherGuard.onLaunch(guardStore, guardStore.watcherOn());
        if (watcherDecision == WatcherGuard.Launch.FORCE_OFF) {
            guardStore.setWatcherOn(false);
        }
        final String watcherNotice =
                WatcherGuard.consumeNotice(guardStore);
        // If a session ever died with the Hunt lens still on
        // (v0.9), the identity reset belongs to the next
        // launch — the watcher does the same when it starts.
        HuntJournal.restoreIfLeftOn(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        pageHost = new FrameLayout(this);
        root.addView(pageHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(buildTabBar());
        setContentView(root);

        handleIntent(getIntent());
        showTab(getIntent() != null
                ? getIntent().getIntExtra(EXTRA_TAB, 0) : 0);

        // What's new (v0.15): once after an update, never on
        // a fresh install (the wizard is that first run) and
        // never twice. Settings -> About can reopen it.
        if (WhatsNew.shouldShow(guardStore.whatsNewSeen(),
                WhatsNew.CURRENT, guardStore.wizardDone())
                && detailPkg == null) {
            guardStore.setWhatsNewSeen(WhatsNew.CURRENT);
            ui.postDelayed(() -> {
                if (!isFinishing() && !isDestroyed()) {
                    showWhatsNew();
                }
            }, 600);
        } else if (!guardStore.wizardDone()) {
            guardStore.setWhatsNewSeen(WhatsNew.CURRENT);
        }

        // First run (v0.11): the setup wizard opens over the
        // Lobby — unless a deep link already opened a page.
        // Skipping it is one tap and marks it done; Settings
        // can re-run it any time.
        if (!guardStore.wizardDone() && detailPkg == null) {
            ui.post(() -> openWizard());
        }

        // The UI is up: now the watcher may auto-start (only
        // when the guard said START), and a guard notice left
        // by a failed start can be shown.
        if (watcherNotice != null) {
            ui.post(() -> toast(watcherNotice));
        }
        if (watcherDecision == WatcherGuard.Launch.START) {
            ui.post(() -> startWatcher());
        }

        // Family update pattern: a quiet daily check, then the
        // one-popup-per-version offer.
        // maybeCheck's callback can arrive on its network
        // thread, so the popup always hops to the UI thread
        // first — showing a dialog off-thread would crash.
        UpdateChecker.maybeCheck(this, () -> ui.post(() -> {
            if (isFinishing() || isDestroyed()) return;
            Catalogue.Entry e = UpdateChecker.pendingUpdate(this);
            if (e != null && !UpdateChecker.popupShown(this, e.versionCode)) {
                UpdateChecker.markPopupShown(this, e.versionCode);
                showUpdateDialog(e);
            }
        }));
    }

    @Override
    protected void onDestroy() {
        try {
            rikka.shizuku.Shizuku.removeRequestPermissionResultListener(
                    shizukuListener);
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        if (intent.hasExtra(EXTRA_PREPARE_CAPTURE)) {
            pendingCapturePkg = intent.getStringExtra(EXTRA_PREPARE_CAPTURE);
            requestProjection();
        }
        if (intent.hasExtra(EXTRA_OPEN_MACROS)) {
            String pkg = intent.getStringExtra(EXTRA_OPEN_MACROS);
            if (pkg != null) openMacros(pkg);
        }
        if (intent.hasExtra(EXTRA_OPEN_ACCESS)) {
            detailPkg = "access";
            openPage(accessModePage());
        }
        if (intent.hasExtra(EXTRA_OPEN_FLOATS)) {
            detailPkg = "floats";
            openPage(floatAppsPage());
        }
        if (intent.hasExtra(EXTRA_TAB)) {
            showTab(intent.getIntExtra(EXTRA_TAB, 0));
        }
        if (intent.hasExtra(EXTRA_RECAP)) {
            String pkg = intent.getStringExtra(EXTRA_RECAP);
            if (pkg != null) {
                detailPkg = "recap";
                openPage(recapPage(pkg));
            }
        }
        if (intent.hasExtra(EXTRA_SHOW_OVERLAY)) {
            final String pkg = intent.getStringExtra(EXTRA_SHOW_OVERLAY);
            if (pkg != null) {
                // We are in the foreground now, so starting the
                // overlay service is lawful here. Then hand the
                // user straight back to their game.
                ui.postDelayed(() -> {
                    if (!Settings.canDrawOverlays(this)) {
                        toast("The game bar still needs the "
                                + "\"draw over apps\" permission — "
                                + "turn it on in Setup, then reopen "
                                + "the game.");
                        return;
                    }
                    try {
                        Intent ov = new Intent(this, OverlayService.class);
                        ov.setAction(OverlayService.ACTION_SHOW);
                        ov.putExtra(OverlayService.EXTRA_PKG, pkg);
                        startService(ov);
                    } catch (Throwable refused) {
                        CrashLog.recordCaught(this,
                                "fallback overlay start", refused);
                        toast("The game bar could not start on this "
                                + "phone.");
                        return;
                    }
                    Intent back = getPackageManager()
                            .getLaunchIntentForPackage(pkg);
                    if (back != null) {
                        back.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        try {
                            startActivity(back);
                        } catch (Throwable ignored) {
                        }
                    }
                }, 350);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Coming back from a system settings trip: refresh the
        // visible page so statuses tell the truth.
        if (detailPkg == null) {
            showTab(currentTab);
        } else if ("wizard".equals(detailPkg)) {
            // The wizard's permission step reads live grant
            // states — rebuild it so a trip to a system
            // settings screen lands on the truth.
            openPage(wizardPage());
        }
        // Achievements (v0.11): re-fold the session log, and
        // celebrate any tier-up that has not been celebrated
        // yet — one toast each, then the queue is clear.
        try {
            AchievementCenter.refresh(this);
            for (String label : AchievementCenter.takePendingLabels(this)) {
                toast("Achievement unlocked: " + label);
            }
        } catch (Throwable ignored) {
        }
        // Start gate (v0.7): a boost was waiting for Setup to
        // go green. If it has, the boost starts by itself —
        // the user should not have to tap Play twice.
        if (pendingGatePkg != null) {
            String pkg = pendingGatePkg;
            if (gateMissing(pkg).isEmpty()) {
                pendingGatePkg = null;
                boostAndPlay(pkg);
            }
        }
    }

    /** Ends the coach-mark tour (its own finish, or Back). */
    private void endTour() {
        if (tourView == null) return;
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        decor.removeView(tourView);
        tourView = null;
        GxStore.of(this).setTourDone(true);
    }

    /**
     * Back walks back inside the app first (v0.18): the
     * tour closes; a sub-page returns to its parent by
     * running the very action its on-screen back row
     * runs; the wizard steps back (and leaves from its
     * first step); a Games search clears; Games/Settings
     * return to the Lobby. Only at the root does Back
     * exit, and only on a second press inside BackNav's
     * window. Dialogs dismiss themselves (the system
     * routes Back to them before here). The launch
     * theatre is a running boost: Back explains instead
     * of abandoning it.
     */
    @Override
    public void onBackPressed() {
        if (theatreRunning) {
            toast("Boosting \u2014 tap to skip the wait, "
                    + "the game opens in a moment.");
            return;
        }
        if (tourView != null) {
            endTour();
            return;
        }
        if ("wizard".equals(detailPkg)) {
            if (wizardStepIdx > 0) {
                wizardGo(wizardStepIdx - 1);
            } else {
                finishWizard();
            }
            return;
        }
        if (detailPkg != null) {
            Runnable back = pageBackAction;
            pageBackAction = null;
            if (back != null) {
                back.run();
            } else {
                showTab(currentTab);
            }
            return;
        }
        if (currentTab == 1 && gamesSearchField != null
                && gamesSearchField.getText().length() > 0) {
            gamesSearchField.setText("");
            return;
        }
        if (currentTab != 0) {
            showTab(0);
            return;
        }
        long now = System.currentTimeMillis();
        if (BackNav.isExitPress(now, lastRootBackMs)) {
            super.onBackPressed();
            return;
        }
        lastRootBackMs = now;
        toast(BackNav.EXIT_HINT);
    }

    // ---------------------------------------------------------------
    // Shell: tabs and pages

    private View buildTabBar() {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setPadding(dp(18), dp(6), dp(18), dp(12));
        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        // The glass choice (v0.11) reaches the app's own
        // frosted bar too: off means a solid card surface.
        tabBar.setBackgroundResource(GxStore.of(this).glassOn()
                ? R.drawable.frost_bg : R.drawable.card_bg);
        tabBar.setPadding(dp(8), dp(7), dp(8), dp(7));
        String[] labels = {"Lobby", "Games", "Settings"};
        int[] icons = {R.drawable.ic_tab_lobby, R.drawable.ic_tab_games,
                R.drawable.ic_tab_settings};
        for (int i = 0; i < labels.length; i++) {
            final int tab = i;
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(dp(4), dp(5), dp(4), dp(5));
            ImageView iv = new ImageView(this);
            iv.setImageResource(icons[i]);
            item.addView(iv, new LinearLayout.LayoutParams(dp(22), dp(22)));
            TextView tv = new TextView(this);
            tv.setText(labels[i]);
            tv.setTextSize(10.5f);
            tv.setGravity(Gravity.CENTER);
            item.addView(tv);
            item.setTag("tab_" + i);
            item.setContentDescription(labels[i] + " tab");
            item.setOnClickListener(v -> {
                GxHaptics.tap(v);
                detailPkg = null;
                showTab(tab);
            });
            tabBar.addView(item, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        wrap.addView(tabBar, lp);
        return wrap;
    }

    private void paintTabs() {
        for (int i = 0; i < tabBar.getChildCount(); i++) {
            LinearLayout item = (LinearLayout) tabBar.getChildAt(i);
            ImageView iv = (ImageView) item.getChildAt(0);
            TextView tv = (TextView) item.getChildAt(1);
            int color = i == currentTab ? CYAN : MUTED;
            iv.setColorFilter(color);
            tv.setTextColor(color);
            item.setSelected(i == currentTab);
        }
    }

    private void showTab(int tab) {
        currentTab = tab;
        detailPkg = null;
        pageBackAction = null;
        gamesSearchField = null;
        // Moving anywhere disarms a pending root exit.
        lastRootBackMs = 0;
        View page;
        switch (tab) {
            case 1:
                page = gamesPage();
                break;
            case 2:
                page = settingsPage();
                break;
            default:
                page = lobbyPage();
                break;
        }
        pageHost.removeAllViews();
        pageHost.addView(page);
        paintTabs();
        applyOrientation();
        UiAnim.fadeIn(page);
        UiAnim.attachPressables(page);
        if (page.getTag() instanceof LinearLayout) {
            UiAnim.stagger((LinearLayout) page.getTag());
        }
    }

    private void openPage(View page) {
        pageHost.removeAllViews();
        pageHost.addView(page);
        applyOrientation();
        UiAnim.slideInPage(page, true);
        UiAnim.attachPressables(page);
        if (page.getTag() instanceof LinearLayout) {
            UiAnim.stagger((LinearLayout) page.getTag());
        }
    }

    /**
     * The flagship surfaces are consoles (v0.11): the Lobby,
     * the setup wizard and the Career page run in landscape;
     * everything else follows the sensor, the way the app
     * always has. The manifest declares the orientation
     * config change as handled, so asking never restarts
     * the activity — the page on screen simply turns.
     */
    private void applyOrientation() {
        boolean landscape = detailPkg == null && currentTab == 0
                || "wizard".equals(detailPkg)
                || "career".equals(detailPkg);
        setRequestedOrientation(landscape
                ? android.content.pm.ActivityInfo
                        .SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : android.content.pm.ActivityInfo
                        .SCREEN_ORIENTATION_UNSPECIFIED);
    }

    private LinearLayout pageColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(16), dp(10), dp(16), dp(14));
        ScrollView sv = new ScrollView(this);
        sv.addView(col);
        LinearLayout outer = new LinearLayout(this);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        outer.setTag(col);
        return outer;
    }

    private LinearLayout columnOf(View page) {
        return (LinearLayout) page.getTag();
    }

    private TextView backRow(String title, Runnable back) {
        // Remember where this page's back goes: the phone
        // Back button runs the same action (v0.18).
        pageBackAction = back;
        TextView t = new TextView(this);
        t.setText("‹  " + title);
        t.setTextColor(CYAN);
        t.setTextSize(15);
        t.setPadding(0, dp(2), 0, dp(12));
        t.setOnClickListener(v -> {
            GxHaptics.tap(v);
            back.run();
        });
        return t;
    }

    // ---------------------------------------------------------------
    // Small builders

    int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private TextView header(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(TEXT);
        t.setTextSize(22);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView sub(String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(MUTED);
        t.setTextSize(13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        t.setLayoutParams(lp);
        return t;
    }

    private TextView sectionTitle(String text) {
        TextView t = new TextView(this);
        t.setText(text.toUpperCase(java.util.Locale.US));
        t.setTextColor(MUTED);
        t.setTextSize(11.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(12);
        lp.bottomMargin = dp(4);
        t.setLayoutParams(lp);
        return t;
    }


    /** Less scrolling (v0.17): tappable heading, body starts
     *  collapsed for secondary sections. Nothing removed. */
    private LinearLayout collapsibleSection(LinearLayout parent,
            String title, boolean startExpanded) {
        TextView head = sectionTitle(title);
        head.setClickable(true);
        parent.addView(head);
        LinearLayout bodyBox = new LinearLayout(this);
        bodyBox.setOrientation(LinearLayout.VERTICAL);
        bodyBox.setVisibility(startExpanded ? View.VISIBLE : View.GONE);
        parent.addView(bodyBox);
        final boolean[] open = {startExpanded};
        head.setText(title.toUpperCase(java.util.Locale.US)
                + (open[0] ? "  \u25be" : "  \u25b8"));
        head.setOnClickListener(v -> {
            GxHaptics.tap(v);
            open[0] = !open[0];
            bodyBox.setVisibility(open[0] ? View.VISIBLE : View.GONE);
            head.setText(title.toUpperCase(java.util.Locale.US)
                    + (open[0] ? "  \u25be" : "  \u25b8"));
        });
        return bodyBox;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackgroundResource(R.drawable.card_bg);
        c.setPadding(dp(14), dp(10), dp(14), dp(10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(7);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView body(String text, int color, float size) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(color);
        t.setTextSize(size);
        return t;
    }


    /** Card dialogs (v0.19): every AlertDialog in this activity
     *  goes through cardBuilder(), so a long body can never
     *  push the title or buttons off-screen (the Hatch Help
     *  bug). The body — message text or a custom view — sits
     *  in a ScrollView capped at 58% of the screen height;
     *  the dialog's own title and buttons stay pinned outside
     *  it. Back and a tap outside always dismiss. */
    private ScrollView dialogScroll(View content) {
        ScrollView scroll = new ScrollView(this) {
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
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(true);
        scroll.addView(content, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private AlertDialog.Builder cardBuilder() {
        return new AlertDialog.Builder(this) {
            @Override
            public AlertDialog.Builder setMessage(
                    CharSequence message) {
                TextView tv = body(message == null ? ""
                        : message.toString(), MUTED, 15);
                tv.setPadding(dp(24), dp(8), dp(24), dp(4));
                return setView(dialogScroll(tv));
            }

            @Override
            public AlertDialog.Builder setView(View view) {
                return super.setView(dialogScroll(view));
            }

            @Override
            public AlertDialog create() {
                AlertDialog d = super.create();
                d.setCancelable(true);
                d.setCanceledOnTouchOutside(true);
                return d;
            }

            @Override
            public AlertDialog show() {
                AlertDialog d = create();
                d.show();
                return d;
            }
        };
    }

    private Button primaryButton(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(Color.WHITE);
        b.setTextSize(15);
        b.setTypeface(Typeface.DEFAULT_BOLD);
        b.setBackgroundResource(R.drawable.btn_primary);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(46));
        lp.topMargin = dp(7);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            GxHaptics.tap(v);
            if (click != null) click.onClick(v);
        });
        return b;
    }

    private Button softButton(String text, View.OnClickListener click) {
        Button b = new Button(this);
        b.setText(text);
        b.setTextColor(TEXT);
        b.setTextSize(14);
        b.setBackgroundResource(R.drawable.btn_soft);
        b.setAllCaps(false);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(42));
        lp.topMargin = dp(5);
        b.setLayoutParams(lp);
        b.setOnClickListener(v -> {
            GxHaptics.tap(v);
            if (click != null) click.onClick(v);
        });
        return b;
    }

    private LinearLayout switchRow(String title, String note, boolean initial,
                                   java.util.function.Consumer<Boolean> onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(4), 0, dp(4));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(body(title, TEXT, 14.5f));
        if (note != null) texts.addView(body(note, MUTED, 12));
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Switch sw = new Switch(this);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, checked) -> {
            GxHaptics.tap(b);
            onChange.accept(checked);
        });
        row.addView(sw);
        return row;
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private Drawable iconOf(String pkg) {
        try {
            return getPackageManager().getApplicationIcon(pkg);
        } catch (Exception e) {
            return null;
        }
    }

    private String fmtDuration(long ms) {
        if (ms < 0) return "no data";
        long mins = ms / 60000;
        if (mins < 60) return mins + " min";
        long h = mins / 60;
        long m = mins % 60;
        return m == 0 ? h + " h" : h + " h " + m + " min";
    }

    // ---------------------------------------------------------------
    // LOBBY

    private View lobbyPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(lobbyTopBar(page));

        final boolean landscape = getResources().getConfiguration()
                .orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;

        // Filled in once the library has loaded (below).
        final LinearLayout mainHost = new LinearLayout(this);
        mainHost.setOrientation(LinearLayout.VERTICAL);
        col.addView(mainHost);
        final LinearLayout boHost = new LinearLayout(this);
        boHost.setOrientation(LinearLayout.VERTICAL);
        col.addView(boHost);

        collapsibleSection(col, "Game watcher", false)
                .addView(watcherCard());

        new Thread(() -> {
            List<GameData.GameInfo> lib = GameData.library(this);
            boolean usage = GameData.hasUsageAccess(this);
            long todayMs = 0;
            if (usage) {
                for (GameData.GameInfo g : lib) {
                    if (g.playTodayMs > 0) todayMs += g.playTodayMs;
                }
            }
            final long todayFinal = todayMs;
            final boolean usageFinal = usage;
            ui.post(() -> fillLobby(mainHost, boHost, lib, landscape,
                    todayFinal, usageFinal));
        }).start();
        // Lobby theme (v0.4): the drawn starfield sits behind
        // the whole page; the scroll content paints over it.
        // A custom wallpaper (Wave 4) takes the backdrop's
        // place when one is set and still readable.
        FrameLayout themed = new FrameLayout(this);
        GxStore themeStore = GxStore.of(this);
        View backdrop = wallpaperBackdrop(themeStore);
        if (backdrop == null && lightMode) {
            // Light appearance: the dark starfield would fight
            // the light pages, so the Lobby rests on the plain
            // light background (a custom wallpaper still wins).
            backdrop = new View(this);
            backdrop.setBackgroundColor(BG);
        }
        if (backdrop == null) {
            backdrop = new StarfieldView(this,
                    LobbyTheme.theme(themeStore.lobbyTheme()));
        }
        themed.addView(backdrop,
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        themed.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return themed;
    }

    /** The custom lobby wallpaper view (Wave 4), or null when
     *  none is set / readable — the caller falls back to the
     *  drawn themes. Video plays muted and looped on a
     *  TextureView; a GIF animates through Movie; with the
     *  phone's battery saver on, both degrade to a still
     *  first frame (LobbyWallpaper.shouldAnimate). Playback
     *  pauses whenever the view leaves the window. */
    private View wallpaperBackdrop(GxStore store) {
        String uriText = store.lobbyWallpaperUri();
        int kind = store.lobbyWallpaperKind();
        if (uriText.isEmpty() || kind == LobbyWallpaper.KIND_NONE) {
            return null;
        }
        final Uri uri = Uri.parse(uriText);
        boolean saver = false;
        try {
            android.os.PowerManager pm = (android.os.PowerManager)
                    getSystemService(POWER_SERVICE);
            saver = pm != null && pm.isPowerSaveMode();
        } catch (Throwable ignored) {
        }
        final boolean animate = LobbyWallpaper.shouldAnimate(kind, saver);
        if (kind == LobbyWallpaper.KIND_VIDEO) {
            if (!animate) {
                try {
                    MediaMetadataRetriever mmr =
                            new MediaMetadataRetriever();
                    mmr.setDataSource(this, uri);
                    Bitmap frame = mmr.getFrameAtTime(0);
                    mmr.release();
                    if (frame != null) {
                        ImageView iv = new ImageView(this);
                        iv.setImageBitmap(frame);
                        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                        return iv;
                    }
                } catch (Throwable ignored) {
                }
                return null;
            }
            final TextureView tv = new TextureView(this);
            final android.media.MediaPlayer[] mpRef =
                    new android.media.MediaPlayer[1];
            tv.setSurfaceTextureListener(
                    new TextureView.SurfaceTextureListener() {
                        @Override
                        public void onSurfaceTextureAvailable(
                                android.graphics.SurfaceTexture st,
                                int w, int h) {
                            try {
                                android.media.MediaPlayer mp =
                                        new android.media.MediaPlayer();
                                mp.setDataSource(MainActivity.this, uri);
                                mp.setSurface(new android.view.Surface(st));
                                mp.setLooping(true);
                                mp.setVolume(0f, 0f);
                                mp.setOnPreparedListener(p -> {
                                    // Centre-crop scale: fill the
                                    // view, cropping the overflow.
                                    float vw = p.getVideoWidth();
                                    float vh = p.getVideoHeight();
                                    if (vw > 0 && vh > 0 && w > 0 && h > 0) {
                                        float scale = Math.max(w / vw,
                                                h / vh);
                                        android.graphics.Matrix m =
                                                new android.graphics.Matrix();
                                        m.setScale(scale * vw / w,
                                                scale * vh / h, w / 2f,
                                                h / 2f);
                                        tv.setTransform(m);
                                    }
                                    p.start();
                                });
                                mp.prepareAsync();
                                mpRef[0] = mp;
                            } catch (Throwable ignored) {
                            }
                        }

                        @Override
                        public void onSurfaceTextureSizeChanged(
                                android.graphics.SurfaceTexture st,
                                int w, int h) {
                        }

                        @Override
                        public boolean onSurfaceTextureDestroyed(
                                android.graphics.SurfaceTexture st) {
                            if (mpRef[0] != null) {
                                try {
                                    mpRef[0].release();
                                } catch (Throwable ignored) {
                                }
                                mpRef[0] = null;
                            }
                            return true;
                        }

                        @Override
                        public void onSurfaceTextureUpdated(
                                android.graphics.SurfaceTexture st) {
                        }
                    });
            return tv;
        }
        // GIF: our own tiny Movie-backed view.
        try {
            java.io.InputStream in =
                    getContentResolver().openInputStream(uri);
            if (in == null) return null;
            final android.graphics.Movie movie =
                    android.graphics.Movie.decodeStream(in);
            in.close();
            if (movie == null) return null;
            View gif = new View(this) {
                private long gifStart = -1;

                @Override
                protected void onDraw(Canvas canvas) {
                    super.onDraw(canvas);
                    int vw = getWidth();
                    int vh = getHeight();
                    if (vw <= 0 || vh <= 0) return;
                    int t = 0;
                    if (animate && movie.duration() > 0) {
                        if (gifStart < 0) {
                            gifStart = System.currentTimeMillis();
                        }
                        t = (int) ((System.currentTimeMillis()
                                - gifStart) % movie.duration());
                    }
                    movie.setTime(t);
                    float scale = Math.max(
                            vw / (float) Math.max(1, movie.width()),
                            vh / (float) Math.max(1, movie.height()));
                    canvas.save();
                    canvas.scale(scale, scale);
                    movie.draw(canvas,
                            (vw / scale - movie.width()) / 2f,
                            (vh / scale - movie.height()) / 2f);
                    canvas.restore();
                    if (animate) {
                        postInvalidateDelayed(50);
                    }
                }
            };
            return gif;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** The player's avatar as a small round view (v0.11):
     *  the mascot's main or mini form, Bo, or the picked
     *  photo — whatever the wizard's profile step stored.
     *  Falls back to the mini form when a photo is missing. */
    private View playerAvatarView(int sizeDp) {
        GxStore store = GxStore.of(this);
        int kind = store.playerAvatar();
        if (kind == GxStore.AVATAR_BO) {
            BoMascotView bo = new BoMascotView(this);
            bo.setMood(BoMascotView.Mood.IDLE);
            return bo;
        }
        Bitmap bmp = null;
        if (kind == GxStore.AVATAR_PHOTO) {
            String path = store.playerAvatarPhoto();
            if (!path.isEmpty()) {
                bmp = coverBitmap(path);
            }
        }
        if (bmp == null) {
            bmp = CharacterStore.loadArt(this, CharPack.builtin(),
                    kind == GxStore.AVATAR_MASCOT_MAIN
                            ? CharPack.FORM_MAIN : CharPack.FORM_MINI,
                    256);
        }
        ImageView iv = new ImageView(this);
        if (bmp != null) {
            iv.setImageBitmap(bmp);
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        }
        return iv;
    }

    /** Top bar: the wordmark, the player chip (v0.11 — the
     *  wizard's offline profile, avatar + name), a session
     *  timer counting up while this console is open, a live
     *  clock and the battery % — refreshed while the Lobby
     *  is on screen and stopped when it leaves. */
    private View lobbyTopBar(final View page) {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.addView(header("Gx Galaxy"));

        // Player chip: avatar + name, once a profile exists.
        GxStore store = GxStore.of(this);
        String playerName = store.playerName();
        if (!playerName.isEmpty()) {
            LinearLayout chip = new LinearLayout(this);
            chip.setOrientation(LinearLayout.HORIZONTAL);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackgroundResource(R.drawable.chip_bg);
            chip.setPadding(dp(4), dp(3), dp(10), dp(3));
            chip.addView(playerAvatarView(26),
                    new LinearLayout.LayoutParams(dp(26), dp(26)));
            TextView nm = body(playerName, TEXT, 13);
            nm.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            nlp.leftMargin = dp(7);
            chip.addView(nm, nlp);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(12);
            bar.addView(chip, clp);
        }
        View spacer = new View(this);
        bar.addView(spacer, new LinearLayout.LayoutParams(
                0, 1, 1));

        TextView helpBtn = body("Help", CYAN, 14);
        helpBtn.setTypeface(Typeface.DEFAULT_BOLD);
        helpBtn.setPadding(dp(10), dp(8), dp(10), dp(8));
        helpBtn.setOnClickListener(v -> {
            detailPkg = "help";
            openPage(helpPage());
        });
        bar.addView(helpBtn);

        // Session timer: how long this console has been open,
        // ticking once a second while the page is attached.
        final TextView timer = body("00:00", MUTED, 13.5f);
        timer.setTypeface(Typeface.DEFAULT_BOLD);
        bar.addView(timer);
        final long openedAt = System.currentTimeMillis();
        final Runnable[] timerRef = new Runnable[1];
        timerRef[0] = () -> {
            long s = (System.currentTimeMillis() - openedAt) / 1000;
            timer.setText(s >= 3600
                    ? String.format(java.util.Locale.US, "%d:%02d:%02d",
                            s / 3600, (s % 3600) / 60, s % 60)
                    : String.format(java.util.Locale.US, "%02d:%02d",
                            s / 60, s % 60));
            if (page.isAttachedToWindow()) {
                timer.postDelayed(timerRef[0], 1000);
            }
        };
        page.addOnAttachStateChangeListener(
                new View.OnAttachStateChangeListener() {
                    @Override
                    public void onViewAttachedToWindow(View v) {
                        timerRef[0].run();
                    }

                    @Override
                    public void onViewDetachedFromWindow(View v) {
                        timer.removeCallbacks(timerRef[0]);
                    }
                });

        final TextView clock = body("", TEXT, 15);
        clock.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams clockLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        clockLp.leftMargin = dp(12);
        bar.addView(clock, clockLp);
        final TextView batt = body("", MUTED, 13.5f);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.leftMargin = dp(10);
        bar.addView(batt, blp);

        final Runnable[] tickRef = new Runnable[1];
        tickRef[0] = () -> {
            clock.setText(Friendly.formatClock(System.currentTimeMillis()));
            int pct = GameWatcherService.batteryPct(this);
            batt.setText(pct >= 0 ? "Battery " + pct + "%" : "");
            if (page.isAttachedToWindow()) {
                clock.postDelayed(tickRef[0], 20_000);
            }
        };
        page.addOnAttachStateChangeListener(
                new View.OnAttachStateChangeListener() {
                    @Override
                    public void onViewAttachedToWindow(View v) {
                        tickRef[0].run();
                    }

                    @Override
                    public void onViewDetachedFromWindow(View v) {
                        clock.removeCallbacks(tickRef[0]);
                    }
                });
        tickRef[0].run(); // first paint; the loop starts on attach
        return bar;
    }

    private void fillLobby(LinearLayout mainHost, LinearLayout boHost,
                           List<GameData.GameInfo> lib, boolean landscape,
                           long todayMs, boolean usage) {
        if (lib.isEmpty()) {
            BoMascotView bo = new BoMascotView(this);
            bo.setMood(BoMascotView.Mood.IDLE);
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    dp(90), dp(90));
            blp.gravity = Gravity.CENTER_HORIZONTAL;
            blp.topMargin = dp(18);
            boHost.addView(bo, blp);
            TextView empty = body("No games yet.", MUTED, 13.5f);
            empty.setGravity(Gravity.CENTER);
            boHost.addView(empty);
            boHost.addView(primaryButton("Add a game",
                    v -> openAppPicker()));
            return;
        }

        GxStore store = GxStore.of(this);
        // First ever visit: feature the most recently played
        // game, as the old Lobby did.
        if (GameStore.selectedGame(store) == null) {
            GameData.GameInfo recent = lib.get(0);
            for (GameData.GameInfo g : lib) {
                if (g.lastUsedMs > recent.lastUsedMs) recent = g;
            }
            GameStore.setSelectedGame(store, recent.pkg); GxTileService.refresh(this);
        }
        List<String> pkgs = new ArrayList<>();
        for (GameData.GameInfo g : lib) pkgs.add(g.pkg);
        String selPkg = GameStore.resolveSelectedGame(store, pkgs);
        GameData.GameInfo sel = lib.get(0);
        for (GameData.GameInfo g : lib) {
            if (g.pkg.equals(selPkg)) {
                sel = g;
                break;
            }
        }
        final GameData.GameInfo selected = sel;

        if (landscape
                && store.screenMode() == ScreenModes.CONSOLE) {
            // The console (v0.11): cover rail, the Gx core,
            // the pick in big type, an icon rail — one
            // landscape surface, everything a glance away.
            mainHost.addView(lobbyConsole(lib, selected));
        } else if (landscape) {
            // The RedMagic-style composition sideways: the game
            // rail down the left, the ring and the pick on the
            // right.
            LinearLayout split = new LinearLayout(this);
            split.setOrientation(LinearLayout.HORIZONTAL);
            split.addView(lobbyRailColumn(lib, selected),
                    new LinearLayout.LayoutParams(
                            dp(272), ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout right = new LinearLayout(this);
            right.setOrientation(LinearLayout.VERTICAL);
            right.addView(lobbyRingBlock(selected));
            right.addView(lobbyGauges());
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            rlp.leftMargin = dp(16);
            split.addView(right, rlp);
            mainHost.addView(split);
        } else {
            mainHost.addView(lobbyRingBlock(selected));
            mainHost.addView(lobbyGauges());
            mainHost.addView(sectionTitle("Your games"));
            mainHost.addView(lobbyRailRow(lib, selected));
        }

        TextView stats = body("Playtime today, all games: "
                + (usage ? fmtDuration(todayMs)
                        : "needs usage access — see Setup"), MUTED, 12.5f);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(10);
        mainHost.addView(stats, slp);
    }

    /** The reactor ring with the selected game's icon in the
     *  centre, its name in big type, its real stats, and the
     *  big BOOST & PLAY button. */
    private View lobbyRingBlock(final GameData.GameInfo sel) {
        LinearLayout block = new LinearLayout(this);
        block.setOrientation(LinearLayout.VERTICAL);
        block.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = dp(8);
        block.setLayoutParams(blp);

        FrameLayout ringFrame = new FrameLayout(this);
        int ringSize = dp(236);
        ReactorRingView ring = new ReactorRingView(this);
        int accentIdx = GxStore.of(this).lobbyAccent();
        ring.setAccent(LobbyTheme.accent(accentIdx),
                LobbyTheme.secondaryFor(accentIdx));
        ringFrame.addView(ring,
                new FrameLayout.LayoutParams(ringSize, ringSize,
                        Gravity.CENTER));
        Drawable icon = iconOf(sel.pkg);
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            int iconSize = dp(92);
            ringFrame.addView(iv, new FrameLayout.LayoutParams(
                    iconSize, iconSize, Gravity.CENTER));
        }
        block.addView(ringFrame, new LinearLayout.LayoutParams(
                ringSize, ringSize));

        TextView name = body(sel.label, TEXT, 23);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(10);
        block.addView(name, nlp);

        TextView line1 = body("Played today: " + fmtDuration(sel.playTodayMs)
                + " · Last 30 days: " + fmtDuration(sel.playTotalMs),
                MUTED, 12.5f);
        line1.setGravity(Gravity.CENTER);
        block.addView(line1);
        TextView line2 = body("Size: "
                + (sel.sizeBytes > 0
                        ? Friendly.formatBytes(sel.sizeBytes) : "—")
                + (sel.lastUsedMs > 0
                        ? " · Last played: " + Friendly.formatWhen(sel.lastUsedMs)
                        : ""), MUTED, 12.5f);
        line2.setGravity(Gravity.CENTER);
        block.addView(line2);

        Button boost = primaryButton("BOOST & PLAY",
                v -> boostAndPlay(sel.pkg));
        tourBoostView = boost;
        // The lobby accent re-tints BOOST & PLAY too (the
        // button everywhere else keeps btn_primary).
        int accIdx = GxStore.of(this).lobbyAccent();
        android.graphics.drawable.GradientDrawable boostBg =
                new android.graphics.drawable.GradientDrawable(
                        android.graphics.drawable.GradientDrawable
                                .Orientation.LEFT_RIGHT,
                        new int[]{LobbyTheme.accent(accIdx),
                                LobbyTheme.secondaryFor(accIdx)});
        boostBg.setCornerRadius(dp(20));
        boost.setBackground(boostBg);
        block.addView(boost);

        // Per-game cover (v0.7): the picked picture backs the
        // whole hero, dimmed under a scrim so the ring, the
        // name and the figures stay readable over any photo.
        android.graphics.Bitmap cover =
                coverBitmap(coverPathOf(sel.pkg));
        if (cover == null) return block;
        FrameLayout hero = new FrameLayout(this);
        hero.setLayoutParams(block.getLayoutParams());
        ImageView bgImg = new ImageView(this);
        bgImg.setImageBitmap(cover);
        bgImg.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.addView(bgImg, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        View scrim = new View(this);
        scrim.setBackgroundColor(0x9905060F);
        hero.addView(scrim, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        block.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        hero.addView(block);
        return hero;
    }

    /**
     * The console Lobby (v0.11): the flagship landscape
     * surface. Left: the games as a cover-art rail. Centre:
     * the Gx core — the reactor ring with its crystal — with
     * the HUD gauges as readouts underneath. Right of it:
     * the selected game's cover large, its name in big
     * italic type, and the blade BOOST &amp; PLAY. Far right:
     * a slim icon rail to Games, Character, Career and
     * Settings. Every control the classic Lobby has is here;
     * only the arrangement is new.
     */
    private View lobbyConsole(List<GameData.GameInfo> lib,
                              final GameData.GameInfo sel) {
        GxStore store = GxStore.of(this);
        int accentIdx = store.lobbyAccent();
        int accent = LobbyTheme.accent(accentIdx);
        int secondary = LobbyTheme.secondaryFor(accentIdx);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rootLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rootLp.topMargin = dp(6);
        root.setLayoutParams(rootLp);

        // --- Left: the cover-art rail -------------------------
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        TextView railTitle = body("YOUR GAMES", MUTED, 10.5f);
        railTitle.setTypeface(Typeface.DEFAULT_BOLD);
        rail.addView(railTitle);
        for (final GameData.GameInfo g : lib) {
            boolean isSel = g.pkg.equals(sel.pkg);
            LinearLayout tile = new LinearLayout(this);
            tile.setOrientation(LinearLayout.VERTICAL);
            tile.setPadding(dp(5), dp(5), dp(5), dp(5));
            if (isSel) tile.setBackgroundResource(R.drawable.card_glow);
            Bitmap tileCover = coverBitmap(coverPathOf(g.pkg));
            Drawable icon = iconOf(g.pkg);
            if (tileCover != null) {
                ImageView cv = new ImageView(this);
                cv.setImageBitmap(tileCover);
                cv.setScaleType(ImageView.ScaleType.CENTER_CROP);
                tile.addView(cv, new LinearLayout.LayoutParams(
                        dp(86), dp(50)));
            } else if (icon != null) {
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(icon);
                LinearLayout.LayoutParams ilp =
                        new LinearLayout.LayoutParams(dp(44), dp(44));
                ilp.gravity = Gravity.CENTER_HORIZONTAL;
                tile.addView(iv, ilp);
            }
            TextView nm = body(g.label, isSel ? TEXT : MUTED, 10f);
            nm.setMaxLines(1);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setGravity(Gravity.CENTER);
            tile.addView(nm);
            tile.setOnClickListener(v -> {
                GameStore.setSelectedGame(GxStore.of(this), g.pkg); GxTileService.refresh(this);
                showTab(0);
            });
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.topMargin = dp(6);
            rail.addView(tile, tlp);
        }
        root.addView(rail, new LinearLayout.LayoutParams(
                dp(100), ViewGroup.LayoutParams.WRAP_CONTENT));
        tourRailView = rail;

        // --- Centre: the Gx core + HUD readouts ---------------
        LinearLayout centre = new LinearLayout(this);
        centre.setOrientation(LinearLayout.VERTICAL);
        centre.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout coreFrame = new FrameLayout(this);
        int coreSize = dp(252);
        GxCoreView core = new GxCoreView(this);
        core.setAccent(accent, secondary);
        coreFrame.addView(core, new FrameLayout.LayoutParams(
                coreSize, coreSize, Gravity.CENTER));
        Drawable selIcon = iconOf(sel.pkg);
        if (selIcon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(selIcon);
            int iconSize = dp(54);
            FrameLayout.LayoutParams ilp = new FrameLayout.LayoutParams(
                    iconSize, iconSize, Gravity.CENTER);
            // The crystal owns the centre; the game's icon
            // sits low in the ring, under the gem.
            ilp.topMargin = dp(118);
            coreFrame.addView(iv, ilp);
        }
        centre.addView(coreFrame, new LinearLayout.LayoutParams(
                coreSize, coreSize));
        centre.addView(lobbyGauges());
        LinearLayout.LayoutParams centreLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        centreLp.leftMargin = dp(14);
        root.addView(centre, centreLp);

        // --- The pick: cover, big italic name, blade ----------
        LinearLayout pick = new LinearLayout(this);
        pick.setOrientation(LinearLayout.VERTICAL);
        Bitmap cover = coverBitmap(coverPathOf(sel.pkg));
        if (cover != null) {
            ImageView cv = new ImageView(this);
            cv.setImageBitmap(cover);
            cv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams cvlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(118));
            pick.addView(cv, cvlp);
        }
        TextView name = body(sel.label, TEXT, 30);
        name.setTypeface(Typeface.create(
                Typeface.DEFAULT_BOLD, Typeface.BOLD | Typeface.ITALIC));
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(8);
        pick.addView(name, nlp);
        pick.addView(body("Played today: " + fmtDuration(sel.playTodayMs)
                + " · Last 30 days: " + fmtDuration(sel.playTotalMs),
                MUTED, 12.5f));
        pick.addView(body("Size: "
                + (sel.sizeBytes > 0
                        ? Friendly.formatBytes(sel.sizeBytes) : "—")
                + (sel.lastUsedMs > 0
                        ? " · Last played: "
                                + Friendly.formatWhen(sel.lastUsedMs)
                        : ""), MUTED, 12.5f));

        Button boost = new Button(this);
        boost.setText("BOOST & PLAY");
        boost.setTextColor(0xFFFFFFFF);
        boost.setTextSize(17);
        boost.setTypeface(Typeface.DEFAULT_BOLD);
        boost.setAllCaps(false);
        boost.setBackground(new BladeDrawable(accent, secondary, secondary));
        boost.setPadding(dp(34), dp(13), dp(34), dp(13));
        boost.setOnClickListener(v -> boostAndPlay(sel.pkg));
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        blp2.topMargin = dp(14);
        pick.addView(boost, blp2);
        tourBoostView = boost;

        LinearLayout.LayoutParams pickLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        pickLp.leftMargin = dp(16);
        root.addView(pick, pickLp);

        // --- Far right: the slim icon rail ---------------------
        LinearLayout icons = new LinearLayout(this);
        icons.setOrientation(LinearLayout.VERTICAL);
        icons.setGravity(Gravity.CENTER_HORIZONTAL);
        tourCharView = consoleRailButton(icons, null, "Character", v -> {
            detailPkg = "character";
            openPage(characterPage());
        });
        tourCareerView = consoleRailButton(icons,
                R.drawable.ic_gauge, "Career", v -> {
            detailPkg = "career";
            openPage(careerPage());
        });
        consoleRailButton(icons, R.drawable.ic_tab_games, "Games",
                v -> showTab(1));
        tourSettingsView = consoleRailButton(icons,
                R.drawable.ic_tab_settings, "Settings", v -> showTab(2));
        LinearLayout.LayoutParams iconsLp = new LinearLayout.LayoutParams(
                dp(62), ViewGroup.LayoutParams.WRAP_CONTENT);
        iconsLp.leftMargin = dp(12);
        root.addView(icons, iconsLp);
        return root;
    }

    /** One button of the console's slim icon rail: an icon
     *  (or the companion's mini form for Character) over a
     *  tiny label, in a soft card. */
    private View consoleRailButton(LinearLayout host, Integer iconRes,
                                   String label,
                                   View.OnClickListener click) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(4), dp(8), dp(4), dp(7));
        b.setBackgroundResource(R.drawable.card_bg);
        if (iconRes != null) {
            ImageView iv = new ImageView(this);
            iv.setImageResource(iconRes);
            iv.setColorFilter(MUTED);
            b.addView(iv, new LinearLayout.LayoutParams(dp(23), dp(23)));
        } else {
            // Character wears the companion's mini form.
            Bitmap mini = CharacterStore.loadArt(this,
                    CharPack.builtin(), CharPack.FORM_MINI, 128);
            ImageView iv = new ImageView(this);
            if (mini != null) iv.setImageBitmap(mini);
            b.addView(iv, new LinearLayout.LayoutParams(dp(26), dp(26)));
        }
        TextView tv = body(label, MUTED, 9f);
        tv.setGravity(Gravity.CENTER);
        b.addView(tv);
        b.setOnClickListener(click);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(8);
        host.addView(b, lp);
        return b;
    }

    /** The v0.1 gauges, kept: free RAM, battery temperature,
     *  display refresh rate — a compact strip under the ring. */
    private View lobbyGauges() {
        LinearLayout gauges = new LinearLayout(this);
        gauges.setOrientation(LinearLayout.HORIZONTAL);
        gauges.setBackgroundResource(R.drawable.card_bg);
        gauges.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams glp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        glp.topMargin = dp(14);
        gauges.setLayoutParams(glp);
        long free = Boost.freeRam(this);
        long total = Boost.totalRam(this);
        float temp = GameWatcherService.batteryTempC(this);
        android.view.Display disp = getWindowManager().getDefaultDisplay();
        float hz = disp != null ? disp.getRefreshRate() : 60f;
        int accent = LobbyTheme.accent(GxStore.of(this).lobbyAccent());
        gauges.addView(gauge("Free RAM",
                free < 0 ? "—" : Friendly.formatBytes(free)
                        + (total > 0 ? " of " + Friendly.formatBytes(total) : ""),
                accent));
        gauges.addView(gauge("Battery",
                temp < 0 ? "—" : String.format(java.util.Locale.US, "%.0f°C", temp),
                accent));
        gauges.addView(gauge("Display",
                String.format(java.util.Locale.US, "%.0f Hz", hz),
                accent));
        // Whole-device CPU load (v0.7): /proc/stat needs two
        // readings before it can say anything, so the gauge
        // primes now and fills in a beat later — and stays
        // "—" on a phone where the file cannot be read.
        final View cpuGauge = gauge("CPU load", "—", accent);
        gauges.addView(cpuGauge);
        CpuMeter.sample();
        cpuGauge.postDelayed(() -> {
            int cpu = CpuMeter.sample();
            if (cpu >= 0) setGaugeValue(cpuGauge, cpu + "%");
        }, 700);
        return gauges;
    }

    /** Replace a gauge's value text (its first child). */
    private void setGaugeValue(View gaugeView, String value) {
        if (gaugeView instanceof LinearLayout) {
            View first = ((LinearLayout) gaugeView).getChildAt(0);
            if (first instanceof TextView) {
                ((TextView) first).setText(value);
            }
        }
    }

    /** Portrait rail: the library as a horizontal row of
     *  tiles under the ring. Tapping one puts it in the ring. */
    private View lobbyRailRow(List<GameData.GameInfo> lib,
                              GameData.GameInfo selected) {
        android.widget.HorizontalScrollView hsv =
                new android.widget.HorizontalScrollView(this);
        hsv.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        for (GameData.GameInfo g : lib) {
            row.addView(railTile(g, g.pkg.equals(selected.pkg)));
        }
        hsv.addView(row);
        tourRailView = hsv;
        return hsv;
    }

    private View railTile(final GameData.GameInfo g, boolean isSel) {
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER_HORIZONTAL);
        tile.setPadding(dp(10), dp(10), dp(10), dp(8));
        if (isSel) tile.setBackgroundResource(R.drawable.card_glow);
        Drawable icon = iconOf(g.pkg);
        android.graphics.Bitmap tileCover =
                coverBitmap(coverPathOf(g.pkg));
        if (tileCover != null) {
            // The game's cover stands in for its icon in the
            // rail too (v0.7).
            ImageView cv = new ImageView(this);
            cv.setImageBitmap(tileCover);
            cv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            tile.addView(cv, new LinearLayout.LayoutParams(dp(84), dp(52)));
        } else if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            tile.addView(iv, new LinearLayout.LayoutParams(dp(52), dp(52)));
        }
        TextView name = body(g.label, isSel ? TEXT : MUTED, 11.5f);
        name.setMaxLines(1);
        name.setEllipsize(android.text.TextUtils.TruncateAt.END);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                dp(84), ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(6);
        tile.addView(name, nlp);
        TextView line = body(g.playTodayMs > 0
                ? fmtDuration(g.playTodayMs) + " today" : "—", MUTED, 10f);
        line.setGravity(Gravity.CENTER);
        tile.addView(line);
        tile.setOnClickListener(v -> {
            GameStore.setSelectedGame(GxStore.of(this), g.pkg); GxTileService.refresh(this);
            showTab(0);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(8);
        tile.setLayoutParams(lp);
        return tile;
    }

    /** Landscape rail: the library as a column of rows down
     *  the left side, each with its real playtime / size. */
    private View lobbyRailColumn(List<GameData.GameInfo> lib,
                                 GameData.GameInfo selected) {
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        tourRailView = rail;
        rail.addView(sectionTitle("Your games"));
        for (GameData.GameInfo g : lib) {
            rail.addView(railRow(g, g.pkg.equals(selected.pkg)));
        }
        return rail;
    }

    private View railRow(final GameData.GameInfo g, boolean isSel) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(9), dp(10), dp(9));
        row.setBackgroundResource(isSel
                ? R.drawable.card_glow : R.drawable.card_bg);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(6);
        row.setLayoutParams(rlp);
        Drawable icon = iconOf(g.pkg);
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            row.addView(iv, new LinearLayout.LayoutParams(dp(36), dp(36)));
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = body(g.label, isSel ? TEXT : MUTED, 14);
        if (isSel) name.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(name);
        texts.addView(body(fmtDuration(g.playTodayMs) + " today · "
                + (g.sizeBytes > 0
                        ? Friendly.formatBytes(g.sizeBytes) : "—"),
                MUTED, 11.5f));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tlp.leftMargin = dp(10);
        row.addView(texts, tlp);
        row.setOnClickListener(v -> {
            GameStore.setSelectedGame(GxStore.of(this), g.pkg); GxTileService.refresh(this);
            showTab(0);
        });
        return row;
    }

    private View gauge(String label, String value) {
        return gauge(label, value, CYAN);
    }

    private View gauge(String label, String value, int valueColor) {
        LinearLayout g = new LinearLayout(this);
        g.setOrientation(LinearLayout.VERTICAL);
        g.setGravity(Gravity.CENTER);
        TextView v = body(value, valueColor, 15);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER);
        g.addView(v);
        TextView l = body(label, MUTED, 10.5f);
        l.setGravity(Gravity.CENTER);
        g.addView(l);
        g.setLayoutParams(new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        return g;
    }

    /**
     * Starts the watcher, guarded end to end: the crash-loop
     * marker goes down first (synchronously — see
     * WatcherGuard), and if the platform refuses the start,
     * the watcher is switched off with a plain message
     * instead of taking the app down.
     */
    private void startWatcher() {
        GxStore store = GxStore.of(this);
        WatcherGuard.markStarting(store);
        try {
            Intent i = new Intent(this, GameWatcherService.class);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
        } catch (Throwable refused) {
            WatcherGuard.markRunning(store);
            store.setWatcherOn(false);
            toast("The game watcher could not start on this phone, "
                    + "so it was switched off.");
            if (detailPkg == null) showTab(currentTab);
        }
    }

    private void stopWatcher() {
        // A deliberate stop is not a crashed start.
        WatcherGuard.markRunning(GxStore.of(this));
        stopService(new Intent(this, GameWatcherService.class));
    }

    /** The watcher switch card, shared by the Lobby and
     *  Settings so the two can never drift apart. */
    private LinearLayout watcherCard() {
        LinearLayout c = card();
        c.addView(switchRow("Watch for games",
                "When a library game opens, its profile applies itself and the game bar appears. Needs usage access + draw over apps.",
                GxStore.of(this).watcherOn(),
                on -> {
                    GxStore.of(this).setWatcherOn(on);
                    if (on) startWatcher();
                    else stopWatcher();
                }));
        String note = watcherStateNote();
        if (note != null) c.addView(body(note, MUTED, 12));
        return c;
    }

    /** A plain line under the watcher switch when the watcher
     *  is on but cannot do its job right now. */
    private String watcherStateNote() {
        if (!GxStore.of(this).watcherOn()) return null;
        if (!GameData.hasUsageAccess(this)) {
            return "On, but usage access is off — the watcher cannot "
                    + "see games yet. Turn it on in Setup — permissions.";
        }
        if (GameWatcherService.STATE_PAUSED.equals(GameWatcherService.state())) {
            return "The watcher hit a problem and paused itself. "
                    + "Turn it off and on to try again.";
        }
        return null;
    }

    /**
     * The Start gate (v0.7): what this game still needs before
     * a boost can do its whole job — each line names the
     * permission and what it unlocks. Empty = all green.
     * Do Not Disturb access only gates a game whose Game
     * Focus is on (it is Focus that moves the DND filter);
     * a live shell helper is an advisory note in the dialog,
     * never a blocker — the boost has a full no root tier.
     */
    private List<String> gateMissing(String pkg) {
        List<String> missing = new ArrayList<>();
        if (!Settings.canDrawOverlays(this)) {
            missing.add("Draw over other apps — the game bar "
                    + "itself: without it there is no bar, no "
                    + "chips, no tools over the game.");
        }
        if (!GameData.hasUsageAccess(this)) {
            missing.add("Usage access — the watcher that "
                    + "applies this game's profile when it opens "
                    + "and logs the session (with its FPS "
                    + "results) when it closes.");
        }
        GameStore.Profile profile;
        try {
            profile = GameStore.loadProfile(GxStore.of(this), pkg);
        } catch (Throwable bad) {
            profile = new GameStore.Profile();
        }
        if (profile.gameFocus
                && !GameWatcherService.dndAccessGranted(this)) {
            missing.add("Do Not Disturb access — this game's "
                    + "Game Focus is on, and Focus is what "
                    + "silences the phone while you play.");
        }
        return missing;
    }

    /** Boost, apply the profile, launch, overlay — the Lobby's
     *  one big button, also used by the Games tab. */
    void boostAndPlay(final String pkg) {
        List<String> missing = gateMissing(pkg);
        if (!missing.isEmpty()) {
            // The Start gate: Play blocks until the list is
            // green. The boost waits in pendingGatePkg, and
            // onResume starts it by itself the moment the
            // user comes back with everything granted.
            pendingGatePkg = pkg;
            StringBuilder msg = new StringBuilder();
            msg.append("Before ").append(GameData.labelOf(this, pkg))
                    .append(" can start with everything working, "
                            + "it still needs:\n");
            for (String line : missing) {
                msg.append("\n• ").append(line);
            }
            if (!PrivCaps.shellLive(PrivAccess.liveTier(this))) {
                msg.append("\n\nNote: no shell helper (Shizuku "
                        + "or Root) is live. That is fine — the "
                        + "boost still works; the helper only "
                        + "adds true FPS readings and the deep "
                        + "tools. Set one up in Access mode "
                        + "whenever you like.");
            }
            msg.append("\n\nFinish these in Setup, come back, "
                    + "and the boost starts by itself.");
            cardBuilder()
                    .setTitle("Before you play")
                    .setMessage(msg.toString())
                    .setPositiveButton("Open Setup", (d, w) -> {
                        detailPkg = "setup";
                        openPage(setupPage());
                    })
                    .setNegativeButton("Not now", (d, w) ->
                            pendingGatePkg = null)
                    .show();
            return;
        }
        // The gate is green: the launch theatre (v0.11)
        // takes the screen and runs the boost as a console
        // launch sequence — the old pair of dialogs is gone.
        runLaunchTheatre(pkg);
    }

    /**
     * The console launch theatre (v0.11): BOOST &amp; PLAY
     * becomes a full-screen landscape sequence — the Gx core
     * on its ring, a percentage that tracks the REAL boost
     * steps, and one line per step as it truly completes
     * (the script is {@link LaunchSteps}, built from the
     * boost's measured outcomes). It finishes on the result
     * line — the freed figure the boost measured — and then
     * the game opens. A tap skips the wait; Battery saving
     * shortens the whole show.
     */
    private void runLaunchTheatre(final String pkg) {
        if (theatreRunning) return;
        theatreRunning = true;
        final GxStore store = GxStore.of(this);
        final GameStore.Profile prof;
        try {
            prof = GameStore.loadProfile(store, pkg);
        } catch (Throwable bad) {
            CrashLog.recordCaught(this, "theatre profile load", bad);
            theatreRunning = false;
            launchGame(pkg);
            return;
        }
        final String modeName = GameStore.perfModeName(prof.perfMode);
        final boolean helperLive =
                PrivCaps.shellLive(PrivAccess.liveTier(this));
        final int hzPick = parseIntSafe(store.get("hz_" + pkg));
        final boolean batterySaving =
                prof.perfMode == GameStore.PERF_BATTERY_SAVING;
        // The script's size is known up front (the clean-up
        // step exists in every variant), so the percentage
        // can track completed steps honestly from the start.
        final int totalSteps = LaunchSteps.build(modeName,
                prof.preloadOn ? "x" : null, 0, 0,
                prof.gameFocus, hzPick, helperLive).size();

        // --- Build the theatre --------------------------------
        final FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(BG);
        root.addView(new StarfieldView(this,
                        LobbyTheme.theme(store.lobbyTheme())),
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout centre = new LinearLayout(this);
        centre.setOrientation(LinearLayout.VERTICAL);
        centre.setGravity(Gravity.CENTER_HORIZONTAL);
        FrameLayout coreFrame = new FrameLayout(this);
        int coreSize = dp(168);
        GxCoreView core = new GxCoreView(this);
        int accentIdx = store.lobbyAccent();
        core.setAccent(LobbyTheme.accent(accentIdx),
                LobbyTheme.secondaryFor(accentIdx));
        coreFrame.addView(core, new FrameLayout.LayoutParams(
                coreSize, coreSize, Gravity.CENTER));
        final TextView pct = body("0%", TEXT, 30);
        pct.setTypeface(Typeface.DEFAULT_BOLD);
        pct.setGravity(Gravity.CENTER);
        coreFrame.addView(pct, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        centre.addView(coreFrame, new LinearLayout.LayoutParams(
                coreSize, coreSize));
        TextView word = body("GX GALAXY", MUTED, 12);
        word.setTypeface(Typeface.DEFAULT_BOLD);
        word.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams wordLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        wordLp.topMargin = dp(8);
        centre.addView(word, wordLp);
        final LinearLayout stepsCol = new LinearLayout(this);
        stepsCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams stepsLp = new LinearLayout.LayoutParams(
                dp(340), ViewGroup.LayoutParams.WRAP_CONTENT);
        stepsLp.topMargin = dp(16);
        centre.addView(stepsCol, stepsLp);
        final TextView result = body("", CYAN, 14.5f);
        result.setTypeface(Typeface.DEFAULT_BOLD);
        result.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams resLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        resLp.topMargin = dp(14);
        centre.addView(result, resLp);
        FrameLayout.LayoutParams centreLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        centreLp.gravity = Gravity.CENTER;
        root.addView(centre, centreLp);
        TextView hint = body("Tap to skip", MUTED, 11);
        FrameLayout.LayoutParams hintLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hintLp.bottomMargin = dp(18);
        root.addView(hint, hintLp);

        final ViewGroup decor =
                (ViewGroup) getWindow().getDecorView();
        decor.addView(root, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        UiAnim.fadeIn(root);

        // --- Run the sequence ---------------------------------
        final int[] shownPct = {0};
        final int[] targetPct = {0};
        final int[] doneCount = {0};
        final boolean[] finished = {false};
        final boolean[] skipped = {false};
        final boolean[] ended = {false};
        final Runnable[] ticker = new Runnable[1];
        final Runnable endTheatre = () -> {
            if (ended[0]) return;
            ended[0] = true;
            ui.removeCallbacks(ticker[0]);
            decor.removeView(root);
            theatreRunning = false;
            theatreLaunch = true;
            launchGame(pkg);
        };
        ticker[0] = () -> {
            if (ended[0]) return;
            if (shownPct[0] < targetPct[0]) {
                int step = Math.max(1,
                        (targetPct[0] - shownPct[0]) / 5);
                shownPct[0] = Math.min(targetPct[0],
                        shownPct[0] + step);
                pct.setText(shownPct[0] + "%");
            }
            if (finished[0] && shownPct[0] >= 100) {
                // The hold: a breath on the result line, then
                // the game. A tap has already zeroed it.
                ui.postDelayed(endTheatre,
                        skipped[0] ? 0 : (batterySaving ? 200 : 650));
                return;
            }
            ui.postDelayed(ticker[0], 16);
        };
        root.setOnClickListener(v -> {
            skipped[0] = true;
            if (finished[0]) {
                ui.removeCallbacks(ticker[0]);
                endTheatre.run();
            }
        });
        final java.util.function.Consumer<LaunchSteps.Step> completeStep =
                step -> {
                    LinearLayout row = new LinearLayout(this);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    TextView tick = body("▸", CYAN, 14);
                    row.addView(tick);
                    LinearLayout texts = new LinearLayout(this);
                    texts.setOrientation(LinearLayout.VERTICAL);
                    texts.addView(body(step.title, TEXT, 14));
                    if (!step.detail.isEmpty()) {
                        texts.addView(body(step.detail, MUTED, 11.5f));
                    }
                    LinearLayout.LayoutParams tlp =
                            new LinearLayout.LayoutParams(
                                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
                    tlp.leftMargin = dp(8);
                    row.addView(texts, tlp);
                    LinearLayout.LayoutParams rlp =
                            new LinearLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.WRAP_CONTENT);
                    rlp.topMargin = dp(5);
                    stepsCol.addView(row, rlp);
                    UiAnim.fadeIn(row);
                    doneCount[0]++;
                    targetPct[0] = LaunchSteps.percent(
                            doneCount[0], totalSteps);
                };

        ui.post(ticker[0]);
        // Step one is true the moment the theatre opens: the
        // profile (and its mode) is already loaded.
        completeStep.accept(new LaunchSteps.Step(
                modeName + " mode on", "the profile for this game"));

        new Thread(() -> {
            // Preload (v0.9): when this game opted in, the
            // helper warms it up BEFORE the boost measures.
            String preloadLine = null;
            if (prof.preloadOn) {
                try {
                    preloadLine = runPreload(pkg);
                    GxStore.of(this).put(
                            "preload_result_" + pkg, preloadLine);
                } catch (Throwable bad) {
                    CrashLog.recordCaught(this, "preload", bad);
                }
                final String pl = preloadLine;
                if (pl != null) {
                    ui.post(() -> completeStep.accept(
                            new LaunchSteps.Step("Game warmed up", pl)));
                }
            }
            Boost.Result r = null;
            if (!prof.boostOnLaunch) {
                // Profile says no boost for this game: launch
                // straight away, everything else still applies.
                ui.post(() -> {
                    result.setText("Boost off for this game — "
                            + "launching");
                    targetPct[0] = 100;
                    finished[0] = true;
                });
                return;
            }
            try {
                r = Boost.run(this, pkg);
            } catch (Throwable bad) {
                CrashLog.recordCaught(this, "boost", bad);
            }
            final Boost.Result done = r;
            final String preloadDone = preloadLine;
            ui.post(() -> {
                if (done == null) {
                    ui.removeCallbacks(ticker[0]);
                    decor.removeView(root);
                    theatreRunning = false;
                    toast("The boost could not run this time — "
                            + "the game can still be played.");
                    return;
                }
                // The real script, from the real outcomes —
                // its remaining steps land in order, a beat
                // apart, and the result line closes the show.
                List<LaunchSteps.Step> script = LaunchSteps.build(
                        modeName, preloadDone,
                        done.forceStopped, done.killRequested,
                        prof.gameFocus, hzPick, helperLive);
                int already = doneCount[0];
                for (int i = already; i < script.size(); i++) {
                    final LaunchSteps.Step s = script.get(i);
                    ui.postDelayed(() -> completeStep.accept(s),
                            (long) (i - already) * 140);
                }
                ui.postDelayed(() -> {
                    long freed = done.freeAfter - done.freeBefore;
                    result.setText(LaunchSteps.resultLine(freed));
                    UiAnim.fadeIn(result);
                    // The show is complete whatever the step
                    // count made of itself (a preload that
                    // failed silently drops its step) — the
                    // percentage lands on 100 with the result.
                    targetPct[0] = 100;
                    finished[0] = true;
                }, (long) (script.size() - already) * 140 + 120);
            });
        }).start();
    }

    /**
     * Preload (v0.9): the two helper actions, each reported
     * as it actually ended — the dexopt compile's own
     * verdict and the page-cache warm read's exit. No live
     * helper, or a step the helper refused, is a plain line
     * saying so; nothing is dressed up. Background thread
     * only (helper round-trips).
     */
    private String runPreload(String pkg) {
        if (!PrivCaps.shellLive(PrivAccess.liveTier(this))) {
            return "skipped — no shell helper is live, and "
                    + "preload needs one.";
        }
        StringBuilder sb = new StringBuilder();
        try {
            PrivBackend b = PrivAccess.backend(this);
            ShellProtocol.Result compile = b.exec(
                    PrivCommands.compileSpeedProfile(pkg));
            sb.append(compile != null && compile.exitCode == 0
                    ? "code pre-compiled (dexopt)"
                    : "dexopt refused by the helper");
            String sourceDir = null;
            try {
                sourceDir = getPackageManager()
                        .getApplicationInfo(pkg, 0).sourceDir;
            } catch (Throwable ignored) {
            }
            String warm = PrivCommands.warmApkCache(sourceDir);
            if (warm == null) {
                sb.append("; APK path not usable for the "
                        + "cache warm-up");
            } else {
                ShellProtocol.Result read = b.exec(warm);
                sb.append(read != null && read.exitCode == 0
                        ? "; APK warmed in the page cache"
                        : "; the cache warm-up read failed");
            }
        } catch (Throwable failed) {
            PrivAccess.invalidate();
            return "the shell helper stopped answering — "
                    + "nothing was preloaded.";
        }
        return sb.toString();
    }

    void launchGame(String pkg) {
        // Daily limit first.
        GxStore store = GxStore.of(this);
        GameStore.Profile profile;
        try {
            profile = GameStore.loadProfile(store, pkg);
        } catch (Throwable bad) {
            CrashLog.recordCaught(this, "launch profile load", bad);
            profile = new GameStore.Profile();
        }
        if (profile.dailyLimitMinutes > 0) {
            long mineMs = 0;
            for (GameStore.Session s : GameStore.loadSessions(store)) {
                if (s.pkg.equals(pkg) && s.startMs >= GameData.dayStartMs()) {
                    mineMs += GameStore.durationMs(s);
                }
            }
            if (mineMs >= profile.dailyLimitMinutes * 60_000L) {
                Intent i = new Intent(this, LimitActivity.class);
                i.putExtra(LimitActivity.EXTRA_PKG, pkg);
                startActivity(i);
                return;
            }
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null) {
            toast("That game cannot be opened.");
            return;
        }
        if (!profile.overlayOnLaunch) {
            // Profile says no game bar for this game.
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
            } catch (Throwable refused) {
                toast("That game could not be opened — it may have "
                        + "been uninstalled or disabled.");
            }
            return;
        }
        // Overlay now; the watcher (if on) keeps it in step.
        // A refused service start must not stop the game from
        // launching — the bar degrades, the game opens.
        Intent ov = new Intent(this, OverlayService.class);
        ov.setAction(OverlayService.ACTION_SHOW);
        ov.putExtra(OverlayService.EXTRA_PKG, pkg);
        if (theatreLaunch) {
            // The theatre was this session's welcome; the
            // overlay's own launch animation stands down.
            ov.putExtra(OverlayService.EXTRA_FROM_THEATRE, true);
            theatreLaunch = false;
        }
        try {
            startService(ov);
        } catch (Throwable refused) {
            CrashLog.recordCaught(this, "launch overlay start", refused);
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(launch);
        } catch (Throwable refused) {
            toast("That game could not be opened — it may have "
                    + "been uninstalled or disabled.");
        }
    }

    // ---------------------------------------------------------------
    // GAMES

    private View gamesPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(header("Games"));
        col.addView(sub("Tap Play, or tap a game for settings."));

        EditText search = new EditText(this);
        gamesSearchField = search;
        search.setHint("Search games");
        search.setTextColor(TEXT);
        search.setHintTextColor(MUTED);
        search.setSingleLine(true);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = dp(8);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_VERTICAL);
        tools.addView(search, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView addBtn = body("Add a game", CYAN, 14);
        addBtn.setTypeface(Typeface.DEFAULT_BOLD);
        addBtn.setPadding(dp(12), dp(10), dp(2), dp(10));
        addBtn.setOnClickListener(v -> openAppPicker());
        tools.addView(addBtn);
        col.addView(tools, slp);

        LinearLayout listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        col.addView(listHost);
        listHost.addView(body("Loading your games\u2026", MUTED, 13));

        final List<GameData.GameInfo> all = new ArrayList<>();
        final boolean[] loaded = {false};
        Runnable render = () -> {
            listHost.removeAllViews();
            String q = search.getText().toString().toLowerCase().trim();
            for (GameData.GameInfo g : all) {
                if (!q.isEmpty() && !g.label.toLowerCase().contains(q)) continue;
                listHost.addView(gameRow(g));
            }
            if (listHost.getChildCount() == 0 && loaded[0]) {
                boolean searching = !q.isEmpty();
                int action = StartGuide.gamesEmptyAction(
                        all.isEmpty(), searching);
                LinearLayout empty = card();
                TextView t = body(searching
                        ? "No game matches \u201C" + q + "\u201D."
                        : "No games yet.", TEXT, 15);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                empty.addView(t);
                empty.addView(body(searching
                        ? "Check the spelling, or clear the search "
                                + "to see every game again."
                        : "Android lists some games on its own. "
                                + "Add any other app as a game here.",
                        MUTED, 12.5f));
                empty.addView(primaryButton(
                        StartGuide.gamesEmptyLabel(action), v -> {
                    if (action == StartGuide.CLEAR_SEARCH) {
                        search.setText("");
                    } else {
                        openAppPicker();
                    }
                }));
                listHost.addView(empty);
            }
        };
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
                render.run();
            }

            @Override
            public void afterTextChanged(android.text.Editable s) {
            }
        });
        new Thread(() -> {
            List<GameData.GameInfo> lib = GameData.library(this);
            ui.post(() -> {
                all.clear();
                all.addAll(lib);
                loaded[0] = true;
                render.run();
            });
        }).start();
        return page;
    }

    private View gameRow(GameData.GameInfo g) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.card_bg);
        row.setPadding(dp(10), dp(7), dp(10), dp(7));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(8);
        row.setLayoutParams(rlp);
        Drawable icon = iconOf(g.pkg);
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            row.addView(iv, new LinearLayout.LayoutParams(dp(42), dp(42)));
        }
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView name = body((g.favorite ? "★ " : "") + g.label, TEXT, 15.5f);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(name);
        texts.addView(body("Today " + fmtDuration(g.playTodayMs)
                + " · 30 days " + fmtDuration(g.playTotalMs), MUTED, 12));
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        tlp.leftMargin = dp(10);
        row.addView(texts, tlp);
        Button play = new Button(this);
        play.setText("Play");
        play.setAllCaps(false);
        play.setOnClickListener(v -> boostAndPlay(g.pkg));
        row.addView(play);
        row.setOnClickListener(v -> openGameDetail(g.pkg));
        row.setOnLongClickListener(v -> {
            cardBuilder()
                    .setTitle(g.label)
                    .setItems(new String[]{
                            g.favorite ? "Remove from favorites" : "Add to favorites",
                            "Hide from library"},
                            (d, which) -> {
                                GxStore store = GxStore.of(this);
                                if (which == 0) {
                                    store.setFavorite(g.pkg, !g.favorite);
                                } else {
                                    store.setHidden(g.pkg, true);
                                    Set<String> manual = store.manualGames();
                                    if (manual.remove(g.pkg)) store.setManualGames(manual);
                                }
                                showTab(1);
                            })
                    .setNegativeButton("Close", null)
                    .show();
            return true;
        });
        return row;
    }

    private void openAppPicker() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Add a game", () -> showTab(1)));
        col.addView(sub("Tap any app to add it as a game. It will appear in Games and the Lobby."));
        LinearLayout listHost = new LinearLayout(this);
        listHost.setOrientation(LinearLayout.VERTICAL);
        col.addView(listHost);
        listHost.addView(body("Loading your apps\u2026", MUTED, 13));
        openPage(page);
        new Thread(() -> {
            List<GameData.GameInfo> apps = GameData.allLaunchableApps(this);
            Set<String> inLib = new HashSet<>();
            for (GameData.GameInfo g : GameData.library(this)) inLib.add(g.pkg);
            ui.post(() -> {
                listHost.removeAllViews();
                int shownApps = 0;
                for (GameData.GameInfo g : apps) {
                    if (inLib.contains(g.pkg)) continue;
                    shownApps++;
                    TextView t = body(g.label, TEXT, 15);
                    t.setPadding(0, dp(10), 0, dp(10));
                    t.setOnClickListener(v -> {
                        GxStore store = GxStore.of(this);
                        Set<String> manual = store.manualGames();
                        manual.add(g.pkg);
                        store.setManualGames(manual);
                        store.setHidden(g.pkg, false);
                        toast(g.label + " added to the library");
                        showTab(1);
                    });
                    listHost.addView(t);
                }
                if (shownApps == 0) {
                    LinearLayout empty = card();
                    TextView t = body("Everything is already added.",
                            TEXT, 15);
                    t.setTypeface(Typeface.DEFAULT_BOLD);
                    empty.addView(t);
                    empty.addView(body("Every app that can be a game "
                            + "is already in your library.",
                            MUTED, 12.5f));
                    empty.addView(primaryButton("Go to Games",
                            v -> showTab(1)));
                    listHost.addView(empty);
                }
            });
        }).start();
    }

    // ---------------------------------------------------------------
    // GAME DETAIL

    private void openGameDetail(final String pkg) {
        detailPkg = pkg;
        final GxStore store = GxStore.of(this);
        final GameStore.Profile profile = GameStore.loadProfile(store, pkg);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        LinearLayout section = col;
        col.addView(backRow(GameData.labelOf(this, pkg), () -> showTab(1)));

        LinearLayout headCard = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        Drawable icon = iconOf(pkg);
        if (icon != null) {
            ImageView iv = new ImageView(this);
            iv.setImageDrawable(icon);
            row.addView(iv, new LinearLayout.LayoutParams(dp(48), dp(48)));
        }
        TextView name = body(GameData.labelOf(this, pkg), TEXT, 18);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.leftMargin = dp(12);
        row.addView(name, nlp);
        headCard.addView(row);
        headCard.addView(primaryButton("BOOST & PLAY", v -> boostAndPlay(pkg)));
        headCard.addView(softButton("Open the game bar here",
                v -> {
                    if (!Settings.canDrawOverlays(this)) {
                        toast("Draw over apps is needed — see Setup.");
                        return;
                    }
                    Intent ov = new Intent(this, OverlayService.class);
                    ov.setAction(OverlayService.ACTION_MANUAL);
                    ov.putExtra(OverlayService.EXTRA_PKG, pkg);
                    startService(ov);
                    toast("The G handle is on your screen edge.");
                }));
        col.addView(headCard);

        // Per-game cover (v0.7): the user's own picture for
        // this game, shown as the Lobby hero's backdrop.
        section = collapsibleSection(col, "Cover", false);
        LinearLayout coverCard = card();
        android.graphics.Bitmap coverBmp =
                coverBitmap(profile.coverPath);
        if (coverBmp != null) {
            ImageView cv = new ImageView(this);
            cv.setImageBitmap(coverBmp);
            cv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            coverCard.addView(cv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(140)));
            coverCard.addView(body("This picture backs the game "
                    + "in the Lobby. Pick another to change the "
                    + "banner band it uses.", MUTED, 11.5f));
        } else {
            coverCard.addView(body("No cover yet — the Lobby "
                    + "shows this game's icon over the plain "
                    + "reactor backdrop. Pick a picture and it "
                    + "becomes the game's banner instead.",
                    MUTED, 12.5f));
        }
        coverCard.addView(softButton("Pick a cover picture",
                v -> pickCover(pkg)));
        if (coverBmp != null) {
            coverCard.addView(softButton("Remove the cover", v -> {
                try {
                    new java.io.File(profile.coverPath).delete();
                } catch (Throwable ignored) {
                }
                profile.coverPath = "";
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            }));
        }
        section.addView(coverCard);

        section = collapsibleSection(col, "Profile — applied automatically", true);
        LinearLayout pc = card();
        pc.addView(body("Saved for this game only, and applied "
                + "every time it launches — from Boost & Play or "
                + "opened directly with the watcher on.", MUTED, 12));
        pc.addView(switchRow("Boost on launch",
                "Boost & Play frees memory before this game "
                        + "opens. Off: it launches straight away; "
                        + "the rest of this profile still applies.",
                profile.boostOnLaunch, on -> {
                    profile.boostOnLaunch = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Game bar on launch",
                "The overlay — bar, chips, crosshair, companion "
                        + "— comes up with this game. Off: none of "
                        + "it appears until you turn this back on.",
                profile.overlayOnLaunch, on -> {
                    profile.overlayOnLaunch = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("FPS overlay",
                "A small frame-rate pill over this game. With "
                        + "Shizuku or Root it shows true game FPS "
                        + "(measured by gfxinfo). Without a helper "
                        + "no app can read another game's FPS, so "
                        + "the pill honestly shows the display's "
                        + "measured cadence, labelled \"not game "
                        + "FPS\".",
                profile.fpsOverlayOn, on -> {
                    profile.fpsOverlayOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Crosshair", "Shown over the game, centred.",
                profile.crosshairOn, on -> {
                    profile.crosshairOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        // Crosshair style
        pc.addView(body("Crosshair style", MUTED, 12));
        LinearLayout styles = new LinearLayout(this);
        styles.setOrientation(LinearLayout.HORIZONTAL);
        String[] styleNames = {"Cross", "Dot", "Circle", "X"};
        for (int i = 0; i < styleNames.length; i++) {
            final int s = i;
            Button b = new Button(this);
            b.setText(styleNames[i]);
            b.setAllCaps(false);
            if (profile.crosshairStyle == i) b.setBackgroundResource(R.drawable.btn_primary);
            else b.setBackgroundResource(R.drawable.btn_soft);
            b.setTextColor(Color.WHITE);
            b.setOnClickListener(v -> {
                profile.crosshairStyle = s;
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            });
            styles.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        pc.addView(styles);
        // Crosshair colour
        pc.addView(body("Crosshair colour", MUTED, 12));
        LinearLayout colors = new LinearLayout(this);
        colors.setOrientation(LinearLayout.HORIZONTAL);
        int[] palette = {0xFF00E5FF, 0xFF8B5CF6, 0xFF34D399, 0xFFF87171,
                0xFFFFFFFF, 0xFFFFD60A};
        for (int c : palette) {
            View sw = new View(this);
            android.graphics.drawable.GradientDrawable g =
                    new android.graphics.drawable.GradientDrawable();
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            g.setColor(c);
            if (profile.crosshairColor == c) {
                g.setStroke(dp(2), Color.WHITE);
            }
            sw.setBackground(g);
            sw.setOnClickListener(v -> {
                profile.crosshairColor = c;
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            });
            LinearLayout.LayoutParams swlp = new LinearLayout.LayoutParams(dp(34), dp(34));
            swlp.rightMargin = dp(8);
            colors.addView(sw, swlp);
        }
        pc.addView(colors);
        pc.addView(seekRow("Crosshair size", 8, 60, profile.crosshairSize,
                val -> {
                    profile.crosshairSize = val;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(seekRow("Centre offset X", -100, 100, profile.crosshairOffsetX,
                val -> {
                    profile.crosshairOffsetX = val;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(seekRow("Centre offset Y", -100, 100, profile.crosshairOffsetY,
                val -> {
                    profile.crosshairOffsetY = val;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Performance chips", "Refresh rate, ping, battery temperature and drain.",
                profile.chipsOn, on -> {
                    profile.chipsOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        // Companion + barrage (v0.8)
        pc.addView(switchRow("Mini companion", "Your character's mini form keeps you company at the screen's edge during this game — drag her where you like, tap her to open the bar. She speaks up on game moments: session start, boost done, low battery, shaky ping. The global switch is on the Character page.",
                profile.companionOn, on -> {
                    profile.companionOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Barrage bubbles", "The companion's lines also drift across the top of the screen as floating bubbles while this game runs. Needs the mini companion on.",
                profile.barrageOn, on -> {
                    profile.barrageOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Game Focus", "Turns on Do Not Disturb and holds notifications while this game is in front, then restores your previous DND state exactly when the session ends. In Performance, Game Focus also runs the force-stop parade.",
                profile.gameFocus, on -> {
                    profile.gameFocus = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        // Wi-Fi low-latency lock (v0.7)
        pc.addView(switchRow("Wi-Fi low-latency lock", "Holds the Wi-Fi radio in its low-latency mode while this game runs — steadier ping on Wi-Fi. It is the public WifiManager lock: the phone and its driver decide what the mode really does, so the line below reports what actually happened last session.",
                profile.wifiLock, on -> {
                    profile.wifiLock = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        String wlState = store.wifiLockState();
        if (!wlState.isEmpty()) {
            pc.addView(body("held".equals(wlState)
                    ? "Last session: the Wi-Fi lock was held."
                    : "Last session: the phone refused the Wi-Fi lock.",
                    MUTED, 11.5f));
        }
        // Thermal Advance (v0.9)
        pc.addView(switchRow("Thermal Advance", "Watches the battery temperature while this game runs. At 42 °C it warns you, at 45 °C it suggests dropping a mode, and at 48 °C it drops Performance or Max+ to Balance by itself — and the session record says it happened. In Max+ the 48 °C cut-off is armed even with this switch off.",
                profile.thermalOn, on -> {
                    profile.thermalOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        // Preload (v0.9)
        pc.addView(switchRow("Preload before launch", "When you Boost & Play this game, the shell helper first pre-compiles the game's code (dexopt) and reads its APK end to end so it sits in the page cache — the game then starts from warm memory. Needs the shell helper; the boost report says exactly what was done.",
                profile.preloadOn, on -> {
                    profile.preloadOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        String preloadResult = store.get("preload_result_" + pkg);
        if (preloadResult != null && !preloadResult.isEmpty()) {
            pc.addView(body("Last preload: " + preloadResult,
                    MUTED, 11.5f));
        }
        // Recorder pro settings (v0.7)
        pc.addView(body("Recording quality", MUTED, 12));
        pc.addView(body("Resolution", MUTED, 11.5f));
        LinearLayout resRow = new LinearLayout(this);
        resRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] resNames = {"Native", "1080p", "720p"};
        for (int i = 0; i < resNames.length; i++) {
            final int pick = i;
            Button b = new Button(this);
            b.setText(resNames[i]);
            b.setAllCaps(false);
            b.setBackgroundResource(profile.recRes == i
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(Color.WHITE);
            b.setOnClickListener(v -> {
                profile.recRes = pick;
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            });
            resRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        pc.addView(resRow);
        pc.addView(body("Frame rate", MUTED, 11.5f));
        LinearLayout fpsRow = new LinearLayout(this);
        fpsRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final int pick : new int[]{30, 60}) {
            Button b = new Button(this);
            b.setText(pick + " fps");
            b.setAllCaps(false);
            b.setBackgroundResource(profile.recFps == pick
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(Color.WHITE);
            b.setOnClickListener(v -> {
                profile.recFps = pick;
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            });
            fpsRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        pc.addView(fpsRow);
        pc.addView(body("Bitrate", MUTED, 11.5f));
        LinearLayout brRow = new LinearLayout(this);
        brRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final int pick : new int[]{4, 8, 16, 32}) {
            Button b = new Button(this);
            b.setText(pick + " Mbps");
            b.setAllCaps(false);
            b.setTextSize(11);
            b.setBackgroundResource(profile.recBitrateMbps == pick
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(Color.WHITE);
            b.setOnClickListener(v -> {
                profile.recBitrateMbps = pick;
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            });
            brRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        pc.addView(brRow);
        pc.addView(body("These apply to screen recordings of "
                + "this game. Native keeps the screen's own size; "
                + "the caps shrink the picture to fit, keeping "
                + "its shape. The capture watermark in Settings "
                + "applies on top, exactly as before.",
                MUTED, 11.5f));
        pc.addView(switchRow("Keep screen awake", null,
                profile.keepAwake, on -> {
                    profile.keepAwake = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Eye-care wash", "A warm tint over the game.",
                profile.eyeCare, on -> {
                    profile.eyeCare = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Mistouch guard", "Touch-swallowing strips on the screen edges.",
                profile.mistouch, on -> {
                    profile.mistouch = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(switchRow("Custom brightness", "Applied to the overlay windows for this game.",
                profile.brightnessMode >= 0, on -> {
                    profile.brightnessMode = on ? 180 : -1;
                    GameStore.saveProfile(store, pkg, profile);
                    openGameDetail(pkg);
                }));
        if (profile.brightnessMode >= 0) {
            pc.addView(seekRow("Brightness", 10, 255, profile.brightnessMode,
                    val -> {
                        profile.brightnessMode = val;
                        GameStore.saveProfile(store, pkg, profile);
                    }));
        }
        // Performance mode
        pc.addView(body("Performance mode", MUTED, 12));
        LinearLayout modes = new LinearLayout(this);
        modes.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < 4; i++) {
            final int m = i;
            Button b = new Button(this);
            b.setText(GameStore.perfModeName(i));
            b.setAllCaps(false);
            b.setTextSize(12);
            b.setBackgroundResource(profile.perfMode == i
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(Color.WHITE);
            b.setOnClickListener(v -> {
                if (m == GameStore.PERF_MAXPLUS
                        && profile.perfMode != GameStore.PERF_MAXPLUS) {
                    // The Max+ gate (v0.9): the heat warning
                    // comes first, every time the tier is
                    // entered from below.
                    cardBuilder()
                            .setTitle("Max+ — the hottest tier")
                            .setMessage("Max+ runs this phone at "
                                    + "its limit: the performance "
                                    + "governor (Root), the panel's "
                                    + "best refresh rate, the Hunt "
                                    + "lens and keep-awake, all at "
                                    + "once. The phone WILL get hot "
                                    + "and the battery will drain "
                                    + "fast.\n\nOne protection cannot "
                                    + "be switched off in Max+: "
                                    + "Thermal Advance watches the "
                                    + "battery temperature, and at "
                                    + "48 °C it drops this game to "
                                    + "Balance by itself. If the "
                                    + "phone feels too hot before "
                                    + "that, stop playing and let "
                                    + "it cool.")
                            .setPositiveButton("I understand — Max+",
                                    (d, w) -> {
                                        profile.perfMode =
                                                GameStore.PERF_MAXPLUS;
                                        profile.gameFocus = true;
                                        GameStore.saveProfile(
                                                store, pkg, profile);
                                        openGameDetail(pkg);
                                    })
                            .setNegativeButton("Cancel", null)
                            .show();
                    return;
                }
                profile.perfMode = m;
                // Game Focus is Performance's default (the
                // user can still switch it off above).
                if (m == GameStore.PERF_PERFORMANCE) profile.gameFocus = true;
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            });
            modes.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        pc.addView(modes);
        pc.addView(body("Battery saving slows the chips and dims the overlay by default. Performance refreshes fastest, keeps the screen awake, turns Game Focus on, and — when a session starts — force-stops background apps (through the shell helper when one is live, else the Accessibility parade; the game, the launcher, the keyboard and your Safe list are never stopped). Max+ (v0.9) goes past Performance — governor, forced refresh and the Hunt lens — behind a heat warning, with Thermal Advance's 48 °C cut-off always armed. Per-game refresh rate and DPI picks live under Root / Shizuku extras below.", MUTED, 11.5f));
        pc.addView(softButton("Edit the parade Safe list", v -> {
            detailPkg = "safe";
            openPage(safeListPage());
        }));
        pc.addView(softButton("App Templates — never-close & close-at-start lists", v -> {
            detailPkg = "templates";
            openPage(templatesPage());
        }));
        // Ping warning (v0.4)
        pc.addView(seekRow("Ping warning (ms)", 0, 250, profile.pingWarnMs,
                val -> {
                    profile.pingWarnMs = val;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        pc.addView(body("When this game's rolling ping stays at or above "
                + "the warning level for about five seconds, the overlay "
                + "shows one small \"Connection unstable\" pill. It never "
                + "spams: one pill per bad spell, and recovering re-arms "
                + "it. 0 turns the warning off.", MUTED, 11.5f));
        // Screen filter (v0.4)
        pc.addView(body("Screen filter", MUTED, 12));
        LinearLayout filterRow = new LinearLayout(this);
        filterRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < ScreenFilters.NAMES.length; i++) {
            final int fm = i;
            Button b = new Button(this);
            b.setText(ScreenFilters.NAMES[i]);
            b.setAllCaps(false);
            b.setTextSize(11);
            b.setBackgroundResource(profile.filterMode == i
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(Color.WHITE);
            b.setOnClickListener(v -> {
                profile.filterMode = fm;
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            });
            filterRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        pc.addView(filterRow);
        if (profile.filterMode != ScreenFilters.NONE) {
            pc.addView(seekRow("Filter intensity", 10, 80,
                    profile.filterIntensity, val -> {
                        profile.filterIntensity = val;
                        GameStore.saveProfile(store, pkg, profile);
                    }));
        }
        pc.addView(body("A filter is a translucent colour wash over the "
                + "game: it tints the picture, but cannot truly re-grade "
                + "or invert it — that needs the game itself. The game "
                + "bar's Filter tile cycles it while playing.",
                MUTED, 11.5f));
        // Range circles (v0.4): status only here — placement
        // happens on the game, from the bar's Range tile.
        int circlesOn = 0;
        for (GameStore.RangeCircle c : profile.rangeCircles) {
            if (c.on) circlesOn++;
        }
        pc.addView(body("Range circles: " + circlesOn + " of 3 on. "
                + "Place and size them over the game from the game bar's "
                + "Range tile.", MUTED, 11.5f));
        section.addView(pc);

        // Screen Preset (v0.9): one named bundle of this
        // game's display picks. Save snapshots the picks as
        // they stand (the refresh / DPI keys below in Root /
        // Shizuku extras, the Hunt preset beside them, and
        // the screen filter above); Apply writes the bundle
        // back through those same keys and fields, so a
        // session applies it as one unit through the
        // existing appliers — nothing new runs at session
        // start.
        section = collapsibleSection(col, "Screen Preset", false);
        LinearLayout spc = card();
        if (profile.presetSet) {
            spc.addView(body("“" + (profile.presetName.isEmpty()
                            ? "My preset" : profile.presetName) + "” — "
                    + "refresh " + (profile.presetHz > 0
                            ? profile.presetHz + " Hz" : "not forced")
                    + " · DPI " + (profile.presetDpi > 0
                            ? Integer.toString(profile.presetDpi) : "default")
                    + " · Hunt " + HuntMode.name(profile.presetHunt)
                    + " · filter " + ScreenFilters.name(profile.presetFilterMode)
                    + " " + profile.presetFilterIntensity + "%",
                    TEXT, 13));
        } else {
            spc.addView(body("No preset saved. Set this game's "
                    + "refresh rate, DPI, Hunt preset and screen "
                    + "filter the way you like them, then save "
                    + "them here as one named bundle — applying "
                    + "it later restores the whole set at once.",
                    MUTED, 12.5f));
        }
        final EditText presetNameEdit = new EditText(this);
        presetNameEdit.setHint("Preset name");
        presetNameEdit.setText(profile.presetName);
        presetNameEdit.setTextColor(TEXT);
        presetNameEdit.setHintTextColor(MUTED);
        presetNameEdit.setSingleLine(true);
        spc.addView(presetNameEdit);
        spc.addView(softButton("Save current setup as the preset", v -> {
            profile.presetHz = store.get("hz_" + pkg) == null ? 0
                    : parseIntSafe(store.get("hz_" + pkg));
            profile.presetDpi = store.get("dpi_" + pkg) == null ? 0
                    : parseIntSafe(store.get("dpi_" + pkg));
            profile.presetHunt = profile.huntPreset;
            profile.presetFilterMode = profile.filterMode;
            profile.presetFilterIntensity = profile.filterIntensity;
            String nm = presetNameEdit.getText().toString().trim();
            profile.presetName = nm.length() > 40
                    ? nm.substring(0, 40) : nm;
            profile.presetSet = true;
            GameStore.saveProfile(store, pkg, profile);
            toast("Preset saved — it holds the picks exactly "
                    + "as they stand now.");
            openGameDetail(pkg);
        }));
        if (profile.presetSet) {
            spc.addView(softButton("Apply the preset", v -> {
                store.put("hz_" + pkg,
                        Integer.toString(profile.presetHz));
                store.put("dpi_" + pkg,
                        Integer.toString(profile.presetDpi));
                profile.huntPreset = profile.presetHunt;
                profile.filterMode = profile.presetFilterMode;
                profile.filterIntensity = profile.presetFilterIntensity;
                GameStore.saveProfile(store, pkg, profile);
                toast("Preset applied — refresh, DPI, Hunt and "
                        + "filter now match the bundle.");
                openGameDetail(pkg);
            }));
            spc.addView(softButton("Clear the preset", v -> {
                profile.presetSet = false;
                profile.presetName = "";
                GameStore.saveProfile(store, pkg, profile);
                openGameDetail(pkg);
            }));
        }
        section.addView(spc);

        section = collapsibleSection(col, "Floating apps allowed on the network guard", false);
        LinearLayout fc = card();
        fc.addView(body(profile.floatingAppsAllowed.isEmpty()
                ? "None yet. When the network guard is on, only this game can use the network — allow a chat app here if you want it to keep working too."
                : profile.floatingAppsAllowed.size() + " app(s) allowed.", MUTED, 12.5f));
        fc.addView(softButton("Choose allowed apps", v -> chooseAllowedApps(pkg, profile)));
        section.addView(fc);

        section = collapsibleSection(col, "Daily playtime limit", false);
        LinearLayout lc = card();
        EditText limitEdit = new EditText(this);
        limitEdit.setInputType(InputType.TYPE_CLASS_NUMBER);
        limitEdit.setText(profile.dailyLimitMinutes > 0
                ? String.valueOf(profile.dailyLimitMinutes) : "");
        limitEdit.setHint("Minutes per day (blank or 0 = no limit)");
        limitEdit.setTextColor(TEXT);
        limitEdit.setHintTextColor(MUTED);
        lc.addView(limitEdit);
        lc.addView(body("Your message on the blocker screen:", MUTED, 12));
        EditText msgEdit = new EditText(this);
        msgEdit.setText(store.limitMessage());
        msgEdit.setTextColor(TEXT);
        lc.addView(msgEdit);
        lc.addView(softButton("Save limit", v -> {
            int mins = 0;
            try {
                mins = Integer.parseInt(limitEdit.getText().toString().trim());
            } catch (Exception ignored) {
            }
            profile.dailyLimitMinutes = Math.max(0, mins);
            GameStore.saveProfile(store, pkg, profile);
            store.setLimitMessage(msgEdit.getText().toString());
            toast("Limit saved");
        }));
        section.addView(lc);

        section = collapsibleSection(col, "Macros", false);
        LinearLayout mc = card();
        GameStore.Macro macro = GameStore.loadMacro(store, pkg);
        mc.addView(body(macro.points.isEmpty()
                ? "No macro recorded for this game."
                : macro.points.size() + " tap points · loops " + macro.loopCount, MUTED, 12.5f));
        mc.addView(softButton("Macro studio", v -> openMacros(pkg)));
        section.addView(mc);

        section = collapsibleSection(col, "Session reminders", false);
        LinearLayout rmc = card();
        rmc.addView(body("A gentle nudge while you play — the "
                + "companion speaks and a small pill shows how "
                + "long this session has run. Separate from the "
                + "daily limit above: reminders never block "
                + "anything.", MUTED, 12.5f));
        rmc.addView(softButton("Remind me: "
                + ReminderSchedule.optionName(profile.reminderEveryMin),
                v -> {
                    profile.reminderEveryMin =
                            ReminderSchedule.nextOption(
                                    profile.reminderEveryMin);
                    GameStore.saveProfile(store, pkg, profile);
                    openGameDetail(pkg);
                }));
        section.addView(rmc);

        section = collapsibleSection(col, "Input mapping", false);
        LinearLayout imc = card();
        imc.addView(body("Floating trigger buttons over the "
                + "game, and the AI Trigger that watches for an "
                + "on-screen button and taps it for you. "
                + "Automation — the same ban-risk warning as "
                + "macros applies.", MUTED, 12.5f));
        imc.addView(softButton("Input mapping — triggers & AI Trigger",
                v -> openInputMapping(pkg)));
        section.addView(imc);

        section = collapsibleSection(col, "Root / Shizuku extras", false);
        section.addView(shellExtrasCard(pkg));

        section = collapsibleSection(col, "Sessions", false);
        LinearLayout sc = card();
        List<GameStore.Session> mine = new ArrayList<>();
        for (GameStore.Session s : GameStore.loadSessions(store)) {
            if (s.pkg.equals(pkg)) mine.add(s);
        }
        if (mine.isEmpty()) {
            sc.addView(body("No sessions logged yet. Sessions are recorded while the game watcher is on.", MUTED, 12.5f));
        } else {
            mine.sort((a, b) -> Long.compare(b.startMs, a.startMs));
            long totalMs = 0;
            for (GameStore.Session s : mine) totalMs += GameStore.durationMs(s);
            sc.addView(body("Total logged: " + fmtDuration(totalMs)
                    + " over " + mine.size() + " sessions", TEXT, 13.5f));
            int shown = 0;
            for (GameStore.Session s : mine) {
                if (++shown > 8) break;
                int batt = (s.batteryStartPct >= 0 && s.batteryEndPct >= 0)
                        ? s.batteryStartPct - s.batteryEndPct : -1;
                sc.addView(body(Friendly.formatWhen(s.startMs) + " · "
                        + fmtDuration(GameStore.durationMs(s))
                        + (batt >= 0 ? " · battery −" + batt + "%" : ""), MUTED, 12.5f));
            }
        }
        sc.addView(softButton("FPS results", v -> {
            detailPkg = "fps";
            openPage(fpsResultsPage(pkg));
        }));
        if (!mine.isEmpty()) {
            sc.addView(softButton("Session recap — latest session", v -> {
                detailPkg = "recap";
                openPage(recapPage(pkg));
            }));
        }
        section.addView(sc);
        openPage(page);
    }

    // ---------------------------------------------------------------
    // COVERS (v0.7)

    /** The game's saved cover bitmap, or null when it has
     *  none (or the file is gone). Decoded small — it is a
     *  backdrop, never a photo viewer. */
    private android.graphics.Bitmap coverBitmap(String path) {
        if (path == null || path.isEmpty()) return null;
        try {
            java.io.File f = new java.io.File(path);
            if (!f.isFile()) return null;
            android.graphics.BitmapFactory.Options o =
                    new android.graphics.BitmapFactory.Options();
            o.inSampleSize = 2;
            return android.graphics.BitmapFactory.decodeFile(path, o);
        } catch (Throwable bad) {
            return null;
        }
    }

    /** A game's cover path from its profile; "" when none. */
    private String coverPathOf(String pkg) {
        try {
            return GameStore.loadProfile(GxStore.of(this), pkg).coverPath;
        } catch (Throwable bad) {
            return "";
        }
    }

    private void pickCover(String pkg) {
        pendingCoverPkg = pkg;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("image/*");
        try {
            startActivityForResult(i, REQ_COVER);
        } catch (Throwable bad) {
            pendingCoverPkg = null;
            toast("This phone has no picture picker to offer.");
        }
    }

    /** Decode a picked image, capped at maxW wide. */
    private android.graphics.Bitmap decodeImage(Uri uri, int maxW) {
        try {
            java.io.InputStream in =
                    getContentResolver().openInputStream(uri);
            if (in == null) return null;
            android.graphics.BitmapFactory.Options bounds =
                    new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            android.graphics.BitmapFactory.decodeStream(in, null, bounds);
            try { in.close(); } catch (Throwable ignored) {
            }
            int sample = 1;
            while (bounds.outWidth / sample > maxW) sample *= 2;
            android.graphics.BitmapFactory.Options o =
                    new android.graphics.BitmapFactory.Options();
            o.inSampleSize = sample;
            java.io.InputStream in2 =
                    getContentResolver().openInputStream(uri);
            if (in2 == null) return null;
            android.graphics.Bitmap bmp =
                    android.graphics.BitmapFactory.decodeStream(in2, null, o);
            try { in2.close(); } catch (Throwable ignored) {
            }
            return bmp;
        } catch (Throwable bad) {
            return null;
        }
    }

    /** The 2:1 banner band of a picture at position pos
     *  (0..1 along the long dimension). */
    private static android.graphics.Bitmap cropBand(
            android.graphics.Bitmap src, float pos) {
        int w = src.getWidth();
        int h = src.getHeight();
        if (w >= h * 2) {
            int bw = h * 2;
            int x = Math.round((w - bw) * pos);
            return android.graphics.Bitmap.createBitmap(src, x, 0, bw, h);
        }
        int bh = Math.max(1, w / 2);
        if (bh >= h) return src;
        int y = Math.round((h - bh) * pos);
        return android.graphics.Bitmap.createBitmap(src, 0, y, w, bh);
    }

    /** The crop-to-banner step: preview the band, slide to
     *  choose it, save it as the game's cover file. */
    private void showCoverCropDialog(final String pkg, Uri uri) {
        final android.graphics.Bitmap full = decodeImage(uri, 1080);
        if (full == null) {
            toast("That picture could not be read.");
            return;
        }
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), 0);
        final ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.FIT_CENTER);
        preview.setImageBitmap(cropBand(full, 0.5f));
        box.addView(preview, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(160)));
        final SeekBar slide = new SeekBar(this);
        slide.setMax(100);
        slide.setProgress(50);
        box.addView(slide);
        box.addView(body("Slide to choose which band of the "
                + "picture becomes the banner.", MUTED, 12));
        slide.setOnSeekBarChangeListener(
                new SeekBar.OnSeekBarChangeListener() {
                    @Override
                    public void onProgressChanged(SeekBar s, int p,
                                                  boolean fromUser) {
                        if (fromUser) {
                            preview.setImageBitmap(
                                    cropBand(full, p / 100f));
                        }
                    }

                    @Override
                    public void onStartTrackingTouch(SeekBar s) {
                    }

                    @Override
                    public void onStopTrackingTouch(SeekBar s) {
                    }
                });
        cardBuilder()
                .setTitle("Cover for " + GameData.labelOf(this, pkg))
                .setView(box)
                .setPositiveButton("Use this band", (d, w) -> {
                    try {
                        android.graphics.Bitmap band =
                                cropBand(full, slide.getProgress() / 100f);
                        int tw = Math.min(1080, band.getWidth());
                        android.graphics.Bitmap out =
                                android.graphics.Bitmap.createScaledBitmap(
                                        band, tw, Math.max(1, tw / 2), true);
                        java.io.File dir = new java.io.File(
                                getFilesDir(), "covers");
                        if (!dir.isDirectory()) dir.mkdirs();
                        java.io.File file = new java.io.File(
                                dir, pkg + ".jpg");
                        java.io.FileOutputStream fos =
                                new java.io.FileOutputStream(file);
                        out.compress(android.graphics.Bitmap.CompressFormat.JPEG,
                                85, fos);
                        fos.close();
                        GxStore store = GxStore.of(this);
                        GameStore.Profile p =
                                GameStore.loadProfile(store, pkg);
                        p.coverPath = file.getAbsolutePath();
                        GameStore.saveProfile(store, pkg, p);
                        toast("Cover saved.");
                    } catch (Throwable bad) {
                        CrashLog.recordCaught(this, "cover save", bad);
                        toast("The cover could not be saved.");
                    }
                    if (pkg.equals(detailPkg)) openGameDetail(pkg);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------------------------------------------------------------
    // FPS RESULTS (v0.7)

    /**
     * Per-game FPS Results: every recorded session that
     * carries an FPS series, newest first — average, peak,
     * lowest, the 1% / 5% lows, the stutter count, and (when
     * the phone reported them) average power draw and peak
     * battery temperature — with the drawn chart and the CSV
     * share. Sessions without a series are not hidden: the
     * page says plainly why they have no chart.
     */
    private View fpsResultsPage(final String pkg) {
        final GxStore store = GxStore.of(this);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow(GameData.labelOf(this, pkg) + " — FPS results",
                () -> openGameDetail(pkg)));
        col.addView(sub("Frame-rate history from the shell "
                + "helper's sampler, one point every "
                + (GameStore.FPS_SAMPLE_INTERVAL_MS / 1000)
                + " seconds while a session ran. The 1% and 5% "
                + "lows average the slowest points — how bad the "
                + "worst moments felt. A stutter is a point that "
                + "dropped more than 20% against the one before "
                + "it."));
        List<GameStore.Session> mine = new ArrayList<>();
        int withoutSeries = 0;
        for (GameStore.Session s : GameStore.loadSessions(store)) {
            if (!s.pkg.equals(pkg)) continue;
            if (s.fpsSamples.size() >= 2) mine.add(s);
            else withoutSeries++;
        }
        mine.sort((a, b) -> Long.compare(b.startMs, a.startMs));
        if (mine.isEmpty()) {
            LinearLayout c = card();
            c.addView(body("No FPS history for this game yet. "
                    + "FPS results need sessions recorded while "
                    + "the watcher was on AND a shell helper "
                    + "(Shizuku or Root) was live — without the "
                    + "helper there is no true frame-rate source "
                    + "to record, and Gx Galaxy does not invent "
                    + "one.", MUTED, 12.5f));
            col.addView(c);
        }
        for (final GameStore.Session s : mine) {
            LinearLayout c = card();
            TextView head = body(Friendly.formatWhen(s.startMs)
                    + " · " + fmtDuration(GameStore.durationMs(s)),
                    TEXT, 14);
            head.setTypeface(Typeface.DEFAULT_BOLD);
            c.addView(head);
            c.addView(body(String.format(java.util.Locale.US,
                    "Average %.1f FPS · peak %d · lowest %d",
                    FpsStats.average(s.fpsSamples),
                    FpsStats.max(s.fpsSamples),
                    FpsStats.min(s.fpsSamples)), TEXT, 13));
            c.addView(body("1% low " + FpsStats.lowPercent(s.fpsSamples, 1)
                    + " · 5% low " + FpsStats.lowPercent(s.fpsSamples, 5)
                    + " · stutters " + FpsStats.stutters(s.fpsSamples),
                    MUTED, 12.5f));
            if (s.avgPowerW >= 0) {
                c.addView(body(String.format(java.util.Locale.US,
                        "Power: about %.1f W average (battery "
                                + "current × voltage, as this phone "
                                + "reports it)", s.avgPowerW),
                        MUTED, 12.5f));
            }
            if (s.maxTempC >= 0) {
                c.addView(body(String.format(java.util.Locale.US,
                        "Battery temperature peaked at %.1f°C",
                        s.maxTempC), MUTED, 12.5f));
            }
            FpsChartView chart = new FpsChartView(this);
            chart.setData(s.fpsSamples, s.fpsIntervalMs);
            c.addView(chart, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(200)));
            c.addView(softButton("Share CSV", v -> {
                try {
                    java.io.File f = writeCacheFile(
                            "fps_" + pkg.replace('.', '_') + "_"
                                    + s.startMs + ".csv",
                            FpsStats.csv(pkg, s.startMs, s.fpsSamples,
                                    s.fpsIntervalMs));
                    shareFile(f, "text/csv", "Share the FPS history");
                } catch (Throwable bad) {
                    toast("The CSV could not be written.");
                }
            }));
            col.addView(c);
        }
        if (withoutSeries > 0 && !mine.isEmpty()) {
            col.addView(body(withoutSeries + " session(s) for "
                    + "this game have no FPS series — recorded "
                    + "without a live shell helper, or too short "
                    + "to sample.", MUTED, 11.5f));
        }
        return page;
    }

    // ---------------------------------------------------------------
    // APP TEMPLATES (v0.7)

    /** Write a text file into the cache dir for sharing. */
    private java.io.File writeCacheFile(String name, String content)
            throws java.io.IOException {
        java.io.File f = new java.io.File(getCacheDir(), name);
        java.io.FileOutputStream out = new java.io.FileOutputStream(f);
        out.write(content.getBytes(
                java.nio.charset.StandardCharsets.UTF_8));
        out.close();
        return f;
    }

    /** Share a file through the family ShareProvider. */
    private void shareFile(java.io.File file, String type,
                           String chooserTitle) {
        try {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType(type);
            send.putExtra(Intent.EXTRA_STREAM,
                    ShareProvider.uriFor(this, file));
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(send, chooserTitle));
        } catch (Throwable bad) {
            toast("No app here can take the share.");
        }
    }

    /** Read a picked file as UTF-8 text; null when unreadable. */
    private String readTextUri(Uri uri) {
        try {
            java.io.InputStream in =
                    getContentResolver().openInputStream(uri);
            if (in == null) return null;
            java.io.ByteArrayOutputStream buf =
                    new java.io.ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            int n;
            while ((n = in.read(chunk)) > 0) buf.write(chunk, 0, n);
            in.close();
            return new String(buf.toByteArray(),
                    java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable bad) {
            return null;
        }
    }

    private void promptName(String title, String initial,
                            java.util.function.Consumer<String> onOk) {
        EditText edit = new EditText(this);
        edit.setText(initial == null ? "" : initial);
        edit.setTextColor(TEXT);
        edit.setHintTextColor(MUTED);
        edit.setPadding(dp(16), dp(8), dp(16), dp(8));
        cardBuilder()
                .setTitle(title)
                .setView(edit)
                .setPositiveButton("Save", (d, w) -> {
                    String name = edit.getText().toString().trim();
                    if (!name.isEmpty()) onOk.accept(name);
                    else toast("A template needs a name.");
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /**
     * App Templates: named never-close / close-at-start
     * lists. Active templates' never-close lists join the
     * protected set everywhere (parade, boost, template
     * closes); their close-at-start lists are closed when a
     * watcher session begins — through the same protected
     * rules, so a close list can never override protection.
     */
    private View templatesPage() {
        final GxStore store = GxStore.of(this);
        store.ensureTemplates();
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("App Templates", () -> showTab(2)));
        col.addView(sub("Named lists that shape every boost. "
                + "Never close: apps no boost, parade or template "
                + "may ever stop (your old Safe list became the "
                + "first template). Close at start: apps closed "
                + "when a game session begins. Only ACTIVE "
                + "templates apply, and protection always wins — "
                + "an app on any active never-close list is safe "
                + "even if another template lists it for closing."));
        String closeLine = store.templateCloseResult();
        if (closeLine != null && !closeLine.isEmpty()) {
            LinearLayout rc = card();
            rc.addView(body(closeLine, MUTED, 12.5f));
            col.addView(rc);
        }
        final List<GameStore.Template> templates =
                GameStore.loadTemplates(store);
        for (int i = 0; i < templates.size(); i++) {
            final int idx = i;
            final GameStore.Template t = templates.get(i);
            LinearLayout c = card();
            TextView name = body(t.name, TEXT, 15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            c.addView(name);
            c.addView(body("Never close: " + t.neverClose.size()
                    + " app(s) · Close at start: "
                    + t.closeAtStart.size() + " app(s)", MUTED, 12));
            c.addView(switchRow("Active", null, t.active, on -> {
                t.active = on;
                GameStore.saveTemplates(store, templates);
            }));
            c.addView(softButton("Edit the never-close list", v ->
                    pickApps("Never close — " + t.name,
                            new java.util.HashSet<>(t.neverClose),
                            picked -> {
                                t.neverClose = sortedByLabel(picked);
                                GameStore.saveTemplates(store, templates);
                                detailPkg = "templates";
                                openPage(templatesPage());
                            })));
            c.addView(softButton("Edit the close-at-start list", v ->
                    pickApps("Close at start — " + t.name,
                            new java.util.HashSet<>(t.closeAtStart),
                            picked -> {
                                t.closeAtStart = sortedByLabel(picked);
                                GameStore.saveTemplates(store, templates);
                                detailPkg = "templates";
                                openPage(templatesPage());
                            })));
            c.addView(softButton("Rename", v ->
                    promptName("Rename the template", t.name, newName -> {
                        t.name = newName;
                        GameStore.saveTemplates(store, templates);
                        detailPkg = "templates";
                        openPage(templatesPage());
                    })));
            c.addView(softButton("Delete this template", v ->
                    cardBuilder()
                            .setTitle("Delete \"" + t.name + "\"?")
                            .setMessage("The template and both of "
                                    + "its lists go away. Apps on "
                                    + "its never-close list lose "
                                    + "that protection (the "
                                    + "always-protected set still "
                                    + "applies).")
                            .setPositiveButton("Delete", (d, w) -> {
                                templates.remove(idx);
                                GameStore.saveTemplates(store, templates);
                                detailPkg = "templates";
                                openPage(templatesPage());
                            })
                            .setNegativeButton("Cancel", null)
                            .show()));
            col.addView(c);
        }
        LinearLayout tools = card();
        tools.addView(softButton("New template", v ->
                promptName("Name the new template", "", newName -> {
                    GameStore.Template t = new GameStore.Template();
                    t.name = newName;
                    templates.add(t);
                    GameStore.saveTemplates(store, templates);
                    detailPkg = "templates";
                    openPage(templatesPage());
                })));
        tools.addView(softButton("Export templates as a file", v -> {
            try {
                java.io.File f = writeCacheFile("gx-templates.json",
                        GameStore.templatesToJson(templates));
                shareFile(f, "application/json",
                        "Share the templates file");
            } catch (Throwable bad) {
                toast("The file could not be written.");
            }
        }));
        tools.addView(softButton("Import templates from a file", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            try {
                startActivityForResult(i, REQ_TEMPLATE_IMPORT);
            } catch (Throwable bad) {
                toast("This phone has no file picker to offer.");
            }
        }));
        col.addView(tools);
        return page;
    }

    /** Packages sorted by their on-screen label, for stable
     *  template lists. */
    private List<String> sortedByLabel(java.util.Set<String> pkgs) {
        List<String> out = new ArrayList<>(pkgs);
        Collections.sort(out, (a, b) -> GameData.labelOf(this, a)
                .compareToIgnoreCase(GameData.labelOf(this, b)));
        return out;
    }

    /** The import preview: what the file holds, and the plain
     *  word that importing REPLACES the current templates. */
    private void handleTemplateImport(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null
                || data.getData() == null) return;
        String text = readTextUri(data.getData());
        if (text == null) {
            toast("That file could not be read.");
            return;
        }
        final List<GameStore.Template> imported =
                GameStore.templatesFromJson(text);
        if (imported.isEmpty()) {
            toast("That file holds no templates Gx Galaxy can read.");
            return;
        }
        StringBuilder msg = new StringBuilder();
        for (GameStore.Template t : imported) {
            msg.append("• ").append(t.name)
                    .append(" — never close ").append(t.neverClose.size())
                    .append(", close at start ").append(t.closeAtStart.size())
                    .append(t.active ? ", active" : ", inactive")
                    .append("\n");
        }
        msg.append("\nImporting REPLACES the templates you "
                + "have now, including the migrated Safe list.");
        cardBuilder()
                .setTitle("Import these templates?")
                .setMessage(msg.toString())
                .setPositiveButton("Replace mine", (d, w) -> {
                    GameStore.saveTemplates(GxStore.of(this), imported);
                    toast("Templates imported.");
                    if ("templates".equals(detailPkg)) {
                        openPage(templatesPage());
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private LinearLayout seekRow(String label, int min, int max, int initial,
                                 java.util.function.Consumer<Integer> onChange) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(0, dp(6), 0, dp(2));
        TextView t = body(label + ": " + initial, MUTED, 12);
        row.addView(t);
        SeekBar sb = new SeekBar(this);
        sb.setMax(max - min);
        sb.setProgress(initial - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                int val = min + progress;
                t.setText(label + ": " + val);
                if (fromUser) onChange.accept(val);
            }

            @Override
            public void onStartTrackingTouch(SeekBar s) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar s) {
            }
        });
        row.addView(sb);
        return row;
    }

    private void chooseAllowedApps(final String pkg, final GameStore.Profile profile) {
        new Thread(() -> {
            List<GameData.GameInfo> apps = GameData.allLaunchableApps(this);
            ui.post(() -> {
                String[] names = new String[apps.size()];
                boolean[] checked = new boolean[apps.size()];
                for (int i = 0; i < apps.size(); i++) {
                    names[i] = apps.get(i).label;
                    checked[i] = profile.floatingAppsAllowed.contains(apps.get(i).pkg);
                }
                cardBuilder()
                        .setTitle("Apps allowed during the guard")
                        .setMultiChoiceItems(names, checked,
                                (d, which, isChecked) -> checked[which] = isChecked)
                        .setPositiveButton("Save", (d, w) -> {
                            profile.floatingAppsAllowed.clear();
                            for (int i = 0; i < apps.size(); i++) {
                                if (checked[i]) {
                                    profile.floatingAppsAllowed.add(apps.get(i).pkg);
                                }
                            }
                            GameStore.saveProfile(GxStore.of(this), pkg, profile);
                            openGameDetail(pkg);
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }).start();
    }

    // ---------------------------------------------------------------
    // SAFE LIST + FLOAT LIST EDITORS

    /** A multi-choice app picker over all launchable apps;
     *  onSave receives the picked packages. */
    private void pickApps(String title, java.util.Set<String> current,
                          java.util.function.Consumer<java.util.Set<String>> onSave) {
        new Thread(() -> {
            List<GameData.GameInfo> apps = GameData.allLaunchableApps(this);
            ui.post(() -> {
                String[] names = new String[apps.size()];
                boolean[] checked = new boolean[apps.size()];
                for (int i = 0; i < apps.size(); i++) {
                    names[i] = apps.get(i).label;
                    checked[i] = current.contains(apps.get(i).pkg);
                }
                cardBuilder()
                        .setTitle(title)
                        .setMultiChoiceItems(names, checked,
                                (d, which, isChecked) -> checked[which] = isChecked)
                        .setPositiveButton("Save", (d, w) -> {
                            java.util.Set<String> picked = new java.util.HashSet<>();
                            for (int i = 0; i < apps.size(); i++) {
                                if (checked[i]) picked.add(apps.get(i).pkg);
                            }
                            onSave.accept(picked);
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            });
        }).start();
    }

    private View safeListPage() {
        final GxStore store = GxStore.of(this);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Safe list", () -> showTab(2)));
        col.addView(sub("Apps the Performance force-stop parade never stops — on top of the always-protected set: the game you are playing, Gx Galaxy, your launcher, your keyboard, and system essentials (System UI, phone, Settings). Put chat and music apps here if you want them untouched."));
        LinearLayout c = card();
        java.util.Set<String> safe = store.safeApps();
        if (safe.isEmpty()) {
            c.addView(body("No Safe apps yet. Tap Choose apps to protect chat, music or anything you must not stop.", MUTED, 13));
        } else {
            List<String> sorted = new ArrayList<>(safe);
            Collections.sort(sorted,
                    (a, b) -> GameData.labelOf(this, a)
                            .compareToIgnoreCase(GameData.labelOf(this, b)));
            for (String pkg : sorted) {
                c.addView(body(GameData.labelOf(this, pkg), TEXT, 13.5f));
            }
        }
        c.addView(softButton("Choose apps", v -> pickApps("Safe list",
                store.safeApps(), picked -> {
                    store.setSafeApps(picked);
                    detailPkg = "safe";
                    openPage(safeListPage());
                })));
        col.addView(c);
        return page;
    }

    private View floatAppsPage() {
        final GxStore store = GxStore.of(this);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Floating apps", () -> showTab(2)));
        col.addView(sub("Your float list: the apps the game bar's Floating apps picker offers, next to the built-in mini tools. Tapping one in-game floats it where the phone supports freeform windows — the system's own window handles then let you move and resize it — and Gx Galaxy remembers the bounds it opened at for next time."));
        LinearLayout c = card();
        List<String> floats = GameStore.floatList(store);
        if (floats.isEmpty()) {
            c.addView(body("No floating apps yet. Tap Choose apps to pick apps you can float over a game.", MUTED, 13));
        } else {
            for (String pkg : floats) {
                c.addView(body(GameData.labelOf(this, pkg), TEXT, 13.5f));
            }
        }
        c.addView(softButton("Choose apps", v -> pickApps("Floating apps",
                new java.util.HashSet<>(GameStore.floatList(store)), picked -> {
                    List<String> ordered = new ArrayList<>(picked);
                    Collections.sort(ordered,
                            (a, b) -> GameData.labelOf(this, a)
                                    .compareToIgnoreCase(GameData.labelOf(this, b)));
                    GameStore.setFloatList(store, ordered);
                    detailPkg = "floats";
                    openPage(floatAppsPage());
                })));
        col.addView(c);
        return page;
    }

    // ---------------------------------------------------------------
    // MACROS

    void openMacros(final String pkg) {
        detailPkg = pkg;
        final GxStore store = GxStore.of(this);
        if (!store.macroWarningAccepted()) {
            View page = pageColumn();
            LinearLayout col = columnOf(page);
            col.addView(backRow("Macros", () -> openGameDetail(pkg)));
            LinearLayout wc = new LinearLayout(this);
            wc.setOrientation(LinearLayout.VERTICAL);
            wc.setBackgroundResource(R.drawable.warn_bg);
            wc.setPadding(dp(16), dp(14), dp(16), dp(14));
            TextView wt = body("Before you use macros or key mapping", TEXT, 16);
            wt.setTypeface(Typeface.DEFAULT_BOLD);
            wc.addView(wt);
            wc.addView(body("Some games ban accounts for automation — macros and key mapping are automation, and using them can get an account banned. Gx Galaxy cannot hide that you use them, and it will not try. Use them at your own risk, and only in games where you accept that risk.", TEXT, 13.5f));
            col.addView(wc);
            col.addView(primaryButton("I understand — continue", v -> {
                store.setMacroWarningAccepted();
                openMacros(pkg);
            }));
            openPage(page);
            return;
        }
        final GameStore.Macro macro = GameStore.loadMacro(store, pkg);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Macro studio — " + GameData.labelOf(this, pkg),
                () -> openGameDetail(pkg)));
        col.addView(sub("A macro is a list of tap points with the wait before each tap. Recording: open the game, tap Record here, Gx Galaxy sends you to the game with a see-through tap catcher — tap where the buttons are, then tap Stop. The catcher is slightly tinted so you know it is up; the game underneath does not receive those taps."));

        LinearLayout mc = card();
        TextView pointsLabel = body(macro.points.isEmpty()
                ? "No tap points yet."
                : macro.points.size() + " tap points recorded.", TEXT, 14);
        mc.addView(pointsLabel);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < macro.points.size(); i++) {
            GameStore.Point p = macro.points.get(i);
            sb.append(i + 1).append(". (").append(p.x).append(", ").append(p.y)
                    .append(") after ").append(p.delayMsBefore).append(" ms\n");
        }
        if (sb.length() > 0) mc.addView(body(sb.toString().trim(), MUTED, 12));
        mc.addView(seekRow("Loops", 1, 20, macro.loopCount,
                val -> macro.loopCount = val));
        mc.addView(seekRow("Wait between loops (ms)", 0, 5000,
                (int) Math.min(5000, macro.intervalMs),
                val -> macro.intervalMs = val));
        mc.addView(softButton("Save macro", v -> {
            GameStore.saveMacro(store, pkg, macro);
            toast("Macro saved");
        }));
        mc.addView(softButton("Clear macro", v -> {
            macro.points.clear();
            GameStore.saveMacro(store, pkg, macro);
            openMacros(pkg);
        }));
        col.addView(mc);

        col.addView(sectionTitle("Record"));
        LinearLayout rc = card();
        rc.addView(body("Needs draw over apps + the game installed. You will be sent to the game with the catcher up.", MUTED, 12.5f));
        rc.addView(primaryButton("Record taps in the game", v -> {
            if (!Settings.canDrawOverlays(this)) {
                toast("Draw over apps is needed — see Setup.");
                return;
            }
            Intent ov = new Intent(this, OverlayService.class);
            ov.setAction(OverlayService.ACTION_RECORD_TAPS);
            ov.putExtra(OverlayService.EXTRA_PKG, pkg);
            try {
                startService(ov);
            } catch (Throwable refused) {
                toast("The game bar could not start on this phone.");
                return;
            }
            Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                try {
                    startActivity(launch);
                } catch (Throwable refused) {
                    toast("That game could not be opened — it may "
                            + "have been uninstalled or disabled.");
                }
            } else {
                toast("That game cannot be opened.");
            }
        }));
        col.addView(rc);

        col.addView(sectionTitle("Play"));
        LinearLayout pc = card();
        pc.addView(body(GxAccessibilityService.connected()
                ? "The accessibility helper is on."
                : "The accessibility helper is OFF — macros play through it. Turn it on in Setup.", MUTED, 12.5f));
        pc.addView(switchRow("Volume keys play this game's taps",
                "While this game is in front, a volume key press starts/stops its macro. The key is swallowed only then.",
                store.volumeKeyPkg().equals(pkg) && store.volumeKeyMode() != 0,
                on -> {
                    if (on) {
                        store.setVolumeKeyPkg(pkg);
                        store.setVolumeKeyMode(3);
                    } else if (store.volumeKeyPkg().equals(pkg)) {
                        store.setVolumeKeyMode(0);
                    }
                }));
        pc.addView(softButton("Play macro now", v -> {
            GxAccessibilityService acc = GxAccessibilityService.instance();
            if (acc == null) {
                toast("Turn on the accessibility helper first (Setup).");
                return;
            }
            if (macro.points.isEmpty()) {
                toast("Record some tap points first.");
                return;
            }
            GameStore.saveMacro(store, pkg, macro);
            acc.playMacro(macro);
            toast("Playing — it taps on this screen too, so watch it here or switch to the game.");
        }));
        col.addView(pc);
        openPage(page);
    }

    // ---------------------------------------------------------------
    // SETUP ("Ways in")

    /** Simple guide (v0.16): plain steps, modes, offline. */
    private View helpPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Help", () -> showTab(2)));
        col.addView(header("How Gx Galaxy works"));
        col.addView(sub("In development \u2014 early build, free to try. "
                + "Works offline; online only adds a few extras."));
        LinearLayout c = card();
        c.addView(body(StartGuide.HELP_TEXT, TEXT, 13.5f));
        col.addView(c);
        col.addView(primaryButton("Add a game", v -> openAppPicker()));
        col.addView(softButton("Go to Games", v -> showTab(1)));
        col.addView(softButton("Setup \u2014 permissions, one by one", v -> {
            detailPkg = "setup";
            openPage(setupPage());
        }));
        col.addView(softButton("Choose a mode \u2014 No root, Shizuku, Root", v -> {
            detailPkg = "access";
            openPage(accessModePage());
        }));
        col.addView(softButton("Take the Lobby tour", v -> {
            showTab(0);
            ui.postDelayed(this::startTour, 450);
        }));
        return page;
    }

    private View setupPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Setup — permissions", () -> showTab(2)));
        col.addView(sub("Each access unlocks something named under it. Nothing here is taken quietly: every one is a system screen you approve yourself."));
        col.addView(softButton("Choose a mode — No root, Shizuku, Root", v -> {
            detailPkg = "access";
            openPage(accessModePage());
        }));
        LinearLayout triggerCard = card();
        triggerCard.addView(body("Open the game bar with", TEXT, 15));
        triggerCard.addView(body("Right now: " + barTriggerName(
                GxStore.of(this).barTrigger()) + ". A floating "
                + "icon, or a swipe from one screen edge — your "
                + "choice, changeable any time.", MUTED, 12));
        triggerCard.addView(softButton("Choose how the bar opens", v -> {
            detailPkg = "trigger";
            openPage(barTriggerPage());
        }));
        col.addView(triggerCard);

        NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);

        col.addView(setupRow("Draw over apps",
                "The game bar, chips, crosshair and mini windows.",
                Settings.canDrawOverlays(this),
                () -> startActivity(new Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName())))));
        col.addView(setupRow("Usage access",
                "Playtime figures, game detection and the watcher.",
                GameData.hasUsageAccess(this),
                () -> startActivity(new Intent(
                        Settings.ACTION_USAGE_ACCESS_SETTINGS))));
        col.addView(setupRow("Notification access",
                "Music controls, quick reply, and holding notifications during a game.",
                GxNotificationListener.connected(),
                () -> startActivity(new Intent(
                        Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
        col.addView(setupRow("Do Not Disturb access",
                "Game Focus can actually change DND. Without it, Game Focus still holds notifications.",
                nm != null && nm.isNotificationPolicyAccessGranted(),
                () -> startActivity(new Intent(
                        Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))));
        col.addView(setupRow("Accessibility helper",
                "Macro playback, volume-key mapping, and the Performance force-stop parade. Off: macros cannot play and the parade falls back to the basic boost.",
                GxAccessibilityService.connected(),
                () -> startActivity(new Intent(
                        Settings.ACTION_ACCESSIBILITY_SETTINGS))));
        android.os.PowerManager pm = (android.os.PowerManager)
                getSystemService(POWER_SERVICE);
        col.addView(setupRow("Ignore battery optimisation",
                "Keeps the watcher alive between games.",
                pm != null && pm.isIgnoringBatteryOptimizations(getPackageName()),
                () -> {
                    Intent i = new Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                }));
        col.addView(setupRow("Camera + microphone",
                "Face camera while recording, and microphone sound in recordings.",
                checkSelfPermission(Manifest.permission.CAMERA)
                        == PackageManager.PERMISSION_GRANTED
                        && checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                        == PackageManager.PERMISSION_GRANTED,
                () -> requestPermissions(new String[]{
                        Manifest.permission.CAMERA,
                        Manifest.permission.RECORD_AUDIO}, REQ_PERMS)));
        col.addView(setupRow("Screen capture",
                "Recording, screenshots, the magnifier and text reading. Android asks again every session — that is its rule, not ours.",
                CaptureService.ready(),
                this::requestProjection));
        col.addView(setupRow("Root / Shizuku helper",
                "Unlocks the force-stop boost tier, real FPS readings, force refresh rate, per-app DPI, freeze + clear caches. Managed on the Access mode page — its live status shows there.",
                PrivCaps.shellLive(PrivAccess.liveTier(this)),
                () -> {
                    detailPkg = "access";
                    openPage(accessModePage());
                }));
        return page;
    }

    private View setupRow(String title, String note, boolean on, Runnable open) {
        LinearLayout c = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        TextView t = body(title, TEXT, 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        texts.addView(t);
        texts.addView(body(note, MUTED, 12));
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView status = body(on ? "ON" : "OFF", on ? CYAN : MUTED, 13);
        status.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(status);
        c.addView(row);
        if (open != null) {
            c.addView(softButton(on ? "Open settings" : "Set it up", v -> open.run()));
        }
        return c;
    }

    // ---------------------------------------------------------------
    // SETUP WIZARD (v0.11)
    // The first-run flow: a full-screen landscape step
    // sequence that turns the install into the player's own
    // console — welcome, honest notes, an offline player
    // profile, access, permissions with their purposes, the
    // glass choice, the panel style, the screen mode, and
    // the all-set summary. Skippable from every step,
    // resumable where it stopped, re-runnable from Settings.
    // The step machine is WizardFlow (pure); this is its skin.

    private void openWizard() {
        detailPkg = "wizard";
        wizardStepIdx = GxStore.of(this).wizardStep();
        wizardNameField = null;
        openPage(wizardPage());
    }

    /** Leaves the wizard for good: the choices stand, the
     *  Lobby opens, and the tour is offered if it has never
     *  run. */
    private void finishWizard() {
        saveWizardProfileStep();
        GxStore store = GxStore.of(this);
        store.setWizardDone(true);
        store.setWizardStep(WizardFlow.WELCOME);
        wizardNameField = null;
        showTab(0);
        if (!store.tourDone()) {
            ui.postDelayed(this::startTour, 450);
        }
    }

    /** Moving between steps: the profile step's name field
     *  is read on the way out, whichever direction. */
    private void wizardGo(int step) {
        saveWizardProfileStep();
        wizardStepIdx = WizardFlow.clamp(step);
        GxStore.of(this).setWizardStep(wizardStepIdx);
        wizardNameField = null;
        detailPkg = "wizard";
        openPage(wizardPage());
    }

    private void saveWizardProfileStep() {
        if (wizardNameField != null) {
            GxStore.of(this).setPlayerName(
                    wizardNameField.getText().toString());
            wizardNameField = null;
        }
    }

    private View wizardPage() {
        final GxStore store = GxStore.of(this);
        final int step = WizardFlow.clamp(wizardStepIdx);
        wizardStepIdx = step;

        FrameLayout themed = new FrameLayout(this);
        themed.addView(new StarfieldView(this,
                        LobbyTheme.theme(store.lobbyTheme())),
                new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(22), dp(14), dp(22), dp(12));

        // Header: progress + title + subtitle, Skip at right.
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.TOP);
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView prog = body(WizardFlow.progressText(step), CYAN, 11.5f);
        prog.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(prog);
        TextView title = body(WizardFlow.title(step), TEXT, 24);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        titles.addView(title);
        titles.addView(body(WizardFlow.subtitle(step), MUTED, 12.5f));
        head.addView(titles, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        Button skip = softButton("Skip setup", v -> finishWizard());
        head.addView(skip);
        col.addView(head);

        // Progress dots.
        LinearLayout dots = new LinearLayout(this);
        dots.setOrientation(LinearLayout.HORIZONTAL);
        dots.setGravity(Gravity.CENTER);
        for (int i = 0; i < WizardFlow.COUNT; i++) {
            TextView d = body("●", i <= step ? CYAN : 0xFF3A415E, 10);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.leftMargin = dp(3);
            dlp.rightMargin = dp(3);
            dots.addView(d, dlp);
        }
        LinearLayout.LayoutParams dotsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        dotsLp.topMargin = dp(8);
        dotsLp.bottomMargin = dp(6);
        col.addView(dots, dotsLp);

        // The step itself, scrollable when it needs to be.
        ScrollView sv = new ScrollView(this);
        sv.addView(wizardStepView(step));
        col.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        // Footer: Back / Next.
        LinearLayout foot = new LinearLayout(this);
        foot.setOrientation(LinearLayout.HORIZONTAL);
        foot.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams footLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        footLp.topMargin = dp(8);
        if (!WizardFlow.isFirst(step)) {
            foot.addView(softButton("‹ Back",
                    v -> wizardGo(WizardFlow.prev(step))));
        }
        View spacer = new View(this);
        foot.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1));
        Button next = primaryButton(WizardFlow.forwardLabel(step), v -> {
            if (WizardFlow.isLast(step)) {
                finishWizard();
            } else {
                wizardGo(WizardFlow.next(step));
            }
        });
        foot.addView(next);
        col.addView(foot, footLp);

        themed.addView(col, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        return themed;
    }

    private View wizardStepView(int step) {
        switch (step) {
            case WizardFlow.BEFORE: return wizardBeforeStep();
            case WizardFlow.PROFILE: return wizardProfileStep();
            case WizardFlow.ACCESS: return wizardAccessStep();
            case WizardFlow.PERMISSIONS: return wizardPermissionsStep();
            case WizardFlow.GLASS: return wizardGlassStep();
            case WizardFlow.PANEL: return wizardPanelStep();
            case WizardFlow.SCREEN_MODE: return wizardScreenStep();
            case WizardFlow.DONE: return wizardDoneStep();
            default: return wizardWelcomeStep();
        }
    }

    private LinearLayout wizardColumn() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(4), dp(4), dp(4), dp(8));
        return col;
    }

    private View wizardWelcomeStep() {
        LinearLayout col = wizardColumn();
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        GxStore store = GxStore.of(this);
        GxCoreView core = new GxCoreView(this);
        int accentIdx = store.lobbyAccent();
        core.setAccent(LobbyTheme.accent(accentIdx),
                LobbyTheme.secondaryFor(accentIdx));
        LinearLayout.LayoutParams coreLp = new LinearLayout.LayoutParams(
                dp(148), dp(148));
        coreLp.gravity = Gravity.CENTER_HORIZONTAL;
        coreLp.topMargin = dp(6);
        col.addView(core, coreLp);
        TextView big = body("Welcome to Gx Galaxy", TEXT, 21);
        big.setTypeface(Typeface.DEFAULT_BOLD);
        big.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams bigLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        bigLp.topMargin = dp(10);
        col.addView(big, bigLp);
        TextView line = body("A game space that lives on your phone: "
                + "boost a game, and the console comes with you — "
                + "performance, tools and your companion, all in "
                + "one panel.", MUTED, 13);
        line.setGravity(Gravity.CENTER);
        col.addView(line);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER);
        for (String chip : new String[]{"In-game console",
                "Live performance", "Your phone, your rules"}) {
            TextView c = body(chip, TEXT, 12);
            c.setBackgroundResource(R.drawable.chip_violet_bg);
            c.setPadding(dp(10), dp(5), dp(10), dp(5));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.leftMargin = dp(4);
            clp.rightMargin = dp(4);
            clp.topMargin = dp(12);
            chips.addView(c, clp);
        }
        col.addView(chips);
        return col;
    }

    private View wizardBeforeStep() {
        LinearLayout col = wizardColumn();
        String[][] notes = {
                {"Play Protect may warn",
                        "Gx Galaxy is installed from outside the Play "
                                + "Store, so Google Play Protect may show "
                                + "a warning about it. That warning appears "
                                + "for many sideloaded apps; read it, and "
                                + "only continue if you trust where your "
                                + "copy came from."},
                {"Official and free",
                        "Gx Galaxy is free, with no ads and no "
                                + "in-app purchases. The official place "
                                + "to get it is our GitHub — if a site "
                                + "asks you to pay for it, it is not us."},
                {"No account, nothing collected",
                        "There is no sign-in and no analytics. Your "
                                + "settings, profiles, playtime and "
                                + "player name live only in this app's "
                                + "private storage on this phone."},
                {"Permissions are asked one by one",
                        "Nothing is taken quietly: a later step lists "
                                + "each access, what it unlocks, and "
                                + "whether it is required, recommended "
                                + "or optional. Skip any of them — the "
                                + "app works around what is missing and "
                                + "says what that costs."},
        };
        for (String[] n : notes) {
            LinearLayout c = card();
            c.addView(body(n[0], TEXT, 14.5f));
            c.addView(body(n[1], MUTED, 12.5f));
            col.addView(c);
        }
        col.addView(softButton("Our home on GitHub", v -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://github.com/ceejvfx")));
            } catch (Throwable ignored) {
                toast("github.com/ceejvfx");
            }
        }));
        return col;
    }

    private View wizardProfileStep() {
        final GxStore store = GxStore.of(this);
        LinearLayout col = wizardColumn();
        LinearLayout c = card();
        c.addView(body("Player name", TEXT, 14.5f));
        wizardNameField = new EditText(this);
        wizardNameField.setText(store.playerName());
        wizardNameField.setHint("e.g. Carl");
        wizardNameField.setTextColor(TEXT);
        wizardNameField.setHintTextColor(MUTED);
        wizardNameField.setTextSize(15);
        wizardNameField.setSingleLine(true);
        wizardNameField.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        c.addView(wizardNameField);
        c.addView(body("Offline only — it shows in your Lobby and "
                + "your companion greets you by it. It is part of "
                + "the backups you export by hand, and of nothing "
                + "else.", MUTED, 12));
        col.addView(c);

        col.addView(sectionTitle("Avatar"));
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(avatarTile(GxStore.AVATAR_MASCOT_MAIN, "Main form"));
        row.addView(avatarTile(GxStore.AVATAR_MASCOT_MINI, "Mini form"));
        row.addView(avatarTile(GxStore.AVATAR_BO, "Bo"));
        row.addView(avatarTile(GxStore.AVATAR_PHOTO, "My photo"));
        col.addView(row);
        return col;
    }

    /** One avatar choice on the profile step. The photo tile
     *  opens the picker; the others select at a tap. */
    private View avatarTile(final int kind, String label) {
        final GxStore store = GxStore.of(this);
        boolean selected = store.playerAvatar() == kind;
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setGravity(Gravity.CENTER);
        tile.setPadding(dp(8), dp(10), dp(8), dp(8));
        tile.setBackgroundResource(selected
                ? R.drawable.card_glow : R.drawable.card_bg);
        View art;
        if (kind == GxStore.AVATAR_PHOTO) {
            ImageView iv = new ImageView(this);
            Bitmap photo = store.playerAvatarPhoto().isEmpty()
                    ? null : coverBitmap(store.playerAvatarPhoto());
            if (photo != null) {
                iv.setImageBitmap(photo);
                iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            } else {
                iv.setImageResource(R.drawable.ic_floatapps);
                iv.setColorFilter(MUTED);
            }
            art = iv;
        } else if (kind == GxStore.AVATAR_BO) {
            art = playerAvatarViewFor(GxStore.AVATAR_BO);
        } else {
            ImageView iv = new ImageView(this);
            Bitmap bmp = CharacterStore.loadArt(this,
                    CharPack.builtin(),
                    kind == GxStore.AVATAR_MASCOT_MAIN
                            ? CharPack.FORM_MAIN : CharPack.FORM_MINI,
                    192);
            if (bmp != null) iv.setImageBitmap(bmp);
            art = iv;
        }
        tile.addView(art, new LinearLayout.LayoutParams(dp(56), dp(56)));
        TextView tv = body(label, selected ? TEXT : MUTED, 11.5f);
        tv.setGravity(Gravity.CENTER);
        tile.addView(tv);
        tile.setOnClickListener(v -> {
            // The step is about to rebuild (or the picker is
            // about to cover us): keep whatever name is typed.
            saveWizardProfileStep();
            if (kind == GxStore.AVATAR_PHOTO) {
                Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                pick.addCategory(Intent.CATEGORY_OPENABLE);
                pick.setType("image/*");
                startActivityForResult(pick, REQ_AVATAR);
            } else {
                store.setPlayerAvatar(kind);
                detailPkg = "wizard";
                openPage(wizardPage());
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        tile.setLayoutParams(lp);
        return tile;
    }

    /** playerAvatarView with an explicit kind (the avatar
     *  tiles preview choices the store has not picked yet). */
    private View playerAvatarViewFor(int kind) {
        if (kind == GxStore.AVATAR_BO) {
            BoMascotView bo = new BoMascotView(this);
            bo.setMood(BoMascotView.Mood.IDLE);
            return bo;
        }
        ImageView iv = new ImageView(this);
        Bitmap bmp = CharacterStore.loadArt(this, CharPack.builtin(),
                kind == GxStore.AVATAR_MASCOT_MAIN
                        ? CharPack.FORM_MAIN : CharPack.FORM_MINI, 192);
        if (bmp != null) iv.setImageBitmap(bmp);
        return iv;
    }

    private View wizardAccessStep() {
        LinearLayout col = wizardColumn();
        PrivCaps.Tier tier = PrivAccess.liveTier(this);
        String[][] modes = {
                {"No root", "Works on any phone, no setup. The "
                        + "boost, the bar, Game Focus and the "
                        + "watcher all run; the deep shell tools "
                        + "stay off."},
                {"Shizuku", "A free companion app gives Gx Galaxy "
                        + "a shell bridge: true FPS readings, the "
                        + "force-stop boost tier, refresh-rate "
                        + "and DPI picks, freezing apps."},
                {"Root", "For rooted phones: everything Shizuku "
                        + "unlocks, plus the CPU governor and the "
                        + "kernel tools."},
        };
        for (int i = 0; i < modes.length; i++) {
            boolean live = (i == 0)
                    || (i == 1 && tier == PrivCaps.Tier.SHIZUKU)
                    || (i == 2 && tier == PrivCaps.Tier.ROOT);
            LinearLayout c = card();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = body(modes[i][0], TEXT, 15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView st = body(live ? "LIVE NOW" : "Not set up",
                    live ? CYAN : MUTED, 12);
            st.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(st);
            c.addView(row);
            c.addView(body(modes[i][1], MUTED, 12.5f));
            col.addView(c);
        }
        col.addView(body("No root is always live — the other two "
                + "are set up on the Access mode page, whenever "
                + "you like. Nothing here blocks the wizard.",
                MUTED, 12));
        col.addView(softButton("Open Access mode", v -> {
            detailPkg = "access";
            openPage(accessModePage());
        }));
        return col;
    }

    private View wizardPermissionsStep() {
        LinearLayout col = wizardColumn();
        NotificationManager nm = (NotificationManager)
                getSystemService(NOTIFICATION_SERVICE);
        android.os.PowerManager pm = (android.os.PowerManager)
                getSystemService(POWER_SERVICE);
        // name, tag, purpose, granted, grant action
        Object[][] rows = {
                {"Draw over other apps", "Required",
                        "The game bar, chips, crosshair and mini "
                                + "windows over your games.",
                        Settings.canDrawOverlays(this),
                        (Runnable) () -> startActivity(new Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:" + getPackageName())))},
                {"Usage access", "Recommended",
                        "Playtime figures, game detection and the "
                                + "watcher that opens the bar for you.",
                        GameData.hasUsageAccess(this),
                        (Runnable) () -> startActivity(new Intent(
                                Settings.ACTION_USAGE_ACCESS_SETTINGS))},
                {"Notification access", "Recommended",
                        "Music controls, quick reply, and holding "
                                + "alerts while you play.",
                        GxNotificationListener.connected(),
                        (Runnable) () -> startActivity(new Intent(
                                Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))},
                {"Ignore battery optimisation", "Recommended",
                        "Keeps the watcher alive between games "
                                + "instead of the phone putting it "
                                + "to sleep.",
                        pm != null && pm.isIgnoringBatteryOptimizations(
                                getPackageName()),
                        (Runnable) () -> startActivity(new Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:" + getPackageName())))},
                {"Do Not Disturb access", "Optional",
                        "Lets Game Focus actually silence the "
                                + "phone; without it, Focus still "
                                + "holds your alerts.",
                        nm != null && nm.isNotificationPolicyAccessGranted(),
                        (Runnable) () -> startActivity(new Intent(
                                Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))},
                {"Accessibility helper", "Optional",
                        "Macro playback, volume-key mapping and "
                                + "the full force-stop parade.",
                        GxAccessibilityService.connected(),
                        (Runnable) () -> startActivity(new Intent(
                                Settings.ACTION_ACCESSIBILITY_SETTINGS))},
        };
        int granted = 0;
        for (Object[] r : rows) {
            if ((Boolean) r[3]) granted++;
        }
        col.addView(body(granted + " of " + rows.length + " granted",
                TEXT, 14));
        for (Object[] r : rows) {
            final Runnable grant = (Runnable) r[4];
            boolean on = (Boolean) r[3];
            LinearLayout c = card();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = body((String) r[0], TEXT, 14.5f);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView tag = body((String) r[1],
                    "Required".equals(r[1]) ? DANGER : CYAN, 11);
            tag.setTypeface(Typeface.DEFAULT_BOLD);
            tag.setBackgroundResource(R.drawable.chip_bg);
            tag.setPadding(dp(8), dp(3), dp(8), dp(3));
            row.addView(tag);
            c.addView(row);
            c.addView(body((String) r[2], MUTED, 12));
            LinearLayout btnRow = new LinearLayout(this);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setGravity(Gravity.CENTER_VERTICAL);
            TextView st = body(on ? "Granted" : "Not granted",
                    on ? CYAN : MUTED, 12.5f);
            btnRow.addView(st, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (!on) {
                btnRow.addView(softButton("Grant", v -> grant.run()));
            }
            c.addView(btnRow);
            col.addView(c);
        }
        return col;
    }

    private View wizardGlassStep() {
        LinearLayout col = wizardColumn();
        boolean on = GxStore.of(this).glassOn();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.addView(glassTile(true, on));
        row.addView(glassTile(false, on));
        col.addView(row);
        LinearLayout c = card();
        c.addView(body("The honest trade-off", TEXT, 14));
        c.addView(body("Glass on: panels are frosted and "
                + "translucent — prettier, and a little more work "
                + "for the GPU on every frame they are up. Glass "
                + "off: panels are solid — lighter, cooler, "
                + "better battery. On a low-end phone, off is "
                + "the smoother ride; you can change this any "
                + "time by re-running the wizard from Settings.",
                MUTED, 12.5f));
        col.addView(c);
        return col;
    }

    private View glassTile(final boolean glass, boolean currentOn) {
        boolean selected = glass == currentOn;
        LinearLayout tile = new LinearLayout(this);
        tile.setOrientation(LinearLayout.VERTICAL);
        tile.setPadding(dp(10), dp(10), dp(10), dp(10));
        tile.setBackgroundResource(selected
                ? R.drawable.card_glow : R.drawable.card_bg);
        // A little sample panel wearing the choice.
        LinearLayout sample = new LinearLayout(this);
        sample.setOrientation(LinearLayout.VERTICAL);
        sample.setBackgroundResource(glass
                ? R.drawable.frost_bg : R.drawable.card_bg);
        sample.setPadding(dp(10), dp(8), dp(10), dp(8));
        sample.addView(body("In-game panel", TEXT, 12));
        sample.addView(body(glass ? "Frosted and translucent"
                : "Solid and flat", MUTED, 11));
        tile.addView(sample, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(64)));
        TextView name = body(glass ? "Glass on" : "Glass off",
                selected ? TEXT : MUTED, 14);
        name.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams nlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        nlp.topMargin = dp(8);
        tile.addView(name, nlp);
        tile.setOnClickListener(v -> {
            GxStore.of(this).setGlassOn(glass);
            detailPkg = "wizard";
            openPage(wizardPage());
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.leftMargin = dp(4);
        lp.rightMargin = dp(4);
        tile.setLayoutParams(lp);
        return tile;
    }

    private View wizardPanelStep() {
        LinearLayout col = wizardColumn();
        int current = GxStore.of(this).panelStyle();
        for (int i = 0; i < PanelStyles.COUNT; i++) {
            final int pick = i;
            boolean selected = i == current;
            LinearLayout c = card();
            if (selected) c.setBackgroundResource(R.drawable.card_glow);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = body(PanelStyles.NAMES[i], TEXT, 15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (selected) {
                TextView st = body("IN USE", CYAN, 11.5f);
                st.setTypeface(Typeface.DEFAULT_BOLD);
                row.addView(st);
            }
            c.addView(row);
            c.addView(body(PanelStyles.DESCRIPTIONS[i], MUTED, 12));
            c.addView(panelPreview(pick));
            c.setOnClickListener(v -> {
                GxStore.of(this).setPanelStyle(pick);
                detailPkg = "wizard";
                openPage(wizardPage());
            });
            col.addView(c);
        }
        return col;
    }

    /** A pocket-size preview of a panel style, built from
     *  the style's own surfaces: three mini tiles for the
     *  classic shapes, a slim deck slab for the Deck. */
    private View panelPreview(int style) {
        LinearLayout prev = new LinearLayout(this);
        prev.setOrientation(LinearLayout.HORIZONTAL);
        prev.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        plp.topMargin = dp(8);
        prev.setLayoutParams(plp);
        if (PanelStyles.isDeck(style)) {
            TextView slab = body("CPU   ·   GX GALAXY   ·   GPU", TEXT, 11);
            slab.setGravity(Gravity.CENTER);
            slab.setBackground(new DeckDrawable());
            slab.setPadding(dp(14), dp(10), dp(14), dp(10));
            prev.addView(slab);
            return prev;
        }
        int bg = style == PanelStyles.COMPACT
                ? R.drawable.tile_bg_min
                : style == PanelStyles.CONTRAST
                        ? R.drawable.tile_bg_contrast
                        : R.drawable.tile_bg;
        for (String label : new String[]{"Record", "Shot", "Music"}) {
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            t.setGravity(Gravity.CENTER);
            t.setBackgroundResource(bg);
            t.setPadding(dp(8), dp(6), dp(8), dp(6));
            TextView tv = body(label, MUTED,
                    PanelStyles.tileTextSp(style));
            t.addView(tv);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            tlp.leftMargin = dp(3);
            tlp.rightMargin = dp(3);
            prev.addView(t, tlp);
        }
        return prev;
    }

    private View wizardScreenStep() {
        LinearLayout col = wizardColumn();
        int current = GxStore.of(this).screenMode();
        for (int i = 0; i < ScreenModes.COUNT; i++) {
            final int pick = i;
            boolean selected = i == current;
            LinearLayout c = card();
            if (selected) c.setBackgroundResource(R.drawable.card_glow);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = body(ScreenModes.NAMES[i], TEXT, 15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            row.addView(name, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            if (selected) {
                TextView st = body("IN USE", CYAN, 11.5f);
                st.setTypeface(Typeface.DEFAULT_BOLD);
                row.addView(st);
            }
            c.addView(row);
            c.addView(body(ScreenModes.DESCRIPTIONS[i], MUTED, 12.5f));
            c.setOnClickListener(v -> {
                GxStore.of(this).setScreenMode(pick);
                detailPkg = "wizard";
                openPage(wizardPage());
            });
            col.addView(c);
        }
        return col;
    }

    private View wizardDoneStep() {
        LinearLayout col = wizardColumn();
        GxStore store = GxStore.of(this);
        String name = store.playerName();
        LinearLayout c = card();
        c.addView(body("Your console at a glance", TEXT, 15));
        String[][] chips = {
                {"Player", name.isEmpty() ? "No name yet" : name},
                {"Access", PrivCaps.shellLive(PrivAccess.liveTier(this))
                        ? PrivAccess.liveTier(this).name()
                        : "No root"},
                {"Panel style", PanelStyles.name(store.panelStyle())},
                {"Screen mode", ScreenModes.name(store.screenMode())},
                {"Glass effect", store.glassOn() ? "On" : "Off"},
        };
        for (String[] chip : chips) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView k = body(chip[0], MUTED, 13);
            row.addView(k, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView v = body(chip[1], TEXT, 13.5f);
            v.setTypeface(Typeface.DEFAULT_BOLD);
            v.setBackgroundResource(R.drawable.chip_bg);
            v.setPadding(dp(10), dp(4), dp(10), dp(4));
            row.addView(v);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = dp(7);
            c.addView(row, rlp);
        }
        col.addView(c);
        col.addView(body("Press Start playing and the Lobby opens. "
                + "A short tour points at the good parts — skip it "
                + "if you would rather explore. Everything you "
                + "picked here can be changed later in Settings.",
                MUTED, 12.5f));
        return col;
    }

    // ---------------------------------------------------------------
    // CAREER (v0.11)
    // The player's own history as a landscape console page:
    // the week chart, the totals, the achievement frames and
    // a notes field per game. Everything is folded from the
    // session log on this phone (CareerStats + Achievements)
    // — no account, no server, nothing to compare against
    // anyone else.

    private View careerPage() {
        View page = pageColumn();
        final LinearLayout col = columnOf(page);
        final GxStore store = GxStore.of(this);
        col.addView(backRow("Career", () -> showTab(0)));

        List<GameStore.Session> sessions = GameStore.loadSessions(store);
        long tz = java.util.TimeZone.getDefault()
                .getOffset(System.currentTimeMillis());
        Achievements.Stats stats = Achievements.statsFrom(sessions, tz);
        java.util.Map<String, Integer> tiers =
                AchievementCenter.unlocked(this);
        if (tiers.isEmpty()) {
            // First visit before any evaluation ran (the seed
            // happens on resume / session end): evaluate now,
            // silently — the Career page shows the truth.
            tiers = Achievements.evaluate(stats);
        }

        // Player card: avatar, name, and the honour count.
        LinearLayout player = card();
        LinearLayout prow = new LinearLayout(this);
        prow.setOrientation(LinearLayout.HORIZONTAL);
        prow.setGravity(Gravity.CENTER_VERTICAL);
        prow.addView(playerAvatarView(52),
                new LinearLayout.LayoutParams(dp(52), dp(52)));
        LinearLayout ptexts = new LinearLayout(this);
        ptexts.setOrientation(LinearLayout.VERTICAL);
        String pname = store.playerName();
        TextView pn = body(pname.isEmpty() ? "Player" : pname, TEXT, 19);
        pn.setTypeface(Typeface.DEFAULT_BOLD);
        ptexts.addView(pn);
        int golds = 0, unlockedCount = 0;
        for (int t : tiers.values()) {
            if (t >= Achievements.TIER_GOLD) golds++;
            if (t > Achievements.TIER_NONE) unlockedCount++;
        }
        ptexts.addView(body(unlockedCount + " of "
                + Achievements.ALL.length + " achievements started · "
                + golds + " at Gold · " + stats.sessions
                + " sessions logged", MUTED, 12.5f));
        LinearLayout.LayoutParams ptlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        ptlp.leftMargin = dp(12);
        prow.addView(ptexts, ptlp);
        player.addView(prow);
        col.addView(player);

        // The week chart.
        col.addView(sectionTitle("Playtime — last 7 days"));
        LinearLayout chartCard = card();
        WeekChartView chart = new WeekChartView(this);
        long[] days = CareerStats.last7Days(sessions,
                System.currentTimeMillis(), tz);
        String[] labels = new String[7];
        java.text.SimpleDateFormat df =
                new java.text.SimpleDateFormat("EEE",
                        java.util.Locale.US);
        for (int i = 0; i < 7; i++) {
            long dayMs = System.currentTimeMillis()
                    - (6 - i) * 86_400_000L;
            labels[i] = df.format(new java.util.Date(dayMs));
        }
        int accentIdx = store.lobbyAccent();
        chart.setData(days, labels, LobbyTheme.accent(accentIdx),
                LobbyTheme.secondaryFor(accentIdx));
        chartCard.addView(chart, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(132)));
        chartCard.addView(body("Total, all time: "
                + fmtDuration(CareerStats.totalAll(sessions))
                + " · Today: "
                + fmtDuration(GameStore.totalPlaytimeToday(sessions,
                        GameData.dayStartMs())), MUTED, 12));
        col.addView(chartCard);

        // Per-game totals + notes.
        col.addView(sectionTitle("Your games"));
        List<CareerStats.GameTotal> totals =
                CareerStats.perGameTotals(sessions);
        if (totals.isEmpty()) {
            col.addView(body("No sessions logged yet — play a game "
                    + "with the watcher on and your career starts "
                    + "here.", MUTED, 12.5f));
        }
        for (final CareerStats.GameTotal gt : totals) {
            LinearLayout c = card();
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            Drawable icon = iconOf(gt.pkg);
            if (icon != null) {
                ImageView iv = new ImageView(this);
                iv.setImageDrawable(icon);
                row.addView(iv, new LinearLayout.LayoutParams(
                        dp(36), dp(36)));
            }
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(body(GameData.labelOf(this, gt.pkg), TEXT, 14));
            texts.addView(body(fmtDuration(gt.totalMs) + " · "
                    + gt.sessions + (gt.sessions == 1
                            ? " session" : " sessions"), MUTED, 12));
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
            tlp.leftMargin = dp(10);
            row.addView(texts, tlp);
            c.addView(row);
            final EditText note = new EditText(this);
            note.setText(store.gameNote(gt.pkg));
            note.setHint("Notes for this game — builds, settings, "
                    + "things to remember…");
            note.setTextColor(TEXT);
            note.setHintTextColor(MUTED);
            note.setTextSize(13);
            note.setMinLines(1);
            note.setMaxLines(4);
            c.addView(note);
            c.addView(softButton("Save note", v -> {
                store.setGameNote(gt.pkg, note.getText().toString());
                toast("Note saved.");
            }));
            col.addView(c);
        }

        // Achievements grid.
        col.addView(sectionTitle("Achievements"));
        GridLayout grid = new GridLayout(this);
        grid.setColumnCount(3);
        for (Achievements.Def def : Achievements.ALL) {
            int tier = tiers.getOrDefault(def.id, 0);
            long metric = Achievements.metric(def, stats);
            long next = Achievements.nextThreshold(def, tier);
            LinearLayout cell = new LinearLayout(this);
            cell.setOrientation(LinearLayout.VERTICAL);
            cell.setPadding(dp(10), dp(10), dp(10), dp(10));
            android.graphics.drawable.GradientDrawable cellBg =
                    new android.graphics.drawable.GradientDrawable();
            cellBg.setColor(CARD);
            cellBg.setCornerRadius(dp(14));
            cellBg.setStroke(dp(2), Achievements.tierColor(tier));
            cell.setBackground(cellBg);
            TextView an = body(def.name, TEXT, 13.5f);
            an.setTypeface(Typeface.DEFAULT_BOLD);
            cell.addView(an);
            TextView at = body(Achievements.tierName(tier),
                    Achievements.tierColor(tier), 12);
            at.setTypeface(Typeface.DEFAULT_BOLD);
            cell.addView(at);
            String progress;
            if (next < 0) {
                progress = "Complete — " + achFigure(def, metric);
            } else if (def == Achievements.MARATHON
                    || def == Achievements.PLAYTIME) {
                progress = fmtDuration(metric) + " of "
                        + fmtDuration(next) + " " + def.unit;
            } else {
                progress = metric + " of " + next + " " + def.unit;
            }
            cell.addView(body(progress, MUTED, 11.5f));
            GridLayout.LayoutParams glp = new GridLayout.LayoutParams();
            glp.width = 0;
            glp.columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f);
            glp.setMargins(dp(4), dp(4), dp(4), dp(4));
            cell.setLayoutParams(glp);
            grid.addView(cell);
        }
        col.addView(grid);
        return page;
    }

    /** A duration-flavoured figure for a finished card. */
    private String achFigure(Achievements.Def def, long metric) {
        if (def == Achievements.MARATHON
                || def == Achievements.PLAYTIME) {
            return fmtDuration(metric) + " " + def.unit;
        }
        return metric + " " + def.unit;
    }

    // ---------------------------------------------------------------
    // COACH-MARK TOUR (v0.11)
    // After the wizard, a short walk over the Lobby's good
    // parts: the games rail, BOOST & PLAY, Character, Career,
    // Settings. Targets are measured on the Lobby as built —
    // whichever surface (console or classic) is showing
    // supplies them; a step whose target is not on screen is
    // skipped rather than pointed at nothing.

    private void startTour() {
        if (tourView != null) return;
        if (detailPkg != null || currentTab != 0) return;
        List<TourView.Step> steps = new ArrayList<>();
        addTourStep(steps, tourRailView, "Your games",
                "Your library lives down this side. Tap a game "
                        + "to feature it; add more from the "
                        + "Games tab.");
        addTourStep(steps, tourBoostView, "Boost & Play",
                "One tap: the clean-up runs as a launch "
                        + "sequence, the game's profile applies, "
                        + "and the game opens with the console "
                        + "riding along.");
        addTourStep(steps, tourCharView, "Your companion",
                "She rides into your games with you. Change "
                        + "her look, her lines and her packs "
                        + "here.");
        addTourStep(steps, tourCareerView, "Your career",
                "Playtime charts, achievements and your notes "
                        + "for each game — your history, kept on "
                        + "this phone.");
        addTourStep(steps, tourSettingsView != null
                        ? tourSettingsView
                        : (tabBar != null && tabBar.getChildCount() > 2
                                ? tabBar.getChildAt(2) : null),
                "Settings",
                "Every switch lives here — the watcher, access "
                        + "modes, the game bar's style, backups, "
                        + "and this tour again whenever you want "
                        + "it.");
        if (steps.isEmpty()) {
            GxStore.of(this).setTourDone(true);
            return;
        }
        final ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        tourView = new TourView(this, steps, this::endTour);
        decor.addView(tourView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void addTourStep(List<TourView.Step> steps, View target,
                             String title, String text) {
        if (target == null || !target.isAttachedToWindow()) return;
        int[] loc = new int[2];
        target.getLocationInWindow(loc);
        if (target.getWidth() <= 0 || target.getHeight() <= 0) return;
        steps.add(new TourView.Step(new android.graphics.RectF(
                loc[0], loc[1],
                loc[0] + target.getWidth(),
                loc[1] + target.getHeight()), title, text));
    }

    // ---------------------------------------------------------------
    // ACCESS MODE

    /**
     * The three ways in — No root, Shizuku, Root — with live
     * detection, the mode that is actually active, a setup
     * guide per mode, and the honest feature matrix
     * (AccessMatrix, folded with the live tier by PrivCaps).
     */
    /** Run shell commands through the live helper on a
     *  background thread; the toast reports what actually
     *  happened. A dead helper degrades to a plain note. */
    private void privExec(final String doneMsg,
                          final String... commands) {
        new Thread(() -> {
            boolean ok = true;
            try {
                PrivBackend backend = PrivAccess.backend(this);
                for (String cmd : commands) {
                    if (cmd == null) {
                        ok = false;
                        continue;
                    }
                    ShellProtocol.Result r = backend.exec(cmd);
                    if (r == null || r.exitCode != 0) ok = false;
                }
            } catch (Throwable failed) {
                PrivAccess.invalidate();
                ok = false;
            }
            final boolean done = ok;
            ui.post(() -> toast(done ? doneMsg
                    : "The shell helper could not do that — it may "
                            + "have stopped. Check Access mode."));
        }, "gx-priv").start();
    }

    /**
     * The per-game shell extras (v0.5): refresh-rate and DPI
     * picks that apply when a session for this game starts
     * (and are put back when it ends), plus freeze/thaw for
     * parking the game completely. Without a live helper the
     * card says so and links to Access mode — no dead buttons.
     */
    private View shellExtrasCard(final String pkg) {
        final GxStore store = GxStore.of(this);
        LinearLayout rc = card();
        PrivCaps.Tier tier = PrivAccess.liveTier(this);
        if (!PrivCaps.shellLive(tier)) {
            rc.addView(body("Force refresh rate, DPI, freezing and the "
                    + "other deep tools need the shell helper (Shizuku "
                    + "or Root). No helper is live right now — set one "
                    + "up in Access mode and these open up. Everything "
                    + "else on this page works without it.", MUTED, 12.5f));
            rc.addView(softButton("Open Access mode", v -> {
                detailPkg = "access";
                openPage(accessModePage());
            }));
            return rc;
        }
        rc.addView(body("Shell helper live (" + tier.name() + "). The "
                + "refresh-rate and DPI picks below apply when a "
                + "session for this game starts, and are put back "
                + "when the session ends.", MUTED, 12.5f));
        final GameStore.Profile profile =
                GameStore.loadProfile(store, pkg);

        final int hz = store.get("hz_" + pkg) == null ? 0
                : parseIntSafe(store.get("hz_" + pkg));
        rc.addView(body("Refresh rate: "
                + (hz > 0 ? "force " + hz + " Hz" : "not forced"),
                TEXT, 13.5f));
        LinearLayout hzRow = new LinearLayout(this);
        hzRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final int pick : new int[]{0, 60, 90, 120, 144}) {
            Button b = softButton(pick == 0 ? "Off" : pick + " Hz",
                    v -> {
                        store.put("hz_" + pkg,
                                Integer.toString(pick));
                        toast(pick == 0
                                ? "Refresh rate will not be forced "
                                        + "for this game."
                                : "Will force " + pick + " Hz when "
                                        + "this game starts.");
                        if (pkg.equals(detailPkg)) {
                            openGameDetail(pkg);
                        }
                    });
            hzRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        rc.addView(hzRow);

        final int dpi = store.get("dpi_" + pkg) == null ? 0
                : parseIntSafe(store.get("dpi_" + pkg));
        rc.addView(body("Screen DPI (device-wide while this game "
                + "runs): " + (dpi > 0 ? Integer.toString(dpi)
                : "default"), TEXT, 13.5f));
        LinearLayout dpiRow = new LinearLayout(this);
        dpiRow.setOrientation(LinearLayout.HORIZONTAL);
        for (final int pick : new int[]{0, 320, 360, 400, 440}) {
            Button b = softButton(pick == 0 ? "Off" : Integer.toString(pick),
                    v -> {
                        store.put("dpi_" + pkg,
                                Integer.toString(pick));
                        toast(pick == 0
                                ? "DPI will stay default for this game."
                                : "Will set DPI " + pick + " when "
                                        + "this game starts.");
                        if (pkg.equals(detailPkg)) {
                            openGameDetail(pkg);
                        }
                    });
            dpiRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        rc.addView(dpiRow);

        // Hunt Mode (v0.9): the shell-tier colour lens.
        rc.addView(body("Hunt Mode lens: "
                + HuntMode.name(profile.huntPreset), TEXT, 13.5f));
        LinearLayout huntRow = new LinearLayout(this);
        huntRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < HuntMode.NAMES.length; i++) {
            final int pick = i;
            Button b = new Button(this);
            b.setText(HuntMode.NAMES[i]);
            b.setAllCaps(false);
            b.setTextSize(10.5f);
            b.setBackgroundResource(profile.huntPreset == i
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(Color.WHITE);
            b.setOnClickListener(v -> {
                profile.huntPreset = pick;
                GameStore.saveProfile(store, pkg, profile);
                toast(pick == HuntMode.OFF
                        ? "Hunt Mode is off for this game."
                        : "Hunt Mode: " + HuntMode.name(pick)
                                + " — applies when this game's "
                                + "session starts.");
                if (pkg.equals(detailPkg)) openGameDetail(pkg);
            });
            huntRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        rc.addView(huntRow);
        rc.addView(body("LOUD AND HONEST: the lens is not an "
                + "overlay. The helper rewrites the display's "
                + "colour matrix in SurfaceFlinger, so the tint "
                + "covers the WHOLE screen — game, notifications, "
                + "everything — for as long as the session "
                + "runs. When the session ends, Gx Galaxy writes "
                + "the identity matrix back; if a session ever "
                + "dies first, the restore happens at the next "
                + "launch instead. Shell helper only.", MUTED, 12));

        // Dexopt (v0.7): ask Android to pre-compile this
        // game's code with the speed-profile compiler.
        rc.addView(softButton("Optimize this game (dexopt)", v -> {
            privExec("Compiled — the game may start faster now.",
                    PrivCommands.compileSpeedProfile(pkg));
        }));
        rc.addView(body("Pre-compiling can make the game start "
                + "faster. It never touches saves, data or "
                + "settings — only the compiled code Android "
                + "keeps for the game.", MUTED, 12));

        // Texture Quality via ANGLE (Wave 4): the honest,
        // public slice of what other apps call a texture
        // setting — the system's own ANGLE driver-selection
        // lists. Per game: render through ANGLE, stay native,
        // or leave the system default. Written through the
        // helper; read back the same way. Vulkan games ignore
        // these lists (they are not GL games), and the
        // beta-grade ANGLE feature overrides some apps write
        // are deliberately NOT offered — per-ROM, unstable.
        rc.addView(body("Texture Quality (ANGLE): the system's "
                + "GL driver choice for this game. ANGLE can "
                + "smooth out some OpenGL ES games; Native is "
                + "the phone maker's own driver. Vulkan games "
                + "ignore this completely.", MUTED, 12.5f));
        final TextView angleStatus = body("Reading the current "
                + "setting…", TEXT, 12.5f);
        rc.addView(angleStatus);
        new Thread(() -> {
            ShellProtocol.Result rp = PrivAccess.execOrNull(this,
                    PrivCommands.settingsGetGlobal(AngleSettings.KEY_PKGS));
            ShellProtocol.Result rv = PrivAccess.execOrNull(this,
                    PrivCommands.settingsGetGlobal(AngleSettings.KEY_VALUES));
            final String status = AngleSettings.statusName(
                    AngleSettings.statusOf(
                            rp == null ? null : rp.output,
                            rv == null ? null : rv.output, pkg));
            ui.post(() -> angleStatus.setText("Now: " + status));
        }, "gx-angle-read").start();
        LinearLayout angleRow = new LinearLayout(this);
        angleRow.setOrientation(LinearLayout.HORIZONTAL);
        final String[] angleLabels = {"System default", "ANGLE", "Native"};
        // "System default" is a null choice: the package
        // leaves the lists entirely, which is exactly the
        // state the status line calls "System decides".
        final String[] angleValues = {
                null, AngleSettings.VALUE_ANGLE,
                AngleSettings.VALUE_NATIVE};
        for (int ai = 0; ai < angleLabels.length; ai++) {
            final String choice = angleValues[ai];
            Button b = new Button(this);
            b.setText(angleLabels[ai]);
            b.setTextSize(11.5f);
            b.setOnClickListener(v -> new Thread(() -> {
                ShellProtocol.Result rp = PrivAccess.execOrNull(this,
                        PrivCommands.settingsGetGlobal(
                                AngleSettings.KEY_PKGS));
                ShellProtocol.Result rv = PrivAccess.execOrNull(this,
                        PrivCommands.settingsGetGlobal(
                                AngleSettings.KEY_VALUES));
                String[] next = AngleSettings.withChoice(
                        rp == null ? null : rp.output,
                        rv == null ? null : rv.output, pkg, choice);
                ShellProtocol.Result w1 = null;
                ShellProtocol.Result w2 = null;
                if (next != null) {
                    w1 = PrivAccess.execOrNull(this,
                            PrivCommands.anglePkgsPut(next[0]));
                    w2 = PrivAccess.execOrNull(this,
                            PrivCommands.angleValuesPut(next[1]));
                }
                final boolean ok = w1 != null && w1.exitCode == 0
                        && w2 != null && w2.exitCode == 0;
                ui.post(() -> {
                    toast(ok
                            ? "ANGLE choice saved for this game — "
                                    + "it applies the next time the "
                                    + "game starts."
                            : "That setting could not be written "
                                    + "on this phone.");
                    if (pkg.equals(detailPkg)) openGameDetail(pkg);
                });
            }, "gx-angle-write").start());
            angleRow.addView(b, new LinearLayout.LayoutParams(
                    0, WindowManager.LayoutParams.WRAP_CONTENT, 1));
        }
        rc.addView(angleRow);
        rc.addView(body("Frame Generation: not available — "
                + "and not faked. Inventing in-between frames "
                + "needs vendor/system support inside the "
                + "phone's graphics stack; an app cannot add "
                + "it. There is no frame-generation switch "
                + "anywhere in Gx Galaxy.", MUTED, 12));

        boolean frozen = false;
        try {
            int state = getPackageManager()
                    .getApplicationEnabledSetting(pkg);
            frozen = state == android.content.pm.PackageManager
                    .COMPONENT_ENABLED_STATE_DISABLED
                    || state == android.content.pm.PackageManager
                            .COMPONENT_ENABLED_STATE_DISABLED_USER;
        } catch (Throwable ignored) {
        }
        rc.addView(body(frozen
                ? "This game is FROZEN: it cannot run or update "
                        + "until thawed."
                : "Freeze parks this game completely — it cannot "
                        + "run at all until thawed.", MUTED, 12.5f));
        if (frozen) {
            rc.addView(softButton("Thaw this game", v -> {
                privExec("Thawed — the game can run again.",
                        PrivCommands.unfreeze(pkg));
                ui.postDelayed(() -> {
                    if (pkg.equals(detailPkg)) openGameDetail(pkg);
                }, 900);
            }));
        } else {
            rc.addView(softButton("Freeze this game", v -> {
                cardBuilder()
                        .setTitle("Freeze this game?")
                        .setMessage("A frozen game cannot open, run "
                                + "in the background, or update until "
                                + "you thaw it here. Your saves and "
                                + "data are not touched.")
                        .setPositiveButton("Freeze", (d, w) -> {
                            privExec("Frozen — the game is parked.",
                                    PrivCommands.freeze(pkg));
                            ui.postDelayed(() -> {
                                if (pkg.equals(detailPkg)) {
                                    openGameDetail(pkg);
                                }
                            }, 900);
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }));
        }
        return rc;
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Throwable e) {
            return 0;
        }
    }

    /** The live tier the matrix cards are drawn against;
     *  set by accessModePage() before it builds them. */
    private PrivCaps.Tier matrixTier = PrivCaps.Tier.NONE;

    private View accessModePage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Choose a mode", () -> showTab(2)));
        col.addView(sub("Three ways in. No root is the default and everything works. The family's shell helper (new in v0.5) lets Shizuku or Root unlock the deeper tools — true FPS, one-tap force-stop boost, freeze, cache trim and more. This page detects both helpers live and says plainly what each can do."));

        final String mode = PrivAccess.mode(this);
        final PrivAccess.ShizukuStatus shizuku =
                PrivAccess.shizukuStatusCached(this);
        final boolean rootReady = PrivAccess.rootAvailableCached(this);
        final boolean rootChecked = PrivAccess.rootChecked(this);
        matrixTier = PrivAccess.liveTier(this);

        col.addView(sectionTitle("Your mode now"));
        col.addView(modeStatusCard("No root",
                PrivAccess.MODE_NOROOT.equals(mode) ? "ACTIVE" : "READY",
                PrivAccess.MODE_NOROOT.equals(mode) ? CYAN : MUTED,
                "Always available. Everything works through Android's own permissions, each granted by you in Setup — permissions."));
        if (!PrivAccess.MODE_NOROOT.equals(mode)) {
            col.addView(softButton("Use No root", v -> {
                PrivAccess.setMode(this, PrivAccess.MODE_NOROOT);
                openPage(accessModePage());
                toast("No root mode is on. The helper is not used.");
            }));
        }

        String shizukuState;
        int shizukuColor = MUTED;
        String shizukuBody;
        switch (shizuku) {
            case READY:
                shizukuState = PrivAccess.MODE_SHIZUKU.equals(mode)
                        ? "ACTIVE" : "READY";
                shizukuColor = PrivAccess.MODE_SHIZUKU.equals(mode)
                        ? CYAN : TEXT;
                shizukuBody = "Shizuku is running and Gx Galaxy is allowed. "
                        + "The shell helper answers — true FPS, force-stop "
                        + "boost, freeze and the other shell tools are live "
                        + "when this mode is picked.";
                break;
            case NEEDS_PERMISSION:
                shizukuState = "NEEDS YOUR OK";
                shizukuBody = "Shizuku is running, but Gx Galaxy is not "
                        + "allowed yet. Tap the button and allow the "
                        + "request — denial is fine too; everything keeps "
                        + "working in No root mode.";
                break;
            case NOT_RUNNING:
                shizukuState = "NOT RUNNING";
                shizukuBody = "Shizuku is installed but not started. Open "
                        + "the Shizuku app and start it (after every phone "
                        + "restart too), then come back here.";
                break;
            default:
                shizukuState = "NOT INSTALLED";
                shizukuBody = "The Shizuku app is not on this phone. It is "
                        + "free — the setup guide below walks through it. "
                        + "Gx Galaxy works fully without it.";
                break;
        }
        col.addView(modeStatusCard("Shizuku", shizukuState, shizukuColor,
                shizukuBody));
        if (shizuku == PrivAccess.ShizukuStatus.NEEDS_PERMISSION) {
            col.addView(softButton("Allow Gx Galaxy in Shizuku", v -> {
                PrivAccess.requestShizukuPermission(REQ_SHIZUKU);
                toast("Watch for Shizuku's permission question.");
            }));
        }
        if (shizuku == PrivAccess.ShizukuStatus.READY
                && !PrivAccess.MODE_SHIZUKU.equals(mode)) {
            col.addView(softButton("Use Shizuku", v -> {
                PrivAccess.setMode(this, PrivAccess.MODE_SHIZUKU);
                openPage(accessModePage());
                toast("Shizuku mode is on — the shell tools are live.");
            }));
        }

        String rootState;
        int rootColor = MUTED;
        String rootBody;
        if (rootReady) {
            rootState = PrivAccess.MODE_ROOT.equals(mode)
                    ? "ACTIVE" : "READY";
            rootColor = PrivAccess.MODE_ROOT.equals(mode) ? CYAN : TEXT;
            rootBody = "Root answered the last check. The root helper "
                    + "does everything the Shizuku helper does, plus the "
                    + "CPU governor.";
        } else if (rootChecked) {
            rootState = "NOT FOUND";
            rootBody = "The last check found no root (or it was not "
                    + "allowed). If you root this phone later, check "
                    + "again here.";
        } else {
            rootState = "NOT CHECKED";
            rootBody = "Gx Galaxy has not asked yet. Checking runs "
                    + "`su` once — your root app (Magisk) will ask if "
                    + "Gx Galaxy may use root; that question is the "
                    + "check working.";
        }
        col.addView(modeStatusCard("Root", rootState, rootColor, rootBody));
        col.addView(softButton(rootChecked ? "Check for root again"
                : "Check for root", v -> {
            toast("Checking — your root app may ask about Gx Galaxy.");
            new Thread(() -> {
                boolean ok = PrivAccess.detectRoot(this);
                ui.post(() -> {
                    if ("access".equals(detailPkg)) {
                        openPage(accessModePage());
                    }
                    toast(ok ? "Root answered — it is ready to use."
                            : "No root answered. No root mode "
                                    + "keeps working as always.");
                });
            }, "gx-root-check").start();
        }));
        if (rootReady && !PrivAccess.MODE_ROOT.equals(mode)) {
            col.addView(softButton("Use Root", v -> {
                PrivAccess.setMode(this, PrivAccess.MODE_ROOT);
                openPage(accessModePage());
                toast("Root mode is on — the shell tools are live.");
            }));
        }
        col.addView(softButton("Refresh status", v -> {
            new Thread(() -> {
                PrivAccess.shizukuStatus(this);
                ui.post(() -> {
                    if ("access".equals(detailPkg)) {
                        openPage(accessModePage());
                    }
                });
            }, "gx-access-refresh").start();
        }));

        col.addView(sectionTitle("Set up each mode"));

        LinearLayout nr = card();
        TextView nrt = body("No root — set up in Setup", TEXT, 15);
        nrt.setTypeface(Typeface.DEFAULT_BOLD);
        nr.addView(nrt);
        nr.addView(body("No extra app, no root — just Android's own permission screens, each one approved by you. Open Setup — permissions and turn on what you want:", MUTED, 12.5f));
        nr.addView(stepsText(new String[]{
                "Draw over apps — the game bar, chips, crosshair and mini windows.",
                "Usage access — playtime figures, game detection, the watcher, and the recent-apps list the force-stop parade works from.",
                "Notification access — music controls, quick reply, and Game Focus holding notifications during a game.",
                "Do Not Disturb access — Game Focus can actually change DND (without it, Game Focus still holds notifications).",
                "Accessibility helper — macro playback, volume-key mapping, and the Performance force-stop parade (it taps Force stop on App Info pages for you, and reads window text only while a parade runs, only to find that button).",
                "Ignore battery optimisation — keeps the watcher alive between games.",
        }));
        nr.addView(softButton("Open Setup — permissions", v -> {
            detailPkg = "setup";
            openPage(setupPage());
        }));
        col.addView(nr);

        LinearLayout sh = card();
        TextView sht = body("Shizuku — the guide, ready for the helper", TEXT, 15);
        sht.setTypeface(Typeface.DEFAULT_BOLD);
        sh.addView(sht);
        sh.addView(body("Shizuku is a free helper app. While it is running, apps you allow can use some of the shell's powers — no root needed. You only need to start it again after the phone restarts. Gx Galaxy's helper is built in (v0.5): once Shizuku is running, allow Gx Galaxy's request and pick “Use Shizuku” at the top of this page.", MUTED, 12.5f));
        sh.addView(stepsText(new String[]{
                "Install the Shizuku app — it is free on the Play Store.",
                "Turn on Developer options: open Settings, tap “About phone”, then tap “Build number” 7 times.",
                "In Settings, open “Developer options” and turn on “Wireless debugging”.",
                "Open Shizuku and tap “Start via Wireless debugging”, then tap “Pairing”.",
                "Go to “Wireless debugging”, tap “Pair device with pairing code”, and type the code you see into Shizuku's pairing notification.",
                "Back in Shizuku, tap “Start”.",
                "Come back to this page, tap “Allow Gx Galaxy in Shizuku” if it shows, then “Use Shizuku”.",
        }));
        col.addView(sh);

        LinearLayout rt = card();
        TextView rtt = body("Root — the deepest way in", TEXT, 15);
        rtt.setTypeface(Typeface.DEFAULT_BOLD);
        rt.addView(rtt);
        rt.addView(body("Root means this phone lets chosen apps act with the system's own powers — usually through Magisk. Gx Galaxy's root helper (v0.5) force-stops apps for a deeper boost, reads a game's real FPS, and — root only — sets the CPU governor.", MUTED, 12.5f));
        rt.addView(stepsText(new String[]{
                "Root the phone with Magisk — that part happens outside Gx Galaxy, and it is your call.",
                "On this page, tap “Check for root”.",
                "Your root app will ask if Gx Galaxy may use root. On Magisk, the question pops up by itself.",
                "Tap “Grant”. If you do not want to be asked every time, choose the option that remembers your answer.",
                "Then tap “Use Root” at the top of this page.",
        }));
        rt.addView(body("No root on this phone? Shizuku does most of the same jobs without root.", MUTED, 12.5f));
        col.addView(rt);

        col.addView(sectionTitle("Game detection"));
        LinearLayout det = card();
        if (!GxStore.of(this).watcherOn()) {
            det.addView(body("The watcher is off, so nothing is "
                    + "detecting games right now. Turn it on in "
                    + "Settings and this line reports how "
                    + "detection runs.", TEXT, 13));
        } else if (GameWatcherService.DETECTION_EVENTS.equals(
                GameWatcherService.detection())) {
            det.addView(body("Event-driven detection is live: "
                    + "the shell helper's process observer tells "
                    + "Gx Galaxy the moment a game opens or "
                    + "closes — sessions start and end on the "
                    + "event, not on a timer.", TEXT, 13));
        } else {
            det.addView(body("Detection is polling: the watcher "
                    + "checks the foreground app every 2 seconds. "
                    + "Event-driven detection (v0.9) needs the "
                    + "shell helper live and able to register its "
                    + "process observer — when that works, the "
                    + "watcher switches by itself and this line "
                    + "says so.", TEXT, 13));
        }
        col.addView(det);

        col.addView(sectionTitle("What each mode can do"));
        col.addView(body("Every feature, once, with its mark per mode — the same marks the app itself lives by.", MUTED, 12.5f));
        for (AccessMatrix.Row row : AccessMatrix.ROWS) {
            col.addView(matrixCard(row));
        }
        return page;
    }

    /**
     * AOSP recipe (v0.9): the session tweaks Gx Galaxy
     * applies, written out as a plain shell script the user
     * can copy, inspect and run BY HAND on their own device.
     * The page generates text only — it never runs it.
     */
    private View aospRecipePage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("AOSP recipe", () -> showTab(2)));
        col.addView(sub("Every system tweak Gx Galaxy's modes "
                + "apply, written out as a shell script — for a "
                + "rooted user who would rather apply and "
                + "inspect them by hand. Gx Galaxy only writes "
                + "this text; it never runs it. Run it yourself, "
                + "line by line if you like, on your own device "
                + "and at your own risk."));
        final GxStore store = GxStore.of(this);
        List<AospRecipe.Tweak> tweaks = new ArrayList<>();
        String savedGov = store.get("gov_saved");
        if (savedGov != null && !savedGov.isEmpty()) {
            tweaks.add(new AospRecipe.Tweak(
                    "CPU governor — Performance and Max+ set "
                            + "it to performance; the value found "
                            + "first was " + savedGov,
                    "for c in 0 1 2 3 4 5 6 7; do echo performance"
                            + " > /sys/devices/system/cpu/cpu$c"
                            + "/cpufreq/scaling_governor; done",
                    "for c in 0 1 2 3 4 5 6 7; do echo " + savedGov
                            + " > /sys/devices/system/cpu/cpu$c"
                            + "/cpufreq/scaling_governor; done"));
        }
        String tcpPick = store.get("kernel_tcp_name");
        if (tcpPick != null && !tcpPick.isEmpty()) {
            String restoreTcp = store.get("kernel_saved_tcp");
            tweaks.add(new AospRecipe.Tweak(
                    "TCP congestion control (Kernel depth pick)",
                    "echo " + tcpPick + " > "
                            + KernelNodes.TCP_CURRENT_PATH,
                    restoreTcp != null && !restoreTcp.isEmpty()
                            ? "echo " + restoreTcp + " > "
                                    + KernelNodes.TCP_CURRENT_PATH
                            : "# no earlier value was saved; the "
                                    + "phone's default is usually "
                                    + "cubic"));
        }
        String ioDev = store.get("kernel_io_device");
        String ioPick = store.get("kernel_io_name");
        if (ioDev != null && ioPick != null) {
            String restoreIo = store.get("kernel_saved_io");
            tweaks.add(new AospRecipe.Tweak(
                    "I/O scheduler on " + ioDev
                            + " (Kernel depth pick)",
                    "echo " + ioPick + " > "
                            + KernelNodes.ioSchedulerPath(ioDev),
                    restoreIo != null && !restoreIo.isEmpty()
                            ? "echo " + restoreIo + " > "
                                    + KernelNodes.ioSchedulerPath(ioDev)
                            : "# no earlier value was saved"));
        }
        tweaks.add(new AospRecipe.Tweak(
                "Freeform floating windows (the floating-apps "
                        + "feature turns these on and restores "
                        + "your exact prior values; by hand, "
                        + "deleting the keys returns most phones "
                        + "to their default)",
                "settings put global enable_freeform_support 1\n"
                        + "settings put global "
                        + "force_resizable_activities 1",
                "settings delete global enable_freeform_support\n"
                        + "settings delete global "
                        + "force_resizable_activities"));
        for (GameData.GameInfo g : GameData.library(this)) {
            String label = g.label == null || g.label.isEmpty()
                    ? g.pkg : g.label;
            int hz = store.get("hz_" + g.pkg) == null ? 0
                    : parseIntSafe(store.get("hz_" + g.pkg));
            if (hz > 0) {
                String[] set = PrivCommands.refreshRateSet(hz);
                String[] clear = PrivCommands.refreshRateClear();
                if (set != null && clear != null) {
                    tweaks.add(new AospRecipe.Tweak(
                            label + " — forced refresh rate "
                                    + hz + " Hz (a display-wide "
                                    + "setting while the session runs)",
                            String.join("\n", set),
                            String.join("\n", clear)));
                }
            }
            int dpi = store.get("dpi_" + g.pkg) == null ? 0
                    : parseIntSafe(store.get("dpi_" + g.pkg));
            if (dpi > 0) {
                String set = PrivCommands.densitySet(dpi);
                String reset = PrivCommands.densityReset();
                if (set != null && reset != null) {
                    tweaks.add(new AospRecipe.Tweak(
                            label + " — DPI " + dpi, set, reset));
                }
            }
            GameStore.Profile prof =
                    GameStore.loadProfile(store, g.pkg);
            if (prof.huntPreset != HuntMode.OFF) {
                String[] hunt = PrivCommands.huntApply(prof.huntPreset);
                String[] huntBack = PrivCommands.huntReset();
                if (hunt != null && huntBack != null) {
                    tweaks.add(new AospRecipe.Tweak(
                            label + " — Hunt Mode lens ("
                                    + HuntMode.name(prof.huntPreset)
                                    + "); covers the whole screen "
                                    + "while the session runs",
                            String.join("\n", hunt),
                            String.join("\n", huntBack)));
                }
            }
        }
        final String script = AospRecipe.script(tweaks);
        LinearLayout c = card();
        TextView tv = body(script, TEXT, 12);
        tv.setTextIsSelectable(true);
        tv.setTypeface(Typeface.MONOSPACE);
        c.addView(tv);
        col.addView(c);
        col.addView(softButton("Copy the script", v -> {
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData
                        .newPlainText("Gx Galaxy AOSP recipe", script));
                toast("Copied. Paste it wherever you keep "
                        + "your scripts.");
            }
        }));
        col.addView(softButton("Share the script", v -> {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, script);
            startActivity(Intent.createChooser(share,
                    "Share the AOSP recipe"));
        }));
        return page;
    }

    private View modeStatusCard(String name, String status, int statusColor,
                                String text) {
        LinearLayout c = card();
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = body(name, TEXT, 15);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(t, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView s = body(status, statusColor, 12);
        s.setTypeface(Typeface.DEFAULT_BOLD);
        row.addView(s);
        c.addView(row);
        c.addView(body(text, MUTED, 12.5f));
        return c;
    }

    /** Numbered steps, family tutorial style. */
    private TextView stepsText(String[] steps) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < steps.length; i++) {
            if (i > 0) sb.append('\n');
            sb.append(i + 1).append(".  ").append(steps[i]);
        }
        TextView t = body(sb.toString(), TEXT, 13);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        t.setLayoutParams(lp);
        return t;
    }

    private View matrixCard(AccessMatrix.Row row) {
        LinearLayout c = card();
        TextView t = body(row.feature, TEXT, 14.5f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(t);
        String[] modeNames = {"No root", "Shizuku", "Root"};
        for (AccessMatrix.Mode mode : AccessMatrix.Mode.values()) {
            // The effective mark folds the live tier in: a mode
            // above the tier that actually answers reads
            // INACTIVE here, even though its capability is real.
            AccessMatrix.Mark mark =
                    PrivCaps.effectiveMark(row, mode, matrixTier);
            TextView line = body(modeNames[mode.ordinal()] + " — "
                    + markLabel(mark), markColor(mark), 12.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(6);
            c.addView(line, lp);
            String note = PrivCaps.effectiveNote(row, mode, matrixTier);
            if (!note.isEmpty()) c.addView(body(note, MUTED, 12));
        }
        return c;
    }

    private String markLabel(AccessMatrix.Mark mark) {
        switch (mark) {
            case WORKS:
                return "Works";
            case LIMITED:
                return "Limited";
            case NEEDS:
                return "Needs a stronger mode";
            case INACTIVE:
                return "Not the active way in";
            default:
                return "Not in this build yet";
        }
    }

    private int markColor(AccessMatrix.Mark mark) {
        switch (mark) {
            case WORKS:
                return CYAN;
            case LIMITED:
                return 0xFFFBBF24;
            default:
                return MUTED;
        }
    }

    // ---------------------------------------------------------------
    // SETTINGS

    /** Settings → Lobby theme (v0.4): the drawn space
     *  backgrounds and the accent that re-tints the reactor
     *  ring, the lobby gauges and BOOST & PLAY. Lobby-only:
     *  the in-game bar and wings keep the family palette. */
    // ---------------------------------------------------------------
    // BAR TRIGGER (v0.6)

    /** The five ways into the game bar, in EdgeSwipe order. */
    private static final String[] BAR_TRIGGER_NAMES = {
            "Floating icon",
            "Swipe up — from the bottom edge",
            "Swipe down — from the top edge",
            "Swipe left — from the right edge",
            "Swipe right — from the left edge",
    };

    private static final String[] BAR_TRIGGER_NOTES = {
            "The small G handle floats on the screen edge. "
                    + "Tap it to open the bar; drag it where "
                    + "you like and it stays there.",
            "A thin invisible strip along the bottom edge. "
                    + "Swipe up from it, into the game, and the "
                    + "bar opens.",
            "A thin invisible strip along the top edge. "
                    + "Swipe down from it and the bar opens.",
            "A thin invisible strip along the right edge. "
                    + "Swipe left from it and the bar opens.",
            "A thin invisible strip along the left edge. "
                    + "Swipe right from it and the bar opens.",
    };

    private static String barTriggerName(int trigger) {
        int i = EdgeSwipe.clamp(trigger);
        return BAR_TRIGGER_NAMES[i];
    }

    /**
     * Settings → "Open the game bar with" (mirrored in
     * Setup): a single-choice picker over the five triggers,
     * the "also show the floating icon" safety toggle, and
     * the honest gesture-clash note. The choice is global
     * and applies from the next session.
     */
    private View barTriggerPage() {
        final GxStore store = GxStore.of(this);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Open the game bar with", () -> showTab(2)));
        col.addView(body("How the in-game bar opens while you "
                + "play. One choice, for every game — it takes "
                + "effect from your next session.", MUTED, 12.5f));
        int current = store.barTrigger();
        for (int i = 0; i < BAR_TRIGGER_NAMES.length; i++) {
            final int idx = i;
            LinearLayout c = card();
            TextView name = body(BAR_TRIGGER_NAMES[i], TEXT, 15);
            name.setTypeface(Typeface.DEFAULT_BOLD);
            c.addView(name);
            c.addView(body(BAR_TRIGGER_NOTES[i], MUTED, 12));
            Button use = new Button(this);
            use.setText(i == current ? "In use" : "Use this");
            use.setAllCaps(false);
            use.setBackgroundResource(i == current
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            use.setTextColor(Color.WHITE);
            use.setOnClickListener(v -> {
                store.setBarTrigger(idx);
                openPage(barTriggerPage());
            });
            c.addView(use);
            col.addView(c);
        }
        col.addView(sectionTitle("Safety net"));
        LinearLayout safe = card();
        safe.addView(switchRow("Also show the floating icon",
                "With a swipe method picked, keep the G handle "
                        + "on screen too — a second way into the "
                        + "bar, so a swipe can never lock you "
                        + "out of it.",
                store.barTriggerIconToo(),
                on -> store.setBarTriggerIconToo(on)));
        safe.addView(switchRow("Dual Press Launch",
                "Hold BOTH side edges of the screen at once "
                        + "for about half a second and the bar "
                        + "opens — a two-handed way in that works "
                        + "alongside whichever trigger is picked "
                        + "above. Mind the clash: with a side "
                        + "swipe trigger (in from the left or "
                        + "right edge) the strips share an edge; "
                        + "the floating icon or a top/bottom "
                        + "swipe pairs best with Dual Press.",
                store.dualPress(),
                on -> store.setDualPress(on)));
        col.addView(safe);
        LinearLayout note = card();
        note.addView(body("Honest note: edge swipes can clash "
                + "with your phone's own back and home gestures "
                + "on some phones. On gesture-navigation phones, "
                + "swipe up from the bottom and swipe down from "
                + "the top are usually the safest picks. The "
                + "strip is thin — about 22 dp along that one "
                + "edge — and only that edge zone is watched; "
                + "the rest of the screen is always the game's.",
                MUTED, 12));
        col.addView(note);
        return page;
    }

    private View themePage() {
        final GxStore store = GxStore.of(this);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Lobby theme", () -> showTab(2)));
        col.addView(body("Drawn space backgrounds for the Lobby — "
                + "original gradients and starfields, no images. Themes "
                + "dress the Lobby only: the game bar and wings keep "
                + "the family violet and cyan.", MUTED, 12.5f));
        col.addView(sectionTitle("Appearance — Light, Dark, System"));
        LinearLayout appearanceCard = card();
        appearanceCard.addView(body("Dark is the deep-space "
                + "cockpit Gx Galaxy started as. Light brightens "
                + "the app's own pages; System follows your "
                + "phone. The in-game bar stays dark in every "
                + "mode — it sits over games, where a light panel "
                + "would glare.", MUTED, 12.5f));
        LinearLayout appearanceRow = new LinearLayout(this);
        appearanceRow.setOrientation(LinearLayout.HORIZONTAL);
        int curAppearance = store.appearance();
        for (int i = 0; i < Appearance.NAMES.length; i++) {
            final int mode = i;
            Button b = new Button(this);
            b.setText(Appearance.NAMES[i]);
            b.setAllCaps(false);
            b.setBackgroundResource(i == curAppearance
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(i == curAppearance ? Color.WHITE : TEXT);
            b.setOnClickListener(v -> {
                if (mode == store.appearance()) return;
                store.setAppearance(mode);
                recreate();
            });
            appearanceRow.addView(b, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        }
        appearanceCard.addView(appearanceRow);
        col.addView(appearanceCard);
        col.addView(sectionTitle("Custom wallpaper — your own video or GIF"));
        LinearLayout wpc = card();
        String wpUri = store.lobbyWallpaperUri();
        int wpKind = store.lobbyWallpaperKind();
        wpc.addView(body(wpUri.isEmpty()
                ? "None set — the drawn themes below rule the Lobby."
                : "In use: a " + (wpKind == LobbyWallpaper.KIND_VIDEO
                        ? "video" : "GIF")
                        + " you picked. It plays muted and looped "
                        + "behind the Lobby; while the phone's "
                        + "battery saver is on it rests as a still "
                        + "frame.", TEXT, 12.5f));
        wpc.addView(softButton("Pick a video", v -> pickWallpaper()));
        wpc.addView(softButton("Pick a GIF", v -> pickWallpaper()));
        if (!wpUri.isEmpty()) {
            wpc.addView(softButton("Use the drawn themes instead", v -> {
                store.setLobbyWallpaper("", LobbyWallpaper.KIND_NONE);
                openPage(themePage());
            }));
        }
        col.addView(wpc);
        col.addView(sectionTitle("Background"));
        int current = store.lobbyTheme();
        for (int i = 0; i < LobbyTheme.THEMES.length; i++) {
            final int idx = i;
            LobbyTheme.Theme t = LobbyTheme.THEMES[i];
            LinearLayout c = card();
            View preview = new View(this);
            android.graphics.drawable.GradientDrawable grad =
                    new android.graphics.drawable.GradientDrawable(
                            android.graphics.drawable.GradientDrawable
                                    .Orientation.TOP_BOTTOM,
                            new int[]{t.top, t.bottom});
            grad.setCornerRadius(dp(12));
            preview.setBackground(grad);
            c.addView(preview, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(54)));
            Button use = new Button(this);
            use.setText(i == current ? t.name + " — in use" : t.name);
            use.setAllCaps(false);
            use.setBackgroundResource(i == current
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            use.setTextColor(Color.WHITE);
            use.setOnClickListener(v -> {
                store.setLobbyTheme(idx);
                openPage(themePage());
            });
            c.addView(use);
            col.addView(c);
        }
        col.addView(sectionTitle("Accent — ring, gauges, BOOST & PLAY, tabs"));
        LinearLayout accents = card();
        int curAcc = store.lobbyAccent();
        for (int r = 0; r < 2; r++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (int c = 0; c < 3; c++) {
                final int idx = r * 3 + c;
                if (idx >= LobbyTheme.ACCENTS.length) break;
                Button b = new Button(this);
                b.setText(LobbyTheme.ACCENT_NAMES[idx]);
                b.setAllCaps(false);
                b.setBackgroundResource(idx == curAcc
                        ? R.drawable.btn_primary : R.drawable.btn_soft);
                b.setTextColor(idx == curAcc ? Color.WHITE
                        : (lightMode
                                ? shade(LobbyTheme.ACCENTS[idx], 0.62f)
                                : LobbyTheme.ACCENTS[idx]));
                b.setOnClickListener(v -> {
                    if (idx == store.lobbyAccent()) return;
                    store.setLobbyAccent(idx);
                    recreate();
                });
                row.addView(b, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            accents.addView(row);
        }
        col.addView(accents);
        return page;
    }

    /**
     * Settings → Shell tools (v0.5): the global helper
     * actions — clear every app's cache, and (Root only) the
     * CPU governor. Without a live helper, the card says so
     * and links to Access mode.
     */
    private View shellToolsCard() {
        final GxStore store = GxStore.of(this);
        LinearLayout c = card();
        PrivCaps.Tier tier = PrivAccess.liveTier(this);
        if (!PrivCaps.shellLive(tier)) {
            c.addView(body("These tools need the shell helper "
                    + "(Shizuku or Root). None is live right now.",
                    MUTED, 12.5f));
            c.addView(softButton("Open Access mode", v -> {
                detailPkg = "access";
                openPage(accessModePage());
            }));
            return c;
        }
        c.addView(softButton("Clear all app caches", v -> {
            privExec("Every app's cache was trimmed.",
                    PrivCommands.trimAllCaches());
        }));
        c.addView(body("Cache only — never app data, never your "
                + "saves or logins.", MUTED, 12));
        if (tier == PrivCaps.Tier.ROOT) {
            final TextView govState = body("CPU governor: reading…",
                    TEXT, 13.5f);
            c.addView(govState);
            new Thread(() -> {
                ShellProtocol.Result r = PrivAccess.execOrNull(this,
                        PrivCommands.governorRead(0));
                final String name = r != null && r.exitCode == 0
                        && r.output != null
                        ? r.output.trim() : null;
                ui.post(() -> govState.setText("CPU governor: "
                        + (name == null || name.isEmpty()
                                ? "could not be read" : name)));
            }, "gx-gov-read").start();
            c.addView(softButton("Set CPU governor to performance",
                    v -> {
                        cardBuilder()
                                .setTitle("Performance governor?")
                                .setMessage("Heat warning: performance "
                                        + "holds the CPU at top clocks. "
                                        + "The phone can get hot and the "
                                        + "battery drains faster. Balance "
                                        + "is the everyday pick — use "
                                        + "performance only when a game "
                                        + "really needs it.")
                                .setPositiveButton("Set performance",
                                        (d, w) -> setGovernorPerformance())
                                .setNegativeButton("Cancel", null)
                                .show();
                    }));
            if (store.get("gov_saved") != null) {
                c.addView(softButton("Restore the previous governor",
                        v -> {
                            String saved = store.get("gov_saved");
                            setGovernorAll(saved);
                            store.put("gov_saved", null);
                        }));
            }
        } else {
            c.addView(body("The CPU governor is Root-only — the "
                    + "Shizuku shell user cannot write it, so Gx "
                    + "Galaxy leaves it alone in this mode.",
                    MUTED, 12));
        }

        // Kernel depth (v0.9, Root only): GPU readouts, the
        // I/O scheduler pick and the TCP congestion pick —
        // each set with the value found first saved for
        // restore, each unavailable node reported as such.
        if (tier == PrivCaps.Tier.ROOT) {
            TextView kernelHead = body("Kernel depth", TEXT, 13.5f);
            kernelHead.setTypeface(Typeface.DEFAULT_BOLD);
            c.addView(kernelHead);
            final LinearLayout kernelHost = new LinearLayout(this);
            kernelHost.setOrientation(LinearLayout.VERTICAL);
            kernelHost.addView(body("Reading this phone's "
                    + "kernel nodes…", MUTED, 12));
            c.addView(kernelHost);
            scanKernel(kernelHost);
        }

        // Charging control (v0.7): the known battery switch
        // nodes, scanned through the helper when this card is
        // built; the rows land when the scan answers. Root is
        // the realistic tier — the Shizuku shell user usually
        // cannot write these nodes, and a refused write is
        // reported, never dressed up as success.
        TextView chargeHead = body("Charging control", TEXT, 13.5f);
        chargeHead.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(chargeHead);
        final LinearLayout chargeHost = new LinearLayout(this);
        chargeHost.setOrientation(LinearLayout.VERTICAL);
        chargeHost.addView(body("Looking for this phone's "
                + "charging switch…", MUTED, 12));
        c.addView(chargeHost);
        scanChargeNodes(chargeHost);
        return c;
    }

    /** What the kernel scan found (v0.9); nulls are honest
     *  "not on this phone" answers, never filled in. */
    private static final class KernelScan {
        String gpuGovernor;
        long gpuFreqHz = -1;
        String ioDevice;
        String ioContent;
        String tcpCurrent;
        List<String> tcpChoices = new ArrayList<>();
    }

    /** Read the KernelNodes table through the helper and
     *  build the rows on the UI thread. */
    private void scanKernel(final LinearLayout host) {
        new Thread(() -> {
            final KernelScan scan = new KernelScan();
            try {
                PrivBackend b = PrivAccess.backend(this);
                for (String path : KernelNodes.GPU_GOVERNOR_PATHS) {
                    ShellProtocol.Result r = b.exec(
                            PrivCommands.sysfsRead(path));
                    if (r != null && r.exitCode == 0) {
                        scan.gpuGovernor =
                                KernelNodes.firstWord(r.output);
                        if (scan.gpuGovernor != null) break;
                    }
                }
                for (String path : KernelNodes.GPU_FREQ_PATHS) {
                    ShellProtocol.Result r = b.exec(
                            PrivCommands.sysfsRead(path));
                    if (r != null && r.exitCode == 0) {
                        scan.gpuFreqHz = KernelNodes.freqHz(r.output);
                        if (scan.gpuFreqHz > 0) break;
                    }
                }
                for (String device : KernelNodes.IO_DEVICES) {
                    String path = KernelNodes.ioSchedulerPath(device);
                    ShellProtocol.Result r = b.exec(
                            PrivCommands.sysfsRead(path));
                    if (r != null && r.exitCode == 0
                            && KernelNodes.schedulerActive(r.output)
                                    != null) {
                        scan.ioDevice = device;
                        scan.ioContent = r.output;
                        break;
                    }
                }
                ShellProtocol.Result cur = b.exec(PrivCommands.sysfsRead(
                        KernelNodes.TCP_CURRENT_PATH));
                if (cur != null && cur.exitCode == 0) {
                    scan.tcpCurrent = KernelNodes.firstWord(cur.output);
                }
                ShellProtocol.Result avail = b.exec(PrivCommands.sysfsRead(
                        KernelNodes.TCP_AVAILABLE_PATH));
                if (avail != null && avail.exitCode == 0) {
                    scan.tcpChoices = KernelNodes.wordList(
                            avail.output, KernelNodes.Kind.TCP);
                }
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
            ui.post(() -> fillKernel(host, scan));
        }, "gx-kernel-scan").start();
    }

    private void fillKernel(LinearLayout host, final KernelScan scan) {
        host.removeAllViews();
        final GxStore store = GxStore.of(this);
        host.addView(body("GPU governor: "
                + (scan.gpuGovernor != null ? scan.gpuGovernor
                        : "not available on this phone"),
                TEXT, 13));
        host.addView(body("GPU frequency: "
                + (scan.gpuFreqHz > 0
                        ? String.format(java.util.Locale.US,
                                "%.0f MHz", scan.gpuFreqHz / 1_000_000.0)
                        : "not available on this phone"),
                TEXT, 13));
        host.addView(body("GPU figures are readouts — kernels "
                + "do not offer one honest way to set them "
                + "across vendors, so Gx Galaxy does not try.",
                MUTED, 11.5f));

        if (scan.ioDevice == null) {
            host.addView(body("I/O scheduler: not available on "
                    + "this phone.", TEXT, 13));
        } else {
            final String path =
                    KernelNodes.ioSchedulerPath(scan.ioDevice);
            final String active =
                    KernelNodes.schedulerActive(scan.ioContent);
            host.addView(body("I/O scheduler (" + scan.ioDevice
                    + "): " + active, TEXT, 13));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (final String choice
                    : KernelNodes.schedulerChoices(scan.ioContent)) {
                Button btn = new Button(this);
                btn.setText(choice);
                btn.setAllCaps(false);
                btn.setTextSize(11);
                btn.setBackgroundResource(choice.equals(active)
                        ? R.drawable.btn_primary : R.drawable.btn_soft);
                btn.setTextColor(Color.WHITE);
                btn.setOnClickListener(v ->
                        setKernelNode(path, choice, "kernel_saved_io",
                                "I/O scheduler set to " + choice + ".",
                                () -> {
                                    store.put("kernel_io_device",
                                            scan.ioDevice);
                                    store.put("kernel_io_name", choice);
                                }));
                row.addView(btn, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            host.addView(row);
            if (store.get("kernel_saved_io") != null) {
                host.addView(softButton("Restore the I/O scheduler "
                        + "found first (" + store.get("kernel_saved_io")
                        + ")", v -> restoreKernelNode(path,
                        "kernel_saved_io", "I/O scheduler restored.",
                        () -> {
                            store.put("kernel_io_device", null);
                            store.put("kernel_io_name", null);
                        })));
            }
        }

        if (scan.tcpCurrent == null) {
            host.addView(body("TCP congestion control: not "
                    + "available on this phone.", TEXT, 13));
        } else {
            host.addView(body("TCP congestion control: "
                    + scan.tcpCurrent, TEXT, 13));
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (final String choice : scan.tcpChoices) {
                Button btn = new Button(this);
                btn.setText(choice);
                btn.setAllCaps(false);
                btn.setTextSize(11);
                btn.setBackgroundResource(choice.equals(scan.tcpCurrent)
                        ? R.drawable.btn_primary : R.drawable.btn_soft);
                btn.setTextColor(Color.WHITE);
                btn.setOnClickListener(v ->
                        setKernelNode(KernelNodes.TCP_CURRENT_PATH,
                                choice, "kernel_saved_tcp",
                                "TCP congestion set to " + choice + ".",
                                () -> store.put("kernel_tcp_name", choice)));
                row.addView(btn, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            host.addView(row);
            if (store.get("kernel_saved_tcp") != null) {
                host.addView(softButton("Restore the TCP setting "
                        + "found first (" + store.get("kernel_saved_tcp")
                        + ")", v -> restoreKernelNode(
                        KernelNodes.TCP_CURRENT_PATH, "kernel_saved_tcp",
                        "TCP congestion restored.",
                        () -> store.put("kernel_tcp_name", null))));
            }
        }
        host.addView(body("Every pick saves the value found "
                + "first; Restore writes exactly that back. A "
                + "write the kernel refuses is reported, never "
                + "dressed up as done.", MUTED, 11.5f));
    }

    /**
     * Writes one kernel node through the helper, saving the
     * node's current value first (once) under saveKey. The
     * "current value" is re-read at write time — for the I/O
     * scheduler that is the bracketed active name, for the
     * others the first word.
     */
    private void setKernelNode(final String path, final String value,
                               final String saveKey, final String doneMsg,
                               final Runnable onDone) {
        new Thread(() -> {
            boolean ok = false;
            try {
                PrivBackend b = PrivAccess.backend(this);
                GxStore store = GxStore.of(this);
                if (store.get(saveKey) == null) {
                    ShellProtocol.Result cur = b.exec(
                            PrivCommands.sysfsRead(path));
                    if (cur != null && cur.exitCode == 0) {
                        String found = KernelNodes.TCP_CURRENT_PATH
                                .equals(path)
                                || KernelNodes.kindOf(path)
                                        == KernelNodes.Kind.GOVERNOR
                                || KernelNodes.kindOf(path)
                                        == KernelNodes.Kind.GPU_GOVERNOR
                                ? KernelNodes.firstWord(cur.output)
                                : KernelNodes.schedulerActive(cur.output);
                        if (found != null) store.put(saveKey, found);
                    }
                }
                String cmd = PrivCommands.sysfsWrite(path, value);
                ShellProtocol.Result r = cmd == null ? null : b.exec(cmd);
                ok = r != null && r.exitCode == 0;
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
            final boolean done = ok;
            ui.post(() -> {
                if (done && onDone != null) onDone.run();
                toast(done ? doneMsg
                        : "The kernel refused that write on this "
                                + "phone — nothing was changed.");
                if (detailPkg == null) showTab(2);
            });
        }, "gx-kernel-set").start();
    }

    /** Writes back the value a kernel pick saved first. */
    private void restoreKernelNode(final String path,
                                   final String saveKey,
                                   final String doneMsg,
                                   final Runnable onDone) {
        final String saved = GxStore.of(this).get(saveKey);
        if (saved == null) {
            toast("No saved value to restore.");
            return;
        }
        new Thread(() -> {
            boolean ok = false;
            try {
                PrivBackend b = PrivAccess.backend(this);
                String cmd = PrivCommands.sysfsWrite(path, saved);
                ShellProtocol.Result r = cmd == null ? null : b.exec(cmd);
                ok = r != null && r.exitCode == 0;
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
            final boolean done = ok;
            ui.post(() -> {
                if (done) {
                    GxStore.of(this).put(saveKey, null);
                    if (onDone != null) onDone.run();
                    toast(doneMsg);
                } else {
                    toast("The restore could not be written.");
                }
                if (detailPkg == null) showTab(2);
            });
        }, "gx-kernel-restore").start();
    }

    /** Scan the known charging-switch nodes through the
     *  helper and build their rows on the UI thread. */
    private void scanChargeNodes(final LinearLayout host) {
        new Thread(() -> {
            final List<String[]> found = new ArrayList<>();
            try {
                for (String path : PrivCommands.CHARGE_NODE_PATHS) {
                    String cmd = PrivCommands.chargeNodeRead(path);
                    if (cmd == null) continue;
                    ShellProtocol.Result r =
                            PrivAccess.execOrNull(this, cmd);
                    if (r != null && r.exitCode == 0
                            && r.output != null
                            && !r.output.trim().isEmpty()) {
                        found.add(new String[]{path, r.output.trim()});
                    }
                }
            } catch (Throwable ignored) {
            }
            ui.post(() -> fillChargeNodes(host, found));
        }, "gx-charge-scan").start();
    }

    private void fillChargeNodes(LinearLayout host,
                                 List<String[]> found) {
        host.removeAllViews();
        if (found.isEmpty()) {
            host.addView(body("This phone does not expose a "
                    + "charging switch the helper can reach — "
                    + "charging control is not available here.",
                    MUTED, 12));
            return;
        }
        final GxStore store = GxStore.of(this);
        for (final String[] node : found) {
            final String path = node[0];
            Boolean state = PrivCommands.chargeStateFromValue(path, node[1]);
            String shortName = path.substring(path.lastIndexOf('/') + 1);
            host.addView(body(shortName + " — "
                    + (state == null ? "state unknown"
                            : state ? "charging" : "charging paused"),
                    TEXT, 13));
            if (state != null) {
                final boolean charging = state;
                host.addView(softButton(charging
                        ? "Pause charging" : "Resume charging", v ->
                        cardBuilder()
                                .setTitle(charging
                                        ? "Pause charging?"
                                        : "Resume charging?")
                                .setMessage("Heat warning: on "
                                        + "phones that support "
                                        + "bypass charging this "
                                        + "keeps the battery out of "
                                        + "the loop while you play "
                                        + "on the charger; on others "
                                        + "it simply stops charging "
                                        + "until you resume. Either "
                                        + "way a phone can still get "
                                        + "hot gaming on a charger — "
                                        + "if it feels hot, unplug "
                                        + "it. The value found first "
                                        + "is saved, and Restore "
                                        + "writes it back exactly.")
                                .setPositiveButton(charging
                                                ? "Pause" : "Resume",
                                        (d, w) -> writeChargeNode(
                                                path, !charging))
                                .setNegativeButton("Cancel", null)
                                .show()));
            }
            final String saved = store.get(chargeKey(path));
            if (saved != null) {
                host.addView(softButton("Restore the value found first",
                        v -> restoreChargeNode(path, saved)));
            }
        }
    }

    private static String chargeKey(String path) {
        return "charge_saved_" + path.replace('/', '_');
    }

    /** Write a charging switch through the helper, saving
     *  the node's original value first (once). */
    private void writeChargeNode(final String path,
                                 final boolean charging) {
        new Thread(() -> {
            boolean ok = false;
            try {
                PrivBackend b = PrivAccess.backend(this);
                GxStore store = GxStore.of(this);
                if (store.get(chargeKey(path)) == null) {
                    ShellProtocol.Result cur = b.exec(
                            PrivCommands.chargeNodeRead(path));
                    if (cur != null && cur.exitCode == 0
                            && cur.output != null
                            && !cur.output.trim().isEmpty()) {
                        store.put(chargeKey(path), cur.output.trim());
                    }
                }
                String cmd = PrivCommands.chargeNodeWrite(path, charging);
                ShellProtocol.Result r = cmd == null ? null : b.exec(cmd);
                ok = r != null && r.exitCode == 0;
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
            final boolean done = ok;
            ui.post(() -> {
                toast(done
                        ? (charging ? "Charging resumed."
                                : "Charging paused.")
                        : "The helper could not write that "
                                + "switch — on this phone it may "
                                + "be Root-only, or read-only.");
                if (detailPkg == null) showTab(2);
            });
        }, "gx-charge-write").start();
    }

    /** Put back the exact state the node was found in. */
    private void restoreChargeNode(final String path,
                                   final String savedRaw) {
        Boolean state = PrivCommands.chargeStateFromValue(path, savedRaw);
        if (state == null) {
            toast("The saved value cannot be read back — "
                    + "nothing was written.");
            return;
        }
        new Thread(() -> {
            boolean ok = false;
            try {
                PrivBackend b = PrivAccess.backend(this);
                String cmd = PrivCommands.chargeNodeWrite(path, state);
                ShellProtocol.Result r = cmd == null ? null : b.exec(cmd);
                ok = r != null && r.exitCode == 0;
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
            final boolean done = ok;
            ui.post(() -> {
                if (done) {
                    GxStore.of(this).put(chargeKey(path), null);
                    toast("Charging switch restored.");
                } else {
                    toast("The restore could not be written.");
                }
                if (detailPkg == null) showTab(2);
            });
        }, "gx-charge-restore").start();
    }

    /** Save the current governor once, then set performance
     *  on every CPU the helper can reach. (The work itself
     *  is ShellTweaks' since v0.9 — Max+ sessions use the
     *  same implementation.) */
    private void setGovernorPerformance() {
        new Thread(() -> {
            final int set = ShellTweaks.applyPerformanceGovernor(this);
            ui.post(() -> {
                toast(set > 0
                        ? "Governor set to performance on " + set
                                + " CPU(s). Watch the heat."
                        : "The governor could not be set on this "
                                + "phone.");
                if (detailPkg == null) showTab(2);
            });
        }, "gx-gov-set").start();
    }

    private void setGovernorAll(final String name) {
        if (!PrivCommands.isValidGovernor(name)) {
            toast("No saved governor to restore.");
            return;
        }
        new Thread(() -> {
            final int set = ShellTweaks.setGovernorAll(this, name);
            ui.post(() -> {
                toast(set > 0 ? "Governor restored to " + name + "."
                        : "The governor could not be restored.");
                if (detailPkg == null) showTab(2);
            });
        }, "gx-gov-restore").start();
    }

    /** Settings → Last crash report: the crash net's saved
     *  report, shareable in one tap (that is how a trace
     *  reaches the developer). */
    private View crashReportPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Last crash report", () -> showTab(2)));
        final String report = CrashLog.read(this);
        LinearLayout c = card();
        if (report == null) {
            c.addView(body("No crashes recorded. If Gx Galaxy ever "
                    + "stops unexpectedly, the details land here "
                    + "automatically.", MUTED, 12.5f));
        } else {
            TextView t = body(report, TEXT, 12);
            t.setTextIsSelectable(true);
            c.addView(t);
            c.addView(softButton("Copy this report", v -> {
                android.content.ClipboardManager cm =
                        (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                if (cm != null) {
                    cm.setPrimaryClip(android.content.ClipData
                            .newPlainText("Gx Galaxy crash report",
                                    report));
                    GxHaptics.confirm(v);
                    toast("Crash report copied — paste it "
                            + "anywhere to send it.");
                } else {
                    toast("Copy is not available on this phone.");
                }
            }));
            c.addView(softButton("Share this report", v -> {
                Intent share = new Intent(Intent.ACTION_SEND);
                share.setType("text/plain");
                share.putExtra(Intent.EXTRA_SUBJECT,
                        "Gx Galaxy crash report");
                share.putExtra(Intent.EXTRA_TEXT, report);
                try {
                    startActivity(Intent.createChooser(share,
                            "Share the crash report"));
                } catch (Throwable ignored) {
                    toast("No app here can take the share.");
                }
            }));
            c.addView(softButton("Clear the report", v -> {
                CrashLog.clear(this);
                detailPkg = "crash";
                openPage(crashReportPage());
            }));
        }
        col.addView(c);
        return page;
    }

    // Character page (v0.8) -----------------------------------------
    // The companion system: see the active character in her
    // full form, switch packs, import new ones. A pack is a
    // zip in our own format (gxpack.json manifest first —
    // every file it names must be inside before anything is
    // copied in; the importer shows the validator's verdict
    // word for word).

    private View characterPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Character", () -> showTab(2)));
        GxStore store = GxStore.of(this);
        CharPack.Pack active = CharacterStore.activePack(this);

        LinearLayout stage = card();
        ImageView main = new ImageView(this);
        android.graphics.Bitmap mainArt = CharacterStore.loadArt(
                this, active, CharPack.FORM_MAIN, 720);
        if (mainArt != null) main.setImageBitmap(mainArt);
        main.setAdjustViewBounds(true);
        main.setContentDescription(active.name + ", full form");
        stage.addView(main, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        LinearLayout miniRow = new LinearLayout(this);
        miniRow.setOrientation(LinearLayout.HORIZONTAL);
        miniRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView mini = new ImageView(this);
        android.graphics.Bitmap miniArt = CharacterStore.loadArt(
                this, active, CharPack.FORM_MINI, 192);
        if (miniArt != null) mini.setImageBitmap(miniArt);
        mini.setContentDescription(active.name + ", mini form");
        miniRow.addView(mini, new LinearLayout.LayoutParams(dp(64), dp(64)));
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.addView(body(active.name, TEXT, 15));
        names.addView(body("by " + active.author
                + " · the mini form is your in-game companion", MUTED, 12));
        LinearLayout.LayoutParams namesLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        namesLp.leftMargin = dp(12);
        miniRow.addView(names, namesLp);
        LinearLayout.LayoutParams miniRowLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
        miniRowLp.topMargin = dp(10);
        stage.addView(miniRow, miniRowLp);
        col.addView(stage);

        LinearLayout global = card();
        global.addView(switchRow("Companion in games",
                "The master switch. When off, no companion appears "
                        + "in any game, whatever a game's own setting "
                        + "says. Each game also has its own switch on "
                        + "its page.",
                store.companionGlobal(),
                on -> store.setCompanionGlobal(on)));
        col.addView(global);

        col.addView(sectionTitle("Character packs"));
        LinearLayout packs = card();
        for (CharPack.Pack p : CharacterStore.listPacks(this)) {
            final CharPack.Pack pack = p;
            boolean isActive = CharacterStore.isBuiltin(pack)
                    ? CharacterStore.isBuiltin(active)
                    : pack.id.equals(active.id);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.addView(body(pack.name + (isActive ? "  ·  in use" : ""),
                    TEXT, 13.5f));
            texts.addView(body("by " + pack.author, MUTED, 11.5f));
            row.addView(texts, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
            if (!isActive) {
                row.addView(softButton("Use", v -> {
                    store.setCharActive(CharacterStore.isBuiltin(pack)
                            ? CharacterStore.BUILTIN_ID : pack.id);
                    detailPkg = "character";
                    openPage(characterPage());
                }));
            }
            if (!CharacterStore.isBuiltin(pack)) {
                row.addView(softButton("Remove", v -> {
                    CharacterStore.deletePack(this, pack.id);
                    toast(pack.name + " removed.");
                    detailPkg = "character";
                    openPage(characterPage());
                }));
            }
            packs.addView(row);
        }
        packs.addView(softButton("Import a pack (.zip)", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/zip");
            try {
                startActivityForResult(i, REQ_CHARPACK_IMPORT);
            } catch (Exception e) {
                toast("No file picker is available on this phone.");
            }
        }));
        packs.addView(body("A pack is a zip holding a gxpack.json "
                + "manifest plus the art it names — a main form and "
                + "a mini form. The manifest is checked first and "
                + "every file it names must be inside; anything "
                + "missing or extra is refused, and the reasons are "
                + "shown word for word.", MUTED, 12));
        col.addView(packs);

        if (!active.anchors.isEmpty()) {
            col.addView(sectionTitle("Anchor points — " + active.name));
            LinearLayout anchors = card();
            anchors.addView(body("Spots on the art where future "
                    + "outfits and effects can attach, from the "
                    + "pack's own table.", MUTED, 12));
            for (java.util.Map.Entry<String, java.util.List<CharPack.Anchor>> e
                    : active.anchors.entrySet()) {
                StringBuilder line = new StringBuilder(
                        CharPack.FORM_MINI.equals(e.getKey())
                                ? "Mini form: " : "Main form: ");
                for (int i = 0; i < e.getValue().size(); i++) {
                    if (i > 0) line.append(", ");
                    line.append(e.getValue().get(i).name);
                }
                anchors.addView(body(line.toString(), TEXT, 12.5f));
            }
            col.addView(anchors);
        }
        return page;
    }

    private void handleCharPackImport(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null
                || data.getData() == null) return;
        final Uri uri = data.getData();
        toast("Checking the pack…");
        new Thread(() -> {
            CharacterStore.ImportResult r =
                    CharacterStore.importPack(this, uri);
            ui.post(() -> {
                if (r.ok) {
                    cardBuilder()
                            .setTitle("Pack imported")
                            .setMessage(r.pack.name + " by " + r.pack.author
                                    + " is ready. Open the Character page "
                                    + "to make her your companion.")
                            .setPositiveButton("OK", null)
                            .show();
                    if ("character".equals(detailPkg)) {
                        openPage(characterPage());
                    }
                } else {
                    StringBuilder sb = new StringBuilder(
                            "This pack was not imported:\n");
                    for (String e : r.errors) {
                        sb.append("\n• ").append(e);
                    }
                    cardBuilder()
                            .setTitle("Pack refused")
                            .setMessage(sb.toString())
                            .setPositiveButton("OK", null)
                            .show();
                }
            });
        }, "gx-pack-import").start();
    }

    // Game bar style page (v0.8) --------------------------------------

    private View panelStylePage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Game bar style", () -> showTab(2)));
        col.addView(body("How the game bar, the wings and every "
                + "picker look while you play. One style for "
                + "everything, picked here.", MUTED, 12.5f));
        int current = GxStore.of(this).panelStyle();
        for (int i = 0; i < PanelStyles.COUNT; i++) {
            final int pick = i;
            LinearLayout c = card();
            c.addView(body(PanelStyles.NAMES[i], TEXT, 14));
            c.addView(body(PanelStyles.DESCRIPTIONS[i], MUTED, 12));
            Button b = new Button(this);
            b.setText(i == current ? "In use" : "Use this style");
            b.setEnabled(i != current);
            b.setBackgroundResource(i == current
                    ? R.drawable.btn_primary : R.drawable.btn_soft);
            b.setTextColor(0xFFFFFFFF);
            b.setOnClickListener(v -> {
                GxStore.of(this).setPanelStyle(pick);
                detailPkg = "panelstyle";
                openPage(panelStylePage());
            });
            c.addView(b);
            col.addView(c);
        }
        return page;
    }

    // Task Manager page (v0.8) ----------------------------------------
    // Running apps with honest numbers: real per-process
    // memory (PSS) when the Shizuku/root helper can read
    // `dumpsys meminfo`, last-use order when it cannot — the
    // page says which it is showing. Stopping runs through
    // the same tiers and the same protections as everything
    // else: the never-close set always wins.

    private View taskManagerPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Task Manager", () -> showTab(2)));
        TextView status = body("Reading…", MUTED, 12.5f);
        col.addView(status);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        col.addView(list);
        col.addView(softButton("Refresh", v -> loadTaskRows(list, status)));
        loadTaskRows(list, status);
        return page;
    }

    private void loadTaskRows(final LinearLayout list,
                              final TextView status) {
        list.removeAllViews();
        status.setText("Reading…");
        new Thread(() -> {
            GxStore store = GxStore.of(this);
            java.util.Map<String, Integer> pss = new java.util.HashMap<>();
            boolean helper = PrivCaps.shellLive(PrivAccess.liveTier(this));
            if (helper) {
                try {
                    ShellProtocol.Result r = PrivAccess.backend(this)
                            .exec(PrivCommands.meminfoDump());
                    if (r != null && r.exitCode == 0) {
                        pss = TaskList.parsePssKb(r.output);
                    }
                } catch (Throwable bad) {
                    PrivAccess.invalidate();
                }
            }
            java.util.Map<String, TaskList.Raw> byPkg =
                    new java.util.LinkedHashMap<>();
            if (GameData.hasUsageAccess(this)) {
                try {
                    android.app.usage.UsageStatsManager usm =
                            (android.app.usage.UsageStatsManager)
                                    getSystemService(
                                            Context.USAGE_STATS_SERVICE);
                    long now = System.currentTimeMillis();
                    java.util.List<android.app.usage.UsageStats> stats =
                            usm.queryUsageStats(
                                    android.app.usage.UsageStatsManager
                                            .INTERVAL_DAILY,
                                    now - 24L * 3600 * 1000, now);
                    if (stats != null) {
                        for (android.app.usage.UsageStats u : stats) {
                            if (u.getLastTimeUsed() <= 0) continue;
                            byPkg.put(u.getPackageName(), null);
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
            for (String pkg : pss.keySet()) byPkg.put(pkg, null);
            android.content.pm.PackageManager pm = getPackageManager();
            java.util.List<TaskList.Raw> raws = new ArrayList<>();
            for (String pkg : byPkg.keySet()) {
                try {
                    android.content.pm.ApplicationInfo ai =
                            pm.getApplicationInfo(pkg, 0);
                    boolean system = (ai.flags
                            & android.content.pm.ApplicationInfo
                                    .FLAG_SYSTEM) != 0;
                    long lastUsed = 0;
                    // last use comes back with the usage pass;
                    // the raw row is rebuilt below with it.
                    raws.add(new TaskList.Raw(pkg,
                            pss.containsKey(pkg) ? pss.get(pkg) : -1,
                            lastUsed, system));
                } catch (Throwable gone) {
                    // Not an installed app any more: skip it.
                }
            }
            // Second pass for last-used times (kept separate so
            // the map above stays a plain package set).
            java.util.Map<String, Long> lastUsed = lastUsedMap();
            java.util.List<TaskList.Raw> withTimes = new ArrayList<>();
            for (TaskList.Raw r : raws) {
                Long t = lastUsed.get(r.pkg);
                withTimes.add(new TaskList.Raw(r.pkg, r.pssKb,
                        t == null ? 0 : t, r.systemApp));
            }
            java.util.List<TaskList.Row> rows = TaskList.build(
                    withTimes, store.protectedApps(), getPackageName());
            final boolean helperFinal = helper;
            final boolean usageFinal = GameData.hasUsageAccess(this);
            ui.post(() -> {
                status.setText(helperFinal
                        ? "Memory is real, read from the phone just "
                                + "now through your helper. Biggest "
                                + "first."
                        : usageFinal
                                ? "No helper is live, so there is no "
                                        + "honest memory figure — this "
                                        + "list is ordered by last use "
                                        + "instead. Turn on Shizuku or "
                                        + "root in Access mode for real "
                                        + "memory numbers."
                                : "Usage access is off and no helper is "
                                        + "live, so there is nothing "
                                        + "honest to list. Grant usage "
                                        + "access in Setup, or turn on "
                                        + "Shizuku/root in Access mode.");
                list.removeAllViews();
                if (rows.isEmpty()) {
                    list.addView(body("Nothing to show right now.",
                            MUTED, 13));
                    return;
                }
                for (TaskList.Row row : rows) {
                    list.addView(taskRow(row, list, status));
                }
            });
        }, "gx-tasks").start();
    }

    private java.util.Map<String, Long> lastUsedMap() {
        java.util.Map<String, Long> out = new java.util.HashMap<>();
        if (!GameData.hasUsageAccess(this)) return out;
        try {
            android.app.usage.UsageStatsManager usm =
                    (android.app.usage.UsageStatsManager)
                            getSystemService(Context.USAGE_STATS_SERVICE);
            long now = System.currentTimeMillis();
            java.util.List<android.app.usage.UsageStats> stats =
                    usm.queryUsageStats(
                            android.app.usage.UsageStatsManager.INTERVAL_DAILY,
                            now - 24L * 3600 * 1000, now);
            if (stats != null) {
                for (android.app.usage.UsageStats u : stats) {
                    Long prev = out.get(u.getPackageName());
                    if (prev == null || u.getLastTimeUsed() > prev) {
                        out.put(u.getPackageName(), u.getLastTimeUsed());
                    }
                }
            }
        } catch (Throwable ignored) {
        }
        return out;
    }

    private View taskRow(final TaskList.Row row,
                         final LinearLayout list, final TextView status) {
        LinearLayout c = card();
        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(this);
        android.graphics.drawable.Drawable d = iconOf(row.raw.pkg);
        if (d != null) icon.setImageDrawable(d);
        head.addView(icon, new LinearLayout.LayoutParams(dp(34), dp(34)));
        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(body(GameData.labelOf(this, row.raw.pkg), TEXT, 13.5f));
        String sub;
        if (row.raw.pssKb >= 0) {
            sub = Friendly.formatBytes(row.raw.pssKb * 1024L) + " in memory";
        } else if (row.raw.lastUsedMs > 0) {
            sub = "Last used " + Friendly.formatWhen(row.raw.lastUsedMs);
        } else {
            sub = "";
        }
        if (!TaskList.verdictReason(row.verdict).isEmpty()) {
            sub = (sub.isEmpty() ? "" : sub + " · ")
                    + TaskList.verdictReason(row.verdict);
        }
        texts.addView(body(sub, MUTED, 11.5f));
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        textsLp.leftMargin = dp(10);
        head.addView(texts, textsLp);
        if (row.canStop()) {
            head.addView(softButton("Stop", v ->
                    stopTaskApp(row.raw.pkg, () -> loadTaskRows(list, status))));
        }
        c.addView(head);
        return c;
    }

    /** One app, stopped through the best tier available —
     *  the same ladder as the parade: helper force-stop,
     *  then the accessibility parade of one, then Android's
     *  own background stop. The result is always reported. */
    private void stopTaskApp(final String pkg, final Runnable after) {
        if (PrivCaps.shellLive(PrivAccess.liveTier(this))) {
            toast("Stopping " + GameData.labelOf(this, pkg) + "…");
            new Thread(() -> {
                boolean ok = false;
                try {
                    ShellProtocol.Result r = PrivAccess.backend(this)
                            .exec(PrivCommands.forceStop(pkg));
                    ok = r != null && r.exitCode == 0;
                } catch (Throwable bad) {
                    PrivAccess.invalidate();
                }
                final boolean done = ok;
                ui.post(() -> {
                    toast(done
                            ? GameData.labelOf(this, pkg) + " stopped."
                            : "The helper could not stop "
                                    + GameData.labelOf(this, pkg) + ".");
                    if (after != null) after.run();
                });
            }, "gx-task-stop").start();
            return;
        }
        if (GxAccessibilityService.connected()) {
            java.util.Map<String, String> names = new java.util.HashMap<>();
            names.put(pkg, GameData.labelOf(this, pkg));
            boolean began = ForceStopRun.begin(
                    java.util.Collections.singletonList(pkg), names, "", 0,
                    new ForceStopRun.Listener() {
                        @Override
                        public void onProgress() {
                        }

                        @Override
                        public void onFinished(int stopped, int skipped,
                                               boolean stoppedEarly) {
                            ui.post(() -> {
                                toast(ParadeLogic.resultLine(stopped, skipped));
                                if (after != null) after.run();
                            });
                        }
                    });
            if (!began) {
                toast("A force-stop run is already going — "
                        + "wait for it to finish.");
            }
            return;
        }
        try {
            android.app.ActivityManager am =
                    (android.app.ActivityManager)
                            getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) am.killBackgroundProcesses(pkg);
            toast(GameData.labelOf(this, pkg)
                    + " — Android was asked to stop its background work. "
                    + "Only the helper and the accessibility parade can "
                    + "fully force-stop an app.");
        } catch (Throwable bad) {
            toast("Android refused the stop for "
                    + GameData.labelOf(this, pkg) + ".");
        }
        if (after != null) {
            ui.postDelayed(after, 600);
        }
    }

    // Backup page (v0.8) ----------------------------------------------
    // Everything that is settings — profiles, macros,
    // templates, the session log, every switch — in one JSON
    // file, and back again with a preview. Files are never in
    // the backup: cover pictures and character-pack art are
    // listed by name so nothing pretends otherwise.

    private View backupPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Backup", () -> showTab(2)));
        col.addView(body("Export saves every Gx Galaxy setting — "
                + "game profiles, macros, templates, the session "
                + "log, your lists and switches — as one JSON file "
                + "you can keep or send to another phone. Import "
                + "shows you exactly what a file holds before "
                + "anything is replaced.", MUTED, 12.5f));
        col.addView(body("Not inside the file: cover pictures and "
                + "character-pack art are files, not settings. An "
                + "export lists them by name; re-pick them after "
                + "an import if they are missing.", MUTED, 12.5f));
        col.addView(primaryButton("Export backup", v -> doBackupExport()));
        col.addView(softButton("Import a backup…", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("application/json");
            try {
                startActivityForResult(i, REQ_BACKUP_IMPORT);
            } catch (Exception e) {
                toast("No file picker is available on this phone.");
            }
        }));
        return page;
    }

    private java.util.List<String> backupFilesNotIncluded(GxStore store) {
        java.util.List<String> out = new ArrayList<>();
        for (String key : store.snapshotEntries().keySet()) {
            if (!key.startsWith("profile:")) continue;
            String pkg = key.substring("profile:".length());
            GameStore.Profile p = GameStore.loadProfile(store, pkg);
            if (p != null && p.coverPath != null
                    && !p.coverPath.isEmpty()) {
                out.add("Cover picture for " + GameData.labelOf(this, pkg)
                        + " (" + new java.io.File(p.coverPath).getName()
                        + ")");
            }
        }
        for (CharPack.Pack pack : CharacterStore.listPacks(this)) {
            if (CharacterStore.isBuiltin(pack)) continue;
            out.add("Character pack art: " + pack.name
                    + " (" + pack.id + ")");
        }
        // The player profile's photo avatar (v0.11) is a
        // file too — the name and the avatar CHOICE travel
        // in the backup; the picture itself is listed here.
        if (store.playerAvatar() == GxStore.AVATAR_PHOTO
                && !store.playerAvatarPhoto().isEmpty()) {
            out.add("Player avatar photo ("
                    + new java.io.File(store.playerAvatarPhoto()).getName()
                    + ")");
        }
        return out;
    }

    /** The wizard's photo avatar: copy the picked picture
     *  into private storage (the original may move; the
     *  copy is the avatar), mark the choice, and refresh
     *  whatever surface asked — the wizard step, usually. */
    private void handleAvatarPick(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null
                || data.getData() == null) {
            return;
        }
        try {
            java.io.InputStream in =
                    getContentResolver().openInputStream(data.getData());
            if (in == null) throw new java.io.IOException("unreadable");
            java.io.File out = new java.io.File(
                    getFilesDir(), "avatar_photo.jpg");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
            byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            fos.close();
            in.close();
            GxStore store = GxStore.of(this);
            store.setPlayerAvatarPhoto(out.getAbsolutePath());
            store.setPlayerAvatar(GxStore.AVATAR_PHOTO);
            toast("Avatar photo set.");
        } catch (Throwable bad) {
            toast("That photo could not be read — pick another one.");
        }
        if ("wizard".equals(detailPkg)) {
            openPage(wizardPage());
        }
    }

    private void doBackupExport() {
        GxStore store = GxStore.of(this);
        String json = BackupData.build(store.snapshotEntries(),
                backupFilesNotIncluded(store),
                System.currentTimeMillis());
        try {
            java.io.File f = writeCacheFile("gx-backup.json", json);
            shareFile(f, "application/json", "Gx Galaxy backup");
        } catch (Throwable bad) {
            toast("The backup could not be written.");
        }
    }

    private void handleBackupImport(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null
                || data.getData() == null) return;
        String text = readTextUri(data.getData());
        if (text == null) {
            toast("That file could not be read.");
            return;
        }
        BackupData.Result r = BackupData.parse(text);
        if (!r.ok) {
            cardBuilder()
                    .setTitle("Not a Gx Galaxy backup")
                    .setMessage(r.error)
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        BackupData.Summary s = BackupData.summarize(r);
        StringBuilder sb = new StringBuilder();
        sb.append("Exported ").append(r.exportedAtMs > 0
                ? Friendly.formatWhen(r.exportedAtMs) : "earlier")
                .append(".\n\nThis backup holds:\n");
        sb.append("• ").append(s.profiles).append(" game profile(s)\n");
        sb.append("• ").append(s.macros).append(" macro set(s)\n");
        sb.append("• ").append(s.sessions).append(" logged session(s)\n");
        sb.append("• ").append(s.templateCount)
                .append(" app template(s)\n");
        sb.append("• ").append(s.floatApps)
                .append(" floating-app pick(s)\n");
        sb.append("• ").append(s.totalKeys).append(" settings in all");
        if (s.hasPlaylist) sb.append(", music playlist included");
        if (!s.filesNotIncluded.isEmpty()) {
            sb.append("\n\nNot in the file (files, listed by name):");
            for (String f : s.filesNotIncluded) {
                sb.append("\n• ").append(f);
            }
        }
        sb.append("\n\nImporting replaces the matching settings "
                + "on this phone. Settings the file does not mention "
                + "stay as they are.");
        cardBuilder()
                .setTitle("Import this backup?")
                .setMessage(sb.toString())
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Import", (d, w) -> {
                    GxStore.of(this).restoreEntries(r.entries);
                    toast("Backup imported — "
                            + s.totalKeys + " settings restored.");
                    showTab(2);
                })
                .show();
    }

    // Music playlist page (v0.8) ---------------------------------------
    // Pick songs once; the game bar's Music tile then plays
    // them in-session (play / pause / next / previous)
    // without leaving the game.

    private View playlistPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Music playlist", () -> showTab(2)));
        col.addView(body("Pick the songs you game to, once. In a "
                + "session, the bar's Music tile opens this list "
                + "with play, pause, next and previous — your "
                + "game never closes. Other apps' music keeps "
                + "working through the bar's music line as before.",
                MUTED, 12.5f));
        final Playlist pl = Playlist.load(GxStore.of(this));
        if (pl.isEmpty()) {
            col.addView(body("No songs picked yet.", MUTED, 13));
        } else {
            LinearLayout listCard = card();
            for (int i = 0; i < pl.items().size(); i++) {
                final int idx = i;
                Playlist.Entry e = pl.items().get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.addView(body((idx + 1) + ".  "
                        + (e.title.isEmpty() ? "Track" : e.title),
                        TEXT, 13), new LinearLayout.LayoutParams(
                        0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
                row.addView(softButton("Remove", v -> {
                    Playlist p2 = Playlist.load(GxStore.of(this));
                    p2.removeAt(idx);
                    p2.save(GxStore.of(this));
                    detailPkg = "playlist";
                    openPage(playlistPage());
                }));
                listCard.addView(row);
            }
            col.addView(listCard);
        }
        col.addView(primaryButton("Add songs", v -> {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("audio/*");
            i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
            try {
                startActivityForResult(i, REQ_PLAYLIST_PICK);
            } catch (Exception e) {
                toast("No file picker is available on this phone.");
            }
        }));
        return page;
    }

    private void handlePlaylistPick(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null) return;
        java.util.List<Uri> uris = new ArrayList<>();
        if (data.getClipData() != null) {
            for (int i = 0; i < data.getClipData().getItemCount(); i++) {
                Uri u = data.getClipData().getItemAt(i).getUri();
                if (u != null) uris.add(u);
            }
        } else if (data.getData() != null) {
            uris.add(data.getData());
        }
        if (uris.isEmpty()) return;
        Playlist pl = Playlist.load(GxStore.of(this));
        int added = 0;
        for (Uri u : uris) {
            try {
                getContentResolver().takePersistableUriPermission(u,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
            pl.add(u.toString(), displayNameOf(u));
            added++;
        }
        pl.save(GxStore.of(this));
        toast(added + " song(s) added to the playlist.");
        if ("playlist".equals(detailPkg)) {
            openPage(playlistPage());
        }
    }

    private String displayNameOf(Uri uri) {
        try {
            android.database.Cursor c = getContentResolver().query(
                    uri, null, null, null, null);
            if (c != null) {
                int idx = c.getColumnIndex(
                        android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.moveToFirst()) {
                    String name = c.getString(idx);
                    c.close();
                    if (name != null && !name.isEmpty()) return name;
                }
                c.close();
            }
        } catch (Throwable ignored) {
        }
        String last = uri.getLastPathSegment();
        return last == null ? "" : last;
    }

    // ---------------------------------------------------------------
    // WAVE 4 PAGES — recap, input mapping, album, AI chat,
    // sysctl, custom wallpaper picking.

    /** SAF pick for the lobby wallpaper (video or GIF). */
    private void pickWallpaper() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("*/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES,
                new String[]{"video/*", "image/gif"});
        try {
            startActivityForResult(i, REQ_WALLPAPER);
        } catch (Exception noPicker) {
            toast("No file picker is available on this phone.");
        }
    }

    private void handleWallpaperPick(int resultCode, Intent data) {
        if (resultCode != RESULT_OK || data == null
                || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            getContentResolver().takePersistableUriPermission(uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (Exception ignored) {
        }
        String mime = null;
        try {
            mime = getContentResolver().getType(uri);
        } catch (Exception ignored) {
        }
        String name = uri.getLastPathSegment();
        int kind = LobbyWallpaper.kindFor(mime, name);
        GxStore store = GxStore.of(this);
        if (kind == LobbyWallpaper.KIND_NONE) {
            toast("That file is not a video or a GIF — "
                    + "the wallpaper was not changed.");
        } else {
            store.setLobbyWallpaper(uri.toString(), kind);
            toast("Wallpaper set — it plays behind the Lobby.");
        }
        if ("theme".equals(detailPkg)) openPage(themePage());
    }

    /** The session recap page (Wave 4): the latest session of
     *  a game as a card of honest figures, plus a shareable
     *  drawn image of the same card. Figures the session did
     *  not measure are simply not lines — nothing invented. */
    private View recapPage(final String pkg) {
        final GxStore store = GxStore.of(this);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Session recap — "
                + GameData.labelOf(this, pkg), () -> openGameDetail(pkg)));
        GameStore.Session latest = null;
        long todayMs = 0;
        for (GameStore.Session s : GameStore.loadSessions(store)) {
            if (!s.pkg.equals(pkg)) continue;
            if (s.startMs >= GameData.dayStartMs()) {
                todayMs += GameStore.durationMs(s);
            }
            if (latest == null || s.startMs > latest.startMs) latest = s;
        }
        if (latest == null) {
            col.addView(body("No sessions logged for this game yet. "
                    + "Sessions are recorded while the game watcher "
                    + "is on.", MUTED, 13));
            return page;
        }
        final GameStore.Session shown = latest;
        final long todayFinal = todayMs;
        LinearLayout c = card();
        TextView title = body(GameData.labelOf(this, pkg), TEXT, 16);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        c.addView(title);
        c.addView(body(Friendly.formatWhen(shown.startMs), MUTED, 12));
        for (String line : RecapCard.lines(shown, todayMs)) {
            TextView t = body(line, TEXT, 13.5f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(4);
            c.addView(t, lp);
        }
        col.addView(c);
        col.addView(softButton("Share the recap card", v ->
                shareRecapCard(pkg, shown, todayFinal)));
        col.addView(switchRow("Recap notifications",
                "When a session of a minute or more ends, a "
                        + "notification offers this recap. The card "
                        + "itself is always here, either way.",
                store.recapOn(), on -> store.setRecapOn(on)));
        return page;
    }

    /** Draws the recap card off-screen and shares it as a
     *  PNG through the app's own share provider. */
    private void shareRecapCard(String pkg, GameStore.Session s,
                                long todayMs) {
        try {
            LinearLayout cardView = new LinearLayout(this);
            cardView.setOrientation(LinearLayout.VERTICAL);
            cardView.setBackgroundColor(CARD);
            cardView.setPadding(dp(28), dp(24), dp(28), dp(24));
            TextView brand = new TextView(this);
            brand.setText("GX GALAXY — SESSION RECAP");
            brand.setTextColor(CYAN);
            brand.setTextSize(15);
            brand.setTypeface(Typeface.DEFAULT_BOLD);
            cardView.addView(brand);
            TextView title = new TextView(this);
            title.setText(GameData.labelOf(this, pkg));
            title.setTextColor(TEXT);
            title.setTextSize(24);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            cardView.addView(title);
            TextView when = new TextView(this);
            when.setText(Friendly.formatWhen(s.startMs));
            when.setTextColor(MUTED);
            when.setTextSize(14);
            cardView.addView(when);
            for (String line : RecapCard.lines(s, todayMs)) {
                TextView t = new TextView(this);
                t.setText(line);
                t.setTextColor(TEXT);
                t.setTextSize(17);
                LinearLayout.LayoutParams lp =
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = dp(8);
                cardView.addView(t, lp);
            }
            int width = 1080;
            cardView.measure(
                    View.MeasureSpec.makeMeasureSpec(width,
                            View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(0,
                            View.MeasureSpec.UNSPECIFIED));
            int height = Math.max(1, cardView.getMeasuredHeight());
            cardView.layout(0, 0, width, height);
            Bitmap bmp = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            cardView.draw(canvas);
            File dir = new File(getCacheDir(), "shared");
            if (!dir.isDirectory()) dir.mkdirs();
            File out = new File(dir, "gx_recap.png");
            java.io.FileOutputStream fos =
                    new java.io.FileOutputStream(out);
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            fos.close();
            bmp.recycle();
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("image/png");
            share.putExtra(Intent.EXTRA_STREAM,
                    ShareProvider.uriFor(this, out));
            share.putExtra(Intent.EXTRA_TEXT,
                    RecapCard.shareText(pkg, s, todayMs));
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Share recap"));
        } catch (Throwable failed) {
            CrashLog.recordCaught(this, "recap share", failed);
            toast("The recap card could not be shared on this phone.");
        }
    }

    /** The input mapping gate (Wave 4): the same ban-risk
     *  warning page the macros use — one acceptance covers
     *  the whole automation family. */
    void openInputMapping(final String pkg) {
        detailPkg = pkg;
        final GxStore store = GxStore.of(this);
        if (!store.macroWarningAccepted()) {
            View page = pageColumn();
            LinearLayout col = columnOf(page);
            col.addView(backRow("Input mapping",
                    () -> openGameDetail(pkg)));
            LinearLayout wc = new LinearLayout(this);
            wc.setOrientation(LinearLayout.VERTICAL);
            wc.setBackgroundResource(R.drawable.warn_bg);
            wc.setPadding(dp(16), dp(14), dp(16), dp(14));
            TextView wt = body("Before you use input mapping", TEXT, 16);
            wt.setTypeface(Typeface.DEFAULT_BOLD);
            wc.addView(wt);
            wc.addView(body("Some games ban accounts for "
                    + "automation — trigger buttons, rapid fire "
                    + "and the AI Trigger are automation, and "
                    + "using them can get an account banned. Gx "
                    + "Galaxy cannot hide that you use them, and "
                    + "it will not try. Use them at your own "
                    + "risk, and only in games where you accept "
                    + "that risk.", TEXT, 13.5f));
            col.addView(wc);
            col.addView(primaryButton("I understand — continue", v -> {
                store.setMacroWarningAccepted();
                openInputMapping(pkg);
            }));
            openPage(page);
            return;
        }
        openPage(inputMappingPage(pkg));
    }

    private View inputMappingPage(final String pkg) {
        final GxStore store = GxStore.of(this);
        final GameStore.Profile profile =
                GameStore.loadProfile(store, pkg);
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Input mapping — "
                + GameData.labelOf(this, pkg),
                () -> openGameDetail(pkg)));

        col.addView(sectionTitle("Trigger buttons"));
        LinearLayout tc = card();
        tc.addView(body("Small floating buttons over the game. "
                + "Drag one to move it; tap it to fire. With a "
                + "Shizuku / Root helper live, taps are injected "
                + "through the helper's input tool; without one, "
                + "the accessibility service makes the same taps. "
                + "The native merged-touch tier some apps use is "
                + "not shipped — see Access mode for why.",
                MUTED, 12.5f));
        tc.addView(switchRow("Show trigger buttons",
                "Only in sessions, only for this game.",
                profile.triggersOn, on -> {
                    profile.triggersOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        final List<GameStore.Trigger> triggers =
                GameStore.loadTriggers(store, pkg);
        for (int i = 0; i < triggers.size(); i++) {
            final int idx = i;
            final GameStore.Trigger tr = triggers.get(i);
            tc.addView(body("Trigger " + (idx + 1) + " — "
                    + InputMap.actionName(tr.action)
                    + (tr.action == InputMap.ACTION_RAPID
                            ? " · " + tr.rapidPerSec + "/s" : ""),
                    TEXT, 13.5f));
            tc.addView(softButton("Change action", v -> {
                tr.action = InputMap.clampAction(tr.action + 1);
                GameStore.saveTriggers(store, pkg, triggers);
                detailPkg = pkg;
                openPage(inputMappingPage(pkg));
            }));
            if (tr.action != InputMap.ACTION_MACRO) {
                tc.addView(softButton("Set its tap point in the game",
                        v -> launchPointPicker(pkg, idx)));
            }
            if (tr.action == InputMap.ACTION_RAPID) {
                tc.addView(seekRow("Rapid fire (taps per second)",
                        1, InputMap.MAX_RAPID_PER_SEC, tr.rapidPerSec,
                        val -> {
                            tr.rapidPerSec = val;
                            GameStore.saveTriggers(store, pkg, triggers);
                        }));
            }
            tc.addView(softButton("Remove trigger " + (idx + 1), v -> {
                triggers.remove(idx);
                GameStore.saveTriggers(store, pkg, triggers);
                detailPkg = pkg;
                openPage(inputMappingPage(pkg));
            }));
        }
        if (triggers.size() < GameStore.MAX_TRIGGERS) {
            tc.addView(softButton("Add a trigger button", v -> {
                triggers.add(new GameStore.Trigger());
                GameStore.saveTriggers(store, pkg, triggers);
                detailPkg = pkg;
                openPage(inputMappingPage(pkg));
            }));
        }
        col.addView(tc);

        col.addView(sectionTitle("AI Trigger — watch for a button"));
        LinearLayout ac = card();
        ac.addView(body("Simple template matching, honestly: "
                + "Gx Galaxy compares a small picture you capture "
                + "against the screen every couple of seconds "
                + "(heavily downscaled, so small or fast-moving "
                + "targets can be missed). When the match is "
                + "strong enough, it fires the action below. "
                + "Needs screen capture allowed.", MUTED, 12.5f));
        ac.addView(switchRow("AI Trigger on",
                "Watches during this game's sessions.",
                profile.aiTriggerOn, on -> {
                    profile.aiTriggerOn = on;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        File tpl = OverlayService.templateFile(this, pkg);
        ac.addView(body(tpl.isFile()
                ? "Template: captured and ready."
                : "Template: none yet — capture one in the game.",
                TEXT, 12.5f));
        ac.addView(softButton("Capture a template in the game",
                v -> launchTemplateCapture(pkg)));
        ac.addView(seekRow("Match strength needed (%)",
                60, 98,
                profile.aiThreshold, val -> {
                    profile.aiThreshold = val;
                    GameStore.saveProfile(store, pkg, profile);
                }));
        ac.addView(softButton("When it matches: "
                + (profile.aiAction == InputMap.ACTION_MACRO
                        ? "Play the macro" : "Tap the match"),
                v -> {
                    profile.aiAction = profile.aiAction
                            == InputMap.ACTION_MACRO ? 0 : 1;
                    GameStore.saveProfile(store, pkg, profile);
                    detailPkg = pkg;
                    openPage(inputMappingPage(pkg));
                }));
        col.addView(ac);
        return page;
    }

    /** Sends the user into the game with the point picker up. */
    private void launchPointPicker(String pkg, int triggerIndex) {
        if (!Settings.canDrawOverlays(this)) {
            toast("Draw over apps is needed — see Setup.");
            return;
        }
        Intent ov = new Intent(this, OverlayService.class);
        ov.setAction(OverlayService.ACTION_PICK_POINT);
        ov.putExtra(OverlayService.EXTRA_PKG, pkg);
        ov.putExtra(OverlayService.EXTRA_TRIGGER_INDEX, triggerIndex);
        try {
            startService(ov);
        } catch (Throwable refused) {
            toast("The game bar could not start on this phone.");
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
            } catch (Throwable refused) {
                toast("That game could not be opened — it may "
                        + "have been uninstalled or disabled.");
            }
        } else {
            toast("That game cannot be opened.");
        }
    }

    /** Sends the user into the game with the template
     *  capture square up (capture permission first, through
     *  the same flow the recorder uses). */
    private void launchTemplateCapture(String pkg) {
        if (!Settings.canDrawOverlays(this)) {
            toast("Draw over apps is needed — see Setup.");
            return;
        }
        if (!CaptureService.ready()) {
            toast("Allow screen capture when asked — the "
                    + "template is cropped from a captured frame.");
            pendingCapturePkg = pkg;
            requestProjection();
            // After the grant, onActivityResult relaunches the
            // game; the capture square is started here anyway
            // so a second tap lands straight in.
        }
        Intent ov = new Intent(this, OverlayService.class);
        ov.setAction(OverlayService.ACTION_CAPTURE_TEMPLATE);
        ov.putExtra(OverlayService.EXTRA_PKG, pkg);
        try {
            startService(ov);
        } catch (Throwable refused) {
            toast("The game bar could not start on this phone.");
            return;
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(launch);
            } catch (Throwable refused) {
                toast("That game could not be opened — it may "
                        + "have been uninstalled or disabled.");
            }
        } else {
            toast("That game cannot be opened.");
        }
    }

    /** The in-app Album (Wave 4): everything Gx Galaxy saved
     *  — screenshots, recordings and GIFs — listed straight
     *  from the two public folders the captures already use,
     *  newest first, grouped into Today and Earlier. Direct
     *  file listing: no new permission is needed to show the
     *  app its own files. */
    private View albumPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow("Album", () -> showTab(2)));
        List<File> files = albumFiles();
        if (files.isEmpty()) {
            col.addView(body("Nothing here yet. Screenshots, "
                    + "recordings and GIFs you make from the game "
                    + "bar land in Pictures/GxGalaxy and "
                    + "Movies/GxGalaxy — and show up here.",
                    MUTED, 13));
            return page;
        }
        long dayStart = GameData.dayStartMs();
        boolean todayHead = false;
        boolean earlierHead = false;
        for (final File f : files) {
            boolean today = f.lastModified() >= dayStart;
            if (today && !todayHead) {
                col.addView(sectionTitle("Today"));
                todayHead = true;
            }
            if (!today && !earlierHead) {
                col.addView(sectionTitle("Earlier"));
                earlierHead = true;
            }
            LinearLayout c = card();
            ImageView thumb = new ImageView(this);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            thumb.setBackgroundColor(0xFF0B0E1D);
            c.addView(thumb, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
            loadAlbumThumb(f, thumb);
            c.addView(body(f.getName(), TEXT, 13));
            c.addView(body(Friendly.formatWhen(f.lastModified())
                    + " · " + Friendly.formatBytes(f.length()),
                    MUTED, 12));
            c.addView(softButton("Open", v -> {
                detailPkg = "albumview";
                openPage(albumViewPage(f));
            }));
            col.addView(c);
        }
        return page;
    }

    private List<File> albumFiles() {
        List<File> out = new ArrayList<>();
        File pics = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES), "GxGalaxy");
        File movs = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_MOVIES), "GxGalaxy");
        for (File dir : new File[]{pics, movs}) {
            File[] list = dir.listFiles();
            if (list == null) continue;
            for (File f : list) {
                if (f.isFile()) out.add(f);
            }
        }
        out.sort((a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return out;
    }

    private void loadAlbumThumb(final File f, final ImageView iv) {
        new Thread(() -> {
            Bitmap bmp = null;
            String n = f.getName().toLowerCase(java.util.Locale.US);
            try {
                if (n.endsWith(".mp4")) {
                    MediaMetadataRetriever mmr =
                            new MediaMetadataRetriever();
                    mmr.setDataSource(f.getAbsolutePath());
                    bmp = mmr.getFrameAtTime(0);
                    mmr.release();
                } else {
                    android.graphics.BitmapFactory.Options o =
                            new android.graphics.BitmapFactory.Options();
                    o.inSampleSize = 4;
                    bmp = android.graphics.BitmapFactory
                            .decodeFile(f.getAbsolutePath(), o);
                }
            } catch (Throwable ignored) {
            }
            final Bitmap shown = bmp;
            if (shown != null) {
                ui.post(() -> iv.setImageBitmap(shown));
            }
        }, "gx-album-thumb").start();
    }

    private View albumViewPage(final File f) {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        col.addView(backRow(f.getName(), () -> {
            detailPkg = "album";
            openPage(albumPage());
        }));
        String n = f.getName().toLowerCase(java.util.Locale.US);
        boolean video = n.endsWith(".mp4");
        if (video) {
            final android.widget.VideoView vv =
                    new android.widget.VideoView(this);
            vv.setVideoPath(f.getAbsolutePath());
            vv.setMediaController(
                    new android.widget.MediaController(this));
            col.addView(vv, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
            vv.start();
        } else {
            ImageView iv = new ImageView(this);
            iv.setAdjustViewBounds(true);
            android.graphics.BitmapFactory.Options o =
                    new android.graphics.BitmapFactory.Options();
            o.inSampleSize = 2;
            Bitmap bmp = android.graphics.BitmapFactory
                    .decodeFile(f.getAbsolutePath(), o);
            if (bmp != null) iv.setImageBitmap(bmp);
            col.addView(iv);
        }
        col.addView(body(Friendly.formatWhen(f.lastModified())
                + " · " + Friendly.formatBytes(f.length()), MUTED, 12.5f));
        col.addView(softButton("Share", v -> {
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType(video ? "video/mp4" : "image/*");
            share.putExtra(Intent.EXTRA_STREAM,
                    ShareProvider.uriFor(this, f));
            share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(share, "Share"));
        }));
        col.addView(softButton("Delete", v ->
                cardBuilder()
                        .setTitle("Delete this file?")
                        .setMessage(f.getName()
                                + " will be deleted from the "
                                + "GxGalaxy folder. This cannot be "
                                + "undone.")
                        .setPositiveButton("Delete", (d, w) -> {
                            boolean gone = f.delete();
                            if (gone) {
                                try {
                                    sendBroadcast(new Intent(
                                            Intent.ACTION_MEDIA_SCANNER_SCAN_FILE,
                                            Uri.fromFile(f)));
                                } catch (Throwable ignored) {
                                }
                            }
                            toast(gone ? "Deleted" : "Could not delete it");
                            detailPkg = "album";
                            openPage(albumPage());
                        })
                        .setNegativeButton("Cancel", null)
                        .show()));
        return page;
    }

    /** AI Chat (Wave 4): a plain chat against an
     *  OpenAI-compatible endpoint with the USER's own key.
     *  No key ships with the app and nothing is proxied —
     *  requests go straight from this phone to the endpoint
     *  the user typed. The key lives only in the app's
     *  private storage and never enters a backup. The
     *  conversation is kept in memory only. */
    private View aiChatPage() {
        final GxStore store = GxStore.of(this);
        View page = pageColumn();
        final LinearLayout col = columnOf(page);
        col.addView(backRow("AI Chat — online only, your own key",
                () -> showTab(2)));
        col.addView(body("Online only: this page talks to the "
                + "endpoint below over the internet. Everything "
                + "else in Gx Galaxy works offline — online just "
                + "makes it better.", CYAN, 12.5f));
        final List<AiChat.Msg> convo = new ArrayList<>();
        final LinearLayout setup = card();
        setup.addView(body("Bring your own key: paste an API "
                + "key from an AI provider that speaks the "
                + "OpenAI chat format. Gx Galaxy ships with no "
                + "key and no account — without yours, this page "
                + "cannot chat. The key is stored only in this "
                + "app's private storage on this phone, is sent "
                + "only to the endpoint below, and never enters "
                + "a backup file.", MUTED, 12.5f));
        final EditText epEdit = new EditText(this);
        epEdit.setText(store.aiEndpoint());
        epEdit.setHint("Endpoint URL");
        epEdit.setTextColor(TEXT);
        epEdit.setHintTextColor(MUTED);
        setup.addView(epEdit);
        final EditText modelEdit = new EditText(this);
        modelEdit.setText(store.aiModel());
        modelEdit.setHint("Model name");
        modelEdit.setTextColor(TEXT);
        modelEdit.setHintTextColor(MUTED);
        setup.addView(modelEdit);
        final EditText keyEdit = new EditText(this);
        keyEdit.setText(store.aiKey());
        keyEdit.setHint("API key (stored privately, never backed up)");
        keyEdit.setTextColor(TEXT);
        keyEdit.setHintTextColor(MUTED);
        keyEdit.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        setup.addView(keyEdit);
        setup.addView(body("An http:// endpoint (a local "
                + "server on your own network) sends the key "
                + "unencrypted — use https:// for anything over "
                + "the internet.", MUTED, 12));
        setup.addView(softButton("Save", v -> {
            store.setAiEndpoint(AiChat.cleanEndpoint(
                    epEdit.getText().toString()));
            store.setAiModel(AiChat.cleanModel(
                    modelEdit.getText().toString()));
            store.setAiKey(keyEdit.getText().toString().trim());
            toast("AI Chat settings saved");
        }));
        col.addView(setup);

        final LinearLayout transcript = card();
        transcript.addView(body("Chats are not saved — leaving "
                + "this page clears the conversation.", MUTED, 12));
        col.addView(transcript);
        final EditText input = new EditText(this);
        input.setHint("Message");
        input.setTextColor(TEXT);
        input.setHintTextColor(MUTED);
        col.addView(input);
        col.addView(primaryButton("Send", v -> {
            final String msg = input.getText().toString().trim();
            if (msg.isEmpty()) return;
            if (!AiChat.keyUsable(store.aiKey())) {
                toast("Add your API key above first — "
                        + "Gx Galaxy ships without one.");
                return;
            }
            String ep = AiChat.cleanEndpoint(store.aiEndpoint());
            boolean localEp = ep != null && (ep.contains("://localhost")
                    || ep.contains("://127.0.0.1")
                    || ep.contains("://192.168.")
                    || ep.contains("://10."));
            if (!localEp && !isOnline()) {
                toast("You are offline — AI Chat is online only. "
                        + "Everything else in Gx Galaxy keeps "
                        + "working.");
                return;
            }
            input.setText("");
            convo.add(new AiChat.Msg("user", msg));
            TextView mine = body("You: " + msg, TEXT, 13.5f);
            transcript.addView(mine);
            final TextView replySlot = body("Thinking…", MUTED, 13.5f);
            transcript.addView(replySlot);
            final String endpoint = AiChat.cleanEndpoint(
                    store.aiEndpoint());
            final String model = AiChat.cleanModel(store.aiModel());
            if (endpoint == null || model == null) {
                toast("The endpoint or model above is not valid — "
                        + "fix it and tap Save.");
                return;
            }
            final String key = store.aiKey();
            final List<AiChat.Msg> sendCopy =
                    AiChat.trimmed(convo, 20);
            new Thread(() -> {
                String reply = null;
                String error = null;
                try {
                    java.net.HttpURLConnection conn =
                            (java.net.HttpURLConnection) new java.net.URL(
                                    endpoint).openConnection();
                    conn.setRequestMethod("POST");
                    conn.setConnectTimeout(20000);
                    conn.setReadTimeout(60000);
                    conn.setDoOutput(true);
                    conn.setRequestProperty("Content-Type",
                            "application/json");
                    conn.setRequestProperty("Authorization",
                            "Bearer " + key);
                    byte[] payload = AiChat.requestJson(model, sendCopy)
                            .getBytes(java.nio.charset.StandardCharsets.UTF_8);
                    java.io.OutputStream os = conn.getOutputStream();
                    os.write(payload);
                    os.close();
                    int code = conn.getResponseCode();
                    java.io.InputStream in = code >= 200 && code < 300
                            ? conn.getInputStream()
                            : conn.getErrorStream();
                    String bodyText = "";
                    if (in != null) {
                        java.io.ByteArrayOutputStream bos =
                                new java.io.ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int r;
                        while ((r = in.read(buf)) > 0) {
                            bos.write(buf, 0, r);
                        }
                        bodyText = bos.toString("UTF-8");
                    }
                    if (code >= 200 && code < 300) {
                        reply = AiChat.replyOf(bodyText);
                        if (reply == null) {
                            error = "The reply could not be read.";
                        }
                    } else {
                        String e = AiChat.errorOf(bodyText);
                        error = "The service said (HTTP " + code + "): "
                                + (e != null ? e : "request failed");
                    }
                } catch (Throwable failed) {
                    error = "Could not reach the endpoint: "
                            + failed.getMessage();
                }
                final String replyFinal = reply;
                final String errorFinal = error;
                ui.post(() -> {
                    if (replyFinal != null) {
                        convo.add(new AiChat.Msg("assistant", replyFinal));
                        replySlot.setText("AI: " + replyFinal);
                        replySlot.setTextColor(TEXT);
                    } else {
                        replySlot.setText(errorFinal);
                        replySlot.setTextColor(DANGER);
                    }
                });
            }, "gx-ai-chat").start();
        }));
        return page;
    }

    /** sysctl recipes (Wave 4): the AOSP recipe's sibling —
     *  common kernel values read through the helper, and a
     *  copyable script whose write lines are ALL commented
     *  out. Generate-only, like the AOSP page: nothing here
     *  is ever executed by the app. */
    private View sysctlPage() {
        View page = pageColumn();
        final LinearLayout col = columnOf(page);
        col.addView(backRow("Kernel values (sysctl)",
                () -> showTab(2)));
        col.addView(body("Common kernel tuning values, read "
                + "through the shell helper. The script below is "
                + "a recipe: every write line is commented out, "
                + "so even pasting it into a root shell changes "
                + "nothing until you uncomment a line yourself. "
                + "Gx Galaxy never writes these values.",
                MUTED, 12.5f));
        final TextView scriptView = body("Reading…", MUTED, 12.5f);
        scriptView.setTypeface(Typeface.MONOSPACE);
        scriptView.setTextIsSelectable(true);
        LinearLayout c = card();
        c.addView(scriptView);
        col.addView(c);
        final String[] scriptRef = new String[1];
        col.addView(softButton("Read the values again", v -> {
            detailPkg = "sysctl";
            openPage(sysctlPage());
        }));
        col.addView(softButton("Copy the recipe", v -> {
            if (scriptRef[0] == null) {
                toast("Still reading — try again in a moment.");
                return;
            }
            android.content.ClipboardManager cm =
                    (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(android.content.ClipData.newPlainText(
                        "Gx Galaxy sysctl recipe", scriptRef[0]));
                toast("Copied");
            }
        }));
        col.addView(softButton("Share the recipe", v -> {
            if (scriptRef[0] == null) {
                toast("Still reading — try again in a moment.");
                return;
            }
            Intent share = new Intent(Intent.ACTION_SEND);
            share.setType("text/plain");
            share.putExtra(Intent.EXTRA_TEXT, scriptRef[0]);
            startActivity(Intent.createChooser(share, "Share recipe"));
        }));
        new Thread(() -> {
            java.util.Map<String, String> values =
                    new java.util.LinkedHashMap<>();
            for (SysctlData.Key k : SysctlData.KEYS) {
                ShellProtocol.Result r = PrivAccess.execOrNull(this,
                        PrivCommands.sysctlRead(k.name));
                values.put(k.name,
                        r == null ? null : SysctlData.cleanValue(r.output));
            }
            final String script = SysctlData.recipe(values);
            scriptRef[0] = script;
            ui.post(() -> scriptView.setText(script));
        }, "gx-sysctl").start();
        return page;
    }

    private View settingsPage() {
        View page = pageColumn();
        LinearLayout col = columnOf(page);
        LinearLayout section = col;
        col.addView(header("Settings"));
        col.addView(sub("Help first. The rest is optional."));
        section = collapsibleSection(col, "Start here", true);
        section.addView(primaryButton("Help", v -> {
            detailPkg = "help";
            openPage(helpPage());
        }));
        section.addView(softButton("Report a problem \u2014 bug or suggestion", v -> {
            startActivity(new Intent(this, ReportActivity.class));
        }));
        section.addView(softButton("Setup wizard \u2014 name, avatar, style", v -> {
            openWizard();
        }));
        section.addView(softButton("Take the Lobby tour again", v -> {
            showTab(0);
            ui.postDelayed(this::startTour, 450);
        }));
        section.addView(softButton("Setup \u2014 permissions, one by one", v -> {
            detailPkg = "setup";
            openPage(setupPage());
        }));
        section.addView(softButton("Choose a mode \u2014 No root, Shizuku, Root", v -> {
            detailPkg = "access";
            openPage(accessModePage());
        }));

        section = collapsibleSection(col, "Your games", false);
        section.addView(softButton("Career \u2014 playtime, achievements, notes", v -> {
            detailPkg = "career";
            openPage(careerPage());
        }));
        section.addView(softButton("Floating apps \u2014 apps over your game", v -> {
            detailPkg = "floats";
            openPage(floatAppsPage());
        }));
        section.addView(softButton("Safe list \u2014 apps never stopped", v -> {
            detailPkg = "safe";
            openPage(safeListPage());
        }));
        section.addView(softButton("App lists \u2014 never-close & close-at-start", v -> {
            detailPkg = "templates";
            openPage(templatesPage());
        }));
        section.addView(softButton("Task Manager \u2014 running apps & memory", v -> {
            detailPkg = "tasks";
            openPage(taskManagerPage());
        }));
        section.addView(softButton("Album \u2014 screenshots, recordings & GIFs", v -> {
            detailPkg = "album";
            openPage(albumPage());
        }));
        section.addView(softButton("Music playlist \u2014 songs for the game bar", v -> {
            detailPkg = "playlist";
            openPage(playlistPage());
        }));

        section = collapsibleSection(col, "Look & feel", false);
        section.addView(softButton("Appearance & Lobby theme", v -> {
            detailPkg = "theme";
            openPage(themePage());
        }));
        section.addView(softButton("Character \u2014 your companion", v -> {
            detailPkg = "character";
            openPage(characterPage());
        }));
        section.addView(softButton("Game bar style", v -> {
            detailPkg = "panelstyle";
            openPage(panelStylePage());
        }));

        section = collapsibleSection(col, "Advanced", false);
        section.addView(softButton("Backup \u2014 export / import everything", v -> {
            detailPkg = "backup";
            openPage(backupPage());
        }));
        section.addView(softButton("AI Chat \u2014 online only, your own key", v -> {
            detailPkg = "aichat";
            openPage(aiChatPage());
        }));
        section.addView(softButton("Kernel values \u2014 advanced tweaks", v -> {
            detailPkg = "sysctl";
            openPage(sysctlPage());
        }));

        section = collapsibleSection(col, "While playing", false);
        section.addView(watcherCard());
        section.addView(softButton("Open the game bar with — "
                + barTriggerName(GxStore.of(this).barTrigger()), v -> {
            detailPkg = "trigger";
            openPage(barTriggerPage());
        }));
        LinearLayout feel = card();
        feel.addView(switchRow("Launch animation",
                "A short drawn welcome — stars and the reactor ring — "
                        + "when a session starts. About a second, a tap "
                        + "skips it, and Battery saving mode never "
                        + "shows it.",
                GxStore.of(this).launchAnim(),
                on -> GxStore.of(this).setLaunchAnim(on)));
        feel.addView(switchRow("Haptics",
                "A small tap of feedback on buttons, tabs and "
                        + "switches. Your phone's own touch-"
                        + "feedback setting still wins.",
                GxStore.of(this).hapticsOn(),
                on -> GxStore.of(this).setHapticsOn(on)));
        feel.addView(switchRow("Animations",
                "Page slides, press feedback and rows rising "
                        + "in. Off — or the phone's animator "
                        + "scale off — and everything is still.",
                GxStore.of(this).animationsOn(),
                on -> {
                    GxStore.of(this).setAnimationsOn(on);
                    UiAnim.userEnabled = on;
                }));
        feel.addView(switchRow("UI sounds",
                "Small soft blips when the game bar opens and when "
                        + "a tile is tapped. Off by default — the bar "
                        + "stays silent until you ask for sound.",
                GxStore.of(this).uiSounds(),
                on -> GxStore.of(this).setUiSounds(on)));
        section.addView(feel);
        LinearLayout c1 = card();
        c1.addView(switchRow("Network guard right now",
                GxVpnService.isRunning()
                        ? "Running for " + GameData.labelOf(this, GxVpnService.guardedGame())
                        + ". Turn off here; turn on from a game's bar."
                        : "Off. Turn it on from the game bar while playing.",
                GxVpnService.isRunning(),
                on -> {
                    if (!on) {
                        Intent v = new Intent(this, GxVpnService.class);
                        v.setAction(GxVpnService.ACTION_STOP);
                        startService(v);
                        showTab(2);
                    }
                }));
        section.addView(c1);

        section = collapsibleSection(col, "Offline first", false);
        LinearLayout offlineCard = card();
        offlineCard.addView(body("Works offline — online just "
                + "makes it better.", TEXT, 14));
        offlineCard.addView(body("The Lobby, library, profiles, "
                + "boost, game bar, crosshair, chips, recording, "
                + "macros and stats all run on this phone — no "
                + "account, no connection needed, nothing nags "
                + "or blocks when you are offline. Being online "
                + "only adds: update checks, AI Chat (your own "
                + "key), the mini browser, and the ping reading "
                + "in the chips. Those say \"online only\" "
                + "where they live, and degrade quietly without "
                + "a connection.", MUTED, 12.5f));
        offlineCard.addView(body(isOnline()
                ? "Right now: online."
                : "Right now: offline — everything above still "
                        + "works.", CYAN, 12.5f));
        section.addView(offlineCard);

        section = collapsibleSection(col, "Quick Settings tile", false);
        LinearLayout tileCard = card();
        tileCard.addView(body("Add the \"Gx game bar\" tile to "
                + "your Quick Settings shade (edit tiles, drag "
                + "it in) and one tap toggles the game bar for "
                + "the game picked in the Lobby — Boost lives "
                + "in the bar as Optimize. No game picked yet, "
                + "the tile opens Gx Galaxy instead.", MUTED, 12.5f));
        section.addView(tileCard);

        section = collapsibleSection(col, "All sessions", false);
        LinearLayout c2 = card();
        List<GameStore.Session> sessions = GameStore.loadSessions(GxStore.of(this));
        if (sessions.isEmpty()) {
            c2.addView(body("No sessions yet. Play a game with BOOST & PLAY and it will show here.", MUTED, 13));
        } else {
            sessions.sort((a, b) -> Long.compare(b.startMs, a.startMs));
            int shown = 0;
            for (GameStore.Session s : sessions) {
                if (++shown > 15) break;
                int batt = (s.batteryStartPct >= 0 && s.batteryEndPct >= 0)
                        ? s.batteryStartPct - s.batteryEndPct : -1;
                c2.addView(body(GameData.labelOf(this, s.pkg) + " · "
                        + Friendly.formatWhen(s.startMs) + " · "
                        + fmtDuration(GameStore.durationMs(s))
                        + (batt >= 0 ? " · battery −" + batt + "%" : "")
                        + (s.forceStopped >= 0
                        ? " · " + ParadeLogic.resultLine(
                                s.forceStopped, s.forceSkipped) : ""), TEXT, 13));
            }
            c2.addView(softButton("Clear session log", v -> {
                GameStore.saveSessions(GxStore.of(this), new ArrayList<>());
                showTab(2);
            }));
        }
        section.addView(c2);

        section = collapsibleSection(col, "Captures", false);
        LinearLayout capCard = card();
        capCard.addView(switchRow("Add Gx Galaxy watermark to captures",
                "Screenshots get a small Gx Galaxy wordmark drawn into the "
                        + "bottom-right corner. Recordings show the same "
                        + "mark as a small overlay while they run — it "
                        + "becomes part of the video picture.",
                GxStore.of(this).watermark(),
                on -> GxStore.of(this).setWatermark(on)));
        capCard.addView(body("Make animated GIFs from recordings with the "
                + "game bar's GIF tile while playing.", MUTED, 12));
        section.addView(capCard);

        section = collapsibleSection(col, "Screen text reading", false);
        LinearLayout c3 = card();
        c3.addView(body(OcrHolder.SIZE_NOTE, MUTED, 12.5f));
        section.addView(c3);

        section = collapsibleSection(col, "Shell tools", false);
        section.addView(shellToolsCard());

        section = collapsibleSection(col, "AOSP recipe", false);
        LinearLayout recipeCard = card();
        recipeCard.addView(body("Prefer to run the system "
                + "tweaks yourself? This page writes out every "
                + "tweak Gx Galaxy's modes apply — governor, "
                + "per-game refresh and DPI, the Hunt lens, "
                + "kernel picks — as one commented shell "
                + "script you can copy, inspect and run by "
                + "hand on your own device. The app generates "
                + "the text only; it never runs it.",
                MUTED, 12.5f));
        recipeCard.addView(softButton("Open the AOSP recipe", v -> {
            detailPkg = "recipe";
            openPage(aospRecipePage());
        }));
        section.addView(recipeCard);

        section = collapsibleSection(col, "Crash reports", false);
        LinearLayout crashCard = card();
        crashCard.addView(body(CrashLog.read(this) == null
                ? "No crashes recorded."
                : "A crash or error report is saved — open it to "
                        + "read or share it.", MUTED, 12.5f));
        crashCard.addView(softButton("Last crash report", v -> {
            detailPkg = "crash";
            openPage(crashReportPage());
        }));
        section.addView(crashCard);

        section = collapsibleSection(col, "About", false);
        LinearLayout about = card();
        TextView credit = body("Gx Galaxy " + UpdateChecker.ownVersionName(this)
                + "\nIn development — early build, free to try"
                + "\nMade by Carl Justine Dagohoy\nCJVFX · ZGDNEXT", TEXT, 14);
        about.addView(credit);
        about.addView(softButton("What's new in this version",
                v -> showWhatsNew()));
        about.addView(softButton("Check for updates", v -> {
            toast("Checking…");
            UpdateChecker.checkNow(this, (result, entry) -> ui.post(() -> {
                if (result == 0 && entry != null) {
                    showUpdateDialog(entry);
                } else if (result == 1) {
                    toast("Gx Galaxy is up to date.");
                } else {
                    toast("The check could not finish — no connection, or the catalogue could not be read.");
                }
            }));
        }));
        section.addView(about);
        return page;
    }

    // ---------------------------------------------------------------
    // Capture consent + update dialog

    private void requestProjection() {
        MediaProjectionManager mpm = (MediaProjectionManager)
                getSystemService(MEDIA_PROJECTION_SERVICE);
        if (mpm == null) {
            toast("This phone cannot share its screen.");
            return;
        }
        startActivityForResult(mpm.createScreenCaptureIntent(), REQ_PROJECTION);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_COVER) {
            String pkg = pendingCoverPkg;
            pendingCoverPkg = null;
            if (resultCode == RESULT_OK && data != null
                    && data.getData() != null && pkg != null) {
                showCoverCropDialog(pkg, data.getData());
            }
            return;
        }
        if (requestCode == REQ_TEMPLATE_IMPORT) {
            handleTemplateImport(resultCode, data);
            return;
        }
        if (requestCode == REQ_CHARPACK_IMPORT) {
            handleCharPackImport(resultCode, data);
            return;
        }
        if (requestCode == REQ_BACKUP_IMPORT) {
            handleBackupImport(resultCode, data);
            return;
        }
        if (requestCode == REQ_PLAYLIST_PICK) {
            handlePlaylistPick(resultCode, data);
            return;
        }
        if (requestCode == REQ_WALLPAPER) {
            handleWallpaperPick(resultCode, data);
            return;
        }
        if (requestCode == REQ_AVATAR) {
            handleAvatarPick(resultCode, data);
            return;
        }
        if (requestCode != REQ_PROJECTION) return;
        if (resultCode != RESULT_OK || data == null) {
            toast("Screen capture was not allowed — recording, screenshots, the magnifier and text reading stay off.");
            pendingCapturePkg = null;
            return;
        }
        Intent svc = new Intent(this, CaptureService.class);
        svc.setAction(CaptureService.ACTION_START);
        svc.putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode);
        svc.putExtra(CaptureService.EXTRA_DATA, data);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);
        toast("Capture is ready for this session.");
        if (pendingCapturePkg != null) {
            String pkg = pendingCapturePkg;
            pendingCapturePkg = null;
            ui.postDelayed(() -> launchGame(pkg), 400);
        }
    }

    /** What's new (v0.15): the release list in a dialog. */
    private void showWhatsNew() {
        cardBuilder()
                .setTitle(WhatsNew.TITLE)
                .setMessage(WhatsNew.body()
                        + "\n\nIn development — early build, "
                        + "free to try. Made by Carl Justine "
                        + "Dagohoy · CJVFX · ZGDNEXT")
                .setPositiveButton("Got it", null)
                .show();
    }

    private void showUpdateDialog(final Catalogue.Entry entry) {
        if (entry == null || isFinishing() || isDestroyed()) return;
        View bodyView = getLayoutInflater().inflate(R.layout.dialog_update, null);
        TextView whats = bodyView.findViewById(R.id.tvPopupWhatsNew);
        TextView status = bodyView.findViewById(R.id.tvPopupStatus);
        android.widget.ProgressBar bar = bodyView.findViewById(R.id.pbPopupDownload);
        whats.setText(entry.whatsNew == null || entry.whatsNew.isEmpty()
                ? "A newer Gx Galaxy is ready." : entry.whatsNew);
        // v0.19: a long what's-new scrolls inside its own
        // capped ScrollView; the label, download progress
        // and status below it stay pinned and visible.
        LinearLayout updateBox = (LinearLayout) bodyView;
        int whatsAt = updateBox.indexOfChild(whats);
        updateBox.removeView(whats);
        updateBox.addView(dialogScroll(whats), whatsAt);
        final AlertDialog[] dlg = new AlertDialog[1];
        dlg[0] = new AlertDialog.Builder(this)
                .setTitle("Update found — Gx Galaxy " + entry.versionName)
                .setView(bodyView)
                .setPositiveButton("Update now", null)
                .setNegativeButton("Later", null)
                .setNeutralButton("Skip this version", (d, w) ->
                        UpdateChecker.skip(this, entry.versionCode))
                .setCancelable(true)
                .create();
        dlg[0].setCanceledOnTouchOutside(true);
        dlg[0].setOnShowListener(d -> {
            Button update = dlg[0].getButton(AlertDialog.BUTTON_POSITIVE);
            update.setOnClickListener(v -> {
                update.setEnabled(false);
                bar.setVisibility(View.VISIBLE);
                status.setVisibility(View.VISIBLE);
                status.setText("Downloading…");
                UpdateChecker.downloadAndInstall(this, entry, msg -> {
                    status.setText(msg);
                    bar.setVisibility(View.GONE);
                });
            });
        });
        dlg[0].show();
    }
}

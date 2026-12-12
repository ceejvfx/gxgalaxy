import com.cjd.gxgalaxy.AccessMatrix;
import com.cjd.gxgalaxy.AiChat;
import com.cjd.gxgalaxy.AngleSettings;
import com.cjd.gxgalaxy.AospRecipe;
import com.cjd.gxgalaxy.BackupData;
import com.cjd.gxgalaxy.Barrage;
import com.cjd.gxgalaxy.CharPack;
import com.cjd.gxgalaxy.CompanionLines;
import com.cjd.gxgalaxy.CpuLoad;
import com.cjd.gxgalaxy.DualPress;
import com.cjd.gxgalaxy.EdgeSwipe;
import com.cjd.gxgalaxy.FloatBounds;
import com.cjd.gxgalaxy.FreeformLaunch;
import com.cjd.gxgalaxy.PrivCaps;
import com.cjd.gxgalaxy.PrivCommands;
import com.cjd.gxgalaxy.ShellClient;
import com.cjd.gxgalaxy.ShellProtocol;
import com.cjd.gxgalaxy.ShellServer;
import com.cjd.gxgalaxy.ForceStopRun;
import com.cjd.gxgalaxy.FpsChip;
import com.cjd.gxgalaxy.FpsStats;
import com.cjd.gxgalaxy.GameStore;
import com.cjd.gxgalaxy.GfxInfo;
import com.cjd.gxgalaxy.GifEncoder;
import com.cjd.gxgalaxy.HuntMode;
import com.cjd.gxgalaxy.InputMap;
import com.cjd.gxgalaxy.KernelNodes;
import com.cjd.gxgalaxy.LobbyTheme;
import com.cjd.gxgalaxy.LobbyWallpaper;
import com.cjd.gxgalaxy.NetSpeed;
import com.cjd.gxgalaxy.PanelStyles;
import com.cjd.gxgalaxy.ParadeLogic;
import com.cjd.gxgalaxy.PingAlert;
import com.cjd.gxgalaxy.Playlist;
import com.cjd.gxgalaxy.RecapCard;
import com.cjd.gxgalaxy.ReminderSchedule;
import com.cjd.gxgalaxy.SysctlData;
import com.cjd.gxgalaxy.TemplateMatch;
import com.cjd.gxgalaxy.ProcessNames;
import com.cjd.gxgalaxy.TaskList;
import com.cjd.gxgalaxy.ThermalAdvance;
import com.cjd.gxgalaxy.PingStats;
import com.cjd.gxgalaxy.ScreenFilters;
import com.cjd.gxgalaxy.WatcherGuard;
import com.cjd.gxgalaxy.Achievements;
import com.cjd.gxgalaxy.CareerStats;
import com.cjd.gxgalaxy.LaunchSteps;
import com.cjd.gxgalaxy.ScreenModes;
import com.cjd.gxgalaxy.WizardFlow;
import com.cjd.gxgalaxy.Appearance;
import com.cjd.gxgalaxy.WhatsNew;
import com.cjd.gxgalaxy.BackNav;
import com.cjd.gxgalaxy.ReportLogic;
import com.cjd.gxgalaxy.StartGuide;
import com.cjd.gxgalaxy.FrameMeter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Desktop proof for Gx Galaxy's pure logic:
 *
 *   - GfxInfo: a fabricated framestats dump with ~60 frames
 *     at ~16.6 ms spacing reads as ~60 FPS with data; garbage
 *     and empty input read as no data; a 50 ms frame counts
 *     as jank and a FrameCompleted==0 row is skipped.
 *   - PingStats: avg / min / max / last / loss over known
 *     samples including timeouts, and the 30-sample ring
 *     dropping the oldest samples.
 *   - GameStore: a profile, a macro and session records
 *     round-trip through the Kv store unchanged, and the
 *     session math follows the documented day rule — a
 *     session counts toward the day it STARTED in, at its
 *     full duration.
 */
public class TestMain {

    private static int failures = 0;

    private static void check(boolean cond, String label) {
        System.out.println((cond ? "  OK   " : "  FAIL ") + label);
        if (!cond) failures++;
    }

    /** An in-memory Kv for the GameStore tests. */
    private static final class MapKv implements GameStore.Kv {
        final Map<String, String> map = new HashMap<>();

        @Override
        public String get(String k) {
            return map.get(k);
        }

        @Override
        public void put(String k, String v) {
            map.put(k, v);
        }
    }

    public static void main(String[] args) {
        testGfxInfo();
        testGfxInfoJankAndSkips();
        testPingStats();
        testNetSpeed();
        testProfileRoundTrip();
        testMacroRoundTrip();
        testSessionMath();
        testWatcherGuard();
        testLobbySelection();
        testAccessMatrix();
        testPrivCommands();
        testPrivCaps();
        testShellPipe();
        testPerfModes();
        testGameFocusMigration();
        testParadeLogic();
        testParadeRun();
        testFpsChip();
        testFloatStore();
        testFloatBounds();
        testSessionForceFields();
        testPingAlert();
        testScreenFilters();
        testLobbyTheme();
        testRangeCircles();
        testGifEncoder();
        testEdgeSwipe();
        testFreeformLaunch();
        testFpsStats();
        testCpuLoad();
        testDualPress();
        testProfileV07();
        testSessionFps();
        testSessionPowerTemp();
        testTemplates();
        testPrivCommandsV07();
        testProfileV08();
        testCharPack();
        testCompanionLines();
        testPanelStyles();
        testBarrage();
        testPlaylist();
        testTaskList();
        testBackupData();
        testHuntMode();
        testKernelNodes();
        testProcessNames();
        testThermalAdvance();
        testPerfModesV09();
        testProfileV09();
        testSessionNote();
        testAospRecipe();
        testObserveProtocol();
        testInputMap();
        testTriggersStore();
        testRecapCard();
        testReminderSchedule();
        testTemplateMatch();
        testAiChat();
        testSysctlData();
        testAngleSettings();
        testLobbyWallpaper();
        testProfileV10();
        testWizardFlow();
        testStartGuide();
        testBackNav();
        testReportLogic();
        testScreenModes();
        testLaunchSteps();
        testAchievements();
        testCareerStats();
        testV15();
        System.out.println(failures == 0
                ? "ALL CHECKS PASSED"
                : failures + " CHECK(S) FAILED");
        if (failures > 0) System.exit(1);
    }

    /** One framestats CSV row: only IntendedVsync (col 1) and
     *  FrameCompleted (col 13) carry values the parser reads;
     *  the other timestamp columns are filled with the
     *  intended time so the row stays plausible. */
    private static String frameRow(long intendedVsync, long frameCompleted) {
        StringBuilder sb = new StringBuilder();
        for (int col = 0; col < 16; col++) {
            if (col > 0) sb.append(',');
            if (col == 1) sb.append(intendedVsync);
            else if (col == 13) sb.append(frameCompleted);
            else if (col == 0) sb.append(0);
            else sb.append(intendedVsync);
        }
        return sb.toString();
    }

    private static void testGfxInfo() {
        System.out.println("GfxInfo:");
        StringBuilder sb = new StringBuilder();
        sb.append("Applications Graphics Acceleration Info:\n");
        sb.append("Uptime: 123456 Realtime: 123456\n\n");
        sb.append("** Graphics info for pid 1234 [com.example.game] **\n");
        sb.append("Stats since: 999 ns\n");
        sb.append("Total frames rendered: 60\n");
        sb.append("---PROFILEDATA---\n");
        sb.append("Flags,IntendedVsync,Vsync,OldestInputEvent,NewestInputEvent,"
                + "HandleInputStart,AnimationStart,PerformTraversalsStart,DrawStart,"
                + "SyncQueued,SyncStart,IssueDrawCommandsStart,SwapBuffers,"
                + "FrameCompleted,DequeueBufferDuration,QueueBufferDuration\n");
        long base = 1_000_000_000L;
        long step = 16_666_667L; // ~60 Hz
        for (int i = 0; i < 60; i++) {
            long intended = base + i * step;
            sb.append(frameRow(intended, intended + 8_000_000L)).append('\n');
        }
        sb.append("---PROFILEDATA---\n");

        GfxInfo.Result r = GfxInfo.parse(sb.toString());
        check(r.hasData, "a real framestats dump reads as data");
        check(r.frameCount == 60, "all 60 frames are counted");
        check(r.avgFps > 55 && r.avgFps < 65,
                "FPS is near 60 for 16.6 ms spacing (got " + r.avgFps + ")");
        check(r.jankCount == 0, "no jank in an even 60 FPS stream");
        check(r.avgFrameMs > 7 && r.avgFrameMs < 9,
                "mean frame duration is the fabricated 8 ms");

        check(!GfxInfo.parse("complete garbage, no sections here").hasData,
                "garbage input reads as no data");
        check(!GfxInfo.parse("").hasData && !GfxInfo.parse(null).hasData,
                "empty and null input read as no data");
        check(!GfxInfo.parse("---PROFILEDATA---\nFlags,IntendedVsync\n").hasData,
                "a PROFILEDATA header with no frames reads as no data");
    }

    private static void testGfxInfoJankAndSkips() {
        System.out.println("GfxInfo jank + skipped rows:");
        StringBuilder sb = new StringBuilder();
        sb.append("---PROFILEDATA---\n");
        long base = 5_000_000_000L;
        long step = 16_666_667L;
        for (int i = 0; i < 10; i++) {
            long intended = base + i * step;
            // Frame 4 takes 50 ms: one jank frame.
            long duration = (i == 4) ? 50_000_000L : 8_000_000L;
            sb.append(frameRow(intended, intended + duration)).append('\n');
        }
        // A missed / intended-only row: FrameCompleted == 0.
        sb.append(frameRow(base + 10 * step, 0)).append('\n');

        GfxInfo.Result r = GfxInfo.parse(sb.toString());
        check(r.hasData && r.frameCount == 10,
                "the FrameCompleted==0 row is skipped, the rest are counted");
        check(r.jankCount == 1, "the single 50 ms frame counts as jank");
    }

    private static void testPingStats() {
        System.out.println("PingStats:");
        PingStats empty = new PingStats();
        check(empty.last() == -1 && empty.avg() == -1 && empty.min() == -1
                && empty.max() == -1 && empty.lossPercent() == 0,
                "no samples: figures read as no data, loss as 0");

        PingStats p = new PingStats();
        p.add(10);
        p.add(20);
        p.add(30);
        check(p.last() == 30 && p.avg() == 20.0 && p.min() == 10 && p.max() == 30
                && p.lossPercent() == 0 && p.count() == 3,
                "avg / min / max / last over 10, 20, 30");

        PingStats q = new PingStats();
        q.add(20);
        q.add(-1); // timeout
        q.add(40);
        q.add(-5); // timeout
        check(q.avg() == 30.0 && q.min() == 20 && q.max() == 40,
                "timeouts never enter avg / min / max");
        check(q.lossPercent() == 50.0, "two of four samples lost reads as 50%");
        check(q.last() == 40, "last is the most recent successful sample");

        PingStats ring = new PingStats();
        for (long ms = 0; ms < 40; ms++) ring.add(ms);
        check(ring.count() == PingStats.WINDOW && ring.min() == 10
                && ring.max() == 39 && ring.avg() == 24.5 && ring.last() == 39,
                "the ring keeps only the last 30 samples (10..39)");
    }

    private static void testProfileRoundTrip() {
        System.out.println("GameStore profile:");
        MapKv kv = new MapKv();
        GameStore.Profile p = new GameStore.Profile();
        p.crosshairOn = true;
        p.crosshairStyle = 3;
        p.crosshairColor = 0xFF112233;
        p.crosshairSize = 42;
        p.crosshairOffsetX = -7;
        p.crosshairOffsetY = 13;
        p.chipsOn = true;
        // Game Focus is the live field; dndOn is its stored
        // mirror, so a consistent profile sets both.
        p.gameFocus = true;
        p.dndOn = true;
        p.keepAwake = true;
        p.brightnessMode = 180;
        p.perfMode = 2;
        p.eyeCare = true;
        p.mistouch = true;
        p.dailyLimitMinutes = 90;
        p.floatingAppsAllowed = Arrays.asList(
                "com.android.calculator2", "com.example.notes");
        // v0.4 fields at non-default values.
        p.pingWarnMs = 160;
        p.filterMode = 4;
        p.filterIntensity = 65;
        p.rangeCircles.set(0, new GameStore.RangeCircle(
                true, 150, 420, 610, 0xFFF87171));
        p.rangeCircles.set(2, new GameStore.RangeCircle(
                true, 260, 500, 480, 0xFFFFD60A));
        GameStore.saveProfile(kv, "com.example.game", p);

        GameStore.Profile back = GameStore.loadProfile(kv, "com.example.game");
        check(p.equals(back) && back.hashCode() == p.hashCode(),
                "a full profile round-trips through the store unchanged");
        check(back.crosshairOffsetX == -7 && back.crosshairOffsetY == 13
                && back.floatingAppsAllowed.size() == 2,
                "offsets and the allowed-apps list survive the round-trip");
        check(GameStore.profileFromJson(GameStore.profileToJson(p)).equals(p),
                "the JSON form round-trips directly too");

        GameStore.Profile other = GameStore.loadProfile(kv, "com.other.game");
        check(other.perfMode == 1 && other.brightnessMode == -1
                && !other.crosshairOn && other.floatingAppsAllowed.isEmpty(),
                "an unsaved game reads as the default profile");
        check(other.pingWarnMs == 100 && other.filterMode == 0
                && other.filterIntensity == 40
                && other.rangeCircles.size() == 3
                && !other.rangeCircles.get(0).on,
                "v0.4 defaults: ping warning 100 ms, no filter, three circles off");
        check(GameStore.profileFromJson("not json").equals(new GameStore.Profile())
                && GameStore.profileFromJson(null).equals(new GameStore.Profile()),
                "unreadable stored JSON falls back to the defaults");
    }

    private static void testMacroRoundTrip() {
        System.out.println("GameStore macro:");
        MapKv kv = new MapKv();
        GameStore.Macro m = new GameStore.Macro();
        m.points = Arrays.asList(
                new GameStore.Point(100, 200, 0),
                new GameStore.Point(540, 960, 250),
                new GameStore.Point(900, 300, 1000));
        m.loopCount = 5;
        m.intervalMs = 750;
        GameStore.saveMacro(kv, "com.example.game", m);

        GameStore.Macro back = GameStore.loadMacro(kv, "com.example.game");
        check(m.equals(back), "a macro round-trips through the store unchanged");
        check(back.points.size() == 3 && back.points.get(1).x == 540
                && back.points.get(2).delayMsBefore == 1000
                && back.loopCount == 5 && back.intervalMs == 750,
                "points, delays, loop count and interval survive");
        check(GameStore.loadMacro(kv, "com.other.game").points.isEmpty(),
                "an unsaved game reads as an empty macro");
    }

    private static void testSessionMath() {
        System.out.println("GameStore sessions:");
        long hour = 3600_000L;
        long dayStart = 1_700_006_400_000L; // a midnight boundary
        String pkg = "com.example.game";

        // Started yesterday, ran 2 h across midnight: by the
        // day rule (a session counts toward the day it STARTED
        // in, full duration) none of it is today's.
        GameStore.Session yesterday = new GameStore.Session(
                pkg, dayStart - hour, dayStart + hour, 90, 70);
        // Started and ended today: 1 h, all today's.
        GameStore.Session morning = new GameStore.Session(
                pkg, dayStart + 30 * 60_000L, dayStart + 90 * 60_000L, 70, 65);
        // Started today, runs 2 h past midnight: the full 2 h
        // is today's under the same rule.
        GameStore.Session lateNight = new GameStore.Session(
                pkg, dayStart + 23 * hour, dayStart + 25 * hour, 65, 40);
        GameStore.Session otherGame = new GameStore.Session(
                "com.other.game", dayStart + hour, dayStart + 2 * hour, 100, 95);
        List<GameStore.Session> sessions = Arrays.asList(
                yesterday, morning, lateNight, otherGame);

        check(GameStore.durationMs(morning) == hour,
                "duration is end minus start");
        check(GameStore.durationMs(new GameStore.Session(
                pkg, dayStart + hour, dayStart, 0, 0)) == 0,
                "a backwards session never reads as negative time");
        check(GameStore.totalPlaytimeToday(sessions, dayStart) == 4 * hour,
                "today = morning 1 h + late-night full 2 h + other game 1 h; "
                        + "yesterday's straddler counts for yesterday");
        check(GameStore.totalPlaytimeToday(sessions, dayStart - 24 * hour) == 2 * hour,
                "the straddler's full 2 h lands on the day it started");
        check(GameStore.totalPlaytimeAll(sessions, pkg) == 5 * hour,
                "all-time for the game adds every one of its sessions");
        check(GameStore.totalPlaytimeAll(sessions, "com.never.played") == 0,
                "an unplayed game totals zero");

        MapKv kv = new MapKv();
        for (GameStore.Session s : sessions) GameStore.addSession(kv, s);
        check(GameStore.loadSessions(kv).equals(sessions),
                "session records round-trip through the store unchanged");
        check(GameStore.sessionsFromJson("garbage").isEmpty()
                && GameStore.loadSessions(new MapKv()).isEmpty(),
                "unreadable or missing session data reads as an empty list");
    }

    /** An in-memory WatcherGuard.Store for the guard tests. */
    private static final class GuardStore implements WatcherGuard.Store {
        boolean marker;
        String notice;

        @Override
        public boolean startingMarker() {
            return marker;
        }

        @Override
        public void startingMarker(boolean set) {
            marker = set;
        }

        @Override
        public String notice() {
            return notice;
        }

        @Override
        public void notice(String text) {
            notice = text;
        }
    }

    private static void testWatcherGuard() {
        System.out.println("WatcherGuard:");
        // The v0.1 crash, replayed end to end: a watcher start
        // is marked, the process dies before the service can
        // report itself running (the startForeground
        // SecurityException), and the app relaunches with the
        // persisted watcher flag still ON.
        GuardStore s = new GuardStore();
        boolean watcherOn = true;
        WatcherGuard.markStarting(s);
        check(s.startingMarker(),
                "markStarting records the outstanding start");
        WatcherGuard.Launch d = WatcherGuard.onLaunch(s, watcherOn);
        check(d == WatcherGuard.Launch.FORCE_OFF,
                "a marker still set at relaunch forces the watcher off");
        if (d == WatcherGuard.Launch.FORCE_OFF) {
            watcherOn = false; // MainActivity persists exactly this
        }
        check(!watcherOn && !s.startingMarker(),
                "flag off, marker cleared — startup proceeds normally");
        String notice = WatcherGuard.consumeNotice(s);
        check(notice != null && notice.contains("switched off"),
                "the one-line notice is left for the user");
        check(WatcherGuard.consumeNotice(s) == null,
                "the notice is consumed once, not shown on every launch");
        check(WatcherGuard.onLaunch(s, watcherOn)
                        == WatcherGuard.Launch.IDLE,
                "the next launch is a clean IDLE — the app always opens");

        // The healthy path: a start that completes clears the
        // marker, and the relaunch auto-starts as before.
        GuardStore ok = new GuardStore();
        WatcherGuard.markStarting(ok);
        WatcherGuard.markRunning(ok);
        check(WatcherGuard.onLaunch(ok, true) == WatcherGuard.Launch.START,
                "a completed start relaunches as START, watcher still on");
        check(WatcherGuard.onLaunch(new GuardStore(), false)
                        == WatcherGuard.Launch.IDLE,
                "watcher off and no marker reads IDLE");
    }

    private static void testLobbySelection() {
        System.out.println("GameStore lobby selection:");
        MapKv kv = new MapKv();
        List<String> lib = Arrays.asList(
                "com.a.game", "com.b.game", "com.c.game");
        check(GameStore.resolveSelectedGame(kv, new ArrayList<>()) == null,
                "an empty library selects nothing");
        check("com.a.game".equals(GameStore.resolveSelectedGame(kv, lib)),
                "with nothing stored, the first library game is selected");
        check("com.a.game".equals(GameStore.selectedGame(kv)),
                "and the fallback is stored for next time");
        GameStore.setSelectedGame(kv, "com.c.game");
        check("com.c.game".equals(GameStore.resolveSelectedGame(kv, lib)),
                "a stored pick that is still in the library is kept");
        List<String> shrunk = Arrays.asList("com.b.game", "com.a.game");
        check("com.b.game".equals(GameStore.resolveSelectedGame(kv, shrunk)),
                "a removed pick falls back to the first remaining game");
        check("com.b.game".equals(GameStore.selectedGame(kv)),
                "and the fallback replaces the stored pick");
    }

    private static void testAccessMatrix() {
        System.out.println("AccessMatrix:");
        check(AccessMatrix.ROWS.size()
                        == AccessMatrix.REQUIRED_FEATURES.length,
                "the matrix has exactly one row per required feature");
        Set<String> seen = new HashSet<>();
        boolean unique = true;
        boolean complete = true;
        for (AccessMatrix.Row r : AccessMatrix.ROWS) {
            if (!seen.add(r.feature)) unique = false;
            if (r.marks.length != 3 || r.notes.length != 3) complete = false;
            for (AccessMatrix.Mode m : AccessMatrix.Mode.values()) {
                if (r.mark(m) == null) complete = false;
            }
        }
        boolean covered = true;
        for (String f : AccessMatrix.REQUIRED_FEATURES) {
            if (!seen.contains(f)) covered = false;
        }
        check(unique, "no feature is listed twice");
        check(covered, "every required feature is covered exactly once");
        check(complete, "every row carries a mark for all three modes");

        AccessMatrix.Row fps = null;
        AccessMatrix.Row governor = null;
        for (AccessMatrix.Row r : AccessMatrix.ROWS) {
            if (r.feature.equals("True FPS meter")) fps = r;
            if (r.feature.equals("Performance governor")) governor = r;
        }
        check(fps != null
                        && fps.mark(AccessMatrix.Mode.NON_ROOT)
                                == AccessMatrix.Mark.NEEDS
                        && fps.mark(AccessMatrix.Mode.SHIZUKU)
                                == AccessMatrix.Mark.WORKS
                        && fps.mark(AccessMatrix.Mode.ROOT)
                                == AccessMatrix.Mark.WORKS,
                "the FPS row tells the truth: the helper reads real "
                        + "frame times, Non-root falls back to Hz");
        check(governor != null
                        && governor.mark(AccessMatrix.Mode.NON_ROOT)
                                == AccessMatrix.Mark.NEEDS
                        && governor.mark(AccessMatrix.Mode.SHIZUKU)
                                == AccessMatrix.Mark.NEEDS
                        && governor.mark(AccessMatrix.Mode.ROOT)
                                == AccessMatrix.Mark.WORKS,
                "the governor row: root-only, and Root works");
        // Wave 4 changed this on purpose: two rows are now
        // honest NOT_IN_BUILD notes — Frame Generation and
        // Virtual-display floating windows — features no app
        // on our tiers can ship. They must be exactly those
        // two, in every mode; everything else still exists.
        int notInBuildRows = 0;
        boolean notInBuildAreTheHonestTwo = true;
        for (AccessMatrix.Row r : AccessMatrix.ROWS) {
            boolean rowNot = false;
            for (AccessMatrix.Mode m : AccessMatrix.Mode.values()) {
                if (r.mark(m) == AccessMatrix.Mark.NOT_IN_BUILD) {
                    rowNot = true;
                    if (!r.feature.equals("Frame Generation")
                            && !r.feature.equals(
                                    "Virtual-display floating windows")) {
                        notInBuildAreTheHonestTwo = false;
                    }
                }
            }
            if (rowNot) notInBuildRows++;
        }
        check(notInBuildRows == 2 && notInBuildAreTheHonestTwo
                        && AccessMatrix.rowsChecked(),
                "Wave 4: exactly two matrix rows are honest "
                        + "'not in this build' notes (Frame "
                        + "Generation, virtual displays) and the "
                        + "rows still line up with the required "
                        + "feature list");
    }

    private static void testPrivCommands() {
        System.out.println("PrivCommands:");
        check("am force-stop com.example.game".equals(
                        PrivCommands.forceStop("com.example.game")),
                "force-stop builds the am line");
        check(PrivCommands.forceStop("not a package") == null
                        && PrivCommands.forceStop("com.x;rm") == null
                        && PrivCommands.forceStop("") == null
                        && PrivCommands.forceStop(null) == null,
                "force-stop refuses anything that is not a plain "
                        + "package name");
        check("dumpsys gfxinfo com.example.game framestats".equals(
                        PrivCommands.gfxFramestats("com.example.game")),
                "framestats builds the dumpsys line");
        String[] hz = PrivCommands.refreshRateSet(120);
        check(hz != null && hz.length == 2
                        && hz[0].contains("peak_refresh_rate 120.0")
                        && hz[1].contains("min_refresh_rate 120.0"),
                "refresh-rate set pins peak and min");
        check(PrivCommands.refreshRateSet(12) == null
                        && PrivCommands.refreshRateSet(999) == null,
                "refresh-rate set refuses silly rates");
        check("wm density 400".equals(PrivCommands.densitySet(400))
                        && PrivCommands.densitySet(42) == null,
                "density set validates its range");
        check("pm disable com.example.game".equals(
                        PrivCommands.freeze("com.example.game"))
                        && "pm enable com.example.game".equals(
                                PrivCommands.unfreeze("com.example.game")),
                "freeze/thaw build the pm lines");
        check(PrivCommands.trimAllCaches()
                        .startsWith("pm trim-caches"),
                "cache trim is trim-caches, never pm clear");
        check(("echo performance > /sys/devices/system/cpu/cpu0"
                        + "/cpufreq/scaling_governor")
                        .equals(PrivCommands.governorSet(0, "performance"))
                        && PrivCommands.governorSet(0, "perf;rm") == null
                        && PrivCommands.governorSet(99, "performance") == null,
                "governor set validates cpu and name");
        check("screencap -p /storage/emulated/0/Pictures/GxGalaxy/GX_1.png"
                        .equals(PrivCommands.screencap(
                                "/storage/emulated/0/Pictures/GxGalaxy/GX_1.png"))
                        && PrivCommands.screencap("/tmp/a b.png") == null,
                "screencap validates its path");
        // v0.6: the freeform float route.
        check("settings get global enable_freeform_support"
                        .equals(PrivCommands.settingsGetGlobal(
                                "enable_freeform_support"))
                        && "settings put global force_resizable_activities 1"
                        .equals(PrivCommands.settingsPutGlobal(
                                "force_resizable_activities", "1")),
                "freeform settings get/put build the settings lines");
        check(PrivCommands.settingsGetGlobal("Enable Freeform") == null
                        && PrivCommands.settingsGetGlobal("a b") == null
                        && PrivCommands.settingsPutGlobal(
                                "enable_freeform_support", "1; reboot") == null
                        && PrivCommands.settingsPutGlobal(
                                "enable_freeform_support", "") == null,
                "settings builders refuse bad keys and values");
        check(("am start -W -a android.intent.action.MAIN"
                        + " -c android.intent.category.LAUNCHER"
                        + " --windowingMode 5"
                        + " -n com.example.video/com.example.video.MainActivity")
                        .equals(PrivCommands.startFreeform("com.example.video",
                                "com.example.video.MainActivity")),
                "freeform start builds the am line with windowing mode 5");
        check(PrivCommands.startFreeform("com.example.video",
                        "com.example.video.Main$Inner") == null
                        && PrivCommands.startFreeform("not a package",
                                "com.example.video.MainActivity") == null
                        && PrivCommands.startFreeform("com.example.video",
                                null) == null,
                "freeform start refuses inner classes and bad packages");
        check("dumpsys activity recents".equals(PrivCommands.recentsDump())
                        && "am task resizeable 42 true"
                        .equals(PrivCommands.taskResizeable(42))
                        && "am task resize 42 960 200 2400 880"
                        .equals(PrivCommands.taskResize(42, 960, 200, 2400, 880)),
                "task resize lines build with the remembered bounds");
        check(PrivCommands.taskResizeable(0) == null
                        && PrivCommands.taskResize(-1, 0, 0, 10, 10) == null
                        && PrivCommands.taskResize(42, 900, 200, 900, 880) == null
                        && PrivCommands.taskResize(42, -5, 0, 900, 880) == null
                        && PrivCommands.taskResize(42, 0, 0, 99999, 880) == null,
                "task resize refuses bad ids and inverted or wild rects");
        // Every line a builder can produce must pass the
        // server's own refusal list — the two can never drift.
        boolean allSafe = true;
        String[][] batches = {
                {PrivCommands.forceStop("com.example.game")},
                {PrivCommands.gfxFramestats("com.example.game")},
                PrivCommands.refreshRateSet(144),
                PrivCommands.refreshRateClear(),
                {PrivCommands.densitySet(440),
                        PrivCommands.densityReset()},
                {PrivCommands.freeze("com.example.game"),
                        PrivCommands.unfreeze("com.example.game")},
                {PrivCommands.trimAllCaches()},
                {PrivCommands.governorRead(3),
                        PrivCommands.governorSet(3, "schedutil")},
                {PrivCommands.screencap("/sdcard/Pictures/GxGalaxy/a.png")},
                {PrivCommands.settingsGetGlobal("enable_freeform_support"),
                        PrivCommands.settingsPutGlobal(
                                "force_resizable_activities", "1")},
                {PrivCommands.startFreeform("com.example.video",
                        "com.example.video.MainActivity")},
                {PrivCommands.recentsDump(),
                        PrivCommands.taskResizeable(42),
                        PrivCommands.taskResize(42, 960, 200, 2400, 880)},
        };
        for (String[] batch : batches) {
            for (String cmd : batch) {
                if (cmd == null || !ShellServer.isSafeCommand(cmd)) {
                    allSafe = false;
                }
            }
        }
        check(allSafe, "every builder output passes the server's "
                + "safe-command list");
        check(!ShellServer.isSafeCommand("am force-stop com.x; reboot")
                        && !ShellServer.isSafeCommand("echo a | sh")
                        && !ShellServer.isSafeCommand("echo $(id)")
                        && !ShellServer.isSafeCommand(""),
                "the server refuses separators, pipes, substitution "
                        + "and empty lines by character");
        check(!PrivCommands.trimAllCaches().contains("clear"),
                "no builder ever emits pm clear — caches are "
                        + "trimmed, app data is never wiped");
    }

    private static void testPrivCaps() {
        System.out.println("PrivCaps:");
        check(PrivCaps.liveTier(PrivCaps.MODE_SHIZUKU, true, false)
                        == PrivCaps.Tier.SHIZUKU
                        && PrivCaps.liveTier(PrivCaps.MODE_SHIZUKU, false, true)
                                == PrivCaps.Tier.NONE
                        && PrivCaps.liveTier(PrivCaps.MODE_ROOT, true, true)
                                == PrivCaps.Tier.ROOT
                        && PrivCaps.liveTier(PrivCaps.MODE_ROOT, true, false)
                                == PrivCaps.Tier.NONE
                        && PrivCaps.liveTier(PrivCaps.MODE_NOROOT, true, true)
                                == PrivCaps.Tier.NONE
                        && PrivCaps.liveTier(null, true, true)
                                == PrivCaps.Tier.NONE,
                "the live tier is the picked mode, only when its "
                        + "helper answers");
        check(PrivCaps.shellLive(PrivCaps.Tier.SHIZUKU)
                        && PrivCaps.shellLive(PrivCaps.Tier.ROOT)
                        && !PrivCaps.shellLive(PrivCaps.Tier.NONE),
                "shellLive means Shizuku tier or stronger");
        AccessMatrix.Row fps = AccessMatrix.rowFor("True FPS meter");
        AccessMatrix.Row gov = AccessMatrix.rowFor("Performance governor");
        check(fps != null && gov != null, "matrix rows found by name");
        check(PrivCaps.effectiveMark(fps, AccessMatrix.Mode.SHIZUKU,
                        PrivCaps.Tier.NONE)
                        == AccessMatrix.Mark.INACTIVE
                        && PrivCaps.effectiveMark(fps, AccessMatrix.Mode.SHIZUKU,
                                PrivCaps.Tier.SHIZUKU)
                                == AccessMatrix.Mark.WORKS
                        && PrivCaps.effectiveMark(fps, AccessMatrix.Mode.SHIZUKU,
                                PrivCaps.Tier.ROOT)
                                == AccessMatrix.Mark.WORKS
                        && PrivCaps.effectiveMark(fps, AccessMatrix.Mode.NON_ROOT,
                                PrivCaps.Tier.NONE)
                                == AccessMatrix.Mark.NEEDS,
                "effective marks: above the live tier reads INACTIVE, "
                        + "at or below it the row's own mark");
        check(PrivCaps.effectiveMark(gov, AccessMatrix.Mode.SHIZUKU,
                        PrivCaps.Tier.ROOT)
                        == AccessMatrix.Mark.NEEDS,
                "even with Root live, the governor's Shizuku column "
                        + "stays NEEDS — the shell user cannot write it");
        check(PrivCaps.effectiveNote(fps, AccessMatrix.Mode.ROOT,
                        PrivCaps.Tier.NONE).contains("not the active")
                        && PrivCaps.effectiveNote(fps, AccessMatrix.Mode.SHIZUKU,
                                PrivCaps.Tier.SHIZUKU)
                                .contains("gfxinfo"),
                "effective notes switch with the live tier");
    }

    private static void testShellPipe() {
        System.out.println("ShellPipe:");
        System.setProperty("gxgalaxy.shell", "/bin/sh");
        try {
            java.io.PipedInputStream clientIn =
                    new java.io.PipedInputStream(64 * 1024);
            java.io.PipedOutputStream serverOut =
                    new java.io.PipedOutputStream(clientIn);
            java.io.PipedInputStream serverIn =
                    new java.io.PipedInputStream(64 * 1024);
            java.io.PipedOutputStream clientOut =
                    new java.io.PipedOutputStream(serverIn);
            Thread server = new Thread(() -> {
                try {
                    new ShellServer().serve(serverIn, serverOut);
                } catch (Exception ignored) {
                }
            });
            server.setDaemon(true);
            server.start();
            ShellClient client = new ShellClient(clientIn, clientOut);
            client.ping();
            check(true, "the GXG1 handshake + ping round-trips");
            ShellProtocol.Result echo = client.exec("echo gx-hello");
            check(echo.exitCode == 0
                            && echo.output.contains("gx-hello"),
                    "exec runs a safe command and returns its output");
            boolean refused = false;
            try {
                client.exec("echo hi; reboot");
            } catch (Exception expected) {
                refused = true;
            }
            ShellProtocol.Result after = null;
            if (!refused) {
                after = client.exec("echo still-alive");
                refused = after.exitCode != 0
                        || !after.output.contains("still-alive")
                        || after.output.contains("hi");
            }
            check(refused, "a command with a separator never runs "
                    + "as two commands");
            client.close();
        } catch (Exception e) {
            check(false, "the shell conversation completes (" + e + ")");
        }
    }

    private static void testNetSpeed() {
        System.out.println("NetSpeed:");
        // Formatting: the exact strings the status pill shows.
        check(NetSpeed.format(0).equals("0 KB/S"),
                "zero reads 0 KB/S");
        check(NetSpeed.format(-5).equals("0 KB/S"),
                "a negative rate clamps to 0 KB/S in format");
        check(NetSpeed.format(512).equals("512 B/S"),
                "under a kilobyte reads as bytes");
        check(NetSpeed.format(1023).equals("1023 B/S"),
                "1023 B/S stays in bytes");
        check(NetSpeed.format(1024).equals("1.0 KB/S"),
                "1024 B/S tips into 1.0 KB/S");
        check(NetSpeed.format(35942).equals("35.1 KB/S"),
                "35942 B/S reads 35.1 KB/S (the pill's shape)");
        check(NetSpeed.format(1048576).equals("1.0 MB/S"),
                "1 MiB/S reads 1.0 MB/S");
        check(NetSpeed.format(100L * 1048576).equals("100.0 MB/S"),
                "a 100 MB/S spike stays in MB/S, unclamped");
        check(NetSpeed.format(1610612736L).equals("1.5 GB/S"),
                "1.5 GiB/S reads 1.5 GB/S");
        // Rates from cumulative counters.
        check(NetSpeed.rateBps(1_000_000, 10_000, 1_035_942, 11_000) == 35942,
                "35,942 bytes in 1 s is a 35942 B/S rate");
        check(NetSpeed.rateBps(500, 1000, 400, 2000) == -1,
                "a counter going backwards reads as unknown");
        check(NetSpeed.rateBps(500, 1000, 900, 1000) == -1,
                "zero elapsed time reads as unknown");
        check(NetSpeed.rateBps(-1, 0, 900, 1000) == -1,
                "an unsupported counter (-1) reads as unknown");
        check(NetSpeed.formatOrDash(-1).equals("net —"),
                "an unknown rate shows the dash form on the pill");
    }

    // ---------------------------------------------------------------
    // Performance modes (v0.3 rename): the stored ints never
    // changed — 0/1/2 — only the names did, so a v0.1/v0.2
    // profile needs no value migration. The legacy-name map
    // covers anything that stored a name.
    // ---------------------------------------------------------------

    private static void testPerfModes() {
        System.out.println("Performance modes:");
        check(GameStore.perfModeName(0).equals("Battery saving"),
                "mode 0 is Battery saving");
        check(GameStore.perfModeName(1).equals("Balance"),
                "mode 1 is Balance");
        check(GameStore.perfModeName(2).equals("Performance"),
                "mode 2 is Performance");
        check(GameStore.perfModeShortTag(2).equals("Perf"),
                "Performance's short tag is Perf (v0.9: Max+ owns the top)");
        check(GameStore.perfModeShortTag(0).equals("Battery"),
                "Battery saving's short tag is Battery");
        check(GameStore.perfModeFromLegacyName("Save power") == 0,
                "legacy 'Save power' maps to Battery saving");
        check(GameStore.perfModeFromLegacyName("Beast mode") == 2,
                "legacy 'Beast mode' maps to Performance");
        check(GameStore.perfModeFromLegacyName("Beast") == 2,
                "legacy 'Beast' maps to Performance");
        check(GameStore.perfModeFromLegacyName("Balance") == 1,
                "'Balance' maps to itself");
        check(GameStore.perfModeFromLegacyName("Performance") == 2,
                "'Performance' maps to itself");
        check(GameStore.perfModeFromLegacyName("Battery saving") == 0,
                "'Battery saving' maps to itself");
        check(GameStore.perfModeFromLegacyName(null) == 1
                && GameStore.perfModeFromLegacyName("turbo") == 1,
                "unknown or null names fall back to Balance");
        check(GameStore.normalizePerfMode(-3) == 1
                && GameStore.normalizePerfMode(9) == 1
                && GameStore.normalizePerfMode(2) == 2,
                "out-of-range stored values normalize to Balance");
        // A v0.2 profile JSON (perfMode int only) loads with
        // the same value under the new name.
        GameStore.Profile legacy = GameStore.profileFromJson(
                "{\"perfMode\":0}");
        check(legacy.perfMode == 0
                && GameStore.perfModeName(legacy.perfMode).equals("Battery saving"),
                "a stored 0 (was Save power) now reads Battery saving");
        GameStore.Profile wild = GameStore.profileFromJson("{\"perfMode\":7}");
        check(wild.perfMode == 1, "a stored 7 loads as Balance");
        // The cadence ladder: saving slowest, Performance fastest.
        check(GameStore.pingIntervalMs(0) == 6000
                && GameStore.pingIntervalMs(1) == 3000
                && GameStore.pingIntervalMs(2) == 1500,
                "ping cadence is 6000 / 3000 / 1500 across the modes");
        check(GameStore.chipsRefreshMs(0) == 10000
                && GameStore.chipsRefreshMs(1) == 5000
                && GameStore.chipsRefreshMs(2) == 2000,
                "chips cadence is 10000 / 5000 / 2000 across the modes");
    }

    // ---------------------------------------------------------------
    // Game Focus migration: a v0.1/v0.2 profile has dndOn and
    // no gameFocus key — gameFocus inherits dndOn. An explicit
    // gameFocus always wins.
    // ---------------------------------------------------------------

    private static void testGameFocusMigration() {
        System.out.println("Game Focus migration:");
        GameStore.Profile old = GameStore.profileFromJson("{\"dndOn\":true}");
        check(old.gameFocus && old.dndOn,
                "a v0.2 profile with dndOn=true loads Game Focus on");
        GameStore.Profile oldOff = GameStore.profileFromJson("{\"dndOn\":false}");
        check(!oldOff.gameFocus, "a v0.2 profile with dndOn=false loads Game Focus off");
        GameStore.Profile explicit = GameStore.profileFromJson(
                "{\"dndOn\":true,\"gameFocus\":false}");
        check(!explicit.gameFocus && !explicit.dndOn,
                "an explicit gameFocus=false wins over the legacy dndOn");
        GameStore.Profile fresh = new GameStore.Profile();
        check(!fresh.gameFocus, "a fresh profile defaults Game Focus off");
        GameStore.Profile on = new GameStore.Profile();
        on.gameFocus = true;
        GameStore.Profile back = GameStore.profileFromJson(
                GameStore.profileToJson(on));
        check(back.gameFocus && back.dndOn,
                "Game Focus round-trips, with dndOn written as its mirror");
    }

    // ---------------------------------------------------------------
    // The force-stop parade's pure decisions.
    // ---------------------------------------------------------------

    private static void testParadeLogic() {
        System.out.println("ParadeLogic labels:");
        check(ParadeLogic.isForceStopLabel("Force stop"),
                "'Force stop' matches");
        check(ParadeLogic.isForceStopLabel("FORCE STOP"),
                "upper case matches");
        check(ParadeLogic.isForceStopLabel("  Force   stop… "),
                "whitespace runs and a trailing ellipsis are folded away");
        check(!ParadeLogic.isForceStopLabel("Force stop app"),
                "a longer label does not match");
        check(ParadeLogic.isConfirmLabel("OK")
                && ParadeLogic.isConfirmLabel("Force stop")
                && ParadeLogic.isConfirmLabel("Stop")
                && !ParadeLogic.isConfirmLabel("Cancel"),
                "confirm labels are OK / Force stop / Stop, never Cancel");

        System.out.println("ParadeLogic machine:");
        ParadeLogic.Machine m = new ParadeLogic.Machine();
        m.beginApp();
        check(m.onForceStop(null) == ParadeLogic.Action.WAIT,
                "no button yet: wait");
        check(m.onForceStop(Boolean.TRUE) == ParadeLogic.Action.TAP_FORCE_STOP,
                "an enabled Force stop button is tapped");
        check(m.onConfirmFound() == ParadeLogic.Action.TAP_CONFIRM,
                "the confirmation question is confirmed");
        check(m.settled(), "the app settles after the confirm tap");

        ParadeLogic.Machine grey = new ParadeLogic.Machine();
        grey.beginApp();
        check(grey.onForceStop(Boolean.FALSE) == ParadeLogic.Action.APP_ALREADY_STOPPED,
                "a greyed button means the app was already stopped");

        ParadeLogic.Machine noDialog = new ParadeLogic.Machine();
        noDialog.beginApp();
        noDialog.onForceStop(Boolean.TRUE);
        check(noDialog.onForceStop(Boolean.FALSE) == ParadeLogic.Action.APP_STOPPED,
                "a button greying out after the tap means it stopped without a dialog");

        ParadeLogic.Machine noPage = new ParadeLogic.Machine();
        noPage.beginApp();
        check(noPage.onTimeout() == ParadeLogic.Action.APP_FAILED
                && noPage.failure() == ParadeLogic.Result.PAGE_DID_NOT_OPEN,
                "no page at all reads PAGE_DID_NOT_OPEN");
        ParadeLogic.Machine noButton = new ParadeLogic.Machine();
        noButton.beginApp();
        noButton.noteSettingsPage();
        check(noButton.onTimeout() == ParadeLogic.Action.APP_FAILED
                && noButton.failure() == ParadeLogic.Result.BUTTON_NOT_FOUND,
                "a page without the button reads BUTTON_NOT_FOUND");
        ParadeLogic.Machine noConfirm = new ParadeLogic.Machine();
        noConfirm.beginApp();
        noConfirm.onForceStop(Boolean.TRUE);
        check(noConfirm.onTimeout() == ParadeLogic.Action.APP_FAILED
                && noConfirm.failure() == ParadeLogic.Result.CONFIRM_NOT_FOUND,
                "a dialog that never comes reads CONFIRM_NOT_FOUND");

        System.out.println("ParadeLogic queue:");
        ParadeLogic.Queue q = new ParadeLogic.Queue(
                Arrays.asList("a.one", "b.two", "c.three"));
        check("a.one".equals(q.current()) && q.total() == 3,
                "the queue starts at the first app");
        check(q.advance() && "b.two".equals(q.current()),
                "advance moves to the next app");
        q.requestCancel();
        check(!q.advance() && q.cancelRequested(),
                "a stop request ends the queue between apps");

        System.out.println("ParadeLogic target filtering:");
        Set<String> safe = new HashSet<>(Arrays.asList("com.chat.app"));
        List<String> candidates = Arrays.asList(
                "com.game",            // the game itself
                "com.cjd.gxgalaxy",    // Gx Galaxy
                "com.launcher",        // the launcher
                "com.keyboard",        // the IME
                "com.chat.app",        // Safe list
                "com.android.systemui",
                "android",
                "com.android.settings",
                "com.android.dialer",
                "com.social.app",
                "com.music.app",
                "com.social.app",      // duplicate collapses
                "");
        ParadeLogic.Selection sel = ParadeLogic.selectTargets(
                candidates, "com.game", "com.cjd.gxgalaxy",
                "com.launcher", "com.keyboard", safe);
        check(sel.targets.equals(Arrays.asList("com.social.app", "com.music.app")),
                "only ordinary background apps remain as targets");
        check(sel.skippedProtected == 9,
                "game/self/launcher/IME/safe/system all count as protected (got "
                        + sel.skippedProtected + ")");
        check(ParadeLogic.selectTargets(null, "g", "o", "l", "i", safe)
                        .targets.isEmpty(),
                "a null candidate list selects nothing");
        check(ParadeLogic.resultLine(1, 0).equals("Force-stopped 1 app, 0 skipped (protected)")
                && ParadeLogic.resultLine(4, 2).equals("Force-stopped 4 apps, 2 skipped (protected)"),
                "the result line is honest and pluralized");
    }

    private static void testParadeRun() {
        System.out.println("ForceStopRun:");
        ForceStopRun.resetForTest();
        final int[] finished = new int[3];
        final boolean[] called = {false};
        ForceStopRun.Listener l = new ForceStopRun.Listener() {
            @Override
            public void onProgress() {
            }

            @Override
            public void onFinished(int stopped, int skipped, boolean early) {
                finished[0] = stopped;
                finished[1] = skipped;
                finished[2] = early ? 1 : 0;
                called[0] = true;
            }
        };
        Map<String, String> names = new HashMap<>();
        names.put("a.one", "One");
        names.put("b.two", "Two");
        check(ForceStopRun.begin(Arrays.asList("a.one", "b.two"), names,
                "com.game", 3, l), "a parade begins");
        check(ForceStopRun.isActive(), "the run reads active");
        check(!ForceStopRun.begin(Arrays.asList("x.y"), names, "com.game", 0, l),
                "a second parade never stacks on the first");
        ForceStopRun.recordResult(ParadeLogic.Result.STOPPED);
        ForceStopRun.recordResult(ParadeLogic.Result.PAGE_DID_NOT_OPEN);
        check(ForceStopRun.doneCount() == 2 && ForceStopRun.total() == 2,
                "settled apps are counted as they finish");
        ForceStopRun.finish();
        check(called[0] && finished[0] == 1 && finished[1] == 3 && finished[2] == 0,
                "finish reports stopped=1, skipped=3, not early");
        check(!ForceStopRun.isActive(), "the run is over after finish");
        ForceStopRun.resetForTest();
    }

    // ---------------------------------------------------------------
    // The FPS chip: a true value is labelled FPS; otherwise
    // the display's Hz — never dressed up.
    // ---------------------------------------------------------------

    private static void testFpsChip() {
        System.out.println("FpsChip:");
        check(FpsChip.label(90, 120f).equals("FPS 90"),
                "a true FPS reading is labelled FPS");
        check(FpsChip.label(-1, 119.6f).equals("Hz 120"),
                "no source: the refresh rate, labelled Hz and rounded");
        check(FpsChip.label(0, 0f).equals("Hz —"),
                "no reading at all shows the dash");
        check(FpsChip.label(FpsChip.NO_SOURCE, 60f).equals("Hz 60"),
                "this build's NO_SOURCE seam yields the Hz label");
        check(FpsChip.label(null, 90f).equals("Hz 90"),
                "a null source degrades to Hz too");
    }

    // ---------------------------------------------------------------
    // Float list / window state / freeform bounds round-trips.
    // ---------------------------------------------------------------

    private static void testFloatStore() {
        System.out.println("GameStore floating:");
        MapKv kv = new MapKv();
        check(GameStore.floatList(kv).isEmpty(),
                "an untouched float list is empty");
        GameStore.setFloatList(kv, Arrays.asList(
                "com.chat.app", "com.music.app", "com.chat.app"));
        check(GameStore.floatList(kv).equals(
                Arrays.asList("com.chat.app", "com.music.app")),
                "the float list round-trips, deduped, in pick order");

        GameStore.WindowState ws = new GameStore.WindowState();
        ws.widthPx = 500;
        ws.heightPx = 640;
        ws.xPx = 40;
        ws.yPx = 120;
        ws.opacityPct = 70;
        GameStore.saveWindowState(kv, "notes", ws);
        GameStore.WindowState back = GameStore.loadWindowState(kv, "notes");
        check(ws.equals(back), "a window state round-trips unchanged");
        GameStore.WindowState wild = new GameStore.WindowState();
        wild.opacityPct = 150;
        GameStore.saveWindowState(kv, "calc", wild);
        check(GameStore.loadWindowState(kv, "calc").opacityPct == 100,
                "opacity is clamped to 100 on save");
        GameStore.WindowState fresh = GameStore.loadWindowState(kv, "timer");
        check(fresh.opacityPct == 100 && fresh.widthPx == 0
                && fresh.xPx == Integer.MIN_VALUE,
                "an unsaved tool reads the never-placed defaults");

        check(GameStore.freeformBounds(kv, "com.chat.app") == null,
                "a never-floated app has no remembered bounds");
        GameStore.setFreeformBounds(kv, "com.chat.app",
                new int[]{432, 456, 1080, 1944});
        int[] b = GameStore.freeformBounds(kv, "com.chat.app");
        check(b != null && b[0] == 432 && b[1] == 456 && b[2] == 1080 && b[3] == 1944,
                "freeform bounds round-trip per package");
    }

    // ---------------------------------------------------------------
    // FloatBounds geometry.
    // ---------------------------------------------------------------

    private static void testFloatBounds() {
        System.out.println("FloatBounds:");
        int[] d = FloatBounds.defaultFreeformBounds(1080, 2400);
        int w = d[2] - d[0];
        check(w >= 594 && w <= 702,
                "the default width sits in the 55–65% band (got " + w + ")");
        check(d[2] == 1080, "the default hugs the right edge");
        check(d[1] == (2400 - (d[3] - d[1])) / 2,
                "the default is vertically centered");

        int[] off = FloatBounds.clampBounds(
                new int[]{-50, -20, 500, 700}, 1080, 2400, 200, 200);
        check(off[0] == 0 && off[1] == 0 && off[2] == 550 && off[3] == 720,
                "off-screen bounds slide back inside, size kept");
        int[] big = FloatBounds.clampBounds(
                new int[]{0, 0, 3000, 3000}, 1080, 2400, 200, 200);
        check(big[2] - big[0] == 1080 && big[3] - big[1] == 2400,
                "oversize bounds shrink to the display");
        int[] tiny = FloatBounds.clampBounds(
                new int[]{100, 100, 150, 160}, 1080, 2400, 360, 300);
        check(tiny[2] - tiny[0] == 360 && tiny[3] - tiny[1] == 300,
                "undersize bounds grow to the minimum");
        int[] degen = FloatBounds.clampBounds(
                new int[]{10, 10, 10, 10}, 1080, 2400, 200, 200);
        check(degen[2] > degen[0] && degen[3] > degen[1],
                "degenerate bounds fall back to the default");
        int[] pos = FloatBounds.clampPosition(5000, -30, 400, 300, 1080, 2400);
        check(pos[0] == 680 && pos[1] == 0,
                "a window position clamps fully on-screen");
        int[] sz = FloatBounds.clampSize(50, 5000, 1080, 2400, 200, 160);
        check(sz[0] == 200 && sz[1] == 2400,
                "a window size clamps between the minimum and the display");
    }

    // ---------------------------------------------------------------
    // Session parade counts: round-trip, and older records
    // (no force fields) read as "no parade ran" (-1).
    // ---------------------------------------------------------------

    private static void testSessionForceFields() {
        System.out.println("Session parade counts:");
        MapKv kv = new MapKv();
        GameStore.Session with = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, 5, 3);
        GameStore.addSession(kv, with);
        List<GameStore.Session> back = GameStore.loadSessions(kv);
        check(back.size() == 1 && with.equals(back.get(0)),
                "a session with parade counts round-trips");
        List<GameStore.Session> old = GameStore.sessionsFromJson(
                "[{\"pkg\":\"com.game\",\"startMs\":1,\"endMs\":2,"
                        + "\"batteryStartPct\":50,\"batteryEndPct\":49}]");
        check(old.size() == 1 && old.get(0).forceStopped == -1
                && old.get(0).forceSkipped == -1,
                "a pre-parade session record reads -1 (no parade ran)");
    }

    // ---------------------------------------------------------------
    // Ping alert (v0.4): one pill per degradation episode,
    // sustained-bad only, cooldown against flapping spam.
    // ---------------------------------------------------------------

    private static void testPingAlert() {
        System.out.println("PingAlert:");
        // Spike: bad for two seconds, then fine — never fires.
        PingAlert spike = new PingAlert();
        int fires = 0;
        for (long t = 0; t <= 2000; t += 500) {
            fires += spike.feed(t, 180, 100) == PingAlert.FIRE ? 1 : 0;
        }
        for (long t = 2500; t <= 20000; t += 500) {
            fires += spike.feed(t, 40, 100) == PingAlert.FIRE ? 1 : 0;
        }
        check(fires == 0, "a two-second spike never fires the alert");

        // Sustained bad: fires once, at the five-second mark,
        // and never again while the episode lasts.
        PingAlert sustained = new PingAlert();
        fires = 0;
        long firedAt = -1;
        for (long t = 0; t <= 30000; t += 500) {
            if (sustained.feed(t, 150, 100) == PingAlert.FIRE) {
                fires++;
                firedAt = t;
            }
        }
        check(fires == 1 && firedAt == 5000,
                "sustained bad fires exactly once, at 5 s (got "
                        + fires + " at " + firedAt + ")");

        // Flapping around the threshold: the sustain timer
        // keeps resetting, so nothing fires.
        PingAlert flap = new PingAlert();
        fires = 0;
        for (long t = 0; t <= 60000; t += 1000) {
            double v = (t / 2000) % 2 == 0 ? 150 : 50;
            fires += flap.feed(t, v, 100) == PingAlert.FIRE ? 1 : 0;
        }
        check(fires == 0, "flapping around the threshold never fires");

        // Recovery re-arms: after a good stretch beyond the
        // cooldown, a second episode fires again.
        PingAlert rec = new PingAlert();
        fires = 0;
        for (long t = 0; t <= 6000; t += 500) {
            fires += rec.feed(t, 150, 100) == PingAlert.FIRE ? 1 : 0;
        }
        for (long t = 6500; t <= 80000; t += 500) {
            fires += rec.feed(t, 40, 100) == PingAlert.FIRE ? 1 : 0;
        }
        long secondAt = -1;
        for (long t = 80500; t <= 90000; t += 500) {
            if (rec.feed(t, 170, 100) == PingAlert.FIRE) {
                fires++;
                secondAt = t;
            }
        }
        check(fires == 2 && secondAt == 85500,
                "recovery + cooldown re-arms: a later episode fires again");

        // Within the cooldown, a fresh episode is held until
        // the cooldown ends — then it fires while still bad.
        PingAlert cool = new PingAlert();
        fires = 0;
        for (long t = 0; t <= 6000; t += 500) {
            fires += cool.feed(t, 150, 100) == PingAlert.FIRE ? 1 : 0;
        }
        for (long t = 6500; t <= 10000; t += 500) {
            fires += cool.feed(t, 40, 100) == PingAlert.FIRE ? 1 : 0;
        }
        long heldAt = -1;
        for (long t = 10500; t <= 70000; t += 500) {
            if (cool.feed(t, 150, 100) == PingAlert.FIRE) {
                fires++;
                heldAt = t;
            }
        }
        check(fires == 2 && heldAt == 65000,
                "a re-episode inside the cooldown fires at cooldown end (65 s)");

        // Timeouts count as bad; threshold 0 disables.
        PingAlert timeouts = new PingAlert();
        fires = 0;
        for (long t = 0; t <= 6000; t += 1000) {
            fires += timeouts.feed(t, -1, 100) == PingAlert.FIRE ? 1 : 0;
        }
        check(fires == 1, "no-answer readings count as a bad episode");
        PingAlert off = new PingAlert();
        fires = 0;
        for (long t = 0; t <= 30000; t += 1000) {
            fires += off.feed(t, 900, 0) == PingAlert.FIRE ? 1 : 0;
        }
        check(fires == 0, "threshold 0 turns the alert off");
    }

    // ---------------------------------------------------------------
    // Screen filters (v0.4): honest tint washes.
    // ---------------------------------------------------------------

    private static void testScreenFilters() {
        System.out.println("ScreenFilters:");
        check(ScreenFilters.colorFor(ScreenFilters.NONE, 40) == 0,
                "None means no overlay colour");
        check(ScreenFilters.colorFor(99, 40) == 0
                && ScreenFilters.clampMode(-3) == ScreenFilters.NONE,
                "an unknown mode clamps to None");
        int bright40 = ScreenFilters.colorFor(ScreenFilters.BRIGHT, 40);
        int bright80 = ScreenFilters.colorFor(ScreenFilters.BRIGHT, 80);
        check((bright40 >>> 24) > 0 && (bright80 >>> 24) > (bright40 >>> 24),
                "a wash's alpha grows with intensity");
        check((bright40 & 0xFFFFFF) == 0xFFFFFF,
                "Bright is a pure white wash");
        int night = ScreenFilters.colorFor(ScreenFilters.NIGHT, 40);
        check((night & 0xFF) > ((night >> 16) & 0xFF),
                "Night leans blue, not red");
        int sat = ScreenFilters.colorFor(ScreenFilters.SATURATED, 40);
        int scout = ScreenFilters.colorFor(ScreenFilters.SCOUT, 40);
        check(sat != scout && (sat & 0xFFFFFF) != (scout & 0xFFFFFF),
                "Saturated and Scout are different washes");
        check(ScreenFilters.clampIntensity(2) == 10
                && ScreenFilters.clampIntensity(500) == 80
                && ScreenFilters.clampIntensity(40) == 40,
                "intensity clamps to 10..80");
        check(ScreenFilters.next(ScreenFilters.SCOUT) == ScreenFilters.NONE
                && ScreenFilters.next(ScreenFilters.NONE) == ScreenFilters.BRIGHT,
                "the tile cycle wraps Scout back to None");
    }

    // ---------------------------------------------------------------
    // Lobby themes (v0.4): drawn backgrounds + accents.
    // ---------------------------------------------------------------

    private static void testLobbyTheme() {
        System.out.println("LobbyTheme:");
        check(LobbyTheme.THEMES.length == 4, "four built-in themes");
        boolean distinct = true;
        for (int i = 0; i < LobbyTheme.THEMES.length; i++) {
            for (int j = i + 1; j < LobbyTheme.THEMES.length; j++) {
                if (LobbyTheme.THEMES[i].top == LobbyTheme.THEMES[j].top) {
                    distinct = false;
                }
            }
        }
        check(distinct, "each theme's sky is its own colour");
        check(LobbyTheme.theme(-1) == LobbyTheme.THEMES[0]
                && LobbyTheme.theme(99)
                        == LobbyTheme.THEMES[LobbyTheme.THEMES.length - 1],
                "theme lookup clamps instead of crashing");
        check(LobbyTheme.ACCENTS.length == 6
                && LobbyTheme.ACCENT_NAMES.length == 6,
                "three accents, each named");
        boolean pairOk = true;
        for (int i = 0; i < LobbyTheme.ACCENTS.length; i++) {
            if (LobbyTheme.secondaryFor(i) == LobbyTheme.accent(i)) {
                pairOk = false;
            }
        }
        check(pairOk, "an accent's second colour is never itself");
        check(LobbyTheme.accent(0) == 0xFF8B5CF6
                && LobbyTheme.accentName(1).equals("Cyan"),
                "the default accent is the family violet");
    }

    // ---------------------------------------------------------------
    // Range circles (v0.4): defaults, clamps, profile storage.
    // ---------------------------------------------------------------

    private static void testRangeCircles() {
        System.out.println("Range circles:");
        List<GameStore.RangeCircle> defs = GameStore.defaultRangeCircles();
        check(defs.size() == 3, "three circle slots by default");
        boolean allOff = true;
        for (GameStore.RangeCircle c : defs) allOff &= !c.on;
        check(allOff, "circles start off — nothing draws until placed");
        GameStore.RangeCircle wild = new GameStore.RangeCircle(
                true, 9999, -50, 2000, 0xFF22D3EE);
        check(wild.clampedRadius() == 300 && wild.clampedX() == 0
                && wild.clampedY() == 1000,
                "radius and position clamp to their ranges");
        // A stored profile with one circle loads exactly three.
        String json = "{\"rangeCircles\":[{\"on\":true,\"r\":150,"
                + "\"x\":420,\"y\":610,\"c\":-495247}]}";
        GameStore.Profile p = GameStore.profileFromJson(json);
        check(p.rangeCircles.size() == 3
                && p.rangeCircles.get(0).on
                && p.rangeCircles.get(0).radiusDp == 150
                && p.rangeCircles.get(0).xPermille == 420
                && p.rangeCircles.get(0).color == 0xFFF87171
                && !p.rangeCircles.get(1).on,
                "a stored circle list pads to three slots");
        check(GameStore.RANGE_COLORS.length == 6,
                "six colours in the shared family palette");
    }

    // ---------------------------------------------------------------
    // GIF encoder (v0.4): the block stream of a synthetic
    // three-frame GIF is walked and verified — header,
    // dimensions, loop block, frame count, delays, trailer.
    // ---------------------------------------------------------------

    private static void testGifEncoder() {
        System.out.println("GifEncoder:");
        java.io.ByteArrayOutputStream bos =
                new java.io.ByteArrayOutputStream();
        try {
            GifEncoder enc = new GifEncoder(bos, 8, 6);
            int[] solid = new int[8 * 6];
            Arrays.fill(solid, 0xFFFF0000);
            enc.addFrame(solid, 100);
            Arrays.fill(solid, 0xFF00FF00);
            enc.addFrame(solid, 200);
            // A noisy frame: forces real LZW dictionary work.
            int[] noisy = new int[8 * 6];
            long seed = 42;
            for (int i = 0; i < noisy.length; i++) {
                seed = seed * 1103515245 + 12345;
                noisy[i] = 0xFF000000 | (int) (seed & 0xFFFFFF);
            }
            enc.addFrame(noisy, 100);
            check(enc.frameCount() == 3, "three frames accepted");
            enc.finish();
        } catch (Exception e) {
            check(false, "encoding synthetic frames threw: " + e);
            return;
        }
        byte[] gif = bos.toByteArray();
        check(gif.length > 6
                && gif[0] == 'G' && gif[1] == 'I' && gif[2] == 'F'
                && gif[3] == '8' && gif[4] == '9' && gif[5] == 'a',
                "the GIF89a header is written");
        check((gif[6] & 0xFF) == 8 && (gif[8] & 0xFF) == 6,
                "the logical screen carries the frame size");
        String asText = new String(gif, java.nio.charset.StandardCharsets.ISO_8859_1);
        check(asText.contains("NETSCAPE2.0"),
                "the looping extension is present");
        // Walk the block stream: header (6) + LSD (7) + GCT
        // (768) then extensions / image descriptors to the
        // trailer, counting frames and reading GCE delays.
        int pos = 13 + 768;
        int frames = 0;
        int firstDelay = -1;
        boolean trailer = false;
        boolean ok = true;
        while (pos < gif.length) {
            int b = gif[pos] & 0xFF;
            if (b == 0x3B) {
                trailer = true;
                break;
            } else if (b == 0x21) {
                int label = gif[pos + 1] & 0xFF;
                int p = pos + 2;
                if (label == 0xF9) {
                    int blockSize = gif[p] & 0xFF;
                    if (firstDelay < 0) {
                        firstDelay = (gif[p + 2] & 0xFF)
                                | ((gif[p + 3] & 0xFF) << 8);
                    }
                    p += 1 + blockSize;
                } else if (label == 0xFF) {
                    p += 1 + (gif[p] & 0xFF);
                }
                // Sub-blocks until a zero size.
                while (p < gif.length) {
                    int sz = gif[p] & 0xFF;
                    p++;
                    if (sz == 0) break;
                    p += sz;
                }
                pos = p;
            } else if (b == 0x2C) {
                frames++;
                // 9 descriptor bytes + the LZW minimum code
                // size byte, then the data sub-blocks.
                int p = pos + 11;
                while (p < gif.length) {
                    int sz = gif[p] & 0xFF;
                    p++;
                    if (sz == 0) break;
                    p += sz;
                }
                pos = p;
            } else {
                ok = false;
                break;
            }
        }
        check(ok && trailer, "the block stream walks cleanly to the trailer");
        check(frames == 3, "three image descriptors in the stream");
        check(firstDelay == 10,
                "the first frame's delay is 100 ms (10 hundredths)");
        // Palette maths: index 0 is black, the top red slot is
        // full red, and a pure-red pixel lands on a red index.
        check(GifEncoder.paletteRed(0) == 0 && GifEncoder.paletteBlue(0) == 0,
                "palette index 0 is black");
        check(GifEncoder.paletteRed(0xE0) == 255,
                "the top red slot is full red");
        int redIdx = GifEncoder.indexOf(0xFFFF0000);
        check(GifEncoder.paletteRed(redIdx) == 255
                && GifEncoder.paletteGreen(redIdx) == 0,
                "a pure-red pixel quantizes to a red palette entry");
    }

    // v0.6: the edge-swipe bar triggers. The classifier is
    // fed finger travel in pixels: the named direction must
    // reach the threshold and stay inside the cone.
    private static void testEdgeSwipe() {
        System.out.println("EdgeSwipe:");
        float th = 144f; // 48 dp at density 3
        check(EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_UP, 0, -144, th)
                        && EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_DOWN, 10, 200, th)
                        && EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_LEFT, -180, -20, th)
                        && EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_RIGHT, 150, 30, th),
                "each swipe fires at the threshold in its direction");
        check(!EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_UP, 0, -100, th)
                        && !EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_LEFT, -50, 0, th),
                "travel short of the threshold does not fire");
        check(!EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_UP, 0, 200, th)
                        && !EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_DOWN, -160, 40, th)
                        && !EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_RIGHT, -200, 0, th),
                "the opposite direction never fires");
        check(!EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_UP, 130, -150, th)
                        && EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_UP, 100, -150, th),
                "a diagonal outside the cone is refused, inside it fires");
        check(!EdgeSwipe.fired(EdgeSwipe.TRIGGER_ICON, 0, -500, th)
                        && !EdgeSwipe.fired(99, 0, -500, th)
                        && !EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_UP, 0, -500, 0)
                        && !EdgeSwipe.fired(EdgeSwipe.TRIGGER_SWIPE_UP, 0, -500, -3),
                "the icon trigger and a dead threshold never fire");
        check(EdgeSwipe.isSwipe(EdgeSwipe.TRIGGER_SWIPE_UP)
                        && EdgeSwipe.isSwipe(EdgeSwipe.TRIGGER_SWIPE_RIGHT)
                        && !EdgeSwipe.isSwipe(EdgeSwipe.TRIGGER_ICON)
                        && !EdgeSwipe.isSwipe(7),
                "isSwipe knows the four swipes from the icon");
        check(EdgeSwipe.clamp(-2) == EdgeSwipe.TRIGGER_ICON
                        && EdgeSwipe.clamp(42) == EdgeSwipe.TRIGGER_ICON
                        && EdgeSwipe.clamp(3) == EdgeSwipe.TRIGGER_SWIPE_LEFT,
                "stored values clamp into the real triggers");
    }

    // v0.6: the shell freeform float — settings read-back,
    // launch verdicts, and the recents-dump task-id hunt.
    private static void testFreeformLaunch() {
        System.out.println("FreeformLaunch:");
        check("1".equals(FreeformLaunch.settingValue("1\n"))
                        && "0".equals(FreeformLaunch.settingValue(" 0 ")),
                "a settings get reads back its value");
        check(FreeformLaunch.settingValue("null") == null
                        && FreeformLaunch.settingValue("") == null
                        && FreeformLaunch.settingValue(null) == null
                        && FreeformLaunch.settingValue(
                                "some long error message here") == null,
                "an unset key and error noise read back as no value");
        check(FreeformLaunch.settingIsOn("1")
                        && !FreeformLaunch.settingIsOn("0")
                        && !FreeformLaunch.settingIsOn(null)
                        && FreeformLaunch.needsEnable(null)
                        && FreeformLaunch.needsEnable("0")
                        && !FreeformLaunch.needsEnable("1"),
                "the on/off reading drives the enable decision");
        ShellProtocol.Result good = new ShellProtocol.Result(0,
                "Starting: Intent { act=android.intent.action.MAIN "
                        + "cmp=com.example.video/.MainActivity }\n"
                        + "Status: ok\nThisTime: 120\nTotalTime: 120\n"
                        + "WaitTime: 131\nComplete\n");
        check(FreeformLaunch.launchOk(good),
                "a waited am start with Status ok reads as launched");
        check(!FreeformLaunch.launchOk(new ShellProtocol.Result(0,
                        "Starting: Intent { cmp=com.example.video/.Main }\n"
                                + "Error: Activity not started, unable to "
                                + "resolve Intent\n"))
                        && !FreeformLaunch.launchOk(
                                new ShellProtocol.Result(1,
                                        "Starting: Intent { x }\n"))
                        && !FreeformLaunch.launchOk(null)
                        && !FreeformLaunch.launchOk(
                                new ShellProtocol.Result(0,
                                        "Warning: Activity not started, its "
                                                + "current task has been "
                                                + "brought to the front\n")),
                "errors, dead exits and brought-to-front read as not floated");
        String dump =
                "Recent Tasks:\n"
                + "* Recent #0: Task{8f3e2d1 #42 type=standard "
                + "A=10123:com.example.video U=0 visible=true "
                + "mode=freeform translucent=false sz=1}\n"
                + "  affinity=10123:com.example.video\n"
                + "  intent={act=android.intent.action.MAIN "
                + "cmp=com.example.video/.MainActivity}\n"
                + "* Recent #1: Task{77aa10b #7 type=standard "
                + "A=10045:com.example.game U=0 visible=true "
                + "mode=fullscreen translucent=true sz=1}\n";
        check(FreeformLaunch.parseTaskId(dump, "com.example.video") == 42
                        && FreeformLaunch.parseTaskId(dump, "com.example.game") == 7,
                "the recents dump yields each package's task id");
        check(FreeformLaunch.parseTaskId(dump, "com.example.absent") == -1
                        && FreeformLaunch.parseTaskId("", "com.example.video") == -1
                        && FreeformLaunch.parseTaskId(null, "com.example.video") == -1
                        && FreeformLaunch.parseTaskId(dump, "") == -1
                        && FreeformLaunch.parseTaskId(
                                "no tasks here at all", "com.example.video") == -1,
                "a dump without the package yields no task id");
        String legacy =
                "* Recent #0: TaskRecord{9c8b7a6 #123 A=com.example.video "
                + "U=0 StackId=2 sz=1}\n";
        check(FreeformLaunch.parseTaskId(legacy, "com.example.video") == 123,
                "the older TaskRecord dump shape parses too");
    }

    // ---------------------------------------------------------------
    // v0.7: FpsStats — average / lows / max over a session's
    // recorded FPS samples, and the CSV export shape.
    // ---------------------------------------------------------------

    private static void testFpsStats() {
        System.out.println("FpsStats:");
        // 99 samples at 60 and one dip to 20.
        List<Integer> series = new ArrayList<>();
        for (int i = 0; i < 99; i++) series.add(60);
        series.add(20);
        check(Math.abs(FpsStats.average(series) - 59.6) < 1e-9,
                "average of 99x60 + 1x20 is 59.6 (got "
                        + FpsStats.average(series) + ")");
        check(FpsStats.lowPercent(series, 1) == 20,
                "the 1% low is the single worst sample, 20");
        // Lowest 5: 20, 60, 60, 60, 60 -> 52.
        check(FpsStats.lowPercent(series, 5) == 52,
                "the 5% low averages the lowest five (20+4x60)/5 = 52");
        check(FpsStats.max(series) == 60, "the max is 60");
        check(FpsStats.lowPercent(series, 0) == 20
                        && FpsStats.lowPercent(series, 99)
                                == FpsStats.lowPercent(series, 50),
                "percent clamps into 1..50");

        List<Integer> empty = new ArrayList<>();
        check(FpsStats.average(empty) == -1
                        && FpsStats.lowPercent(empty, 1) == -1
                        && FpsStats.max(empty) == -1,
                "an empty series reads -1 across the board");
        List<Integer> dead = Arrays.asList(0, -3, 0);
        check(FpsStats.average(dead) == -1
                        && FpsStats.lowPercent(dead, 1) == -1
                        && FpsStats.max(dead) == -1,
                "a series of non-positive readings is no data, not 0 FPS");
        check(FpsStats.average(Arrays.asList(0, 30, 60)) == 45.0
                        && FpsStats.max(Arrays.asList(0, 30, 60)) == 60,
                "zero readings never enter the figures");

        String csv = FpsStats.csv("com.example.game", 1_700_000_000_000L,
                Arrays.asList(60, 58, 61), 4000);
        String[] lines = csv.split("\n", -1);
        check(lines[0].equals("pkg,start_ms,interval_ms"),
                "CSV header line 1 is the column names");
        check(lines[1].equals("com.example.game,1700000000000,4000"),
                "CSV line 2 carries the session values");
        check(lines[2].equals("elapsed_s,fps"),
                "CSV line 3 names the series columns");
        check(lines.length == 3 + 3 + 1 && lines[3].equals("0,60")
                        && lines[4].equals("4,58") && lines[5].equals("8,61")
                        && lines[6].isEmpty(),
                "one row per sample, elapsed = index x interval, "
                        + "trailing newline at the end");

        // Min + stutters (the decompile study's data model):
        // the minimum is the lowest REAL reading.
        check(FpsStats.min(series) == 20, "the min is the dip, 20");
        check(FpsStats.min(empty) == -1 && FpsStats.min(dead) == -1,
                "min reads -1 with no real readings");
        check(FpsStats.min(Arrays.asList(0, 30, 60)) == 30,
                "zero readings never enter the min either");
        // A drop of MORE than 20% against the previous point
        // is a stutter; exactly 20% is not; a gap (0) breaks
        // the pair without counting.
        check(FpsStats.stutters(Arrays.asList(60, 60, 60)) == 0,
                "a steady series has no stutters");
        check(FpsStats.stutters(Arrays.asList(60, 47)) == 1,
                "60 -> 47 is a 21.6% drop: one stutter");
        check(FpsStats.stutters(Arrays.asList(60, 48)) == 0,
                "60 -> 48 is exactly 20%: not a stutter");
        check(FpsStats.stutters(Arrays.asList(60, 30, 58, 20)) == 2,
                "two cliff drops count twice");
        check(FpsStats.stutters(Arrays.asList(60, 0, 20)) == 0,
                "a missing reading between points is a gap, not a stutter");
        check(FpsStats.stutters(empty) == 0
                        && FpsStats.stutters(null) == 0,
                "no series, no stutters");
    }

    // ---------------------------------------------------------------
    // v0.7: CpuLoad — the /proc/stat aggregate line and the
    // two-reading busy percentage.
    // ---------------------------------------------------------------

    private static void testCpuLoad() {
        System.out.println("CpuLoad:");
        String stat =
                "cpu  100 0 100 800 0 0 0 0 0 0\n"
                + "cpu0 50 0 50 400 0 0 0 0 0 0\n"
                + "cpu1 50 0 50 400 0 0 0 0 0 0\n"
                + "intr 12345 0 0\n"
                + "ctxt 67890\n";
        long[] agg = CpuLoad.parseAggregate(stat);
        check(agg != null && agg.length == 8 && agg[0] == 100
                        && agg[2] == 100 && agg[3] == 800 && agg[7] == 0,
                "the aggregate line parses to its first 8 fields");
        check(agg != null && agg[0] != 50,
                "the cpu0 line is never mistaken for the aggregate");
        long[] prev = {0, 0, 0, 0, 0, 0, 0, 0};
        check(CpuLoad.loadPercent(prev, agg) == 20,
                "200 busy of 1000 total ticks reads 20%");
        long[] busier = {600, 0, 600, 1800, 0, 0, 0, 0};
        check(CpuLoad.loadPercent(agg, busier) == 50,
                "a half-idle delta (1000 busy of 2000) reads 50%");
        check(CpuLoad.parseAggregate("cpu0 1 2 3 4 5 6 7 8\n") == null
                        && CpuLoad.parseAggregate("no cpu here") == null
                        && CpuLoad.parseAggregate("") == null
                        && CpuLoad.parseAggregate(null) == null
                        && CpuLoad.parseAggregate("cpu  1 2 x 4 5 6 7 8\n") == null
                        && CpuLoad.parseAggregate("cpu  1 2 3\n") == null,
                "missing, per-core-only, short and unparseable text "
                        + "all read as no aggregate");
        check(CpuLoad.loadPercent(null, agg) == -1
                        && CpuLoad.loadPercent(agg, null) == -1
                        && CpuLoad.loadPercent(new long[4], agg) == -1
                        && CpuLoad.loadPercent(agg, agg.clone()) == -1,
                "null, short and unmoved readings read -1, never a guess");
    }

    // ---------------------------------------------------------------
    // v0.7: DualPress — the two-edge hold that opens the bar.
    // ---------------------------------------------------------------

    private static void testDualPress() {
        System.out.println("DualPress:");
        DualPress d = new DualPress();
        check(!d.press(true, true, 0), "one edge down never fires");
        check(!d.press(false, true, 100),
                "both down, but the hold has just started");
        check(!d.press(false, true, 699),
                "599 ms together is not yet a hold");
        check(d.press(true, true, 700),
                "600 ms together fires");
        check(!d.press(false, true, 5000) && !d.press(true, true, 9000),
                "still held: it never fires twice");
        check(!d.press(false, false, 9500),
                "releasing an edge is not a fire");
        check(!d.press(false, true, 9600),
                "re-press starts a fresh hold");
        check(d.press(false, true, 10200),
                "the fresh 600 ms hold fires again");

        DualPress single = new DualPress();
        boolean fired = false;
        for (long t = 0; t <= 10000; t += 500) {
            fired |= single.press(true, true, t);
        }
        check(!fired, "a single edge held forever never fires");

        DualPress restart = new DualPress();
        restart.press(true, true, 0);
        restart.press(false, true, 0);
        restart.press(false, false, 500); // released at 500 ms
        restart.press(false, true, 600);  // both down again
        check(!restart.press(true, true, 1100),
                "after a release the timer restarted: 500 ms is not enough");
        check(restart.press(true, true, 1200),
                "600 ms after the re-press it fires");

        DualPress reset = new DualPress();
        reset.press(true, true, 0);
        reset.press(false, true, 0);
        reset.reset();
        check(!reset.press(true, true, 10000),
                "reset forgets the stretch: one edge alone cannot fire");
    }

    // ---------------------------------------------------------------
    // v0.7: the new Profile fields — round-trip and the load
    // clamps on out-of-range stored values.
    // ---------------------------------------------------------------

    private static void testProfileV07() {
        System.out.println("GameStore profile v0.7 fields:");
        MapKv kv = new MapKv();
        GameStore.Profile p = new GameStore.Profile();
        p.wifiLock = true;
        p.recRes = 2;
        p.recFps = 60;
        p.recBitrateMbps = 20;
        p.coverPath = "/storage/emulated/0/Pictures/GxGalaxy/cover.png";
        GameStore.saveProfile(kv, "com.example.game", p);
        GameStore.Profile back = GameStore.loadProfile(kv, "com.example.game");
        check(p.equals(back) && back.hashCode() == p.hashCode(),
                "a profile with all v0.7 fields round-trips unchanged");
        check(back.wifiLock && back.recRes == 2 && back.recFps == 60
                        && back.recBitrateMbps == 20
                        && back.coverPath.endsWith("cover.png"),
                "wifiLock, recording settings and cover survive");

        GameStore.Profile wild = GameStore.profileFromJson(
                "{\"recRes\":9,\"recFps\":500,\"recBitrate\":0}");
        check(wild.recRes == 0 && wild.recFps == 30
                        && wild.recBitrateMbps == 8,
                "out-of-range stored recording values read as defaults");
        GameStore.Profile wild2 = GameStore.profileFromJson(
                "{\"recRes\":-1,\"recFps\":5,\"recBitrate\":999,"
                        + "\"cover\":123}");
        check(wild2.recRes == 0 && wild2.recFps == 30
                        && wild2.recBitrateMbps == 8
                        && wild2.coverPath.isEmpty(),
                "negative / tiny / huge values and a non-string cover "
                        + "all fall back too");
        GameStore.Profile edges = GameStore.profileFromJson(
                "{\"recRes\":1,\"recFps\":120,\"recBitrate\":80}");
        check(edges.recRes == 1 && edges.recFps == 120
                        && edges.recBitrateMbps == 80,
                "the top of each range is a real value, kept as stored");
        GameStore.Profile fresh = new GameStore.Profile();
        check(!fresh.wifiLock && fresh.recRes == 0 && fresh.recFps == 30
                        && fresh.recBitrateMbps == 8
                        && fresh.coverPath.isEmpty(),
                "v0.7 defaults: no lock, native res, 30 fps, 8 Mbps, no cover");
    }

    // ---------------------------------------------------------------
    // v0.7: Session FPS samples — round-trip with them, and
    // byte-identical JSON without them.
    // ---------------------------------------------------------------

    private static void testSessionFps() {
        System.out.println("Session FPS samples:");
        check(GameStore.FPS_SAMPLE_INTERVAL_MS == 4000,
                "the sample interval constant is 4000 ms");
        GameStore.Session with = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, -1, -1,
                Arrays.asList(60, 59, 61, 20), 2000);
        String json = GameStore.sessionsToJson(Arrays.asList(with));
        check(json.contains("\"fps\":[60,59,61,20]")
                        && json.contains("\"fpsMs\":2000"),
                "a session with samples writes fps and fpsMs");
        List<GameStore.Session> back = GameStore.sessionsFromJson(json);
        check(back.size() == 1 && with.equals(back.get(0))
                        && back.get(0).hashCode() == with.hashCode(),
                "the FPS history round-trips unchanged");

        GameStore.Session plain = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80);
        String plainJson = GameStore.sessionsToJson(Arrays.asList(plain));
        check(!plainJson.contains("\"fps\""),
                "a session without samples writes no fps key at all");
        List<GameStore.Session> plainBack =
                GameStore.sessionsFromJson(plainJson);
        check(plainBack.size() == 1 && plain.equals(plainBack.get(0))
                        && plainBack.get(0).fpsSamples.isEmpty()
                        && plainBack.get(0).fpsIntervalMs
                                == GameStore.FPS_SAMPLE_INTERVAL_MS,
                "and it reads back with an empty history at the "
                        + "default interval");
        MapKv kv = new MapKv();
        GameStore.addSession(kv, with);
        GameStore.addSession(kv, plain);
        check(GameStore.loadSessions(kv).equals(Arrays.asList(with, plain)),
                "mixed old/new sessions round-trip through the store");
    }

    // ---------------------------------------------------------------
    // v0.7 addendum: session power + peak temperature — the
    // decompile study's FPS Results data model. Written only
    // when measured, read back exactly, absent = -1.
    // ---------------------------------------------------------------

    private static void testSessionPowerTemp() {
        System.out.println("Session power + temperature:");
        GameStore.Session full = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, -1, -1,
                Arrays.asList(60, 59, 61), 4000, 6.254, 41.26);
        String json = GameStore.sessionsToJson(Arrays.asList(full));
        check(json.contains("\"pwr\":6.25") && json.contains("\"tmp\":41.3"),
                "measured power/temp are written, rounded to the "
                        + "precision the sources carry (got " + json + ")");
        List<GameStore.Session> back = GameStore.sessionsFromJson(json);
        check(back.size() == 1
                        && Math.abs(back.get(0).avgPowerW - 6.25) < 1e-9
                        && Math.abs(back.get(0).maxTempC - 41.3) < 1e-9,
                "power/temp read back at the stored precision");
        GameStore.Session rounded = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, -1, -1,
                Arrays.asList(60, 59, 61), 4000, 6.25, 41.3);
        check(rounded.equals(back.get(0))
                        && rounded.hashCode() == back.get(0).hashCode(),
                "a record at stored precision round-trips equal "
                        + "(the write rounds, it does not drift)");
        GameStore.Session unmeasured = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, -1, -1,
                Arrays.asList(60, 59, 61), 4000);
        check(unmeasured.avgPowerW == -1 && unmeasured.maxTempC == -1,
                "the FPS-only constructor leaves power/temp unmeasured");
        String bareJson = GameStore.sessionsToJson(
                Arrays.asList(unmeasured));
        check(!bareJson.contains("\"pwr\"") && !bareJson.contains("\"tmp\""),
                "an unmeasured session writes no pwr/tmp keys at all");
        List<GameStore.Session> bareBack =
                GameStore.sessionsFromJson(bareJson);
        check(bareBack.size() == 1 && unmeasured.equals(bareBack.get(0)),
                "and reads back equal, power/temp still -1");
        GameStore.Session powerOnly = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, -1, -1,
                null, 4000, 3.5, -1);
        String poJson = GameStore.sessionsToJson(
                Arrays.asList(powerOnly));
        check(poJson.contains("\"pwr\":3.5") && !poJson.contains("\"tmp\""),
                "power without temperature writes only pwr");
        check(GameStore.sessionsFromJson(poJson).get(0)
                        .equals(powerOnly),
                "and the power-only record round-trips");
    }

    // ---------------------------------------------------------------
    // v0.7: boost Templates — round-trip, export/import,
    // active-only unions and the keepPkg exclusion.
    // ---------------------------------------------------------------

    private static void testTemplates() {
        System.out.println("GameStore templates:");
        GameStore.Template a = new GameStore.Template();
        a.name = "Ranked";
        a.active = true;
        a.neverClose = new ArrayList<>(Arrays.asList(
                "com.chat.app", "com.music.app"));
        a.closeAtStart = new ArrayList<>(Arrays.asList(
                "com.social.app", "com.video.app"));
        GameStore.Template b = new GameStore.Template();
        b.name = "Draft chill";
        b.active = false;
        b.neverClose = new ArrayList<>(Arrays.asList("com.news.app"));
        b.closeAtStart = new ArrayList<>(Arrays.asList("com.shop.app"));
        List<GameStore.Template> templates = Arrays.asList(a, b);

        MapKv kv = new MapKv();
        GameStore.saveTemplates(kv, templates);
        check(GameStore.loadTemplates(kv).equals(templates),
                "templates round-trip through the store unchanged");
        check(GameStore.templatesFromJson(
                        GameStore.templatesToJson(templates)).equals(templates),
                "the export/import JSON form round-trips too");
        check(GameStore.loadTemplates(new MapKv()).isEmpty(),
                "an untouched store reads as no templates");

        Set<String> never = GameStore.templateNeverClose(templates);
        check(never.equals(new HashSet<>(Arrays.asList(
                        "com.chat.app", "com.music.app"))),
                "neverClose unions ACTIVE templates only — the draft's "
                        + "news app is not spared");
        check(GameStore.templateCloseList(templates, null)
                        .equals(Arrays.asList(
                                "com.social.app", "com.video.app")),
                "the close list unions ACTIVE templates only, in order");
        check(GameStore.templateCloseList(templates, "com.social.app")
                        .equals(Arrays.asList("com.video.app")),
                "keepPkg is never on its own close list");

        check(GameStore.templatesFromJson("not json").isEmpty()
                        && GameStore.templatesFromJson(null).isEmpty()
                        && GameStore.templatesFromJson("{}").isEmpty()
                        && GameStore.templatesFromJson(
                                "{\"templates\":42}").isEmpty(),
                "bad template JSON reads as an empty list");
        List<GameStore.Template> messy = GameStore.templatesFromJson(
                "{\"templates\":["
                        + "{\"name\":\"  \",\"neverClose\":[\"com.x.y\"]},"
                        + "{\"name\":\"Ok\",\"active\":false,"
                        + "\"neverClose\":[\"com.a.b\",\"\",\"com.a.b\"],"
                        + "\"closeAtStart\":[\"com.c.d\",\"com.c.d\"]}]}");
        check(messy.size() == 1 && messy.get(0).name.equals("Ok")
                        && !messy.get(0).active
                        && messy.get(0).neverClose.equals(
                                Arrays.asList("com.a.b"))
                        && messy.get(0).closeAtStart.equals(
                                Arrays.asList("com.c.d")),
                "blank names drop; lists keep non-empty strings, "
                        + "de-duplicated, in order");
    }

    // ---------------------------------------------------------------
    // v0.7: PrivCommands — the speed-profile compile and the
    // charge-control node builders.
    // ---------------------------------------------------------------

    private static void testPrivCommandsV07() {
        System.out.println("PrivCommands v0.7:");
        check(("cmd package compile -m speed-profile -f com.example.game")
                        .equals(PrivCommands.compileSpeedProfile(
                                "com.example.game")),
                "speed-profile compile builds the cmd line");
        check(PrivCommands.compileSpeedProfile("not a package") == null
                        && PrivCommands.compileSpeedProfile(null) == null,
                "compile refuses bad package names");

        String normal1 = "/sys/class/power_supply/battery/charging_enabled";
        String normal2 =
                "/sys/class/power_supply/battery/battery_charging_enabled";
        String inv1 = "/sys/class/power_supply/battery/input_suspend";
        String inv2 = "/sys/class/power_supply/battery/charge_disable";
        check(PrivCommands.CHARGE_NODE_PATHS.length == 4
                        && PrivCommands.isValidChargeNode(normal1)
                        && PrivCommands.isValidChargeNode(normal2)
                        && PrivCommands.isValidChargeNode(inv1)
                        && PrivCommands.isValidChargeNode(inv2)
                        && !PrivCommands.isValidChargeNode(
                                "/sys/class/power_supply/battery/capacity")
                        && !PrivCommands.isValidChargeNode(normal1 + " ")
                        && !PrivCommands.isValidChargeNode(null),
                "exactly the four known charge nodes validate");
        check(("cat " + normal1).equals(PrivCommands.chargeNodeRead(normal1))
                        && PrivCommands.chargeNodeRead(
                                "/sys/class/power_supply/battery/capacity") == null,
                "charge read builds cat for a known node only");
        check(("echo 1 > " + normal1).equals(
                        PrivCommands.chargeNodeWrite(normal1, true))
                        && ("echo 0 > " + normal1).equals(
                                PrivCommands.chargeNodeWrite(normal1, false))
                        && ("echo 1 > " + normal2).equals(
                                PrivCommands.chargeNodeWrite(normal2, true))
                        && ("echo 0 > " + normal2).equals(
                                PrivCommands.chargeNodeWrite(normal2, false)),
                "natural nodes: 1 charges, 0 stops");
        check(("echo 0 > " + inv1).equals(
                        PrivCommands.chargeNodeWrite(inv1, true))
                        && ("echo 1 > " + inv1).equals(
                                PrivCommands.chargeNodeWrite(inv1, false))
                        && ("echo 0 > " + inv2).equals(
                                PrivCommands.chargeNodeWrite(inv2, true))
                        && ("echo 1 > " + inv2).equals(
                                PrivCommands.chargeNodeWrite(inv2, false)),
                "inverted nodes: 0 charges, 1 stops");
        check(PrivCommands.chargeNodeWrite(
                        "/sys/class/power_supply/battery/capacity", true) == null,
                "an unknown node builds no write");
        check(PrivCommands.chargeStateFromValue(normal1, "1\n")
                        == Boolean.TRUE
                        && PrivCommands.chargeStateFromValue(normal1, "0")
                                == Boolean.FALSE
                        && PrivCommands.chargeStateFromValue(inv1, "0")
                                == Boolean.TRUE
                        && PrivCommands.chargeStateFromValue(inv1, " 1 ")
                                == Boolean.FALSE
                        && PrivCommands.chargeStateFromValue(inv2, "0")
                                == Boolean.TRUE
                        && PrivCommands.chargeStateFromValue(normal2, "1")
                                == Boolean.TRUE,
                "raw node values read back per each node's semantics");
        check(PrivCommands.chargeStateFromValue(normal1, "2") == null
                        && PrivCommands.chargeStateFromValue(normal1, "on") == null
                        && PrivCommands.chargeStateFromValue(normal1, "") == null
                        && PrivCommands.chargeStateFromValue(normal1, null) == null
                        && PrivCommands.chargeStateFromValue(
                                "/sys/unknown", "1") == null,
                "unparseable values and unknown paths read as unknown, "
                        + "never a guess");

        boolean allSafe = ShellServer.isSafeCommand(
                PrivCommands.compileSpeedProfile("com.example.game"));
        for (String path : PrivCommands.CHARGE_NODE_PATHS) {
            String[] cmds = {
                    PrivCommands.chargeNodeRead(path),
                    PrivCommands.chargeNodeWrite(path, true),
                    PrivCommands.chargeNodeWrite(path, false)};
            for (String cmd : cmds) {
                if (cmd == null || !ShellServer.isSafeCommand(cmd)) {
                    allSafe = false;
                }
            }
        }
        check(allSafe, "every v0.7 builder output passes the server's "
                + "safe-command list");
    }

    // v0.8 ------------------------------------------------------

    private static void testProfileV08() {
        System.out.println("Profile v0.8 fields:");
        GameStore.Profile p = new GameStore.Profile();
        check(p.companionOn && !p.barrageOn,
                "defaults: companion on, barrage off");
        p.companionOn = false;
        p.barrageOn = true;
        MapKv kv = new MapKv();
        GameStore.saveProfile(kv, "com.example.game", p);
        GameStore.Profile back = GameStore.loadProfile(kv, "com.example.game");
        check(back != null && !back.companionOn && back.barrageOn,
                "companion/barrage survive the JSON round-trip");
        check(p.equals(back) && p.hashCode() == back.hashCode(),
                "equals/hashCode cover the new fields");
        GameStore.Profile sparse = GameStore.profileFromJson(
                "{\"pkg\":\"com.example.game\"}");
        check(sparse != null && sparse.companionOn && !sparse.barrageOn,
                "a v0.7 profile (no new keys) loads with the defaults");
    }

    private static void testCharPack() {
        System.out.println("CharPack:");
        String manifest = "{\"format\":\"gx-character\",\"version\":1,"
                + "\"id\":\"test.miko\",\"name\":\"Miko\",\"author\":\"Tester\","
                + "\"forms\":{\"main\":\"art/main.webp\","
                + "\"mini\":\"art/mini.webp\"},"
                + "\"anchors\":{\"main\":{\"head\":[0.5,0.08],"
                + "\"hand\":[1.7,0.5]}},"
                + "\"lines\":{\"session_start\":[\"Hi!\",\"Yo!\"],"
                + "\"dance\":[\"no\"]}}";
        java.util.Set<String> entries = new java.util.HashSet<>(
                java.util.Arrays.asList(
                        "gxpack.json", "art/main.webp", "art/mini.webp"));
        check(CharPack.validate(manifest, entries).isEmpty(),
                "a complete, exact pack validates");
        CharPack.Pack pack = CharPack.parse(manifest);
        check("test.miko".equals(pack.id) && "Miko".equals(pack.name)
                        && "art/main.webp".equals(pack.mainFile)
                        && "art/mini.webp".equals(pack.miniFile),
                "parse reads id, name and both forms");
        check(pack.anchorsFor("main").size() == 2
                        && pack.anchorsFor("main").get(1).x == 1f,
                "anchors parse and clamp into 0..1");
        check("Hi!".equals(pack.lineFor("session_start", 0))
                        && "Yo!".equals(pack.lineFor("session_start", 1))
                        && "Hi!".equals(pack.lineFor("session_start", 2)),
                "pack lines rotate by the caller's counter");
        check(pack.lineFor("dance", 0) == null
                        && pack.lineFor("low_battery", 0) == null,
                "unknown events and unspoken events have no line");

        java.util.Set<String> missing = new java.util.HashSet<>(entries);
        missing.remove("art/mini.webp");
        check(!CharPack.validate(manifest, missing).isEmpty(),
                "a referenced file missing from the zip refuses the pack");
        java.util.Set<String> extra = new java.util.HashSet<>(entries);
        extra.add("sneaky.dex");
        check(!CharPack.validate(manifest, extra).isEmpty(),
                "an unlisted extra file refuses the pack");
        java.util.Set<String> noManifest = new java.util.HashSet<>(entries);
        noManifest.remove("gxpack.json");
        check(!CharPack.validate(manifest, noManifest).isEmpty(),
                "no manifest refuses the pack");
        check(!CharPack.validate(null, entries).isEmpty()
                        && !CharPack.validate("{broken", entries).isEmpty(),
                "a missing or broken manifest refuses the pack");
        check(!CharPack.validate(manifest.replace(
                        "\"gx-character\"", "\"other-format\""),
                        entries).isEmpty(),
                "a foreign format refuses the pack");
        check(!CharPack.validate(manifest.replace(
                        "\"version\":1", "\"version\":2"),
                        entries).isEmpty(),
                "a newer format version refuses the pack");
        check(!CharPack.validate(manifest.replace(
                        "\"test.miko\"", "\"Bad Id!\""), entries).isEmpty(),
                "an unusable pack id refuses the pack");
        check(!CharPack.validate(manifest.replace(
                        "\"art/main.webp\"", "\"../main.webp\""),
                        entries).isEmpty(),
                "a path escaping the pack refuses the pack");

        CharPack.Pack builtin = CharPack.builtin();
        java.util.Set<String> builtinEntries = new java.util.HashSet<>(
                java.util.Arrays.asList(
                        "gxpack.json", "main.webp", "mini.webp"));
        check(CharPack.validate(
                        CharPack.manifestOf(builtin), builtinEntries)
                        .isEmpty(),
                "the bundled mascot's own manifest validates "
                        + "against her shipped files");
        check(!builtin.anchorsFor(CharPack.FORM_MAIN).isEmpty()
                        && !builtin.anchorsFor(CharPack.FORM_MINI).isEmpty(),
                "the bundled mascot carries anchors for both forms");
    }

    private static void testCompanionLines() {
        System.out.println("CompanionLines:");
        boolean allHaveLines = true;
        boolean allKeysKnown = true;
        for (int e = 0; e < CompanionLines.EVENT_COUNT; e++) {
            if (CompanionLines.poolSize(e) < 2) allHaveLines = false;
            boolean known = false;
            for (String k : CharPack.LINE_EVENTS) {
                if (k.equals(CompanionLines.keyFor(e))) known = true;
            }
            if (!known) allKeysKnown = false;
        }
        check(allHaveLines, "every event has at least two lines");
        check(allKeysKnown,
                "every event key is one a pack may speak for");
        check(!CompanionLines.pick(CompanionLines.SESSION_START, 0)
                        .equals(CompanionLines.pick(
                                CompanionLines.SESSION_START, 1)),
                "rotation moves through the pool");
        check(CompanionLines.pick(99, 0)
                        .equals(CompanionLines.pick(
                                CompanionLines.SESSION_START, 0))
                        && CompanionLines.pick(-1, 0)
                                .equals(CompanionLines.pick(
                                        CompanionLines.SESSION_START, 0)),
                "unknown events fall back to the session-start pool, "
                        + "never crash and never stay silent");
    }

    private static void testPanelStyles() {
        System.out.println("PanelStyles:");
        check(PanelStyles.clamp(-5) == PanelStyles.GALAXY
                        && PanelStyles.clamp(99) == PanelStyles.GALAXY
                        && PanelStyles.clamp(PanelStyles.COMPACT)
                                == PanelStyles.COMPACT
                        && PanelStyles.clamp(PanelStyles.CONTRAST)
                                == PanelStyles.CONTRAST,
                "style indexes: valid values pass through, garbage "
                        + "falls back to the Galaxy default");
        boolean named = true;
        for (int i = 0; i < PanelStyles.COUNT; i++) {
            if (PanelStyles.name(i).isEmpty()
                    || PanelStyles.description(i).isEmpty()) named = false;
        }
        check(named, "every style has a name and a description");
        check(PanelStyles.paddingScale(PanelStyles.COMPACT)
                        < PanelStyles.paddingScale(PanelStyles.GALAXY)
                        && PanelStyles.paddingScale(PanelStyles.CONTRAST)
                                == PanelStyles.paddingScale(
                                        PanelStyles.GALAXY),
                "Compact pads tighter; the others keep the room");
        check(PanelStyles.tileTextSp(PanelStyles.CONTRAST)
                        > PanelStyles.tileTextSp(PanelStyles.GALAXY)
                        && PanelStyles.tileTextSp(PanelStyles.GALAXY)
                                > PanelStyles.tileTextSp(
                                        PanelStyles.COMPACT),
                "type grows for contrast, shrinks for compact");
        check(PanelStyles.wingGlowDp(PanelStyles.COMPACT)
                        < PanelStyles.wingGlowDp(PanelStyles.GALAXY)
                        && PanelStyles.wingGlowDp(PanelStyles.GALAXY)
                                < PanelStyles.wingGlowDp(
                                        PanelStyles.CONTRAST)
                        && PanelStyles.wingGlowDp(PanelStyles.GALAXY) == 3f,
                "glow: quiet, the classic 3dp, loud");
        check(PanelStyles.COUNT == 4
                        && PanelStyles.isDeck(PanelStyles.DECK)
                        && !PanelStyles.isDeck(PanelStyles.GALAXY)
                        && PanelStyles.name(PanelStyles.DECK)
                                .equals("Console Deck")
                        && PanelStyles.clamp(PanelStyles.DECK)
                                == PanelStyles.DECK,
                "v0.11 adds the Console Deck as the fourth style");
    }

    private static void testBarrage() {
        System.out.println("Barrage:");
        check(Barrage.lifeFor("hi") == Barrage.MIN_LIFE_MS,
                "short lines get the minimum drift time");
        StringBuilder big = new StringBuilder();
        for (int i = 0; i < 200; i++) big.append('x');
        check(Barrage.lifeFor(big.toString()) == Barrage.MAX_LIFE_MS,
                "long lines clamp at the maximum drift time");
        Barrage b = new Barrage();
        check(b.trySpawn(1000, "one") >= 0
                        && b.trySpawn(1000, "two") >= 0
                        && b.trySpawn(1000, "three") >= 0
                        && b.activeCount() == Barrage.MAX_ACTIVE,
                "bubbles spawn up to the cap");
        check(b.trySpawn(1000, "four") == -1,
                "a full barrage drops the line, never queues it");
        b.sweep(1000 + Barrage.MAX_LIFE_MS + 1);
        check(b.activeCount() == 0 && b.trySpawn(20000, "again") >= 0,
                "expired bubbles free their lanes");
        b.clear();
        check(b.activeCount() == 0, "clear empties the sky");
    }

    private static void testPlaylist() {
        System.out.println("Playlist:");
        Playlist pl = new Playlist();
        check(pl.isEmpty() && pl.index() == -1 && pl.current() == null,
                "an empty playlist has no current track");
        pl.add("content://a", "A.mp3");
        pl.add("content://b", "B.mp3");
        pl.add("content://c", "C.mp3");
        check(pl.size() == 3 && pl.index() == 0
                        && "A.mp3".equals(pl.current().title),
                "the first pick becomes current");
        check(pl.next() == 1 && pl.next() == 2 && pl.next() == 0,
                "next wraps around the end");
        check(pl.prev() == 2, "previous wraps around the start");
        pl.setIndex(99);
        check(pl.index() == 2, "setIndex clamps into the list");
        pl.removeAt(0);
        check(pl.size() == 2 && pl.index() == 1
                        && "C.mp3".equals(pl.current().title),
                "removing before the current track keeps the same song");
        pl.removeAt(1);
        check(pl.size() == 1 && pl.index() == 0
                        && "B.mp3".equals(pl.current().title),
                "removing the current last track clamps to what remains");
        MapKv kv = new MapKv();
        pl.add("content://d", "D.mp3");
        pl.setIndex(1);
        pl.save(kv);
        Playlist back = Playlist.load(kv);
        check(back.items().equals(pl.items()) && back.index() == 1,
                "the playlist survives the store round-trip");
        check(Playlist.fromJson("{not json").isEmpty()
                        && Playlist.fromJson(null).isEmpty(),
                "broken stored JSON reads as an empty playlist");
        pl.clear();
        check(pl.isEmpty() && pl.index() == -1 && pl.next() == -1,
                "clear empties the list and the position");
    }

    private static void testTaskList() {
        System.out.println("TaskList:");
        check("dumpsys meminfo".equals(PrivCommands.meminfoDump())
                        && ShellServer.isSafeCommand(
                                PrivCommands.meminfoDump()),
                "the meminfo builder is fixed-shape and shell-safe");
        String dump = "Applications Memory Usage (in Kilobytes):\n"
                + "Uptime: 123456\n\n"
                + "Total PSS by process:\n"
                + "    123,456K: com.example.big (pid 1111 / activities)\n"
                + "     45,000K: com.example.small (pid 2222)\n"
                + "      9,999K: com.example.big:remote (pid 3333)\n"
                + "      7,500K: system (pid 999)\n\n"
                + "Total PSS by category:\n"
                + "    100,000K: Native\n";
        java.util.Map<String, Integer> pss = TaskList.parsePssKb(dump);
        check(pss.size() == 2
                        && pss.get("com.example.big") == 123456
                        && pss.get("com.example.small") == 45000,
                "PSS parses per plain package; process suffixes and "
                        + "non-packages are skipped");
        check(TaskList.parsePssKb(null).isEmpty()
                        && TaskList.parsePssKb("nothing here").isEmpty(),
                "a dump without the section parses as empty");

        java.util.Set<String> prot = new java.util.HashSet<>(
                java.util.Arrays.asList("com.keep.me"));
        check(TaskList.verdictFor("com.keep.me", false, prot, "com.cjd.gx")
                        == TaskList.STOP_PROTECTED,
                "the never-close set always wins");
        check(TaskList.verdictFor("com.android.phone", true, prot,
                        "com.cjd.gx") == TaskList.STOP_SYSTEM,
                "system apps are not stoppable");
        check(TaskList.verdictFor("com.cjd.gx", false, prot, "com.cjd.gx")
                        == TaskList.STOP_SELF,
                "Gx Galaxy never stops itself");
        check(TaskList.verdictFor("com.example.game", false, prot,
                        "com.cjd.gx") == TaskList.STOP_OK,
                "an ordinary app is stoppable");

        java.util.List<TaskList.Raw> raws = java.util.Arrays.asList(
                new TaskList.Raw("com.example.small", 45000, 500, false),
                new TaskList.Raw("com.example.big", 123456, 100, false),
                new TaskList.Raw("com.keep.me", 999999, 900, false),
                new TaskList.Raw("com.example.nopss", -1, 800, false));
        java.util.List<TaskList.Row> rows =
                TaskList.build(raws, prot, "com.cjd.gx");
        check(rows.size() == 4
                        && "com.keep.me".equals(rows.get(0).raw.pkg)
                        && rows.get(0).verdict == TaskList.STOP_PROTECTED
                        && "com.example.big".equals(rows.get(1).raw.pkg)
                        && "com.example.nopss".equals(rows.get(3).raw.pkg),
                "rows sort biggest-memory first, no-memory last, "
                        + "and protected rows stay listed with their verdict");
    }

    private static void testBackupData() {
        System.out.println("BackupData:");
        java.util.Map<String, BackupData.Entry> entries =
                new java.util.LinkedHashMap<>();
        entries.put("profile:com.example.game",
                new BackupData.Entry("s", "{}"));
        entries.put("macro:com.example.game",
                new BackupData.Entry("s", "{}"));
        entries.put("sessions", new BackupData.Entry("s", "[1,2,3]"));
        entries.put("templates",
                new BackupData.Entry("s", "{\"templates\":[{},{}]}"));
        entries.put("float_apps",
                new BackupData.Entry("s", "[\"a\",\"b\"]"));
        entries.put("playlist", new BackupData.Entry("s", "{}"));
        entries.put("ui_sounds", new BackupData.Entry("b", "1"));
        entries.put("watcher_starting", new BackupData.Entry("s", "x"));
        entries.put("parade_count", new BackupData.Entry("i", "3"));
        entries.put("ff_prior_enable_freeform_support",
                new BackupData.Entry("s", "1"));
        entries.put("wifi_lock_state", new BackupData.Entry("s", "held"));
        String json = BackupData.build(entries,
                java.util.Arrays.asList("Cover picture for Game (c.jpg)"),
                123456789L);
        BackupData.Result r = BackupData.parse(json);
        check(r.ok && r.entries.size() == 7,
                "the round-trip keeps real entries and drops "
                        + "transient state (watcher marker, parade "
                        + "counts, freeform priors, wifi state)");
        check(r.exportedAtMs == 123456789L
                        && r.filesNotIncluded.size() == 1,
                "the header and the not-included list survive");
        BackupData.Summary s = BackupData.summarize(r);
        check(s.profiles == 1 && s.macros == 1 && s.sessions == 3
                        && s.templateCount == 2 && s.floatApps == 2
                        && s.hasPlaylist && s.totalKeys == 7,
                "the preview counts profiles, macros, sessions, "
                        + "templates, float picks and the playlist");
        check(BackupData.isExcluded("parade_anything")
                        && BackupData.isExcluded("ff_prior_x")
                        && !BackupData.isExcluded("profile:x"),
                "exclusion is by exact name and by prefix");
        check(!BackupData.parse("{\"kind\":\"other\"}").ok
                        && !BackupData.parse("{broken").ok
                        && !BackupData.parse(null).ok,
                "foreign, broken and missing files are refused");
        check(!BackupData.parse(json.replace(
                        "\"version\": 1", "\"version\": 2")).ok,
                "a newer format version is refused, not half-read");
    }

    // ---------------------------------------------------------------
    // Wave 3 (v0.9): Hunt Mode presets are our own data — the
    // identity is exact, the off preset builds nothing, and
    // every command the builders produce passes the shell
    // server's own safety gate.
    // ---------------------------------------------------------------

    private static void testHuntMode() {
        System.out.println("Hunt Mode:");
        check(HuntMode.name(HuntMode.OFF).equals("Off")
                && HuntMode.name(HuntMode.ENEMY_POP).equals("Enemy Pop")
                && HuntMode.name(HuntMode.NIGHT_SCOUT).equals("Night Scout")
                && HuntMode.name(HuntMode.VIVID).equals("Vivid"),
                "the four presets carry their names");
        check(HuntMode.clampPreset(-1) == HuntMode.OFF
                && HuntMode.clampPreset(99) == HuntMode.OFF
                && HuntMode.clampPreset(2) == 2,
                "an out-of-range stored preset reads as Off");
        check(HuntMode.isIdentity(HuntMode.identity16())
                && HuntMode.isIdentity(HuntMode.matrix16(HuntMode.OFF)),
                "the identity is exact, and Off's matrix is it");
        check(!HuntMode.isIdentity(HuntMode.matrix16(HuntMode.VIVID))
                && !HuntMode.isIdentity(null)
                && !HuntMode.isIdentity(new float[15]),
                "a real preset is not the identity; junk is not either");
        float[] vivid = HuntMode.matrix16(HuntMode.VIVID);
        check(vivid.length == 16 && vivid[3] == 0 && vivid[15] == 1,
                "the 4x4 shape leaves alpha and offsets untouched");
        check(HuntMode.saturation(HuntMode.OFF) == 1.0f
                && HuntMode.saturation(HuntMode.ENEMY_POP) > 1.3f,
                "saturations: Off untouched, Enemy Pop pushed");
        check(PrivCommands.huntApply(HuntMode.OFF) == null,
                "Off builds no apply commands at all");
        String[] apply = PrivCommands.huntApply(HuntMode.ENEMY_POP);
        check(apply != null && apply.length == 2
                && apply[0].startsWith("service call SurfaceFlinger 1015")
                && apply[1].startsWith("service call SurfaceFlinger 1022"),
                "apply is the matrix call, then the saturation call");
        boolean safe = apply != null;
        if (apply != null) {
            for (String cmd : apply) safe &= ShellServer.isSafeCommand(cmd);
        }
        String[] reset = PrivCommands.huntReset();
        check(reset != null && reset.length == 2, "reset is two calls");
        if (reset != null) {
            for (String cmd : reset) safe &= ShellServer.isSafeCommand(cmd);
        }
        check(safe, "every Hunt command passes the helper's safety gate");
        check(PrivCommands.surfaceFlingerMatrix(new float[15]) == null
                && PrivCommands.surfaceFlingerMatrix(null) == null,
                "a wrong-shaped matrix builds nothing");
        float[] wild = HuntMode.identity16();
        wild[0] = 99f;
        check(PrivCommands.surfaceFlingerMatrix(wild) == null,
                "an out-of-range matrix value builds nothing");
        check(PrivCommands.surfaceFlingerSaturation(-0.5f) == null
                && PrivCommands.surfaceFlingerSaturation(3.5f) == null
                && PrivCommands.surfaceFlingerSaturation(1.0f) != null,
                "saturation is range-checked");
    }

    // ---------------------------------------------------------------
    // Kernel depth (v0.9): the node table, the parsers over
    // real kernel file shapes, and the write gate — an
    // untabled path or an unclean value builds nothing.
    // ---------------------------------------------------------------

    private static void testKernelNodes() {
        System.out.println("Kernel nodes:");
        check("mq-deadline".equals(KernelNodes.schedulerActive(
                        "none [mq-deadline] kyber bfq")),
                "the bracketed scheduler is the active one");
        check(KernelNodes.schedulerActive("none mq-deadline") == null
                && KernelNodes.schedulerActive(null) == null
                && KernelNodes.schedulerActive("[]") == null,
                "no brackets, no active scheduler — never a guess");
        check(KernelNodes.schedulerChoices("none [mq-deadline] kyber bfq")
                        .equals(Arrays.asList(
                                "none", "mq-deadline", "kyber", "bfq")),
                "the choices list strips brackets and keeps order");
        check("cubic".equals(KernelNodes.firstWord("cubic\n"))
                && KernelNodes.firstWord("  ") == null
                && KernelNodes.firstWord(null) == null,
                "firstWord reads single-value nodes");
        check(KernelNodes.wordList("reno cubic bbr cubic",
                        KernelNodes.Kind.TCP)
                        .equals(Arrays.asList("reno", "cubic", "bbr")),
                "the TCP list de-duplicates");
        check(KernelNodes.freqHz("585000000\n") == 585000000L
                && KernelNodes.freqHz("not-a-number") == -1
                && KernelNodes.freqHz("0") == -1,
                "frequency parses to Hz or reads as unavailable");
        check(KernelNodes.kindOf(KernelNodes.TCP_CURRENT_PATH)
                        == KernelNodes.Kind.TCP
                && KernelNodes.kindOf(
                        "/sys/block/sda/queue/scheduler")
                        == KernelNodes.Kind.SCHEDULER
                && KernelNodes.kindOf(
                        "/sys/devices/system/cpu/cpu3/cpufreq/scaling_governor")
                        == KernelNodes.Kind.GOVERNOR
                && KernelNodes.kindOf("/etc/passwd") == null,
                "kindOf knows only the tabled nodes");
        check(KernelNodes.isReadable(KernelNodes.GPU_FREQ_PATHS[0])
                && KernelNodes.isReadable(KernelNodes.TCP_AVAILABLE_PATH)
                && !KernelNodes.isReadable("/proc/self/mem"),
                "reads are tabled too");
        check("/sys/block/mmcblk0/queue/scheduler".equals(
                        KernelNodes.ioSchedulerPath("mmcblk0"))
                && KernelNodes.ioSchedulerPath("nvme0n1") == null,
                "only the tabled block devices get a scheduler path");
        String io = PrivCommands.sysfsWrite(
                "/sys/block/sda/queue/scheduler", "bfq");
        check("echo bfq > /sys/block/sda/queue/scheduler".equals(io)
                && ShellServer.isSafeCommand(io),
                "a tabled write builds and passes the safety gate");
        check(PrivCommands.sysfsWrite("/sys/kernel/whatever", "x") == null,
                "an untabled path builds nothing");
        check(PrivCommands.sysfsWrite(
                        KernelNodes.TCP_CURRENT_PATH, "cubic;reboot") == null
                && PrivCommands.sysfsWrite(
                        KernelNodes.TCP_CURRENT_PATH, "Cubic") == null
                && PrivCommands.sysfsWrite(
                        "/sys/block/sda/queue/scheduler", "mq deadline") == null,
                "unclean values never reach a node");
        check("cat /proc/sys/net/ipv4/tcp_congestion_control".equals(
                        PrivCommands.sysfsRead(KernelNodes.TCP_CURRENT_PATH))
                && PrivCommands.sysfsRead("/root/.ssh/id") == null,
                "reads build only for tabled paths");
    }

    // ---------------------------------------------------------------
    // Process names (v0.9): event payloads become packages
    // only through the same validation as everything else.
    // ---------------------------------------------------------------

    private static void testProcessNames() {
        System.out.println("Process names:");
        check("com.example.game".equals(
                        ProcessNames.packageOf("com.example.game")),
                "a plain process name is its package");
        check("com.example.game".equals(
                        ProcessNames.packageOf("com.example.game:push")),
                "a sub-process name trims to its package");
        check(ProcessNames.packageOf("system") == null
                && ProcessNames.packageOf("") == null
                && ProcessNames.packageOf(null) == null
                && ProcessNames.packageOf("not a package!") == null,
                "system processes and junk name no package");
    }

    // ---------------------------------------------------------------
    // Thermal Advance (v0.9): the staged machine over a fed
    // temperature series — each stage fires once, a cool
    // reading re-arms, and a missing reading changes nothing.
    // ---------------------------------------------------------------

    private static void testThermalAdvance() {
        System.out.println("Thermal Advance:");
        ThermalAdvance t = new ThermalAdvance();
        check(t.feed(-1) == ThermalAdvance.Event.NONE && t.stage() == 0,
                "a missing reading changes nothing");
        check(t.feed(40f) == ThermalAdvance.Event.NONE,
                "40 C is quiet");
        check(t.feed(42.5f) == ThermalAdvance.Event.WARN,
                "crossing 42 C warns once");
        check(t.feed(43f) == ThermalAdvance.Event.NONE,
                "staying warm does not warn again");
        check(t.feed(45.5f) == ThermalAdvance.Event.SUGGEST,
                "crossing 45 C suggests the drop");
        check(t.feed(49f) == ThermalAdvance.Event.CRITICAL,
                "crossing 48 C is critical");
        check(t.feed(50f) == ThermalAdvance.Event.NONE
                && t.stage() == 3,
                "critical fires once, the stage holds");
        check(t.feed(38f) == ThermalAdvance.Event.NONE && t.stage() == 0,
                "cooling below 39 C re-arms");
        check(t.feed(43f) == ThermalAdvance.Event.WARN,
                "after re-arming, warm warns again");
        ThermalAdvance jumper = new ThermalAdvance();
        check(jumper.feed(51f) == ThermalAdvance.Event.CRITICAL,
                "a cold-to-critical jump lands on critical directly");
        check(ThermalAdvance.lineFor(ThermalAdvance.Event.WARN, 42.4f)
                        .contains("42 °C")
                && ThermalAdvance.lineFor(
                        ThermalAdvance.Event.CRITICAL, 48.6f)
                        .contains("Balance")
                && ThermalAdvance.lineFor(
                        ThermalAdvance.Event.NONE, 30f).isEmpty(),
                "the event lines carry the temperature and the action");
    }

    // ---------------------------------------------------------------
    // Max+ (v0.9): the fourth rung — name, tag, legacy names,
    // cadence, and normalization at the new boundary.
    // ---------------------------------------------------------------

    private static void testPerfModesV09() {
        System.out.println("Max+ mode:");
        check(GameStore.PERF_MAXPLUS == 3
                && GameStore.perfModeName(3).equals("Max+")
                && GameStore.perfModeShortTag(3).equals("Max+"),
                "mode 3 is Max+, named and tagged");
        check(GameStore.perfModeFromLegacyName("max+") == 3
                && GameStore.perfModeFromLegacyName("Max") == 2,
                "legacy 'max+' is Max+; the old 'Max' name stays Performance");
        check(GameStore.normalizePerfMode(3) == 3
                && GameStore.normalizePerfMode(4) == 1,
                "3 survives normalization; 4 falls back to Balance");
        check(GameStore.pingIntervalMs(3) == 1000
                && GameStore.chipsRefreshMs(3) == 1500,
                "Max+ cadence is the fastest rung: 1000 / 1500");
        GameStore.Profile stored = GameStore.profileFromJson(
                "{\"perfMode\":3}");
        check(stored.perfMode == 3, "a stored 3 loads as Max+");
    }

    // ---------------------------------------------------------------
    // Profile v0.9 fields: round-trip, clamping, and the
    // defaults an older profile JSON loads with.
    // ---------------------------------------------------------------

    private static void testProfileV09() {
        System.out.println("Profile v0.9 fields:");
        GameStore.Profile p = new GameStore.Profile();
        p.huntPreset = HuntMode.NIGHT_SCOUT;
        p.thermalOn = true;
        p.preloadOn = true;
        p.presetSet = true;
        p.presetName = "Ranked nights";
        p.presetHz = 120;
        p.presetDpi = 420;
        p.presetHunt = HuntMode.ENEMY_POP;
        p.presetFilterMode = 2;
        p.presetFilterIntensity = 65;
        GameStore.Profile back = GameStore.profileFromJson(
                GameStore.profileToJson(p));
        check(p.equals(back) && p.hashCode() == back.hashCode(),
                "every v0.9 field round-trips");
        GameStore.Profile old = GameStore.profileFromJson(
                "{\"perfMode\":2}");
        check(old.huntPreset == HuntMode.OFF && !old.thermalOn
                && !old.preloadOn && !old.presetSet
                && old.presetName.isEmpty() && old.presetHz == 0,
                "an older profile loads with the v0.9 features off");
        GameStore.Profile wild = GameStore.profileFromJson(
                "{\"huntPreset\":77,\"presetHz\":999}");
        check(wild.huntPreset == HuntMode.OFF && wild.presetHz == 0,
                "wild stored values clamp to safe ones");
    }

    // ---------------------------------------------------------------
    // Session note (v0.9): written only when it says
    // something, and it round-trips when it does.
    // ---------------------------------------------------------------

    private static void testSessionNote() {
        System.out.println("Session note:");
        GameStore.Session noted = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, -1, -1,
                Arrays.asList(60, 59), 4000, 6.25, 41.3,
                "Thermal Advance: 49 °C — dropped to Balance.");
        String json = GameStore.sessionsToJson(Arrays.asList(noted));
        check(json.contains("\"note\":"),
                "a non-empty note is written");
        List<GameStore.Session> back = GameStore.sessionsFromJson(json);
        check(back.size() == 1 && back.get(0).equals(noted),
                "the noted session round-trips equal");
        GameStore.Session quiet = new GameStore.Session(
                "com.game", 1000, 61000, 90, 80, -1, -1,
                Arrays.asList(60, 59), 4000, 6.25, 41.3);
        check(quiet.note.isEmpty()
                && !GameStore.sessionsToJson(Arrays.asList(quiet))
                        .contains("\"note\""),
                "an empty note writes no key at all");
    }

    // ---------------------------------------------------------------
    // AOSP recipe (v0.9): the honesty header, the apply and
    // restore sections, and the empty configuration's plain
    // wording.
    // ---------------------------------------------------------------

    private static void testAospRecipe() {
        System.out.println("AOSP recipe:");
        String empty = AospRecipe.script(new ArrayList<>());
        check(empty.contains("FOR YOUR OWN PHONE")
                && empty.contains("Gx Galaxy does not run it")
                && empty.contains("Nothing is configured"),
                "an empty recipe still carries the honesty header "
                        + "and says plainly there is nothing to write");
        List<AospRecipe.Tweak> tweaks = new ArrayList<>();
        tweaks.add(new AospRecipe.Tweak(
                "CPU governor",
                "echo performance > /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor",
                "echo schedutil > /sys/devices/system/cpu/cpu0/cpufreq/scaling_governor"));
        String script = AospRecipe.script(tweaks);
        int applyAt = script.indexOf("echo performance");
        int restoreHeadAt = script.indexOf("Put everything back");
        int restoreAt = script.indexOf("echo schedutil");
        check(applyAt > 0 && restoreHeadAt > applyAt
                && restoreAt > restoreHeadAt,
                "apply comes first, the restore section after it");
        check(script.contains("# CPU governor"),
                "each tweak is commented with what it is");
    }

    // ---------------------------------------------------------------
    // Observe protocol (v0.9): against the desktop shell
    // server, opening the event stream reports the helper's
    // own "not available here" status — the exact signal the
    // watcher falls back to polling on. Event frames are
    // parsed from hand-written bytes.
    // ---------------------------------------------------------------

    private static void testObserveProtocol() {
        System.out.println("Observe protocol:");
        try {
            java.io.PipedInputStream clientIn =
                    new java.io.PipedInputStream(64 * 1024);
            java.io.PipedOutputStream serverOut =
                    new java.io.PipedOutputStream(clientIn);
            java.io.PipedInputStream serverIn =
                    new java.io.PipedInputStream(64 * 1024);
            java.io.PipedOutputStream clientOut =
                    new java.io.PipedOutputStream(serverIn);
            Thread server = new Thread(() -> {
                try {
                    new ShellServer().serve(serverIn, serverOut);
                } catch (Exception ignored) {
                }
            });
            server.setDaemon(true);
            server.start();
            boolean refused = false;
            String reason = "";
            try {
                new com.cjd.gxgalaxy.EventClient(clientIn, clientOut);
            } catch (java.io.IOException expected) {
                refused = true;
                reason = expected.getMessage() == null
                        ? "" : expected.getMessage();
            }
            check(refused && reason.contains("not available"),
                    "the desktop helper refuses observing with its "
                            + "own reason — the polling fallback signal");
        } catch (Exception e) {
            check(false, "the observe handshake completes (" + e + ")");
        }
        try {
            java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream w = new java.io.DataOutputStream(raw);
            w.writeByte(ShellProtocol.EVENT_FG);
            w.writeInt(4242);
            w.writeUTF("com.example.game:push");
            w.writeByte(1);
            w.flush();
            new com.cjd.gxgalaxy.EventClient(
                    new java.io.ByteArrayInputStream(raw.toByteArray()),
                    new java.io.ByteArrayOutputStream());
            check(false, "a stream with no handshake is refused");
        } catch (java.io.IOException expected) {
            check(true, "a stream with no handshake is refused");
        }
        try {
            java.io.ByteArrayOutputStream raw = new java.io.ByteArrayOutputStream();
            java.io.DataOutputStream w = new java.io.DataOutputStream(raw);
            w.writeInt(ShellProtocol.MAGIC);
            w.writeInt(ShellProtocol.VERSION);
            w.writeByte(ShellProtocol.STATUS_OK);
            w.writeByte(ShellProtocol.EVENT_FG);
            w.writeInt(4242);
            w.writeUTF("com.example.game:push");
            w.writeByte(1);
            w.writeByte(ShellProtocol.EVENT_DIED);
            w.writeInt(4242);
            w.writeUTF("com.example.game");
            w.flush();
            final java.io.ByteArrayOutputStream sink =
                    new java.io.ByteArrayOutputStream();
            com.cjd.gxgalaxy.EventClient client =
                    new com.cjd.gxgalaxy.EventClient(
                            new java.io.ByteArrayInputStream(raw.toByteArray()),
                            sink);
            com.cjd.gxgalaxy.EventClient.Event fg = client.readEvent();
            check(!fg.died && fg.pid == 4242 && fg.foreground
                    && "com.example.game:push".equals(fg.name),
                    "a foreground frame parses whole");
            com.cjd.gxgalaxy.EventClient.Event died = client.readEvent();
            check(died.died && died.pid == 4242
                    && "com.example.game".equals(died.name),
                    "a died frame parses whole");
            check(sink.size() == 1,
                    "opening the stream sent exactly the observe request");
            client.close();
        } catch (Exception e) {
            check(false, "event frames parse (" + e + ")");
        }
    }

    // ---------------------------------------------------------------
    // Wave 4 (v0.10)

    private static void testInputMap() {
        System.out.println("InputMap:");
        check(InputMap.clampAction(-1) == InputMap.ACTION_TAP_POINT
                        && InputMap.clampAction(99)
                                == InputMap.ACTION_TAP_POINT
                        && InputMap.clampAction(InputMap.ACTION_RAPID)
                                == InputMap.ACTION_RAPID,
                "actions clamp into the three real ones");
        check(InputMap.clampRapid(0) == 1
                        && InputMap.clampRapid(500)
                                == InputMap.MAX_RAPID_PER_SEC
                        && InputMap.MAX_RAPID_PER_SEC == 20,
                "rapid fire clamps to 1..20 taps a second");
        check(InputMap.rapidIntervalMs(10) == 100
                        && InputMap.rapidIntervalMs(20) == 50,
                "the rapid interval is 1000 / rate");
        check("Tap a point".equals(InputMap.actionName(0))
                        && "Play the macro".equals(
                                InputMap.actionName(InputMap.ACTION_MACRO))
                        && "Rapid fire".equals(
                                InputMap.actionName(InputMap.ACTION_RAPID)),
                "every action has its plain name for the editor");
        GameStore.Macro m = new GameStore.Macro();
        m.points.add(new GameStore.Point(10, 20, 0));
        m.points.add(new GameStore.Point(30, 40, 250));
        java.util.List<InputMap.Step> steps = InputMap.shellSteps(m);
        check(steps.size() == 2
                        && steps.get(0).delayMs == 0
                        && "input tap 10 20".equals(steps.get(0).command)
                        && steps.get(1).delayMs == 250
                        && "input tap 30 40".equals(steps.get(1).command),
                "a macro becomes timed input-tap steps");
        check(InputMap.shellSteps(null).isEmpty()
                        && InputMap.shellSteps(new GameStore.Macro()).isEmpty(),
                "no macro, no steps");
        check(InputMap.shellStepsDurationMs(steps) == 250
                        && InputMap.shellStepsRunnable(steps) == 2,
                "duration and runnable counts read the plan");
        GameStore.Macro looped = new GameStore.Macro();
        looped.points.add(new GameStore.Point(1, 2, 100));
        looped.loopCount = 3;
        looped.intervalMs = 500;
        check(InputMap.shellSteps(looped).size() == 3
                        && InputMap.shellStepsDurationMs(
                                InputMap.shellSteps(looped))
                                == 100 + 500 + 100 + 500 + 100,
                "loops repeat the points with the loop gap "
                        + "folded into each repeat's first step");
    }

    private static void testTriggersStore() {
        System.out.println("Triggers (store):");
        MapKv kv = new MapKv();
        java.util.List<GameStore.Trigger> list =
                new java.util.ArrayList<>();
        GameStore.Trigger a = new GameStore.Trigger();
        a.xPermille = 900;
        a.action = InputMap.ACTION_RAPID;
        a.rapidPerSec = 12;
        list.add(a);
        list.add(new GameStore.Trigger());
        GameStore.saveTriggers(kv, "com.example.game", list);
        java.util.List<GameStore.Trigger> back =
                GameStore.loadTriggers(kv, "com.example.game");
        check(back.size() == 2 && back.equals(list),
                "triggers round-trip through the store");
        java.util.List<GameStore.Trigger> many =
                new java.util.ArrayList<>();
        for (int i = 0; i < 9; i++) many.add(new GameStore.Trigger());
        check(GameStore.triggersFromJson(
                        GameStore.triggersToJson(many)).size()
                        == GameStore.MAX_TRIGGERS,
                "at most four triggers per game, however the "
                        + "stored list was written");
        java.util.List<GameStore.Trigger> dirty =
                GameStore.triggersFromJson("[{\"x\":-5,\"y\":5000,"
                        + "\"a\":9,\"r\":0}]");
        check(dirty.size() == 1 && dirty.get(0).xPermille == 0
                        && dirty.get(0).yPermille == 1000
                        && dirty.get(0).action
                                == InputMap.ACTION_TAP_POINT
                        && dirty.get(0).rapidPerSec == 1,
                "stored trigger values clamp on the way in");
        check(GameStore.loadTriggers(kv, "com.example.none").isEmpty()
                        && GameStore.triggersFromJson("junk").isEmpty()
                        && GameStore.triggersFromJson(null).isEmpty(),
                "missing or junk trigger data reads as none");
    }

    private static void testRecapCard() {
        System.out.println("RecapCard:");
        GameStore.Session bare = new GameStore.Session(
                "com.example.game", 1_000_000L, 1_000_000L + 42 * 60_000L,
                -1, -1, -1, -1, java.util.Collections.emptyList(),
                GameStore.FPS_SAMPLE_INTERVAL_MS, -1, -1, "");
        java.util.List<String> lines = RecapCard.lines(bare, 0);
        check(lines.size() == 1 && lines.get(0).contains("42 min"),
                "a bare session recaps to its duration alone — "
                        + "unmeasured figures are absent, never "
                        + "invented");
        GameStore.Session full = new GameStore.Session(
                "com.example.game", 1_000_000L, 1_000_000L + 65 * 60_000L,
                80, 55, 3, 1,
                java.util.Arrays.asList(60, 60, 30, 60, 60),
                GameStore.FPS_SAMPLE_INTERVAL_MS, 4.2, 41.5, "");
        java.util.List<String> fl = RecapCard.lines(full, 130 * 60_000L);
        String joined = String.join("\n", fl);
        check(joined.contains("1 h 5 min")
                        && joined.contains("Average 54.0 FPS")
                        && joined.contains("1% low 30 FPS")
                        && joined.contains("Stutters: 1")
                        && joined.contains("Peak battery temperature: 41.5 °C")
                        && joined.contains("Average power draw: about 4.2 W")
                        && joined.contains("Battery used: 25%")
                        && joined.contains("Force-stopped 3 apps")
                        && joined.contains("2 h 10 min"),
                "a measured session recaps every real figure");
        check(RecapCard.durationText(0).equals("0 min")
                        && RecapCard.durationText(59_000).equals("0 min")
                        && RecapCard.durationText(3_600_000).equals("1 h")
                        && RecapCard.durationText(3_660_000)
                                .equals("1 h 1 min"),
                "duration wording: minutes under an hour, "
                        + "hours and minutes above");
        check(RecapCard.shareText("com.example.game", bare, 0)
                        .startsWith("Gx Galaxy — com.example.game"),
                "the share text names the app and the game");
    }

    private static void testReminderSchedule() {
        System.out.println("ReminderSchedule:");
        check(ReminderSchedule.clampEveryMin(30) == 30
                        && ReminderSchedule.clampEveryMin(20) == 0
                        && ReminderSchedule.clampEveryMin(-5) == 0,
                "only the offered intervals survive; anything "
                        + "else reads as off");
        check(ReminderSchedule.nextOption(0) == 15
                        && ReminderSchedule.nextOption(15) == 30
                        && ReminderSchedule.nextOption(120) == 0,
                "tapping through the options walks the list "
                        + "and wraps to Off");
        long t0 = 1_000_000L;
        check(ReminderSchedule.dueCount(t0, 30, t0) == 0
                        && ReminderSchedule.dueCount(t0, 30,
                                t0 + 29 * 60_000L) == 0
                        && ReminderSchedule.dueCount(t0, 30,
                                t0 + 30 * 60_000L) == 1
                        && ReminderSchedule.dueCount(t0, 30,
                                t0 + 95 * 60_000L) == 3
                        && ReminderSchedule.dueCount(t0, 0,
                                t0 + 999 * 60_000L) == 0
                        && ReminderSchedule.dueCount(t0, 30, t0 - 5) == 0,
                "due counts land on the interval boundaries "
                        + "and never fire early, late-counted or "
                        + "backwards");
        check(ReminderSchedule.line(30, 3).contains("1 h 30 min")
                        && ReminderSchedule.line(45, 1).contains("45 min")
                        && ReminderSchedule.line(0, 1).isEmpty(),
                "the reminder line says how long the session "
                        + "has run, and stays empty when off");
        check(ReminderSchedule.optionName(0).equals("Off")
                        && ReminderSchedule.optionName(45)
                                .equals("Every 45 min"),
                "the picker wording matches the stored value");
    }

    /** A w×h frame of one gray level, as ARGB pixels. */
    private static int[] grayFrame(int w, int h, int v) {
        int argb = 0xFF000000 | (v << 16) | (v << 8) | v;
        int[] px = new int[w * h];
        java.util.Arrays.fill(px, argb);
        return px;
    }

    private static void testTemplateMatch() {
        System.out.println("TemplateMatch:");
        check(TemplateMatch.clampThreshold(10) == 85
                        && TemplateMatch.clampThreshold(500) == 85
                        && TemplateMatch.clampThreshold(70) == 70,
                "the threshold clamps into 60..98, garbage "
                        + "reads as the 85 default");
        int[] wh = new int[2];
        int[] small = TemplateMatch.downscale(
                grayFrame(384, 200, 40), 384, 200, wh);
        check(wh[0] == TemplateMatch.WORK_WIDTH && wh[1] == 100
                        && small.length == 192 * 100
                        && small[0] == grayFrame(1, 1, 40)[0],
                "frames downscale to the working width, "
                        + "aspect kept");
        int[] frame = grayFrame(TemplateMatch.WORK_WIDTH, 100, 40);
        int[] tpl = grayFrame(10, 10, 40);
        TemplateMatch.Hit same = TemplateMatch.bestMatch(
                frame, TemplateMatch.WORK_WIDTH, 100, tpl, 10, 10);
        check(same != null && same.scorePct == 100,
                "an identical patch scores a perfect 100");
        int[] dark = grayFrame(TemplateMatch.WORK_WIDTH, 100, 240);
        TemplateMatch.Hit diff = TemplateMatch.bestMatch(
                dark, TemplateMatch.WORK_WIDTH, 100, tpl, 10, 10);
        check(diff != null && diff.scorePct < 40,
                "a very different patch scores low");
        // A bright block at a known spot is found there.
        int[] scene = grayFrame(TemplateMatch.WORK_WIDTH, 60, 10);
        int bright = 0xFF000000 | (200 << 16) | (200 << 8) | 200;
        for (int y = 20; y < 30; y++) {
            for (int x = 100; x < 110; x++) {
                scene[y * TemplateMatch.WORK_WIDTH + x] = bright;
            }
        }
        int[] block = grayFrame(10, 10, 200);
        TemplateMatch.Hit found = TemplateMatch.bestMatch(
                scene, TemplateMatch.WORK_WIDTH, 60, block, 10, 10);
        int[] centre = TemplateMatch.hitCenterFull(
                found, 10, 10, TemplateMatch.WORK_WIDTH, 1920, 480);
        check(found != null && found.scorePct == 100
                        && found.x == 100 && found.y == 20
                        && centre != null && centre[0] == 1050
                        && centre[1] == 250,
                "the matcher finds the block where it sits and "
                        + "maps the hit back to full-screen pixels");
        check(TemplateMatch.bestMatch(null, 0, 0, null, 0, 0) == null
                        && TemplateMatch.bestMatch(
                                grayFrame(4, 4, 1), 4, 4, tpl, 10, 10)
                                == null,
                "missing or oversized templates match nothing");
        check(TemplateMatch.fires(new TemplateMatch.Hit(0, 0, 90), 85)
                        && !TemplateMatch.fires(
                                new TemplateMatch.Hit(0, 0, 80), 85)
                        && !TemplateMatch.fires(null, 85),
                "a hit fires only at or above the threshold");
        TemplateMatch.Watch w = new TemplateMatch.Watch();
        check(!w.checkDue(1_000) && w.checkDue(3_000)
                        && !w.checkDue(4_000) && w.checkDue(5_500),
                "the watch checks on its cadence, not faster");
        check(w.fireAllowed(10_000) && !w.fireAllowed(11_000)
                        && w.fireAllowed(14_000),
                "after a fire the trigger cools down, then "
                        + "may fire again");
    }

    private static void testAiChat() {
        System.out.println("AiChat:");
        check(AiChat.cleanEndpoint("notaurl") == null
                        && AiChat.cleanEndpoint(" ftp://x ") == null
                        && AiChat.cleanEndpoint(
                                "https://api.example.com/v1/chat")
                                .equals("https://api.example.com/v1/chat")
                        && AiChat.cleanEndpoint("http://192.168.1.5:1234/v1")
                                .startsWith("http://192.168.1.5")
                        && AiChat.cleanEndpoint("http://localhost:8080/v1")
                                != null,
                "endpoints: a real http(s) URL with a host "
                        + "passes (localhost included); anything "
                        + "else reads as no endpoint");
        check(AiChat.cleanModel("  ") == null
                        && AiChat.cleanModel("my-model").equals("my-model")
                        && AiChat.cleanModel("bad model!") == null
                        && !AiChat.keyUsable("short")
                        && AiChat.keyUsable("sk-1234567890"),
                "model and key hygiene");
        java.util.List<AiChat.Msg> convo = new java.util.ArrayList<>();
        convo.add(new AiChat.Msg("user", "say \"hi\""));
        String json = AiChat.requestJson("m", convo);
        check(json.contains("\\\"hi\\\"")
                        && json.contains("\"role\":\"user\"")
                        && json.contains("\"model\":\"m\""),
                "the request body escapes quotes and carries "
                        + "role, content and model");
        check("Hello!".equals(AiChat.replyOf(
                        "{\"choices\":[{\"message\":{\"role\":\"assistant\","
                                + "\"content\":\"Hello!\"}}]}"))
                        && AiChat.replyOf("{}") == null
                        && AiChat.replyOf(null) == null,
                "replies parse out of the standard shape; "
                        + "anything else reads as no reply");
        check("bad key".equals(AiChat.errorOf(
                        "{\"error\":{\"message\":\"bad key\"}}"))
                        && AiChat.errorOf("{}") == null,
                "provider error messages surface verbatim");
        java.util.List<AiChat.Msg> big = new java.util.ArrayList<>();
        for (int i = 0; i < 40; i++) {
            big.add(new AiChat.Msg("user", "m" + i));
        }
        check(AiChat.trimmed(big, 20).size() == 20
                        && AiChat.trimmed(big, 20).get(0).text.equals("m20"),
                "long conversations keep only the newest "
                        + "messages, in order");
    }

    private static void testSysctlData() {
        System.out.println("SysctlData:");
        boolean pathsOk = true;
        for (SysctlData.Key k : SysctlData.KEYS) {
            if (!k.path.equals("/proc/sys/"
                    + k.name.replace('.', '/'))) pathsOk = false;
            if (k.about.isEmpty()) pathsOk = false;
        }
        check(pathsOk && SysctlData.KEYS.length >= 8,
                "every listed key maps to its /proc/sys path "
                        + "and carries a plain description");
        check(SysctlData.keyFor("vm.swappiness") != null
                        && SysctlData.keyFor("vm.swappiness; rm -rf") == null
                        && SysctlData.keyFor("net.ipv4.ip_forward") == null,
                "only the table's keys resolve — a name outside "
                        + "it builds no read at all");
        check("60".equals(SysctlData.cleanValue(" 60\n"))
                        && "4096 87380".equals(
                                SysctlData.cleanValue("4096\t87380"))
                        && SysctlData.cleanValue(null).isEmpty()
                        && SysctlData.cleanValue("").isEmpty(),
                "values clean to trimmed, folded text; an "
                        + "unreadable value cleans to empty, "
                        + "never to a guess");
        java.util.Map<String, String> vals =
                new java.util.LinkedHashMap<>();
        vals.put("vm.swappiness", "60");
        vals.put("vm.dirty_ratio", null);
        String recipe = SysctlData.recipe(vals);
        boolean anyBareWrite = false;
        for (String line : recipe.split("\n")) {
            if (line.startsWith("sysctl -w")) anyBareWrite = true;
        }
        check(!anyBareWrite
                        && recipe.contains("# current value: 60")
                        && recipe.contains("# sysctl -w vm.swappiness=60")
                        && recipe.contains("(not read"),
                "the recipe comments EVERY write line out and "
                        + "shows unread values as unread");
    }

    private static void testAngleSettings() {
        System.out.println("AngleSettings:");
        check(AngleSettings.statusOf(null, null, "com.a")
                        == AngleSettings.ABSENT
                        && AngleSettings.statusOf("com.a,com.b",
                                "angle,native", "com.b")
                                == AngleSettings.NATIVE
                        && AngleSettings.statusOf("com.a",
                                "angle", "com.a")
                                == AngleSettings.ANGLE
                        && AngleSettings.statusOf("com.a",
                                "somethingelse", "com.a")
                                == AngleSettings.OTHER,
                "status reads the parallel lists honestly, "
                        + "including values we did not write");
        String[] set = AngleSettings.withChoice(null, null,
                "com.a", AngleSettings.VALUE_ANGLE);
        check("com.a".equals(set[0]) && "angle".equals(set[1]),
                "choosing for a fresh list writes the pair");
        String[] add = AngleSettings.withChoice(set[0], set[1],
                "com.b", AngleSettings.VALUE_NATIVE);
        check("com.a,com.b".equals(add[0])
                        && "angle,native".equals(add[1]),
                "a second game appends, lists stay parallel");
        String[] change = AngleSettings.withChoice(add[0], add[1],
                "com.a", AngleSettings.VALUE_NATIVE);
        check("com.b,com.a".equals(change[0])
                        && "native,native".equals(change[1]),
                "changing a choice re-writes that package's "
                        + "entry (it moves to the end) and never "
                        + "duplicates it");
        String[] clear = AngleSettings.withChoice(change[0],
                change[1], "com.a", null);
        check("com.b".equals(clear[0]) && "native".equals(clear[1]),
                "back to system default (a null choice) "
                        + "removes the entry cleanly");
        String[] cleared = AngleSettings.withChoice(clear[0],
                clear[1], "com.b", null);
        check(cleared[0].isEmpty() && cleared[1].isEmpty(),
                "removing the last entry empties both lists "
                        + "(the caller then deletes the settings)");
        check(AngleSettings.withChoice("com.a", "angle",
                        "not a package", AngleSettings.VALUE_ANGLE) == null
                        && AngleSettings.withChoice("com.a", "angle",
                                "com.a", "bogus") == null,
                "a bad package or value builds no new lists "
                        + "at all — the caller writes nothing");
    }

    private static void testLobbyWallpaper() {
        System.out.println("LobbyWallpaper:");
        check(LobbyWallpaper.kindFor("video/mp4", "x.bin")
                        == LobbyWallpaper.KIND_VIDEO
                        && LobbyWallpaper.kindFor("image/gif", "x")
                                == LobbyWallpaper.KIND_GIF
                        && LobbyWallpaper.kindFor(null, "clip.webm")
                                == LobbyWallpaper.KIND_VIDEO
                        && LobbyWallpaper.kindFor(null, "pic.gif")
                                == LobbyWallpaper.KIND_GIF
                        && LobbyWallpaper.kindFor("image/png", "p.png")
                                == LobbyWallpaper.KIND_NONE
                        && LobbyWallpaper.kindFor(null, null)
                                == LobbyWallpaper.KIND_NONE,
                "picked files classify by type, then by name; "
                        + "anything else is not a wallpaper");
        check(LobbyWallpaper.shouldAnimate(
                        LobbyWallpaper.KIND_VIDEO, false)
                        && !LobbyWallpaper.shouldAnimate(
                                LobbyWallpaper.KIND_VIDEO, true)
                        && !LobbyWallpaper.shouldAnimate(
                                LobbyWallpaper.KIND_NONE, false),
                "battery saver rests the wallpaper as a still "
                        + "frame; nothing set never animates");
    }

    private static void testProfileV10() {
        System.out.println("Profile (Wave 4 fields):");
        MapKv kv = new MapKv();
        GameStore.Profile p = new GameStore.Profile();
        p.reminderEveryMin = 45;
        p.triggersOn = true;
        p.aiTriggerOn = true;
        p.aiThreshold = 92;
        p.aiAction = 1;
        p.aiTemplate = "/data/ai_templates/com.example.game.png";
        GameStore.saveProfile(kv, "com.example.game", p);
        GameStore.Profile back =
                GameStore.loadProfile(kv, "com.example.game");
        check(back.equals(p) && back.hashCode() == p.hashCode(),
                "the Wave 4 fields round-trip with the profile");
        GameStore.Profile clamped = GameStore.profileFromJson(
                "{\"reminderMin\":33,\"aiThreshold\":500,"
                        + "\"aiAction\":9}");
        check(clamped.reminderEveryMin == 0
                        && clamped.aiThreshold == 85
                        && clamped.aiAction == 0,
                "stored Wave 4 values clamp on load: reminder "
                        + "to the offered intervals, threshold "
                        + "and action into range");
        check(new GameStore.Profile().reminderEveryMin == 0
                        && !new GameStore.Profile().aiTriggerOn,
                "defaults: reminders and the AI Trigger start "
                        + "off — automation is opt-in per game");
    }

    // ---------------------------------------------------------------
    // v0.11 — the presentation wave

    private static void testWizardFlow() {
        System.out.println("WizardFlow:");
        check(WizardFlow.COUNT == 9
                        && WizardFlow.WELCOME == 0
                        && WizardFlow.DONE == 8,
                "nine steps, welcome first, all-set last");
        check(WizardFlow.clamp(-3) == 0
                        && WizardFlow.clamp(99) == 0
                        && WizardFlow.clamp(4) == 4,
                "steps clamp: valid values pass, garbage falls "
                        + "back to Welcome");
        check(WizardFlow.next(3) == 4 && WizardFlow.next(8) == 8
                        && WizardFlow.prev(3) == 2
                        && WizardFlow.prev(0) == 0,
                "next/prev walk one step and stop at the ends");
        check(WizardFlow.isFirst(0) && !WizardFlow.isFirst(1)
                        && WizardFlow.isLast(8)
                        && !WizardFlow.isLast(7),
                "first/last answers");
        check(WizardFlow.progressText(0).equals("Step 1 of 9")
                        && WizardFlow.progressText(8).equals("Step 9 of 9"),
                "progress text");
        check(Math.abs(WizardFlow.progressFraction(0) - 1f / 9f) < 0.001f
                        && WizardFlow.progressFraction(8) == 1f,
                "progress fraction fills across the steps");
        check(WizardFlow.forwardLabel(0).equals("Next")
                        && WizardFlow.forwardLabel(4).equals("Next")
                        && WizardFlow.forwardLabel(8).equals("Start playing"),
                "the forward button says Next, then Start playing "
                        + "on the last step");
        boolean copyOk = true;
        for (int i = 0; i < WizardFlow.COUNT; i++) {
            if (WizardFlow.title(i).isEmpty()
                    || WizardFlow.subtitle(i).isEmpty()) copyOk = false;
        }
        check(copyOk, "every step carries a title and a subtitle");
    }

    private static void testScreenModes() {
        System.out.println("ScreenModes:");
        check(ScreenModes.COUNT == 2
                        && ScreenModes.CONSOLE == 0
                        && ScreenModes.COMPACT == 1,
                "two modes, Console the default");
        check(ScreenModes.clamp(-1) == 0 && ScreenModes.clamp(7) == 0
                        && ScreenModes.clamp(1) == 1
                        && ScreenModes.name(0).equals("Console")
                        && ScreenModes.name(1).equals("Compact")
                        && ScreenModes.name(9).equals("Console"),
                "modes clamp to the Console default and name");
        check(ScreenModes.description(0).length() > 20
                        && ScreenModes.description(1).length() > 20,
                "both modes explain themselves");
    }

    private static void testLaunchSteps() {
        System.out.println("LaunchSteps:");
        List<LaunchSteps.Step> full = LaunchSteps.build(
                "Performance", "Maps preloaded", 4, 1, true, 120, true);
        boolean hasForce = false, hasDnd = false, hasRefresh = false;
        for (LaunchSteps.Step s : full) {
            if (s.detail.contains("4 apps closed")) hasForce = true;
            if (s.detail.contains("Do Not Disturb")) hasDnd = true;
            if (s.detail.contains("120 Hz")) hasRefresh = true;
        }
        check(full.size() == 5 && hasForce && hasDnd && hasRefresh,
                "a full run tells every line that ran: mode, "
                        + "preload, the helper clean-up with its "
                        + "real count, focus, refresh");
        List<LaunchSteps.Step> quieted = LaunchSteps.build(
                "Balance", null, 0, 2, false, 0, false);
        check(quieted.size() == 2
                        && quieted.get(1).detail.contains(
                                "2 stop requests sent"),
                "without a helper, the script says stop requests "
                        + "were sent — never force-stops that did "
                        + "not happen");
        List<LaunchSteps.Step> bare = LaunchSteps.build(
                "Balance", null, 0, 0, false, 0, false);
        check(bare.size() == 2
                        && bare.get(1).title.contains("already clear"),
                "an empty clean-up says so instead of inventing "
                        + "a count");
        check(LaunchSteps.resultLine(620L * 1024 * 1024)
                        .contains("620 MB"),
                "the result line reports the measured memory");
        check(LaunchSteps.resultLine(0).contains("already clear"),
                "zero measured reports honestly too");
        check(LaunchSteps.percent(0, 5) == 0
                        && LaunchSteps.percent(5, 5) == 100
                        && LaunchSteps.percent(9, 5) == 100
                        && LaunchSteps.percent(1, 0) == 100,
                "the percentage clamps; an empty script is done");
        check(LaunchSteps.formatBytes(0).equals("0 B")
                        && LaunchSteps.formatBytes(1536).equals("1.5 KB")
                        && LaunchSteps.formatBytes(5L * 1024 * 1024)
                                .equals("5.0 MB"),
                "byte figures format the console way");
    }

    private static GameStore.Session sessionAt(long startMs, long durMs) {
        return sessionAt("com.example.game", startMs, durMs);
    }

    private static GameStore.Session sessionAt(String pkg,
                                               long startMs, long durMs) {
        return new GameStore.Session(pkg, startMs, startMs + durMs,
                -1, -1);
    }

    private static void testAchievements() {
        System.out.println("Achievements:");
        // A fixed UTC noon: 2026-12-06 12:00 UTC.
        long noon = 1_796_558_400_000L;
        List<GameStore.Session> list = new ArrayList<>();
        list.add(sessionAt(noon, 30L * 60_000L));
        list.add(sessionAt(noon + 86_400_000L, 10L * 60_000L));
        Achievements.Stats st = Achievements.statsFrom(list, 0);
        check(st.sessions == 2 && st.daysPlayed == 2
                        && st.totalMs == 40L * 60_000L
                        && st.longestMs == 30L * 60_000L
                        && st.games == 1 && st.nightSessions == 0,
                "stats fold sessions: counts, days, totals, "
                        + "longest, games");
        List<GameStore.Session> night = new ArrayList<>();
        night.add(sessionAt(noon + 11L * 3_600_000L, 5L * 60_000L));
        check(Achievements.statsFrom(night, 0).nightSessions == 1,
                "a 23:00 start counts as a night session");
        Map<String, Integer> tiers = Achievements.evaluate(st);
        check(tiers.get("sessions") == Achievements.TIER_BRONZE,
                "two sessions earn the Sessions Bronze");
        check(tiers.get("collector") == Achievements.TIER_NONE,
                "one game earns no Collector frame yet");
        List<GameStore.Session> big = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            big.add(sessionAt("com.example.g" + i,
                    noon + i * 1_800_000L, 260L * 60_000L));
        }
        Achievements.Stats bigStats = Achievements.statsFrom(big, 0);
        Map<String, Integer> bigTiers = Achievements.evaluate(bigStats);
        check(bigTiers.get("sessions") == Achievements.TIER_SILVER
                        && bigTiers.get("collector")
                                == Achievements.TIER_GOLD
                        && bigTiers.get("marathon")
                                == Achievements.TIER_GOLD
                        && bigTiers.get("playtime")
                                == Achievements.TIER_GOLD,
                "a heavy history tiers up across the set");
        Map<String, Integer> before = new HashMap<>();
        before.put("sessions", 1);
        Set<String> freshIds = new HashSet<>();
        for (Achievements.Unlock u
                : Achievements.newlyUnlocked(before, bigTiers)) {
            freshIds.add(u.def.id);
        }
        check(freshIds.contains("sessions")
                        && freshIds.contains("collector")
                        && !freshIds.contains("nightowl"),
                "newly-unlocked reports rises only, never "
                        + "downgrades or untouched rows");
        check(Achievements.nextThreshold(Achievements.SESSIONS, 0) == 1
                        && Achievements.nextThreshold(
                                Achievements.SESSIONS, 1) == 10
                        && Achievements.nextThreshold(
                                Achievements.SESSIONS, 3) == -1,
                "next thresholds walk the frames; Gold has none");
        check(Achievements.tierName(3).equals("Gold")
                        && Achievements.tierColor(3) != 0
                        && Achievements.ALL.length == 6,
                "tier naming, colour and the six-row set");
        String greet = CompanionLines.greeting("Carl", 0);
        check(greet.contains("Carl"),
                "the companion greets the player by name");
        String anon = CompanionLines.greeting("  ", 0);
        check(!anon.isEmpty() && !anon.contains("null")
                        && !anon.contains("{name}"),
                "a blank name falls back to a plain session line, "
                        + "never a greeting with a hole in it");
    }

    private static void testV15() {
        System.out.println("v0.15 appearance / what's new / FPS / profile:");
        check(Appearance.clamp(-1) == Appearance.DARK
                && Appearance.clamp(99) == Appearance.DARK
                && Appearance.name(Appearance.SYSTEM).equals("System"),
                "appearance clamps to Dark, names resolve");
        check(!Appearance.isLight(Appearance.DARK, false)
                && Appearance.isLight(Appearance.LIGHT, true)
                && Appearance.isLight(Appearance.SYSTEM, false)
                && !Appearance.isLight(Appearance.SYSTEM, true),
                "Light/Dark/System resolve against the phone's night mode");
        check(WhatsNew.shouldShow(0, 19, true)
                && WhatsNew.shouldShow(18, 19, true)
                && !WhatsNew.shouldShow(19, 19, true)
                && !WhatsNew.shouldShow(0, 19, false),
                "what's new shows once after an update, never fresh");
        check(WhatsNew.body().contains("Works offline")
                && WhatsNew.body().contains("scrolled properly")
                && WhatsNew.body().contains("close mark")
                && WhatsNew.ITEMS.length >= 4,
                "what's new carries the offline-first line");
        FrameMeter m = new FrameMeter();
        long t0 = 1_000_000_000L;
        for (int i = 0; i <= 60; i++) {
            m.addFrame(t0 + i * 16_666_667L);
        }
        int fps = m.fps(t0 + 60 * 16_666_667L);
        check(fps >= 58 && fps <= 62,
                "60 Hz frame times measure ~60 fps (" + fps + ")");
        check(m.fps(t0 + 5_000_000_000L) == -1,
                "a stale meter says nothing, not a frozen number");
        FrameMeter sparse = new FrameMeter();
        sparse.addFrame(t0);
        sparse.addFrame(t0 + 16_000_000L);
        check(sparse.fps(t0 + 16_000_000L) == -1,
                "too few frames reads as no data");
        check(FrameMeter.label(90, 120, 120f)
                        .contains("Game FPS 90")
                && FrameMeter.label(-1, 120, 120f)
                        .contains("not game FPS")
                && FrameMeter.label(-1, -1, 60f)
                        .contains("not game FPS")
                && FrameMeter.label(-1, -1, 0f)
                        .contains("Shizuku"),
                "FPS label never dresses display cadence as game FPS");
        GameStore.Profile fresh = new GameStore.Profile();
        check(fresh.boostOnLaunch && fresh.overlayOnLaunch
                && !fresh.fpsOverlayOn,
                "v0.15 profile defaults keep old behaviour");
        GameStore.Profile old = GameStore.profileFromJson(
                "{\"perfMode\":2}");
        check(old.boostOnLaunch && old.overlayOnLaunch
                && !old.fpsOverlayOn,
                "an older profile loads with v0.15 defaults");
        GameStore.Profile p = new GameStore.Profile();
        p.boostOnLaunch = false;
        p.overlayOnLaunch = false;
        p.fpsOverlayOn = true;
        GameStore.Profile back = GameStore.profileFromJson(
                GameStore.profileToJson(p));
        check(back.equals(p)
                && !back.boostOnLaunch && !back.overlayOnLaunch
                && back.fpsOverlayOn,
                "per-game boost/bar/FPS switches round-trip");
        MapKv kv = new MapKv();
        GameStore.saveProfile(kv, "com.example.a", p);
        check(!GameStore.loadProfile(kv, "com.example.a")
                        .boostOnLaunch
                && GameStore.loadProfile(kv, "com.example.b")
                        .boostOnLaunch,
                "profile switches persist per package");
    }

    private static void testCareerStats() {
        System.out.println("CareerStats:");
        long noon = 1_796_558_400_000L;
        List<GameStore.Session> list = new ArrayList<>();
        list.add(sessionAt(noon, 60L * 60_000L));            // today
        list.add(sessionAt(noon - 86_400_000L, 30L * 60_000L)); // yesterday
        list.add(sessionAt(noon - 8L * 86_400_000L, 90L * 60_000L)); // outside
        long[] days = CareerStats.last7Days(list, noon + 3_600_000L, 0);
        check(days.length == 7 && days[6] == 60L * 60_000L
                        && days[5] == 30L * 60_000L
                        && days[0] == 0,
                "the week chart buckets the last seven days, "
                        + "oldest first, today last");
        check(CareerStats.totalAll(list) == 180L * 60_000L,
                "the all-time total counts everything");
        list.add(sessionAt("com.example.other", noon, 120L * 60_000L));
        List<CareerStats.GameTotal> totals =
                CareerStats.perGameTotals(list);
        check(totals.size() == 2
                        && totals.get(0).pkg.equals("com.example.game")
                        && totals.get(0).totalMs == 180L * 60_000L
                        && totals.get(0).sessions == 3,
                "per-game totals sort biggest first with counts");
        check(CareerStats.shortFigure(0).equals("—")
                        && CareerStats.shortFigure(45L * 60_000L)
                                .equals("45m")
                        && CareerStats.shortFigure(90L * 60_000L)
                                .equals("1.5h")
                        && CareerStats.shortFigure(7_200_000L)
                                .equals("2.0h"),
                "chart figures stay short");
    }
    private static void testStartGuide() {
        System.out.println("StartGuide (v0.16):");
        check(StartGuide.gamesEmptyAction(true, false) == StartGuide.ADD_GAME,
                "empty library offers Add a game");
        check(StartGuide.gamesEmptyAction(false, true) == StartGuide.CLEAR_SEARCH,
                "search with no match offers Clear search");
        check(StartGuide.gamesEmptyLabel(StartGuide.ADD_GAME).equals("Add a game")
                && StartGuide.HELP_TEXT.contains("No root")
                && StartGuide.HELP_TEXT.contains("in development")
                && StartGuide.HELP_TEXT.contains("Works offline"),
                "guide plain, in-development and offline honest");
    }
    private static void testBackNav() {
        System.out.println("BackNav (v0.18):");
        check(!BackNav.isExitPress(10000, 0),
                "first root Back never exits");
        check(BackNav.isExitPress(10000, 9000)
                && BackNav.isExitPress(10000, 8000),
                "second root Back inside the window exits");
        check(!BackNav.isExitPress(10001, 8000)
                && !BackNav.isExitPress(9000, 10000),
                "stale or future arm never exits");
        check(BackNav.EXIT_HINT.equals("Press Back again to exit")
                && BackNav.EXIT_WINDOW_MS == 2000L,
                "family hint wording and window");
    }


    private static void testReportLogic() {
        System.out.println("ReportLogic (report a problem):");
        check(ReportLogic.SUPPORT_EMAIL.equals(
                "carljustinedagohoy@gmail.com"),
                "reports addressed to the developer");
        check(!ReportLogic.readyToSend("")
                && !ReportLogic.readyToSend("  ")
                && ReportLogic.readyToSend("It froze"),
                "description required before sending");
        check(ReportLogic.subject("Gx Galaxy", "1.2", 0, "",
                "It froze\nmore").equals(
                "[Gx Galaxy v1.2] Bug report: It froze"),
                "subject falls back to first line");
        String body = ReportLogic.body("Gx Galaxy", 1, "Dark mode",
                "Please add it", "", "", false,
                "App: Gx Galaxy 1.2 (3)");
        check(body.contains("Suggestion for Gx Galaxy")
                && body.contains("What happened")
                && !body.contains("Steps to reproduce")
                && !body.contains("Screenshot:")
                && !body.contains("Reply to")
                && body.contains("App: Gx Galaxy 1.2 (3)"),
                "optional parts omitted when not given");
        String full = ReportLogic.body("Gx Galaxy", 0, "", "Broke",
                "1. Tap", "me@example.com", true, "Phone: X");
        check(full.contains("Steps to reproduce")
                && full.contains("Screenshot: attached")
                && full.contains("me@example.com"),
                "optional parts included when given");
    }
}

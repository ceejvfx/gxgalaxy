package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Per-game profiles, macros and session records for Gx
 * Galaxy, kept over a plain string key/value store.
 *
 * The Android side backs Kv with SharedPreferences; the logic
 * here is pure (no Android classes) so the desktop proof can
 * round-trip everything through an in-memory map.
 *
 * Values are JSON, written and read by the small hand-rolled
 * encoder / parser at the bottom of this file — no external
 * JSON dependency, so the APK stays lightweight. Unknown keys
 * in stored JSON are ignored and missing keys fall back to
 * the defaults, so a profile written by an older build still
 * loads after new fields are added.
 *
 * Session day rule: a session counts toward the day it
 * STARTED in, at its full duration — a session that runs past
 * midnight is not split at the boundary. totalPlaytimeToday
 * follows that rule.
 */
public final class GameStore {

    /** The string store this logic persists through. */
    public interface Kv {
        String get(String k);
        void put(String k, String v);
    }

    private GameStore() {
    }

    // ---------------------------------------------------------------
    // Profiles
    // ---------------------------------------------------------------

    public static final class Profile {
        public boolean crosshairOn = false;
        public int crosshairStyle = 0;
        /** ARGB colour of the crosshair. */
        public int crosshairColor = 0xFF00E5FF;
        public int crosshairSize = 24;
        public int crosshairOffsetX = 0;
        public int crosshairOffsetY = 0;
        /** The FPS / ping / temp chips overlay. */
        public boolean chipsOn = false;
        /** Legacy field: the Do Not Disturb switch before it was
         *  folded into Game Focus. Kept in sync with gameFocus on
         *  save so an older build reading this profile sees the
         *  same truth; on load, a profile with no gameFocus key
         *  takes its gameFocus value from here (migration). */
        public boolean dndOn = false;
        /** Game Focus: on session start, turn on Do Not Disturb
         *  and hold notifications; on session end, restore the
         *  previous DND state exactly. */
        public boolean gameFocus = false;
        public boolean keepAwake = false;
        /** -1 = follow the system; otherwise 0..255. */
        public int brightnessMode = -1;
        /** 0 = Battery saving, 1 = Balance, 2 = Performance.
         *  The int values are unchanged from v0.1/v0.2 (where
         *  they were named Save power / Balance / Beast) — only
         *  the names changed, so stored profiles carry over. */
        public int perfMode = 1;
        public boolean eyeCare = false;
        public boolean mistouch = false;
        /** 0 = no daily limit. */
        public int dailyLimitMinutes = 0;
        /** Packages allowed to float over this game. */
        public List<String> floatingAppsAllowed = new ArrayList<>();
        /** Ping warning threshold in ms (v0.4): when the
         *  rolling ping stays at or above this for ~5 s the
         *  overlay shows one "Connection unstable" pill.
         *  0 = the warning is off for this game. */
        public int pingWarnMs = 100;
        /** Screen filter (v0.4): a ScreenFilters mode. */
        public int filterMode = 0;
        /** Screen filter intensity, percent (10..80). */
        public int filterIntensity = 40;
        /** Ability range circles (v0.4): always three slots. */
        public List<RangeCircle> rangeCircles = defaultRangeCircles();
        /** Wi-Fi lock (v0.7): hold a Wi-Fi lock for the whole
         *  session so the radio never dozes mid-match. */
        public boolean wifiLock = false;
        /** Recording resolution cap (v0.7): 0 = the display's
         *  native size, 1 = cap at 1080p, 2 = cap at 720p. */
        public int recRes = 0;
        /** Recording frame rate (v0.7), 15..120. */
        public int recFps = 30;
        /** Recording bit rate in Mbps (v0.7), 1..80. */
        public int recBitrateMbps = 8;
        /** Custom cover art for this game in the Lobby
         *  (v0.7): a file path, "" = the game's own art. */
        public String coverPath = "";
        /** Mini companion (v0.8): the active character's mini
         *  form rides along on screen during this game's
         *  sessions, with short event lines. Needs the global
         *  companion switch in Settings too — both must be on. */
        public boolean companionOn = true;
        /** Barrage bubbles (v0.8): the companion's event lines
         *  also drift across the top of the screen as floating
         *  bubbles. Off by default — it is the busier surface. */
        public boolean barrageOn = false;
        /** Hunt Mode preset (v0.9): a HuntMode index — the
         *  shell-tier colour lens applied to the whole
         *  display for the session, reset at its end. */
        public int huntPreset = 0;
        /** Thermal Advance (v0.9): staged heat responses for
         *  this game (warn, suggest, and the critical
         *  auto-drop to Balance). In Max+ the critical
         *  cut-off is armed regardless of this switch. */
        public boolean thermalOn = false;
        /** Preload (v0.9): before this game launches, the
         *  helper pre-compiles its code (dexopt
         *  speed-profile) and warms its APK in the page
         *  cache; the boost dialog reports what was done. */
        public boolean preloadOn = false;
        /** Screen Preset (v0.9): a named bundle of this
         *  game's display picks. "Save" snapshots the current
         *  refresh / DPI / Hunt / filter picks into the
         *  fields below; "Apply" writes them back through
         *  the same keys and fields the individual pickers
         *  use, so the session-start appliers never change. */
        public boolean presetSet = false;
        public String presetName = "";
        public int presetHz = 0;
        public int presetDpi = 0;
        public int presetHunt = 0;
        public int presetFilterMode = 0;
        public int presetFilterIntensity = 40;
        /** Session time reminders (Wave 4): minutes between
         *  "you've been playing for…" reminders during this
         *  game's sessions; 0 = off. One of
         *  ReminderSchedule.OPTIONS_MIN — anything else
         *  reads back as off. Reminders never block a
         *  launch; the daily limit above is the blocker. */
        public int reminderEveryMin = 0;
        /** Input mapping (Wave 4): this game's on-screen
         *  trigger buttons (the Trigger list stored beside
         *  the macro) ride along during sessions. The macro
         *  warning gate covers them — they are automation. */
        public boolean triggersOn = false;
        /** AI Trigger (Wave 4): watch the screen for this
         *  game's template picture and fire its action when
         *  it appears. Also behind the macro warning gate. */
        public boolean aiTriggerOn = false;
        /** AI Trigger match threshold, percent (60..98):
         *  how close a frame region must be to the template
         *  before the trigger fires. */
        public int aiThreshold = 85;
        /** AI Trigger action: 0 = tap where the template was
         *  found, 1 = play this game's macro. */
        public int aiAction = 0;
        /** The AI Trigger's template picture: a PNG in the
         *  app's private files, cropped from the screen by
         *  the capture flow. "" = no template yet. */
        public String aiTemplate = "";
        /** Boost on launch (v0.15): Boost & Play runs the
         *  boost for this game. Off = launch straight away,
         *  profile still applied. Default on (the old
         *  behaviour for every existing profile). */
        public boolean boostOnLaunch = true;
        /** Game bar on launch (v0.15): the overlay comes up
         *  with this game. Off = no bar, no chips, no
         *  crosshair until it is turned back on here.
         *  Default on (the old behaviour). */
        public boolean overlayOnLaunch = true;
        /** FPS overlay (v0.15): a small frame-rate pill over
         *  this game. True game FPS only with the shell
         *  helper; without it the pill shows the measured
         *  display cadence, labelled as not game FPS. */
        public boolean fpsOverlayOn = false;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Profile)) return false;
            Profile p = (Profile) o;
            return crosshairOn == p.crosshairOn
                    && crosshairStyle == p.crosshairStyle
                    && crosshairColor == p.crosshairColor
                    && crosshairSize == p.crosshairSize
                    && crosshairOffsetX == p.crosshairOffsetX
                    && crosshairOffsetY == p.crosshairOffsetY
                    && chipsOn == p.chipsOn
                    && dndOn == p.dndOn
                    && gameFocus == p.gameFocus
                    && keepAwake == p.keepAwake
                    && brightnessMode == p.brightnessMode
                    && perfMode == p.perfMode
                    && eyeCare == p.eyeCare
                    && mistouch == p.mistouch
                    && dailyLimitMinutes == p.dailyLimitMinutes
                    && floatingAppsAllowed.equals(p.floatingAppsAllowed)
                    && pingWarnMs == p.pingWarnMs
                    && filterMode == p.filterMode
                    && filterIntensity == p.filterIntensity
                    && rangeCircles.equals(p.rangeCircles)
                    && wifiLock == p.wifiLock
                    && recRes == p.recRes
                    && recFps == p.recFps
                    && recBitrateMbps == p.recBitrateMbps
                    && coverPath.equals(p.coverPath)
                    && companionOn == p.companionOn
                    && barrageOn == p.barrageOn
                    && huntPreset == p.huntPreset
                    && thermalOn == p.thermalOn
                    && preloadOn == p.preloadOn
                    && presetSet == p.presetSet
                    && presetName.equals(p.presetName)
                    && presetHz == p.presetHz
                    && presetDpi == p.presetDpi
                    && presetHunt == p.presetHunt
                    && presetFilterMode == p.presetFilterMode
                    && presetFilterIntensity == p.presetFilterIntensity
                    && reminderEveryMin == p.reminderEveryMin
                    && triggersOn == p.triggersOn
                    && aiTriggerOn == p.aiTriggerOn
                    && aiThreshold == p.aiThreshold
                    && aiAction == p.aiAction
                    && aiTemplate.equals(p.aiTemplate)
                    && boostOnLaunch == p.boostOnLaunch
                    && overlayOnLaunch == p.overlayOnLaunch
                    && fpsOverlayOn == p.fpsOverlayOn;
        }

        @Override
        public int hashCode() {
            return Objects.hash(crosshairOn, crosshairStyle, crosshairColor,
                    crosshairSize, crosshairOffsetX, crosshairOffsetY, chipsOn,
                    dndOn, gameFocus, keepAwake, brightnessMode, perfMode,
                    eyeCare, mistouch, dailyLimitMinutes, floatingAppsAllowed,
                    pingWarnMs, filterMode, filterIntensity, rangeCircles,
                    wifiLock, recRes, recFps, recBitrateMbps, coverPath,
                    companionOn, barrageOn, huntPreset, thermalOn, preloadOn,
                    presetSet, presetName, presetHz, presetDpi, presetHunt,
                    presetFilterMode, presetFilterIntensity,
                    reminderEveryMin, triggersOn, aiTriggerOn, aiThreshold,
                    aiAction, aiTemplate, boostOnLaunch, overlayOnLaunch,
                    fpsOverlayOn);
        }
    }

    /** Palette the range circles share with the crosshair. */
    public static final int[] RANGE_COLORS = {
            0xFF22D3EE, 0xFF8B5CF6, 0xFF34D399,
            0xFFF87171, 0xFFFFFFFF, 0xFFFFD60A};

    /**
     * One ability range circle (v0.4): a drawn ring the
     * player places around their character to judge skill
     * range. Position is stored as permille of the screen
     * (0..1000 per axis, the circle's centre) so it survives
     * rotation and resolution changes; the radius is in dp.
     */
    public static final class RangeCircle {
        public boolean on;
        public int radiusDp = 120;
        public int xPermille = 500;
        public int yPermille = 500;
        public int color = RANGE_COLORS[0];

        public RangeCircle() {
        }

        public RangeCircle(boolean on, int radiusDp, int xPermille,
                           int yPermille, int color) {
            this.on = on;
            this.radiusDp = radiusDp;
            this.xPermille = xPermille;
            this.yPermille = yPermille;
            this.color = color;
        }

        RangeCircle copy() {
            return new RangeCircle(on, radiusDp, xPermille, yPermille, color);
        }

        public int clampedRadius() {
            if (radiusDp < 40) return 40;
            if (radiusDp > 300) return 300;
            return radiusDp;
        }

        public int clampedX() {
            if (xPermille < 0) return 0;
            if (xPermille > 1000) return 1000;
            return xPermille;
        }

        public int clampedY() {
            if (yPermille < 0) return 0;
            if (yPermille > 1000) return 1000;
            return yPermille;
        }

        @Override
        public boolean equals(Object o) {
            if (!(o instanceof RangeCircle)) return false;
            RangeCircle c = (RangeCircle) o;
            return on == c.on && radiusDp == c.radiusDp
                    && xPermille == c.xPermille && yPermille == c.yPermille
                    && color == c.color;
        }

        @Override
        public int hashCode() {
            return Objects.hash(on, radiusDp, xPermille, yPermille, color);
        }
    }

    /** The three default circles: all off, centred, growing
     *  radii in the family colours. */
    public static List<RangeCircle> defaultRangeCircles() {
        List<RangeCircle> out = new ArrayList<>();
        out.add(new RangeCircle(false, 120, 500, 500, RANGE_COLORS[0]));
        out.add(new RangeCircle(false, 180, 500, 500, RANGE_COLORS[1]));
        out.add(new RangeCircle(false, 240, 500, 500, RANGE_COLORS[2]));
        return out;
    }

    // ---------------------------------------------------------------
    // Performance modes
    //
    // The stored values are ints and have not changed since
    // v0.1: 0 / 1 / 2. v0.3 renames them — 0 was "Save power",
    // 2 was "Beast mode" / "Beast" — so a stored profile needs
    // no value migration, only the names below. The legacy-name
    // mapping exists for anything that stored a NAME (older
    // notes, exported text) and for the desktop proof.
    // ---------------------------------------------------------------

    public static final int PERF_BATTERY_SAVING = 0;
    public static final int PERF_BALANCE = 1;
    public static final int PERF_PERFORMANCE = 2;
    /** Wave 3: the fourth tier, above Performance — governor
     *  to performance (Root), the fastest cadence, refresh
     *  forced to the panel's best, keep-awake, Hunt allowed,
     *  and the Thermal Advance critical cut-off ALWAYS
     *  armed (it cannot be switched off in this mode). The
     *  stored values 0..2 keep their v0.1 meanings; 3 is
     *  simply appended, so old profiles carry over. */
    public static final int PERF_MAXPLUS = 3;

    /** Any stored value outside 0..3 becomes Balance. */
    public static int normalizePerfMode(int mode) {
        return mode < 0 || mode > 3 ? PERF_BALANCE : mode;
    }

    /** The full display name of a mode. */
    public static String perfModeName(int mode) {
        switch (normalizePerfMode(mode)) {
            case PERF_BATTERY_SAVING: return "Battery saving";
            case PERF_PERFORMANCE: return "Performance";
            case PERF_MAXPLUS: return "Max+";
            default: return "Balance";
        }
    }

    /** The short tag for tight spaces. (Until v0.8
     *  Performance's tag was "Max"; Max+ took the name, so
     *  Performance is "Perf" now.) */
    public static String perfModeShortTag(int mode) {
        switch (normalizePerfMode(mode)) {
            case PERF_BATTERY_SAVING: return "Battery";
            case PERF_PERFORMANCE: return "Perf";
            case PERF_MAXPLUS: return "Max+";
            default: return "Balance";
        }
    }

    /**
     * Maps a mode NAME — current or legacy — back to its value.
     * "Save power" → Battery saving; "Beast mode" and "Beast"
     * → Performance; "Max" stays Performance (that is what
     * the name meant before v0.9) while "Max+" is the new
     * tier; the new names map to themselves. Unknown or null
     * names fall back to Balance.
     */
    public static int perfModeFromLegacyName(String name) {
        if (name == null) return PERF_BALANCE;
        String n = name.trim().toLowerCase(java.util.Locale.US);
        if (n.equals("save power") || n.equals("battery saving")
                || n.equals("battery")) {
            return PERF_BATTERY_SAVING;
        }
        if (n.equals("max+") || n.equals("maxplus")
                || n.equals("max plus")) {
            return PERF_MAXPLUS;
        }
        if (n.equals("beast mode") || n.equals("beast")
                || n.equals("performance") || n.equals("max")) {
            return PERF_PERFORMANCE;
        }
        return PERF_BALANCE;
    }

    /** How often the overlay pings while a game is in front.
     *  Battery saving is the slowest, Max+ the fastest. */
    public static long pingIntervalMs(int mode) {
        switch (normalizePerfMode(mode)) {
            case PERF_BATTERY_SAVING: return 6000;
            case PERF_PERFORMANCE: return 1500;
            case PERF_MAXPLUS: return 1000;
            default: return 3000;
        }
    }

    /** How often the status chips text refreshes. Same ladder
     *  as the ping cadence: saving slowest, Max+ fastest. */
    public static long chipsRefreshMs(int mode) {
        switch (normalizePerfMode(mode)) {
            case PERF_BATTERY_SAVING: return 10000;
            case PERF_PERFORMANCE: return 2000;
            case PERF_MAXPLUS: return 1500;
            default: return 5000;
        }
    }

    private static String profileKey(String pkg) {
        return "profile:" + pkg;
    }

    /** The stored profile for a game, or a default profile
     *  when none was saved (or the stored value is unreadable). */
    public static Profile loadProfile(Kv kv, String pkg) {
        return profileFromJson(kv == null ? null : kv.get(profileKey(pkg)));
    }

    public static void saveProfile(Kv kv, String pkg, Profile profile) {
        if (kv == null || pkg == null || profile == null) return;
        kv.put(profileKey(pkg), profileToJson(profile));
    }

    public static String profileToJson(Profile p) {
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        field(sb, "crosshairOn", p.crosshairOn); sb.append(',');
        field(sb, "crosshairStyle", p.crosshairStyle); sb.append(',');
        field(sb, "crosshairColor", p.crosshairColor); sb.append(',');
        field(sb, "crosshairSize", p.crosshairSize); sb.append(',');
        field(sb, "crosshairOffsetX", p.crosshairOffsetX); sb.append(',');
        field(sb, "crosshairOffsetY", p.crosshairOffsetY); sb.append(',');
        field(sb, "chipsOn", p.chipsOn); sb.append(',');
        field(sb, "dndOn", p.gameFocus); sb.append(',');
        field(sb, "gameFocus", p.gameFocus); sb.append(',');
        field(sb, "keepAwake", p.keepAwake); sb.append(',');
        field(sb, "brightnessMode", p.brightnessMode); sb.append(',');
        field(sb, "perfMode", p.perfMode); sb.append(',');
        field(sb, "eyeCare", p.eyeCare); sb.append(',');
        field(sb, "mistouch", p.mistouch); sb.append(',');
        field(sb, "dailyLimitMinutes", p.dailyLimitMinutes); sb.append(',');
        sb.append("\"floatingAppsAllowed\":");
        stringList(sb, p.floatingAppsAllowed);
        sb.append(',');
        field(sb, "pingWarnMs", p.pingWarnMs); sb.append(',');
        field(sb, "filterMode", p.filterMode); sb.append(',');
        field(sb, "filterIntensity", p.filterIntensity); sb.append(',');
        sb.append("\"rangeCircles\":[");
        for (int i = 0; i < p.rangeCircles.size(); i++) {
            RangeCircle c = p.rangeCircles.get(i);
            if (i > 0) sb.append(',');
            sb.append('{');
            field(sb, "on", c.on); sb.append(',');
            field(sb, "r", c.radiusDp); sb.append(',');
            field(sb, "x", c.xPermille); sb.append(',');
            field(sb, "y", c.yPermille); sb.append(',');
            field(sb, "c", c.color);
            sb.append('}');
        }
        sb.append(']');
        sb.append(',');
        field(sb, "wifiLock", p.wifiLock); sb.append(',');
        field(sb, "recRes", p.recRes); sb.append(',');
        field(sb, "recFps", p.recFps); sb.append(',');
        field(sb, "recBitrate", p.recBitrateMbps); sb.append(',');
        sb.append("\"cover\":"); string(sb, p.coverPath);
        sb.append(',');
        field(sb, "companionOn", p.companionOn); sb.append(',');
        field(sb, "barrageOn", p.barrageOn); sb.append(',');
        field(sb, "huntPreset", p.huntPreset); sb.append(',');
        field(sb, "thermalOn", p.thermalOn); sb.append(',');
        field(sb, "preloadOn", p.preloadOn); sb.append(',');
        field(sb, "presetSet", p.presetSet); sb.append(',');
        sb.append("\"presetName\":"); string(sb, p.presetName);
        sb.append(',');
        field(sb, "presetHz", p.presetHz); sb.append(',');
        field(sb, "presetDpi", p.presetDpi); sb.append(',');
        field(sb, "presetHunt", p.presetHunt); sb.append(',');
        field(sb, "presetFilterMode", p.presetFilterMode); sb.append(',');
        field(sb, "presetFilterIntensity", p.presetFilterIntensity);
        sb.append(',');
        field(sb, "reminderMin", p.reminderEveryMin); sb.append(',');
        field(sb, "triggersOn", p.triggersOn); sb.append(',');
        field(sb, "aiTriggerOn", p.aiTriggerOn); sb.append(',');
        field(sb, "aiThreshold", p.aiThreshold); sb.append(',');
        field(sb, "aiAction", p.aiAction); sb.append(',');
        sb.append("\"aiTemplate\":"); string(sb, p.aiTemplate);
        sb.append(',');
        field(sb, "boostOnLaunch", p.boostOnLaunch); sb.append(',');
        field(sb, "overlayOnLaunch", p.overlayOnLaunch); sb.append(',');
        field(sb, "fpsOverlayOn", p.fpsOverlayOn);
        sb.append('}');
        return sb.toString();
    }

    public static Profile profileFromJson(String json) {
        Profile p = new Profile();
        Map<String, Object> m = asObject(parse(json));
        if (m == null) return p;
        p.crosshairOn = bool(m, "crosshairOn", p.crosshairOn);
        p.crosshairStyle = num(m, "crosshairStyle", p.crosshairStyle);
        p.crosshairColor = num(m, "crosshairColor", p.crosshairColor);
        p.crosshairSize = num(m, "crosshairSize", p.crosshairSize);
        p.crosshairOffsetX = num(m, "crosshairOffsetX", p.crosshairOffsetX);
        p.crosshairOffsetY = num(m, "crosshairOffsetY", p.crosshairOffsetY);
        p.chipsOn = bool(m, "chipsOn", p.chipsOn);
        p.dndOn = bool(m, "dndOn", p.dndOn);
        // Game Focus migration: a v0.1/v0.2 profile has no
        // gameFocus key, so it inherits the old dndOn value; an
        // explicit gameFocus always wins.
        p.gameFocus = bool(m, "gameFocus", p.dndOn);
        p.dndOn = p.gameFocus;
        p.keepAwake = bool(m, "keepAwake", p.keepAwake);
        p.brightnessMode = num(m, "brightnessMode", p.brightnessMode);
        p.perfMode = normalizePerfMode(num(m, "perfMode", p.perfMode));
        p.eyeCare = bool(m, "eyeCare", p.eyeCare);
        p.mistouch = bool(m, "mistouch", p.mistouch);
        p.dailyLimitMinutes = num(m, "dailyLimitMinutes", p.dailyLimitMinutes);
        Object apps = m.get("floatingAppsAllowed");
        if (apps instanceof List) {
            p.floatingAppsAllowed = new ArrayList<>();
            for (Object o : (List<?>) apps) {
                if (o instanceof String) p.floatingAppsAllowed.add((String) o);
            }
        }
        p.pingWarnMs = num(m, "pingWarnMs", p.pingWarnMs);
        if (p.pingWarnMs < 0) p.pingWarnMs = 0;
        if (p.pingWarnMs > 1000) p.pingWarnMs = 1000;
        p.filterMode = ScreenFilters.clampMode(
                num(m, "filterMode", p.filterMode));
        p.filterIntensity = ScreenFilters.clampIntensity(
                num(m, "filterIntensity", p.filterIntensity));
        Object circles = m.get("rangeCircles");
        if (circles instanceof List) {
            List<RangeCircle> loaded = new ArrayList<>();
            for (Object o : (List<?>) circles) {
                Map<String, Object> cm = asObject(o);
                if (cm == null) continue;
                RangeCircle c = new RangeCircle();
                c.on = bool(cm, "on", false);
                c.radiusDp = num(cm, "r", c.radiusDp);
                c.xPermille = num(cm, "x", c.xPermille);
                c.yPermille = num(cm, "y", c.yPermille);
                c.color = num(cm, "c", c.color);
                c.radiusDp = c.clampedRadius();
                c.xPermille = c.clampedX();
                c.yPermille = c.clampedY();
                loaded.add(c);
            }
            // Always exactly three slots: pad with defaults,
            // drop extras an unknown writer may have added.
            List<RangeCircle> defaults = defaultRangeCircles();
            while (loaded.size() < 3) {
                loaded.add(defaults.get(loaded.size()));
            }
            while (loaded.size() > 3) loaded.remove(loaded.size() - 1);
            p.rangeCircles = loaded;
        }
        // v0.7 fields. The recording figures are validated
        // the way the other clamped fields are: a stored
        // value outside its range reads as the default, not
        // as a clamped neighbour — a corrupt 900 fps must
        // not quietly become a real 120 fps recording.
        p.wifiLock = bool(m, "wifiLock", p.wifiLock);
        p.recRes = num(m, "recRes", p.recRes);
        if (p.recRes < 0 || p.recRes > 2) p.recRes = 0;
        p.recFps = num(m, "recFps", p.recFps);
        if (p.recFps < 15 || p.recFps > 120) p.recFps = 30;
        p.recBitrateMbps = num(m, "recBitrate", p.recBitrateMbps);
        if (p.recBitrateMbps < 1 || p.recBitrateMbps > 80) {
            p.recBitrateMbps = 8;
        }
        Object cover = m.get("cover");
        p.coverPath = cover instanceof String ? (String) cover : "";
        // v0.8 fields: an older profile has neither key, so
        // both take their defaults (companion on, barrage off).
        p.companionOn = bool(m, "companionOn", p.companionOn);
        p.barrageOn = bool(m, "barrageOn", p.barrageOn);
        // v0.9 fields: absent in older profiles, defaults
        // apply. The Hunt picks (live and preset) are
        // clamped to the preset table; the preset's filter
        // fields clamp like the live filter's.
        p.huntPreset = HuntMode.clampPreset(
                num(m, "huntPreset", p.huntPreset));
        p.thermalOn = bool(m, "thermalOn", p.thermalOn);
        p.preloadOn = bool(m, "preloadOn", p.preloadOn);
        p.presetSet = bool(m, "presetSet", p.presetSet);
        Object presetName = m.get("presetName");
        p.presetName = presetName instanceof String
                ? (String) presetName : "";
        p.presetHz = num(m, "presetHz", p.presetHz);
        if (p.presetHz < 0 || p.presetHz > 240) p.presetHz = 0;
        p.presetDpi = num(m, "presetDpi", p.presetDpi);
        if (p.presetDpi < 0 || p.presetDpi > 960) p.presetDpi = 0;
        p.presetHunt = HuntMode.clampPreset(
                num(m, "presetHunt", p.presetHunt));
        p.presetFilterMode = ScreenFilters.clampMode(
                num(m, "presetFilterMode", p.presetFilterMode));
        p.presetFilterIntensity = ScreenFilters.clampIntensity(
                num(m, "presetFilterIntensity", p.presetFilterIntensity));
        // Wave 4 fields: absent in older profiles, defaults
        // apply. The reminder pick clamps to the offered
        // intervals, the threshold and action to their
        // ranges (an out-of-range threshold reads as the
        // default, not a clamped neighbour — the same rule
        // the recording fields follow).
        p.reminderEveryMin = ReminderSchedule.clampEveryMin(
                num(m, "reminderMin", p.reminderEveryMin));
        p.triggersOn = bool(m, "triggersOn", p.triggersOn);
        p.aiTriggerOn = bool(m, "aiTriggerOn", p.aiTriggerOn);
        p.aiThreshold = TemplateMatch.clampThreshold(
                num(m, "aiThreshold", p.aiThreshold));
        p.aiAction = num(m, "aiAction", p.aiAction);
        if (p.aiAction < 0 || p.aiAction > 1) p.aiAction = 0;
        Object tpl = m.get("aiTemplate");
        p.aiTemplate = tpl instanceof String ? (String) tpl : "";
        // v0.15 fields: absent in older profiles, defaults
        // apply (boost and bar on, FPS pill off).
        p.boostOnLaunch = bool(m, "boostOnLaunch", p.boostOnLaunch);
        p.overlayOnLaunch = bool(m, "overlayOnLaunch", p.overlayOnLaunch);
        p.fpsOverlayOn = bool(m, "fpsOverlayOn", p.fpsOverlayOn);
        return p;
    }

    // ---------------------------------------------------------------
    // Macros
    // ---------------------------------------------------------------

    public static final class Point {
        public final int x;
        public final int y;
        /** Wait this long before tapping this point. */
        public final long delayMsBefore;

        public Point(int x, int y, long delayMsBefore) {
            this.x = x;
            this.y = y;
            this.delayMsBefore = delayMsBefore;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Point)) return false;
            Point q = (Point) o;
            return x == q.x && y == q.y && delayMsBefore == q.delayMsBefore;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, y, delayMsBefore);
        }
    }

    public static final class Macro {
        public List<Point> points = new ArrayList<>();
        /** How many times the whole point sequence repeats. */
        public int loopCount = 1;
        /** Pause between loops. */
        public long intervalMs = 0;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Macro)) return false;
            Macro other = (Macro) o;
            return loopCount == other.loopCount
                    && intervalMs == other.intervalMs
                    && points.equals(other.points);
        }

        @Override
        public int hashCode() {
            return Objects.hash(points, loopCount, intervalMs);
        }
    }

    private static String macroKey(String pkg) {
        return "macro:" + pkg;
    }

    /** The stored macro for a game, or an empty macro when
     *  none was saved (or the stored value is unreadable). */
    public static Macro loadMacro(Kv kv, String pkg) {
        return macroFromJson(kv == null ? null : kv.get(macroKey(pkg)));
    }

    public static void saveMacro(Kv kv, String pkg, Macro macro) {
        if (kv == null || pkg == null || macro == null) return;
        kv.put(macroKey(pkg), macroToJson(macro));
    }

    public static String macroToJson(Macro macro) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"points\":[");
        for (int i = 0; i < macro.points.size(); i++) {
            Point pt = macro.points.get(i);
            if (i > 0) sb.append(',');
            sb.append('{');
            field(sb, "x", pt.x); sb.append(',');
            field(sb, "y", pt.y); sb.append(',');
            field(sb, "delayMsBefore", pt.delayMsBefore);
            sb.append('}');
        }
        sb.append("],");
        field(sb, "loopCount", macro.loopCount); sb.append(',');
        field(sb, "intervalMs", macro.intervalMs);
        sb.append('}');
        return sb.toString();
    }

    public static Macro macroFromJson(String json) {
        Macro macro = new Macro();
        Map<String, Object> m = asObject(parse(json));
        if (m == null) return macro;
        macro.loopCount = num(m, "loopCount", macro.loopCount);
        macro.intervalMs = numLong(m, "intervalMs", macro.intervalMs);
        Object pts = m.get("points");
        if (pts instanceof List) {
            for (Object o : (List<?>) pts) {
                Map<String, Object> pm = asObject(o);
                if (pm == null) continue;
                macro.points.add(new Point(
                        num(pm, "x", 0),
                        num(pm, "y", 0),
                        numLong(pm, "delayMsBefore", 0)));
            }
        }
        return macro;
    }

    // ---------------------------------------------------------------
    // Input triggers (Wave 4)
    //
    // A game's on-screen trigger buttons: small floating
    // buttons the player positions over the game; tapping
    // one fires its action (a tap at a stored point, the
    // game's macro, or rapid fire while held). Positions
    // are screen permille like the range circles, so they
    // survive rotation and resolution changes. At most
    // MAX_TRIGGERS per game — the reference app's macro
    // buttons cap at four too, and a screen full of buttons
    // is a screen you cannot play on.
    // ---------------------------------------------------------------

    public static final int MAX_TRIGGERS = 4;

    public static final class Trigger {
        /** Button position, screen permille (centre). */
        public int xPermille = 850;
        public int yPermille = 500;
        /** An InputMap action. */
        public int action = InputMap.ACTION_TAP_POINT;
        /** The point the tap / rapid actions fire at,
         *  screen permille. */
        public int tapXPermille = 500;
        public int tapYPermille = 500;
        /** Rapid-fire rate, taps per second (1..20). */
        public int rapidPerSec = 8;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Trigger)) return false;
            Trigger t = (Trigger) o;
            return xPermille == t.xPermille && yPermille == t.yPermille
                    && action == t.action
                    && tapXPermille == t.tapXPermille
                    && tapYPermille == t.tapYPermille
                    && rapidPerSec == t.rapidPerSec;
        }

        @Override
        public int hashCode() {
            return Objects.hash(xPermille, yPermille, action,
                    tapXPermille, tapYPermille, rapidPerSec);
        }
    }

    private static String triggersKey(String pkg) {
        return "triggers:" + pkg;
    }

    /** The stored trigger buttons for a game (at most
     *  MAX_TRIGGERS, values clamped on the way in). */
    public static List<Trigger> loadTriggers(Kv kv, String pkg) {
        return triggersFromJson(kv == null ? null : kv.get(triggersKey(pkg)));
    }

    public static void saveTriggers(Kv kv, String pkg,
                                    List<Trigger> triggers) {
        if (kv == null || pkg == null || triggers == null) return;
        kv.put(triggersKey(pkg), triggersToJson(triggers));
    }

    public static String triggersToJson(List<Trigger> triggers) {
        StringBuilder sb = new StringBuilder();
        sb.append('[');
        if (triggers != null) {
            int n = Math.min(triggers.size(), MAX_TRIGGERS);
            for (int i = 0; i < n; i++) {
                Trigger t = triggers.get(i);
                if (i > 0) sb.append(',');
                sb.append('{');
                field(sb, "x", t.xPermille); sb.append(',');
                field(sb, "y", t.yPermille); sb.append(',');
                field(sb, "a", t.action); sb.append(',');
                field(sb, "tx", t.tapXPermille); sb.append(',');
                field(sb, "ty", t.tapYPermille); sb.append(',');
                field(sb, "r", t.rapidPerSec);
                sb.append('}');
            }
        }
        sb.append(']');
        return sb.toString();
    }

    public static List<Trigger> triggersFromJson(String json) {
        List<Trigger> out = new ArrayList<>();
        Object v = parse(json);
        if (!(v instanceof List)) return out;
        for (Object o : (List<?>) v) {
            Map<String, Object> m = asObject(o);
            if (m == null) continue;
            Trigger t = new Trigger();
            t.xPermille = clampPermille(num(m, "x", t.xPermille));
            t.yPermille = clampPermille(num(m, "y", t.yPermille));
            t.action = InputMap.clampAction(num(m, "a", t.action));
            t.tapXPermille = clampPermille(num(m, "tx", t.tapXPermille));
            t.tapYPermille = clampPermille(num(m, "ty", t.tapYPermille));
            t.rapidPerSec = InputMap.clampRapid(num(m, "r", t.rapidPerSec));
            out.add(t);
            if (out.size() >= MAX_TRIGGERS) break;
        }
        return out;
    }

    private static int clampPermille(int v) {
        if (v < 0) return 0;
        if (v > 1000) return 1000;
        return v;
    }

    // ---------------------------------------------------------------
    // Sessions
    // ---------------------------------------------------------------

    /** How often a session's FPS is sampled (v0.7): one
     *  reading every four seconds keeps a long session's
     *  history small enough to store with the record. */
    public static final int FPS_SAMPLE_INTERVAL_MS = 4000;

    public static final class Session {
        public final String pkg;
        public final long startMs;
        public final long endMs;
        public final int batteryStartPct;
        public final int batteryEndPct;
        /** Apps the Performance force-stop parade stopped at
         *  this session's start; -1 = no parade ran. */
        public final int forceStopped;
        /** Protected apps the parade skipped; -1 = no parade. */
        public final int forceSkipped;
        /** FPS readings taken during the session (v0.7), one
         *  every fpsIntervalMs; empty when none were taken
         *  (older records, or a session with no FPS source). */
        public final List<Integer> fpsSamples;
        /** Milliseconds between fpsSamples readings. */
        public final int fpsIntervalMs;
        /** Average battery power draw in watts over the
         *  session (v0.7, from the decompile study's FPS
         *  Results data model): current × voltage, sampled by
         *  the watcher from BatteryManager. -1 when the phone
         *  does not expose a usable current reading — many
         *  don't — and the Results page then shows nothing
         *  rather than a made-up figure. */
        public final double avgPowerW;
        /** The highest battery temperature in °C seen during
         *  the session (v0.7); -1 when never read. Battery
         *  temperature is what the public battery API reports
         *  — it is labelled as exactly that wherever shown. */
        public final double maxTempC;
        /** A plain note about the session (v0.9): what
         *  Thermal Advance did, in the same words the player
         *  was shown at the time. "" when nothing happened
         *  worth writing down — and, following the rule the
         *  FPS fields set, an empty note is never written
         *  into the stored JSON at all. */
        public final String note;

        public Session(String pkg, long startMs, long endMs,
                       int batteryStartPct, int batteryEndPct) {
            this(pkg, startMs, endMs, batteryStartPct, batteryEndPct, -1, -1);
        }

        public Session(String pkg, long startMs, long endMs,
                       int batteryStartPct, int batteryEndPct,
                       int forceStopped, int forceSkipped) {
            this(pkg, startMs, endMs, batteryStartPct, batteryEndPct,
                    forceStopped, forceSkipped, null,
                    FPS_SAMPLE_INTERVAL_MS, -1, -1);
        }

        public Session(String pkg, long startMs, long endMs,
                       int batteryStartPct, int batteryEndPct,
                       int forceStopped, int forceSkipped,
                       List<Integer> fpsSamples, int fpsIntervalMs) {
            this(pkg, startMs, endMs, batteryStartPct, batteryEndPct,
                    forceStopped, forceSkipped, fpsSamples,
                    fpsIntervalMs, -1, -1);
        }

        public Session(String pkg, long startMs, long endMs,
                       int batteryStartPct, int batteryEndPct,
                       int forceStopped, int forceSkipped,
                       List<Integer> fpsSamples, int fpsIntervalMs,
                       double avgPowerW, double maxTempC) {
            this(pkg, startMs, endMs, batteryStartPct, batteryEndPct,
                    forceStopped, forceSkipped, fpsSamples,
                    fpsIntervalMs, avgPowerW, maxTempC, "");
        }

        public Session(String pkg, long startMs, long endMs,
                       int batteryStartPct, int batteryEndPct,
                       int forceStopped, int forceSkipped,
                       List<Integer> fpsSamples, int fpsIntervalMs,
                       double avgPowerW, double maxTempC, String note) {
            this.pkg = pkg;
            this.startMs = startMs;
            this.endMs = endMs;
            this.batteryStartPct = batteryStartPct;
            this.batteryEndPct = batteryEndPct;
            this.forceStopped = forceStopped;
            this.forceSkipped = forceSkipped;
            this.fpsSamples = fpsSamples == null
                    ? new ArrayList<>() : new ArrayList<>(fpsSamples);
            this.fpsIntervalMs = fpsIntervalMs;
            this.avgPowerW = avgPowerW;
            this.maxTempC = maxTempC;
            this.note = note == null ? "" : note;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Session)) return false;
            Session s = (Session) o;
            return startMs == s.startMs && endMs == s.endMs
                    && batteryStartPct == s.batteryStartPct
                    && batteryEndPct == s.batteryEndPct
                    && forceStopped == s.forceStopped
                    && forceSkipped == s.forceSkipped
                    && fpsSamples.equals(s.fpsSamples)
                    && fpsIntervalMs == s.fpsIntervalMs
                    && Double.compare(avgPowerW, s.avgPowerW) == 0
                    && Double.compare(maxTempC, s.maxTempC) == 0
                    && note.equals(s.note)
                    && Objects.equals(pkg, s.pkg);
        }

        @Override
        public int hashCode() {
            return Objects.hash(pkg, startMs, endMs, batteryStartPct,
                    batteryEndPct, forceStopped, forceSkipped,
                    fpsSamples, fpsIntervalMs, avgPowerW, maxTempC, note);
        }
    }

    private static final String SESSIONS_KEY = "sessions";
    private static final long DAY_MS = 24L * 3600 * 1000;

    public static List<Session> loadSessions(Kv kv) {
        return sessionsFromJson(kv == null ? null : kv.get(SESSIONS_KEY));
    }

    public static void saveSessions(Kv kv, List<Session> sessions) {
        if (kv == null || sessions == null) return;
        kv.put(SESSIONS_KEY, sessionsToJson(sessions));
    }

    /** Loads the stored sessions, appends one, saves them back. */
    public static void addSession(Kv kv, Session session) {
        if (kv == null || session == null) return;
        List<Session> all = loadSessions(kv);
        all.add(session);
        saveSessions(kv, all);
    }

    public static String sessionsToJson(List<Session> sessions) {
        StringBuilder sb = new StringBuilder();
        sb.append('[');
        for (int i = 0; i < sessions.size(); i++) {
            Session s = sessions.get(i);
            if (i > 0) sb.append(',');
            sb.append('{');
            sb.append("\"pkg\":"); string(sb, s.pkg); sb.append(',');
            field(sb, "startMs", s.startMs); sb.append(',');
            field(sb, "endMs", s.endMs); sb.append(',');
            field(sb, "batteryStartPct", s.batteryStartPct); sb.append(',');
            field(sb, "batteryEndPct", s.batteryEndPct); sb.append(',');
            field(sb, "forceStopped", s.forceStopped); sb.append(',');
            field(sb, "forceSkipped", s.forceSkipped);
            // The FPS history is written ONLY when the session
            // has one: a session without samples must keep
            // serializing exactly as it did before v0.7, so
            // older files round-trip byte-identically.
            if (!s.fpsSamples.isEmpty()) {
                sb.append(",\"fps\":[");
                for (int j = 0; j < s.fpsSamples.size(); j++) {
                    if (j > 0) sb.append(',');
                    sb.append(s.fpsSamples.get(j));
                }
                sb.append(']');
                sb.append(',');
                field(sb, "fpsMs", s.fpsIntervalMs);
            }
            // Power and peak temperature follow the same rule:
            // written only when actually measured, so a record
            // without them serializes exactly as before.
            // Values are stored rounded (2 dp watts, 1 dp
            // degrees) — that is all the precision the sources
            // honestly carry.
            if (s.avgPowerW >= 0) {
                sb.append(",\"pwr\":");
                sb.append(Math.round(s.avgPowerW * 100) / 100.0);
            }
            if (s.maxTempC >= 0) {
                sb.append(",\"tmp\":");
                sb.append(Math.round(s.maxTempC * 10) / 10.0);
            }
            // Same rule for the note (v0.9): written only
            // when there is one.
            if (!s.note.isEmpty()) {
                sb.append(",\"note\":");
                string(sb, s.note);
            }
            sb.append('}');
        }
        sb.append(']');
        return sb.toString();
    }

    public static List<Session> sessionsFromJson(String json) {
        List<Session> out = new ArrayList<>();
        Object v = parse(json);
        if (!(v instanceof List)) return out;
        for (Object o : (List<?>) v) {
            Map<String, Object> m = asObject(o);
            if (m == null) continue;
            Object pkg = m.get("pkg");
            List<Integer> fps = new ArrayList<>();
            Object fpsRaw = m.get("fps");
            if (fpsRaw instanceof List) {
                for (Object fo : (List<?>) fpsRaw) {
                    if (fo instanceof Number) fps.add(((Number) fo).intValue());
                }
            }
            Object note = m.get("note");
            out.add(new Session(
                    pkg instanceof String ? (String) pkg : "",
                    numLong(m, "startMs", 0),
                    numLong(m, "endMs", 0),
                    num(m, "batteryStartPct", 0),
                    num(m, "batteryEndPct", 0),
                    num(m, "forceStopped", -1),
                    num(m, "forceSkipped", -1),
                    fps,
                    num(m, "fpsMs", FPS_SAMPLE_INTERVAL_MS),
                    numDouble(m, "pwr", -1),
                    numDouble(m, "tmp", -1),
                    note instanceof String ? (String) note : ""));
        }
        return out;
    }

    /** One session's length; never negative. */
    public static long durationMs(Session s) {
        if (s == null) return 0;
        return Math.max(0, s.endMs - s.startMs);
    }

    /**
     * Playtime credited to the day starting at dayStartMs.
     * Day rule (see the class comment): a session counts
     * toward the day it STARTED in, at its full duration, so a
     * session that starts before midnight and ends after it
     * belongs entirely to the earlier day, and one that starts
     * after midnight belongs entirely to the new day.
     */
    public static long totalPlaytimeToday(List<Session> sessions, long dayStartMs) {
        if (sessions == null) return 0;
        long total = 0;
        for (Session s : sessions) {
            if (s.startMs >= dayStartMs && s.startMs < dayStartMs + DAY_MS) {
                total += durationMs(s);
            }
        }
        return total;
    }

    /** All recorded playtime for one package. */
    public static long totalPlaytimeAll(List<Session> sessions, String pkg) {
        if (sessions == null) return 0;
        long total = 0;
        for (Session s : sessions) {
            if (Objects.equals(s.pkg, pkg)) total += durationMs(s);
        }
        return total;
    }

    // ---------------------------------------------------------------
    // Boost templates (v0.7)
    //
    // A template is a named pair of package lists: apps that
    // must NEVER be closed (they join the Safe list while the
    // template is active) and apps to close at a session's
    // start. Several templates can be active at once; the
    // session-start decisions read the UNION over the active
    // ones only — an inactive template is a draft, and a
    // draft must never stop or spare a single app.
    // ---------------------------------------------------------------

    public static final class Template {
        public String name = "";
        public boolean active = true;
        public List<String> neverClose = new ArrayList<>();
        public List<String> closeAtStart = new ArrayList<>();

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Template)) return false;
            Template t = (Template) o;
            return active == t.active
                    && Objects.equals(name, t.name)
                    && neverClose.equals(t.neverClose)
                    && closeAtStart.equals(t.closeAtStart);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name, active, neverClose, closeAtStart);
        }
    }

    private static final String TEMPLATES_KEY = "templates";

    public static List<Template> loadTemplates(Kv kv) {
        return templatesFromJson(kv == null ? null : kv.get(TEMPLATES_KEY));
    }

    public static void saveTemplates(Kv kv, List<Template> templates) {
        if (kv == null || templates == null) return;
        kv.put(TEMPLATES_KEY, templatesToJson(templates));
    }

    public static String templatesToJson(List<Template> templates) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"templates\":[");
        if (templates != null) {
            for (int i = 0; i < templates.size(); i++) {
                Template t = templates.get(i);
                if (i > 0) sb.append(',');
                sb.append('{');
                sb.append("\"name\":"); string(sb, t.name); sb.append(',');
                field(sb, "active", t.active); sb.append(',');
                sb.append("\"neverClose\":");
                stringList(sb, t.neverClose);
                sb.append(',');
                sb.append("\"closeAtStart\":");
                stringList(sb, t.closeAtStart);
                sb.append('}');
            }
        }
        sb.append("]}");
        return sb.toString();
    }

    /**
     * Parses the templates shape tolerantly, the way every
     * reader here treats stored data: unreadable input is an
     * empty list, entries with blank names are dropped (a
     * nameless template can never be shown or picked), and
     * package lists keep only non-empty strings,
     * de-duplicated, in their stored order.
     */
    public static List<Template> templatesFromJson(String json) {
        List<Template> out = new ArrayList<>();
        Map<String, Object> root = asObject(parse(json));
        if (root == null) return out;
        Object raw = root.get("templates");
        if (!(raw instanceof List)) return out;
        for (Object o : (List<?>) raw) {
            Map<String, Object> m = asObject(o);
            if (m == null) continue;
            Object name = m.get("name");
            if (!(name instanceof String)
                    || ((String) name).trim().isEmpty()) {
                continue;
            }
            Template t = new Template();
            t.name = (String) name;
            t.active = bool(m, "active", t.active);
            t.neverClose = templatePkgList(m.get("neverClose"));
            t.closeAtStart = templatePkgList(m.get("closeAtStart"));
            out.add(t);
        }
        return out;
    }

    /** One stored package list, cleaned: strings only,
     *  non-empty, de-duplicated, order preserved. */
    private static List<String> templatePkgList(Object raw) {
        List<String> out = new ArrayList<>();
        if (raw instanceof List) {
            for (Object o : (List<?>) raw) {
                if (o instanceof String && !((String) o).isEmpty()
                        && !out.contains(o)) {
                    out.add((String) o);
                }
            }
        }
        return out;
    }

    /** Every package any ACTIVE template says never to
     *  close — the union the parade's Safe list grows by. */
    public static Set<String> templateNeverClose(List<Template> templates) {
        Set<String> out = new LinkedHashSet<>();
        if (templates == null) return out;
        for (Template t : templates) {
            if (t != null && t.active && t.neverClose != null) {
                out.addAll(t.neverClose);
            }
        }
        return out;
    }

    /**
     * Every package any ACTIVE template closes at session
     * start — the union, de-duplicated, order preserved —
     * minus keepPkg: the game being launched is never on
     * its own close list, even when a template names it.
     */
    public static List<String> templateCloseList(List<Template> templates,
                                                 String keepPkg) {
        Set<String> union = new LinkedHashSet<>();
        if (templates != null) {
            for (Template t : templates) {
                if (t != null && t.active && t.closeAtStart != null) {
                    union.addAll(t.closeAtStart);
                }
            }
        }
        if (keepPkg != null) union.remove(keepPkg);
        return new ArrayList<>(union);
    }

    // ---------------------------------------------------------------
    // Floating apps + windows
    //
    // The float list is the user's own pick of apps the game
    // bar's Floating apps picker offers (on top of each game's
    // per-profile allowed list). Mini-window geometry and
    // freeform bounds are remembered per tool / per package so
    // a window reopens the way the user left it; the Android
    // side clamps them back into the current display through
    // FloatBounds before applying.
    // ---------------------------------------------------------------

    private static final String FLOAT_LIST_KEY = "float_apps";

    /** The user's float list, in the order they picked it. */
    public static List<String> floatList(Kv kv) {
        List<String> out = new ArrayList<>();
        if (kv == null) return out;
        Object v = parse(kv.get(FLOAT_LIST_KEY));
        if (v instanceof List) {
            for (Object o : (List<?>) v) {
                if (o instanceof String && !out.contains(o)) out.add((String) o);
            }
        }
        return out;
    }

    public static void setFloatList(Kv kv, List<String> pkgs) {
        if (kv == null) return;
        StringBuilder sb = new StringBuilder();
        stringList(sb, pkgs == null ? new ArrayList<>() : pkgs);
        kv.put(FLOAT_LIST_KEY, sb.toString());
    }

    /** Remembered geometry of one of our own floating windows. */
    public static final class WindowState {
        /** Pixel size; 0 = never sized (use the tool default). */
        public int widthPx = 0;
        public int heightPx = 0;
        /** Pixel position; Integer.MIN_VALUE = never placed. */
        public int xPx = Integer.MIN_VALUE;
        public int yPx = Integer.MIN_VALUE;
        /** Window opacity, percent 35..100. */
        public int opacityPct = 100;

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof WindowState)) return false;
            WindowState w = (WindowState) o;
            return widthPx == w.widthPx && heightPx == w.heightPx
                    && xPx == w.xPx && yPx == w.yPx
                    && opacityPct == w.opacityPct;
        }

        @Override
        public int hashCode() {
            return Objects.hash(widthPx, heightPx, xPx, yPx, opacityPct);
        }
    }

    private static String windowKey(String tool) {
        return "floatwin:" + tool;
    }

    public static WindowState loadWindowState(Kv kv, String tool) {
        WindowState w = new WindowState();
        if (kv == null || tool == null) return w;
        Map<String, Object> m = asObject(parse(kv.get(windowKey(tool))));
        if (m == null) return w;
        w.widthPx = num(m, "w", w.widthPx);
        w.heightPx = num(m, "h", w.heightPx);
        w.xPx = num(m, "x", w.xPx);
        w.yPx = num(m, "y", w.yPx);
        w.opacityPct = Math.max(35, Math.min(100, num(m, "opacity", w.opacityPct)));
        return w;
    }

    public static void saveWindowState(Kv kv, String tool, WindowState w) {
        if (kv == null || tool == null || w == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        field(sb, "w", w.widthPx); sb.append(',');
        field(sb, "h", w.heightPx); sb.append(',');
        field(sb, "x", w.xPx); sb.append(',');
        field(sb, "y", w.yPx); sb.append(',');
        field(sb, "opacity", Math.max(35, Math.min(100, w.opacityPct)));
        sb.append('}');
        kv.put(windowKey(tool), sb.toString());
    }

    private static String freeformKey(String pkg) {
        return "freeform:" + pkg;
    }

    /** The last bounds {left, top, right, bottom} a package was
     *  floated at, or null when it was never floated (or the
     *  stored value is unreadable). */
    public static int[] freeformBounds(Kv kv, String pkg) {
        if (kv == null || pkg == null) return null;
        Map<String, Object> m = asObject(parse(kv.get(freeformKey(pkg))));
        if (m == null) return null;
        return new int[]{
                num(m, "l", 0), num(m, "t", 0),
                num(m, "r", 0), num(m, "b", 0)};
    }

    public static void setFreeformBounds(Kv kv, String pkg, int[] bounds) {
        if (kv == null || pkg == null || bounds == null || bounds.length < 4) return;
        StringBuilder sb = new StringBuilder();
        sb.append('{');
        field(sb, "l", bounds[0]); sb.append(',');
        field(sb, "t", bounds[1]); sb.append(',');
        field(sb, "r", bounds[2]); sb.append(',');
        field(sb, "b", bounds[3]);
        sb.append('}');
        kv.put(freeformKey(pkg), sb.toString());
    }

    // ---------------------------------------------------------------
    // Lobby selection
    // ---------------------------------------------------------------

    private static final String SELECTED_KEY = "selected_game";

    /** The game the user last picked in the Lobby, or null
     *  when none was ever picked. */
    public static String selectedGame(Kv kv) {
        if (kv == null) return null;
        String v = kv.get(SELECTED_KEY);
        return v == null || v.isEmpty() ? null : v;
    }

    public static void setSelectedGame(Kv kv, String pkg) {
        if (kv == null || pkg == null) return;
        kv.put(SELECTED_KEY, pkg);
    }

    /**
     * The game the Lobby should feature: the stored selection
     * while it is still in the library; otherwise the first
     * library game, which is then stored so the choice is
     * stable across visits. Null when the library is empty.
     * A stored selection whose game was removed from the
     * library falls back the same way — the Lobby never points
     * at a game that is not there.
     */
    public static String resolveSelectedGame(Kv kv, List<String> libraryPkgs) {
        if (libraryPkgs == null || libraryPkgs.isEmpty()) return null;
        String stored = selectedGame(kv);
        if (stored != null && libraryPkgs.contains(stored)) return stored;
        String first = libraryPkgs.get(0);
        setSelectedGame(kv, first);
        return first;
    }

    // ---------------------------------------------------------------
    // Tiny JSON writer
    // ---------------------------------------------------------------

    private static void field(StringBuilder sb, String name, boolean v) {
        sb.append('"').append(name).append("\":").append(v);
    }

    private static void field(StringBuilder sb, String name, long v) {
        sb.append('"').append(name).append("\":").append(v);
    }

    private static void stringList(StringBuilder sb, List<String> values) {
        sb.append('[');
        if (values != null) {
            for (int i = 0; i < values.size(); i++) {
                if (i > 0) sb.append(',');
                string(sb, values.get(i));
            }
        }
        sb.append(']');
    }

    private static void string(StringBuilder sb, String v) {
        if (v == null) {
            sb.append("null");
            return;
        }
        sb.append('"');
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        sb.append('"');
    }

    // ---------------------------------------------------------------
    // Tiny JSON parser: objects, arrays, strings, numbers,
    // booleans and null — everything the writer above emits.
    // Anything unreadable parses to null, which every reader
    // above treats as "fall back to the defaults".
    // ---------------------------------------------------------------

    private static Object parse(String json) {
        if (json == null) return null;
        Parser p = new Parser(json);
        try {
            Object v = p.value();
            p.ws();
            return p.atEnd() ? v : null;
        } catch (RuntimeException bad) {
            return null;
        }
    }

    private static final class Parser {
        private final String s;
        private int i;

        Parser(String s) {
            this.s = s;
        }

        boolean atEnd() {
            return i >= s.length();
        }

        void ws() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        Object value() {
            ws();
            if (atEnd()) throw new IllegalArgumentException("eof");
            char c = s.charAt(i);
            if (c == '{') return object();
            if (c == '[') return array();
            if (c == '"') return string();
            if (c == 't' || c == 'f') return bool();
            if (c == 'n') {
                expect("null");
                return null;
            }
            return number();
        }

        private Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++; // {
            ws();
            if (!atEnd() && s.charAt(i) == '}') {
                i++;
                return m;
            }
            while (true) {
                ws();
                String key = string();
                ws();
                if (atEnd() || s.charAt(i) != ':') {
                    throw new IllegalArgumentException("colon");
                }
                i++;
                m.put(key, value());
                ws();
                if (atEnd()) throw new IllegalArgumentException("eof");
                char c = s.charAt(i++);
                if (c == '}') return m;
                if (c != ',') throw new IllegalArgumentException("comma");
            }
        }

        private List<Object> array() {
            List<Object> list = new ArrayList<>();
            i++; // [
            ws();
            if (!atEnd() && s.charAt(i) == ']') {
                i++;
                return list;
            }
            while (true) {
                list.add(value());
                ws();
                if (atEnd()) throw new IllegalArgumentException("eof");
                char c = s.charAt(i++);
                if (c == ']') return list;
                if (c != ',') throw new IllegalArgumentException("comma");
            }
        }

        private String string() {
            if (atEnd() || s.charAt(i) != '"') {
                throw new IllegalArgumentException("quote");
            }
            i++;
            StringBuilder sb = new StringBuilder();
            while (!atEnd()) {
                char c = s.charAt(i++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (atEnd()) break;
                    char e = s.charAt(i++);
                    switch (e) {
                        case '"': sb.append('"'); break;
                        case '\\': sb.append('\\'); break;
                        case '/': sb.append('/'); break;
                        case 'n': sb.append('\n'); break;
                        case 'r': sb.append('\r'); break;
                        case 't': sb.append('\t'); break;
                        case 'b': sb.append('\b'); break;
                        case 'f': sb.append('\f'); break;
                        case 'u':
                            if (i + 4 > s.length()) {
                                throw new IllegalArgumentException("unicode");
                            }
                            sb.append((char) Integer.parseInt(
                                    s.substring(i, i + 4), 16));
                            i += 4;
                            break;
                        default:
                            throw new IllegalArgumentException("escape");
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("unterminated");
        }

        private Boolean bool() {
            if (s.startsWith("true", i)) {
                i += 4;
                return Boolean.TRUE;
            }
            if (s.startsWith("false", i)) {
                i += 5;
                return Boolean.FALSE;
            }
            throw new IllegalArgumentException("bool");
        }

        private void expect(String word) {
            if (!s.startsWith(word, i)) throw new IllegalArgumentException(word);
            i += word.length();
        }

        private Number number() {
            int start = i;
            while (i < s.length() && "+-0123456789.eE".indexOf(s.charAt(i)) >= 0) i++;
            if (i == start) throw new IllegalArgumentException("number");
            String text = s.substring(start, i);
            try {
                if (text.indexOf('.') >= 0 || text.indexOf('e') >= 0
                        || text.indexOf('E') >= 0) {
                    return Double.parseDouble(text);
                }
                return Long.parseLong(text);
            } catch (NumberFormatException bad) {
                throw new IllegalArgumentException("number");
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asObject(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    private static boolean bool(Map<String, Object> m, String key, boolean fallback) {
        Object v = m.get(key);
        return v instanceof Boolean ? (Boolean) v : fallback;
    }

    private static int num(Map<String, Object> m, String key, int fallback) {
        Object v = m.get(key);
        return v instanceof Number ? ((Number) v).intValue() : fallback;
    }

    private static long numLong(Map<String, Object> m, String key, long fallback) {
        Object v = m.get(key);
        return v instanceof Number ? ((Number) v).longValue() : fallback;
    }

    private static double numDouble(Map<String, Object> m, String key, double fallback) {
        Object v = m.get(key);
        return v instanceof Number ? ((Number) v).doubleValue() : fallback;
    }
}

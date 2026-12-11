package com.cjd.gxgalaxy;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Gx Galaxy's own settings and lists, in one SharedPreferences
 * file. The per-game profiles, macros and session log live in
 * {@link GameStore} (pure logic) — this class is only the
 * Android side of its key/value store plus the small settings
 * that are not per-game.
 */
public final class GxStore implements GameStore.Kv, WatcherGuard.Store {

    private static final String PREFS = "gxgalaxy";

    private final SharedPreferences sp;

    private GxStore(SharedPreferences sp) {
        this.sp = sp;
    }

    public static GxStore of(Context ctx) {
        return new GxStore(ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE));
    }

    // GameStore.Kv ------------------------------------------------

    @Override
    public String get(String k) {
        return sp.getString(k, null);
    }

    @Override
    public void put(String k, String v) {
        sp.edit().putString(k, v).apply();
    }

    // Library -----------------------------------------------------

    /** Packages the user added by hand (games auto-detected are
     *  computed live, not stored). */
    public Set<String> manualGames() {
        return new HashSet<>(sp.getStringSet("manual_games", new HashSet<>()));
    }

    public void setManualGames(Set<String> pkgs) {
        sp.edit().putStringSet("manual_games", new HashSet<>(pkgs)).apply();
    }

    public Set<String> favorites() {
        return new HashSet<>(sp.getStringSet("favorites", new HashSet<>()));
    }

    public void setFavorite(String pkg, boolean fav) {
        Set<String> f = favorites();
        if (fav) f.add(pkg); else f.remove(pkg);
        sp.edit().putStringSet("favorites", f).apply();
    }

    /** Packages the user removed from the library view. */
    public Set<String> hidden() {
        return new HashSet<>(sp.getStringSet("hidden_games", new HashSet<>()));
    }

    public void setHidden(String pkg, boolean hide) {
        Set<String> h = hidden();
        if (hide) h.add(pkg); else h.remove(pkg);
        sp.edit().putStringSet("hidden_games", h).apply();
    }

    // Force-stop parade -------------------------------------------

    /** The Safe list: apps the Performance force-stop parade
     *  never stops, on top of the always-protected set (the
     *  game, Gx Galaxy, the launcher, the keyboard, system
     *  essentials). Editable in Settings and from a game's
     *  profile. */
    public Set<String> safeApps() {
        return new HashSet<>(sp.getStringSet("safe_apps", new HashSet<>()));
    }

    public void setSafeApps(Set<String> pkgs) {
        sp.edit().putStringSet("safe_apps", new HashSet<>(pkgs)).apply();
    }

    /**
     * The most recent parade's counts, kept until the watcher
     * attaches them to the session record it writes at session
     * end. commit(): a parade result must survive the process
     * churn around a game launch.
     */
    public void setPendingParade(int stopped, int skipped, long atMs) {
        sp.edit().putInt("parade_stopped", stopped)
                .putInt("parade_skipped", skipped)
                .putLong("parade_at", atMs).commit();
    }

    /** {stopped, skipped, atMs} of the pending parade, or
     *  null when there is none. The watcher decides whether it
     *  belongs to the session it is closing (a parade is
     *  stamped within seconds of its session's start). */
    public long[] pendingParade() {
        long at = sp.getLong("parade_at", 0);
        if (at <= 0) return null;
        return new long[]{sp.getInt("parade_stopped", 0),
                sp.getInt("parade_skipped", 0), at};
    }

    public void clearPendingParade() {
        sp.edit().remove("parade_stopped").remove("parade_skipped")
                .remove("parade_at").commit();
    }

    // App Templates (v0.7) -----------------------------------------
    // Named whitelist/blacklist sets on top of the Safe list.
    // The templates themselves live in GameStore (pure logic,
    // JSON over this Kv); this side owns the migration and the
    // combined sets the boost and the parade actually use.

    /**
     * First-run migration: when no templates were ever saved,
     * the existing Safe list becomes the whitelist of a
     * default template named "Safe list" — the user's
     * protection carries over whole, and from then on the
     * Templates page is where it is edited. Runs once; after
     * that, whatever the Templates page saves is the truth.
     */
    public void ensureTemplates() {
        if (get("templates") != null) return;
        java.util.List<GameStore.Template> initial =
                new java.util.ArrayList<>();
        java.util.Set<String> safe = safeApps();
        if (!safe.isEmpty()) {
            GameStore.Template t = new GameStore.Template();
            t.name = "Safe list";
            t.active = true;
            java.util.List<String> sorted =
                    new java.util.ArrayList<>(safe);
            java.util.Collections.sort(sorted);
            t.neverClose.addAll(sorted);
            initial.add(t);
        }
        GameStore.saveTemplates(this, initial);
    }

    /**
     * Every package the boost and the parade must never stop:
     * the Safe list plus the never-close lists of all ACTIVE
     * templates. This is the one protected set — callers pass
     * it to ParadeLogic in place of the bare Safe list.
     */
    public java.util.Set<String> protectedApps() {
        ensureTemplates();
        java.util.Set<String> out = new java.util.HashSet<>(safeApps());
        out.addAll(GameStore.templateNeverClose(
                GameStore.loadTemplates(this)));
        return out;
    }

    /** The last template close-at-start run's honest result
     *  line, shown on the Templates page. */
    public String templateCloseResult() {
        return sp.getString("template_close_result", null);
    }

    public void setTemplateCloseResult(String line) {
        sp.edit().putString("template_close_result", line).apply();
    }

    /** The Wi-Fi low-latency lock's state for the most recent
     *  session ("held" / "refused" / ""), shown on game pages. */
    public String wifiLockState() {
        return sp.getString("wifi_lock_state", "");
    }

    public void setWifiLockState(String state) {
        sp.edit().putString("wifi_lock_state",
                state == null ? "" : state).apply();
    }

    // Settings ----------------------------------------------------

    public boolean watcherOn() {
        return sp.getBoolean("watcher_on", false);
    }

    public void setWatcherOn(boolean on) {
        sp.edit().putBoolean("watcher_on", on).apply();
    }

    // WatcherGuard.Store ------------------------------------------
    // The crash-loop guard's marker and notice. These use
    // commit(), not apply(): the marker has to be on disk
    // before the watcher start it guards, and still there
    // after the process death it exists to detect.

    @Override
    public boolean startingMarker() {
        return sp.getBoolean("watcher_starting", false);
    }

    @Override
    public void startingMarker(boolean set) {
        sp.edit().putBoolean("watcher_starting", set).commit();
    }

    @Override
    public String notice() {
        return sp.getString("watcher_notice", null);
    }

    @Override
    public void notice(String text) {
        if (text == null) {
            sp.edit().remove("watcher_notice").commit();
        } else {
            sp.edit().putString("watcher_notice", text).commit();
        }
    }

    /** The warning shown before macros / key mapping are used
     *  the first time; true once the user accepted it. */
    public boolean macroWarningAccepted() {
        return sp.getBoolean("macro_warning_ok", false);
    }

    public void setMacroWarningAccepted() {
        sp.edit().putBoolean("macro_warning_ok", true).apply();
    }

    public String limitMessage() {
        return sp.getString("limit_message",
                "Time is up for today. You set this limit yourself in Gx Galaxy.");
    }

    public void setLimitMessage(String msg) {
        sp.edit().putString("limit_message", msg).apply();
    }

    // Edge handle position (fractions of the screen) --------------

    public float handleX() {
        return sp.getFloat("handle_x", 1f);
    }

    public float handleY() {
        return sp.getFloat("handle_y", 0.35f);
    }

    public void setHandlePos(float x, float y) {
        sp.edit().putFloat("handle_x", x).putFloat("handle_y", y).apply();
    }

    // Companion position (fractions of the screen, v0.8) ---------
    // Defaults put her low on the left edge, out of the way
    // of the right-edge handle.

    public float companionX() {
        return sp.getFloat("companion_x", 0f);
    }

    public float companionY() {
        return sp.getFloat("companion_y", 0.62f);
    }

    public void setCompanionPos(float x, float y) {
        sp.edit().putFloat("companion_x", x)
                .putFloat("companion_y", y).apply();
    }

    // Screen translator -------------------------------------------

    /** Index into OcrHolder.LANG_NAMES for the "from" language. */
    public int translateFrom() {
        return sp.getInt("translate_from", 0);
    }

    /** Index into OcrHolder.LANG_NAMES for the "to" language. */
    public int translateTo() {
        return sp.getInt("translate_to", 1);
    }

    public void setTranslateLangs(int from, int to) {
        sp.edit().putInt("translate_from", from)
                .putInt("translate_to", to).apply();
    }

    // Notes mini window -------------------------------------------

    public String notesText() {
        return sp.getString("notes_text", "");
    }

    public void setNotesText(String text) {
        sp.edit().putString("notes_text", text).apply();
    }

    // Volume-key mapping ------------------------------------------

    /** 0 = off, 1 = volume up taps, 2 = volume down taps,
     *  3 = both. */
    public int volumeKeyMode() {
        return sp.getInt("volkey_mode", 0);
    }

    public void setVolumeKeyMode(int mode) {
        sp.edit().putInt("volkey_mode", mode).apply();
    }

    /** Package the volume keys currently play taps for. */
    public String volumeKeyPkg() {
        return sp.getString("volkey_pkg", "");
    }

    public void setVolumeKeyPkg(String pkg) {
        sp.edit().putString("volkey_pkg", pkg).apply();
    }

    // Lobby theme (v0.4) -------------------------------------------

    /** Index into LobbyTheme.THEMES for the lobby background. */
    /** How the game bar opens (v0.6): an EdgeSwipe trigger —
     *  0 the floating icon (default), 1..4 the edge swipes.
     *  Global, not per game. */
    public int barTrigger() {
        String v = get("bar_trigger");
        if (v == null) return EdgeSwipe.TRIGGER_ICON;
        try {
            return EdgeSwipe.clamp(Integer.parseInt(v.trim()));
        } catch (NumberFormatException e) {
            return EdgeSwipe.TRIGGER_ICON;
        }
    }

    public void setBarTrigger(int trigger) {
        put("bar_trigger", Integer.toString(EdgeSwipe.clamp(trigger)));
    }

    /** With a swipe trigger picked, whether the floating
     *  icon stays on screen too — a second way into the bar,
     *  so nobody can lock themselves out of it. */
    public boolean barTriggerIconToo() {
        return "1".equals(get("bar_trigger_icon_too"));
    }

    public void setBarTriggerIconToo(boolean on) {
        put("bar_trigger_icon_too", on ? "1" : "0");
    }

    /** Dual Press Launch (v0.7): holding BOTH screen edges
     *  for about half a second also opens the game bar —
     *  an extra way in on top of the picked trigger, off by
     *  default. */
    public boolean dualPress() {
        return "1".equals(get("dual_press"));
    }

    public void setDualPress(boolean on) {
        put("dual_press", on ? "1" : "0");
    }

    public int lobbyTheme() {
        return LobbyTheme.themeIndex(sp.getInt("lobby_theme", 0));
    }

    public void setLobbyTheme(int idx) {
        sp.edit().putInt("lobby_theme",
                LobbyTheme.themeIndex(idx)).apply();
    }

    /** Index into LobbyTheme.ACCENTS for the lobby accent. */
    public int lobbyAccent() {
        return LobbyTheme.accentIndex(sp.getInt("lobby_accent", 0));
    }

    public void setLobbyAccent(int idx) {
        sp.edit().putInt("lobby_accent",
                LobbyTheme.accentIndex(idx)).apply();
    }

    // Capture watermark (v0.4) --------------------------------------

    /** Draw the Gx Galaxy wordmark into screenshots, and show
     *  it over recordings while they run. Default off. */
    public boolean watermark() {
        return sp.getBoolean("capture_watermark", false);
    }

    public void setWatermark(boolean on) {
        sp.edit().putBoolean("capture_watermark", on).apply();
    }

    // Panel style (v0.8) --------------------------------------------

    /** The game bar's look: a PanelStyles index. Global —
     *  the bar is one instrument across all games. */
    public int panelStyle() {
        return PanelStyles.clamp(sp.getInt("panel_style", 0));
    }

    public void setPanelStyle(int style) {
        sp.edit().putInt("panel_style", PanelStyles.clamp(style)).apply();
    }

    // Companion + character (v0.8) -----------------------------------

    /** The global companion switch: when off, no mini
     *  companion appears in any session, whatever a game's
     *  profile says. Default on. */
    public boolean companionGlobal() {
        return sp.getBoolean("companion_global", true);
    }

    public void setCompanionGlobal(boolean on) {
        sp.edit().putBoolean("companion_global", on).apply();
    }

    /** The active character pack's id; "builtin" is the
     *  bundled mascot. Imported packs use their manifest id. */
    public String charActive() {
        String v = sp.getString("char_active", "builtin");
        return v == null || v.isEmpty() ? "builtin" : v;
    }

    public void setCharActive(String id) {
        sp.edit().putString("char_active",
                id == null || id.isEmpty() ? "builtin" : id).apply();
    }

    // Launch animation + UI sounds (v0.8) ----------------------------

    /** The short drawn launch animation at session start.
     *  Default on; Battery saving mode skips it regardless. */
    public boolean launchAnim() {
        return sp.getBoolean("launch_anim", true);
    }

    public void setLaunchAnim(boolean on) {
        sp.edit().putBoolean("launch_anim", on).apply();
    }

    /** Small synthesized blips for bar open / tile taps.
     *  Default OFF — a game space should be silent until
     *  asked otherwise. */
    public boolean uiSounds() {
        return sp.getBoolean("ui_sounds", false);
    }

    public void setUiSounds(boolean on) {
        sp.edit().putBoolean("ui_sounds", on).apply();
    }

    // Session recap (Wave 4) -----------------------------------------

    /** The end-of-session recap: a notification when a
     *  session ends, opening the recap card. Default on;
     *  the reference app lets its recap be switched off and
     *  so does this one. */
    public boolean recapOn() {
        return sp.getBoolean("recap_on", true);
    }

    public void setRecapOn(boolean on) {
        sp.edit().putBoolean("recap_on", on).apply();
    }

    // Custom lobby wallpaper (Wave 4) --------------------------------

    /** The user's own lobby wallpaper: a content URI picked
     *  through SAF (read permission kept), "" = the drawn
     *  themes rule the Lobby. */
    public String lobbyWallpaperUri() {
        String v = sp.getString("lobby_wp_uri", "");
        return v == null ? "" : v;
    }

    /** A LobbyWallpaper kind for the stored URI. */
    public int lobbyWallpaperKind() {
        int k = sp.getInt("lobby_wp_kind", LobbyWallpaper.KIND_NONE);
        return k < 0 || k > 2 ? LobbyWallpaper.KIND_NONE : k;
    }

    public void setLobbyWallpaper(String uri, int kind) {
        sp.edit()
                .putString("lobby_wp_uri", uri == null ? "" : uri)
                .putInt("lobby_wp_kind",
                        kind < 0 || kind > 2
                                ? LobbyWallpaper.KIND_NONE : kind)
                .apply();
    }

    // AI Chat (Wave 4) -------------------------------------------------
    // The user's own endpoint, model and API key. The key is
    // a secret kept in this app's private preferences only,
    // and BackupData excludes "ai_key" by name, so it never
    // travels in a backup file.

    public String aiEndpoint() {
        String v = sp.getString("ai_endpoint", "");
        return v == null || v.isEmpty() ? AiChat.DEFAULT_ENDPOINT : v;
    }

    public void setAiEndpoint(String endpoint) {
        sp.edit().putString("ai_endpoint",
                endpoint == null ? "" : endpoint).apply();
    }

    public String aiModel() {
        String v = sp.getString("ai_model", "");
        return v == null || v.isEmpty() ? AiChat.DEFAULT_MODEL : v;
    }

    public void setAiModel(String model) {
        sp.edit().putString("ai_model",
                model == null ? "" : model).apply();
    }

    public String aiKey() {
        String v = sp.getString("ai_key", "");
        return v == null ? "" : v;
    }

    public void setAiKey(String key) {
        sp.edit().putString("ai_key", key == null ? "" : key).apply();
    }

    // Player profile + wizard (v0.11) --------------------------------
    // The offline identity the setup wizard creates: a name
    // and an avatar for the console. It lives only on this
    // phone (and in backups the player exports by hand —
    // the wizard says so). No account, no server.

    /** Avatar choices on the wizard's profile step. */
    public static final int AVATAR_MASCOT_MAIN = 0;
    public static final int AVATAR_MASCOT_MINI = 1;
    public static final int AVATAR_BO = 2;
    public static final int AVATAR_PHOTO = 3;

    public String playerName() {
        String v = sp.getString("player_name", "");
        return v == null ? "" : v;
    }

    public void setPlayerName(String name) {
        sp.edit().putString("player_name",
                name == null ? "" : name.trim()).apply();
    }

    public int playerAvatar() {
        int k = sp.getInt("player_avatar", AVATAR_MASCOT_MINI);
        return k < 0 || k > 3 ? AVATAR_MASCOT_MINI : k;
    }

    public void setPlayerAvatar(int kind) {
        sp.edit().putInt("player_avatar",
                kind < 0 || kind > 3 ? AVATAR_MASCOT_MINI : kind).apply();
    }

    /** The picked photo avatar's file (a copy inside the
     *  app's private files, made when the photo was picked —
     *  the original may move or vanish; the copy stays). */
    public String playerAvatarPhoto() {
        String v = sp.getString("player_avatar_photo", "");
        return v == null ? "" : v;
    }

    public void setPlayerAvatarPhoto(String path) {
        sp.edit().putString("player_avatar_photo",
                path == null ? "" : path).apply();
    }

    /** The wizard has been finished (or skipped) once. The
     *  first run offers it; after that it lives in Settings. */
    public boolean wizardDone() {
        return sp.getBoolean("wizard_done", false);
    }

    public void setWizardDone(boolean done) {
        sp.edit().putBoolean("wizard_done", done).apply();
    }

    /** Where an unfinished wizard stopped, so re-opening it
     *  resumes on the same step. Excluded from backups (a
     *  moment, not a setup — see BackupData). */
    public int wizardStep() {
        return WizardFlow.clamp(sp.getInt("wizard_step", 0));
    }

    public void setWizardStep(int step) {
        sp.edit().putInt("wizard_step", WizardFlow.clamp(step)).apply();
    }

    // Glass effect (v0.11) -------------------------------------------
    // The wizard's glass pick: frosted translucent panels,
    // or solid ones. Off is the lighter choice — no blur
    // work for the GPU — and the wizard's note says exactly
    // that. Read by the overlay's popup surfaces and the
    // app's own frosted bars.

    public boolean glassOn() {
        return sp.getBoolean("glass_on", true);
    }

    public void setGlassOn(boolean on) {
        sp.edit().putBoolean("glass_on", on).apply();
    }

    // Screen mode (v0.11) ----------------------------------------------

    /** A ScreenModes index: how the flagship surfaces
     *  arrange themselves. */
    public int screenMode() {
        return ScreenModes.clamp(sp.getInt("screen_mode", 0));
    }

    public void setScreenMode(int mode) {
        sp.edit().putInt("screen_mode", ScreenModes.clamp(mode)).apply();
    }

    // Coach-mark tour (v0.11) ------------------------------------------

    /** The lobby tour has been shown (or skipped) once. */
    public boolean tourDone() {
        return sp.getBoolean("tour_done", false);
    }

    public void setTourDone(boolean done) {
        sp.edit().putBoolean("tour_done", done).apply();
    }

    // Game notes (v0.11) -----------------------------------------------
    // A free-text note per game, written on the Career page
    // and kept with the rest of the player's own data.

    public String gameNote(String pkg) {
        String v = sp.getString("gamenote_" + pkg, "");
        return v == null ? "" : v;
    }

    public void setGameNote(String pkg, String note) {
        sp.edit().putString("gamenote_" + pkg,
                note == null ? "" : note).apply();
    }

    // Appearance, haptics, animations, what's new (v0.15) -----------

    /** An Appearance mode: Dark (default, the cockpit look),
     *  Light, or System. */
    public int appearance() {
        return Appearance.clamp(sp.getInt("appearance", Appearance.DARK));
    }

    public void setAppearance(int mode) {
        sp.edit().putInt("appearance", Appearance.clamp(mode)).apply();
    }

    /** Small touch feedback on taps. Default on; the phone's
     *  own touch-feedback setting still wins. */
    public boolean hapticsOn() {
        return sp.getBoolean("haptics_on", true);
    }

    public void setHapticsOn(boolean on) {
        sp.edit().putBoolean("haptics_on", on).apply();
    }

    /** UI animations (page slides, press feedback, staggered
     *  rows). Default on; the system animator scale is
     *  honoured on top of this. */
    public boolean animationsOn() {
        return sp.getBoolean("animations_on", true);
    }

    public void setAnimationsOn(boolean on) {
        sp.edit().putBoolean("animations_on", on).apply();
    }

    /** Last version whose What's-new was seen; 0 = never
     *  recorded (an older build, or a fresh install). */
    public int whatsNewSeen() {
        return sp.getInt("whatsnew_seen", 0);
    }

    public void setWhatsNewSeen(int versionCode) {
        sp.edit().putInt("whatsnew_seen", versionCode).apply();
    }

    // Backup snapshot / restore (v0.8) -------------------------------
    // The whole prefs file as BackupData entries, and back.
    // Types ride along so a boolean comes back a boolean.

    /** Every stored key as a backup entry (transient keys
     *  included here — BackupData.build drops them). */
    public java.util.Map<String, BackupData.Entry> snapshotEntries() {
        java.util.Map<String, BackupData.Entry> out =
                new java.util.LinkedHashMap<>();
        for (java.util.Map.Entry<String, ?> e : sp.getAll().entrySet()) {
            Object v = e.getValue();
            if (v instanceof String) {
                out.put(e.getKey(), new BackupData.Entry("s", (String) v));
            } else if (v instanceof Boolean) {
                out.put(e.getKey(), new BackupData.Entry(
                        "b", (Boolean) v ? "1" : "0"));
            } else if (v instanceof Integer) {
                out.put(e.getKey(), new BackupData.Entry(
                        "i", String.valueOf(v)));
            } else if (v instanceof Long) {
                out.put(e.getKey(), new BackupData.Entry(
                        "l", String.valueOf(v)));
            } else if (v instanceof Float) {
                out.put(e.getKey(), new BackupData.Entry(
                        "f", String.valueOf(v)));
            } else if (v instanceof Set) {
                java.util.List<String> list = new java.util.ArrayList<>();
                for (Object o : (Set<?>) v) {
                    if (o instanceof String) list.add((String) o);
                }
                java.util.Collections.sort(list);
                StringBuilder sb = new StringBuilder("[");
                for (int i = 0; i < list.size(); i++) {
                    if (i > 0) sb.append(',');
                    sb.append(MiniJson.quote(list.get(i)));
                }
                sb.append(']');
                out.put(e.getKey(), new BackupData.Entry("ss", sb.toString()));
            }
        }
        return out;
    }

    /** Writes backup entries back, typed. Keys a backup
     *  excludes (transient state) are never in the map, so
     *  the live ones here survive an import untouched. */
    public void restoreEntries(
            java.util.Map<String, BackupData.Entry> entries) {
        SharedPreferences.Editor ed = sp.edit();
        for (java.util.Map.Entry<String, BackupData.Entry> e
                : entries.entrySet()) {
            String k = e.getKey();
            BackupData.Entry en = e.getValue();
            try {
                switch (en.type) {
                    case "b":
                        ed.putBoolean(k, "1".equals(en.value));
                        break;
                    case "i":
                        ed.putInt(k, Integer.parseInt(en.value.trim()));
                        break;
                    case "l":
                        ed.putLong(k, Long.parseLong(en.value.trim()));
                        break;
                    case "f":
                        ed.putFloat(k, Float.parseFloat(en.value.trim()));
                        break;
                    case "ss": {
                        java.util.Set<String> set = new HashSet<>();
                        Object parsed = MiniJson.parse(en.value);
                        if (parsed instanceof java.util.List) {
                            for (Object o : (java.util.List<?>) parsed) {
                                if (o instanceof String) {
                                    set.add((String) o);
                                }
                            }
                        }
                        ed.putStringSet(k, set);
                        break;
                    }
                    default:
                        ed.putString(k, en.value);
                        break;
                }
            } catch (Throwable bad) {
                // One unreadable entry never sinks the restore.
                ed.putString(k, en.value);
            }
        }
        ed.apply();
    }

    // Helpers -------------------------------------------------------

    static List<String> jsonToList(String json) {
        List<String> out = new ArrayList<>();
        if (json == null || json.isEmpty()) return out;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) out.add(a.getString(i));
        } catch (JSONException ignored) {
        }
        return out;
    }

    static String listToJson(List<String> list) {
        JSONArray a = new JSONArray();
        for (String s : list) a.put(s);
        return a.toString();
    }
}

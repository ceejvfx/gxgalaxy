package com.cjd.gxgalaxy;

/**
 * The shell command lines Gx Galaxy sends its privileged
 * helper (root or Shizuku), each built here — and only here —
 * so every dynamic part can be validated before it reaches
 * the wire:
 *
 *   - package names must look like package names (letters,
 *     digits, dots, underscores; starting with a letter);
 *   - governor names are lowercase words;
 *   - numbers are clamped to sane ranges;
 *   - file paths may only contain the characters a path in
 *     the app's own folders ever contains.
 *
 * A builder returns null for anything it cannot validate,
 * and callers treat null as "do not send". As a second line
 * of defence, {@link ShellServer} refuses any line with
 * shell punctuation these shapes never need — the desktop
 * proof checks every builder's output against that refusal
 * list, so the two can never drift apart.
 *
 * Pure (no Android classes) for the desktop proof.
 */
public final class PrivCommands {

    private PrivCommands() {
    }

    /** A plausible Android package name, and nothing else. */
    public static boolean isValidPackage(String pkg) {
        if (pkg == null || pkg.length() < 3 || pkg.length() > 128) return false;
        boolean dot = false;
        for (int i = 0; i < pkg.length(); i++) {
            char c = pkg.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '_' || c == '.';
            if (!ok) return false;
            if (c == '.') {
                dot = true;
                if (i == 0 || i == pkg.length() - 1) return false;
            }
        }
        char first = pkg.charAt(0);
        boolean firstOk = (first >= 'a' && first <= 'z')
                || (first >= 'A' && first <= 'Z');
        return dot && firstOk;
    }

    /** A plausible CPU governor name ("performance", "schedutil"…). */
    public static boolean isValidGovernor(String name) {
        if (name == null || name.isEmpty() || name.length() > 32) return false;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    /** A path inside the app's own storage: no spaces, no
     *  shell punctuation beyond '/' '.' '_' '-'. (v0.9: '~'
     *  and '=' join — install paths under /data/app carry
     *  both, "/data/app/~~…/pkg-…==/base.apk"; mid-word,
     *  where the shell gives '~' no special meaning.) */
    public static boolean isValidPath(String path) {
        if (path == null || path.length() < 2 || path.length() > 200) return false;
        if (path.charAt(0) != '/') return false;
        for (int i = 0; i < path.length(); i++) {
            char c = path.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '/' || c == '.'
                    || c == '_' || c == '-' || c == '~' || c == '=';
            if (!ok) return false;
        }
        return true;
    }

    // ------------------------------------------------------------------

    public static String forceStop(String pkg) {
        return isValidPackage(pkg) ? "am force-stop " + pkg : null;
    }

    public static String gfxFramestats(String pkg) {
        return isValidPackage(pkg)
                ? "dumpsys gfxinfo " + pkg + " framestats" : null;
    }

    /**
     * The full memory dump the Task Manager (v0.8) reads its
     * per-process PSS table from. Read-only, fixed shape —
     * no argument to validate.
     */
    public static String meminfoDump() {
        return "dumpsys meminfo";
    }

    /**
     * Force the display refresh rate through the system
     * settings the OEM game modes use. Two lines: peak and
     * minimum are pinned to the same rate so the panel cannot
     * drop below it. Null when the rate is out of range.
     */
    public static String[] refreshRateSet(int hz) {
        if (hz < 30 || hz > 240) return null;
        return new String[]{
                "settings put system peak_refresh_rate " + hz + ".0",
                "settings put system min_refresh_rate " + hz + ".0"};
    }

    public static String[] refreshRateClear() {
        return new String[]{
                "settings delete system peak_refresh_rate",
                "settings delete system min_refresh_rate"};
    }

    /** wm density takes a plain dpi number; reset restores
     *  the panel's own density. */
    public static String densitySet(int dpi) {
        if (dpi < 120 || dpi > 960) return null;
        return "wm density " + dpi;
    }

    public static String densityReset() {
        return "wm density reset";
    }

    public static String freeze(String pkg) {
        return isValidPackage(pkg) ? "pm disable " + pkg : null;
    }

    public static String unfreeze(String pkg) {
        return isValidPackage(pkg) ? "pm enable " + pkg : null;
    }

    /**
     * Clear every app's cache: `pm trim-caches` with a size
     * no cache can reach, which frees caches system-wide.
     * Deliberately NOT `pm clear <pkg>` — that wipes an app's
     * data along with its cache, and Gx Galaxy never does
     * that to anyone's game.
     */
    public static String trimAllCaches() {
        return "pm trim-caches 999999999999";
    }

    public static String governorRead(int cpu) {
        if (cpu < 0 || cpu > 15) return null;
        return "cat /sys/devices/system/cpu/cpu" + cpu
                + "/cpufreq/scaling_governor";
    }

    public static String governorSet(int cpu, String name) {
        if (cpu < 0 || cpu > 15 || !isValidGovernor(name)) return null;
        return "echo " + name + " > /sys/devices/system/cpu/cpu" + cpu
                + "/cpufreq/scaling_governor";
    }

    /** A screenshot taken by the shell itself — the way
     *  around FLAG_SECURE screens, which refuse the normal
     *  MediaProjection capture by design. The PNG lands at
     *  the given path (the app's own external folder). */
    public static String screencap(String path) {
        return isValidPath(path) ? "screencap -p " + path : null;
    }

    // Freeform floating (v0.6) --------------------------------

    /** A global-settings key: lowercase words and digits
     *  joined by underscores, nothing else. */
    public static boolean isValidSettingKey(String key) {
        if (key == null || key.length() < 3 || key.length() > 64) {
            return false;
        }
        for (int i = 0; i < key.length(); i++) {
            char c = key.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z')
                    || (c >= '0' && c <= '9') || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    /** A settings value: a short plain token (a number, a
     *  word) — never spaces, never punctuation. */
    public static boolean isValidSettingValue(String value) {
        if (value == null || value.isEmpty() || value.length() > 16) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '-'
                    || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    /** Reads a global setting (prints the value, or the
     *  word "null" when the key was never set). */
    public static String settingsGetGlobal(String key) {
        return isValidSettingKey(key)
                ? "settings get global " + key : null;
    }

    public static String settingsPutGlobal(String key, String value) {
        return isValidSettingKey(key) && isValidSettingValue(value)
                ? "settings put global " + key + " " + value : null;
    }

    /**
     * A launcher activity's class name: letters, digits,
     * dots and underscores, starting with a letter or a dot
     * (a class name relative to its package). Inner-class
     * names with '$' are refused — a launcher activity is a
     * top-level class, and '$' is not on the wire's list.
     */
    public static boolean isValidActivityClass(String cls) {
        if (cls == null || cls.length() < 2 || cls.length() > 192) {
            return false;
        }
        for (int i = 0; i < cls.length(); i++) {
            char c = cls.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '.' || c == '_';
            if (!ok) return false;
        }
        char first = cls.charAt(0);
        return (first >= 'a' && first <= 'z')
                || (first >= 'A' && first <= 'Z') || first == '.';
    }

    /**
     * Starts an app's launcher activity as a freeform
     * window (windowing mode 5) — the small window over the
     * game. -W makes `am` wait and report a Status line, so
     * the caller can tell a launch from a refusal
     * ({@link FreeformLaunch#launchOk}).
     */
    public static String startFreeform(String pkg, String activityClass) {
        if (!isValidPackage(pkg) || !isValidActivityClass(activityClass)) {
            return null;
        }
        return "am start -W -a android.intent.action.MAIN"
                + " -c android.intent.category.LAUNCHER"
                + " --windowingMode " + FreeformLaunch.WINDOWING_MODE_FREEFORM
                + " -n " + pkg + "/" + activityClass;
    }

    /** The recents dump the task-id hunt reads. */
    public static String recentsDump() {
        return "dumpsys activity recents";
    }

    /** Lets a task be resized, then resizes it: the two
     *  halves of putting a floated window at the remembered
     *  bounds. Coordinates are display pixels. */
    public static String taskResizeable(int taskId) {
        return taskId > 0 ? "am task resizeable " + taskId + " true" : null;
    }

    public static String taskResize(int taskId, int left, int top,
                                    int right, int bottom) {
        if (taskId <= 0) return null;
        if (left < 0 || top < 0 || right <= left || bottom <= top) {
            return null;
        }
        if (right > 20000 || bottom > 20000) return null;
        return "am task resize " + taskId + " " + left + " " + top
                + " " + right + " " + bottom;
    }

    // Compile on demand (v0.7) -------------------------------

    /**
     * Compiles a package ahead of time with the speed-profile
     * compiler filter, so its hot methods are AOT-compiled
     * from the profile the system collected instead of being
     * interpreted / JIT-compiled during play. Same package
     * validation as every other builder.
     */
    public static String compileSpeedProfile(String pkg) {
        return isValidPackage(pkg)
                ? "cmd package compile -m speed-profile -f " + pkg : null;
    }

    // Charge control (v0.7) ----------------------------------
    //
    // Stopping the charge while the phone is plugged in lets
    // a long session run off the cable without cooking the
    // battery. There is no standard Android API for it: the
    // kernel exposes a power-supply node, and WHICH node —
    // and which way round its values run — depends on the
    // vendor. The four nodes below are the ones seen in the
    // wild; two read naturally (1 = charging, 0 = stopped)
    // and two are inverted (they are "suspend / disable"
    // switches: 1 = stopped, 0 = charging).
    //
    // Only these exact paths are ever read or written — a
    // caller passes a path it picked from this list, never a
    // string from anywhere else, and an unknown path builds
    // nothing. Whether a node EXISTS on a given phone, and
    // whether the shell may write it, is the caller's check
    // to make: a missing node reads back as no value, which
    // chargeStateFromValue reports as null — unknown — never
    // as a guessed state.

    public static final String[] CHARGE_NODE_PATHS = {
            "/sys/class/power_supply/battery/charging_enabled",
            "/sys/class/power_supply/battery/battery_charging_enabled",
            "/sys/class/power_supply/battery/input_suspend",
            "/sys/class/power_supply/battery/charge_disable"};

    /** True for exactly the known charge-control nodes. */
    public static boolean isValidChargeNode(String path) {
        if (path == null) return false;
        for (String known : CHARGE_NODE_PATHS) {
            if (known.equals(path)) return true;
        }
        return false;
    }

    /** True when the node's value runs inverted: it is a
     *  suspend/disable switch, so 1 means charging stopped. */
    private static boolean chargeNodeInverted(String path) {
        return "/sys/class/power_supply/battery/input_suspend".equals(path)
                || "/sys/class/power_supply/battery/charge_disable"
                        .equals(path);
    }

    /** Reads a charge node's current value. */
    public static String chargeNodeRead(String path) {
        return isValidChargeNode(path) ? "cat " + path : null;
    }

    /** Writes a charge node: charging = true lets the
     *  battery charge, false stops it (the phone keeps
     *  running off the cable where the hardware allows). */
    public static String chargeNodeWrite(String path, boolean charging) {
        if (!isValidChargeNode(path)) return null;
        boolean one = chargeNodeInverted(path) ? !charging : charging;
        return "echo " + (one ? "1" : "0") + " > " + path;
    }

    /**
     * Reads a charge node's state back from its raw printed
     * value: Boolean.TRUE when charging, FALSE when stopped,
     * null for an unknown path or a value that is not a
     * plain "1" / "0" — an unreadable node is an unknown
     * state, never a guess.
     */
    public static Boolean chargeStateFromValue(String path, String rawValue) {
        if (!isValidChargeNode(path) || rawValue == null) return null;
        String v = rawValue.trim();
        if (!v.equals("0") && !v.equals("1")) return null;
        boolean one = v.equals("1");
        return chargeNodeInverted(path) ? !one : one;
    }

    // Hunt Mode (v0.9) ---------------------------------------
    //
    // SurfaceFlinger's colour control, reached with the
    // `service call` lines the decompile study identified:
    // transaction 1015 takes the 4×4 colour matrix (16
    // floats), 1022 takes the saturation. Reset is the
    // identity matrix + saturation 1.0 — see HuntMode for
    // the preset data and the honesty notes (the tint is
    // display-wide while it lasts).

    /** One float as the `service call` tool wants it: a
     *  plain decimal, no exponent, no trailing zeros beyond
     *  one decimal digit ("1.0", "-0.15", "0.92"). */
    public static String sfFloat(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) return null;
        String s = Float.toString(v);
        if (s.indexOf('E') >= 0 || s.indexOf('e') >= 0) return null;
        if (s.endsWith(".0")) return s;
        // Trim a long binary tail (0.15000001-style) to 4
        // decimal places — colour math needs no more.
        int dot = s.indexOf('.');
        if (dot >= 0 && s.length() - dot - 1 > 4) {
            s = s.substring(0, dot + 5);
            while (s.endsWith("0") && s.length() - dot > 2) {
                s = s.substring(0, s.length() - 1);
            }
        }
        return s;
    }

    /** The colour-matrix line for a 16-value matrix, or
     *  null when any value is out of the sane band. */
    public static String surfaceFlingerMatrix(float[] m) {
        if (m == null || m.length != 16) return null;
        StringBuilder sb = new StringBuilder("service call SurfaceFlinger 1015");
        for (float v : m) {
            if (v < -4f || v > 4f) return null;
            String f = sfFloat(v);
            if (f == null) return null;
            sb.append(" f ").append(f);
        }
        return sb.toString();
    }

    /** The saturation line (0 = greyscale, 1 = untouched). */
    public static String surfaceFlingerSaturation(float s) {
        if (s < 0f || s > 3f) return null;
        String f = sfFloat(s);
        return f == null ? null
                : "service call SurfaceFlinger 1022 f " + f;
    }

    /** The two lines that put the display back: identity
     *  matrix, saturation 1.0. */
    public static String[] huntReset() {
        return new String[]{
                surfaceFlingerMatrix(HuntMode.identity16()),
                surfaceFlingerSaturation(1.0f)};
    }

    /** The two lines that apply one Hunt preset. */
    public static String[] huntApply(int preset) {
        if (HuntMode.clampPreset(preset) == HuntMode.OFF) return null;
        return new String[]{
                surfaceFlingerMatrix(HuntMode.matrix16(preset)),
                surfaceFlingerSaturation(HuntMode.saturation(preset))};
    }

    // Kernel depth (v0.9) -------------------------------------
    //
    // Reads and writes for the KernelNodes table only: a
    // path that is not tabled builds nothing, and a write
    // value is validated against the node's kind there.

    /** Reads a tabled kernel node. */
    public static String sysfsRead(String path) {
        return KernelNodes.isReadable(path) ? "cat " + path : null;
    }

    /** Writes a tabled kernel node with a validated value. */
    public static String sysfsWrite(String path, String value) {
        KernelNodes.Kind kind = KernelNodes.kindOf(path);
        if (kind == null
                || !KernelNodes.isValidValue(kind, value)) {
            return null;
        }
        return "echo " + value + " > " + path;
    }

    // Preload (v0.9) ------------------------------------------

    /**
     * Warms a game's installed APK in the page cache by
     * reading it end to end and throwing the bytes away, so
     * the game's first real read comes from RAM instead of
     * storage. The path is the game's own installed base
     * APK (PackageManager's sourceDir), validated like
     * every path here.
     */
    public static String warmApkCache(String apkPath) {
        return isValidPath(apkPath) ? "cat " + apkPath + " > /dev/null" : null;
    }

    // Input injection (Wave 4) --------------------------------
    //
    // The framework tier of the input-mapping family: the
    // platform's own `input` tool, run by the helper. A tap
    // is one command; a macro playback is a sequence of
    // them (see InputMap.shellSteps). Coordinates are
    // screen pixels, bounded to a sane display size; a
    // keyevent is a plain numeric code. Nothing else about
    // the line can vary, so nothing else is validated.

    /** One framework-tier tap at (x, y) screen pixels. */
    public static String inputTap(int x, int y) {
        if (x < 0 || y < 0 || x > 20000 || y > 20000) return null;
        return "input tap " + x + " " + y;
    }

    /** One framework-tier swipe. Duration clamps to
     *  0..10 000 ms (0 = the tool's own default pace). */
    public static String inputSwipe(int x1, int y1, int x2, int y2,
                                    int durationMs) {
        if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0
                || x1 > 20000 || y1 > 20000
                || x2 > 20000 || y2 > 20000) return null;
        if (durationMs < 0 || durationMs > 10000) return null;
        return "input swipe " + x1 + " " + y1 + " " + x2 + " " + y2
                + " " + durationMs;
    }

    /** One framework-tier key event by numeric code
     *  (android.view.KeyEvent codes: 24 = volume up,
     *  25 = volume down, 66 = enter, 4 = back…). */
    public static String inputKeyevent(int code) {
        if (code < 0 || code > 500) return null;
        return "input keyevent " + code;
    }

    // sysctl reads (Wave 4) ----------------------------------
    //
    // Read-only: the only sysctl lines this app ever builds
    // are `cat` reads of the SysctlData table's own paths.
    // There is deliberately no sysctl write builder — the
    // DECIDE item approved reads and a generated recipe,
    // not a new kernel write surface.

    /** Reads one tabled sysctl value. */
    public static String sysctlRead(String name) {
        SysctlData.Key k = SysctlData.keyFor(name);
        return k == null ? null : "cat " + k.path;
    }

    // ANGLE driver selection (Wave 4) ------------------------
    //
    // The two global settings the system reads to pick, per
    // app, between the ANGLE and native GL drivers. The
    // values are parallel comma-separated lists (packages /
    // driver names), so they need their own validation: a
    // package list token by token, a value list token by
    // token, nothing else.

    /** A comma-separated package list (possibly empty). */
    public static boolean isValidPkgCsv(String csv) {
        if (csv == null || csv.length() > 1024) return false;
        if (csv.isEmpty()) return true;
        for (String part : csv.split(",")) {
            if (!isValidPackage(part)) return false;
        }
        return true;
    }

    /** A comma-separated ANGLE driver-value list. */
    public static boolean isValidAngleValuesCsv(String csv) {
        if (csv == null || csv.length() > 1024) return false;
        if (csv.isEmpty()) return true;
        for (String part : csv.split(",")) {
            if (!part.equals(AngleSettings.VALUE_ANGLE)
                    && !part.equals(AngleSettings.VALUE_NATIVE)
                    && !part.equals(AngleSettings.VALUE_DEFAULT)) {
                return false;
            }
        }
        return true;
    }

    /** Writes the ANGLE package list (an empty list clears
     *  the key back to "system decides" for everyone). */
    public static String anglePkgsPut(String pkgsCsv) {
        if (!isValidPkgCsv(pkgsCsv)) return null;
        return pkgsCsv.isEmpty()
                ? "settings delete global " + AngleSettings.KEY_PKGS
                : "settings put global " + AngleSettings.KEY_PKGS
                        + " " + pkgsCsv;
    }

    /** Writes the ANGLE value list, parallel to the
     *  package list. */
    public static String angleValuesPut(String valuesCsv) {
        if (!isValidAngleValuesCsv(valuesCsv)) return null;
        return valuesCsv.isEmpty()
                ? "settings delete global " + AngleSettings.KEY_VALUES
                : "settings put global " + AngleSettings.KEY_VALUES
                        + " " + valuesCsv;
    }
}

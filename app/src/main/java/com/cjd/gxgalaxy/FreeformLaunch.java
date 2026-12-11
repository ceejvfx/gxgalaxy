package com.cjd.gxgalaxy;

/**
 * The pure half of floating a real app through the shell
 * helper (v0.6): reading back what `am start` and
 * `settings get` printed, and finding a task's id in a
 * `dumpsys activity recents` dump so the window can be
 * resized to the remembered bounds.
 *
 * The story: with Shizuku or root live, the helper first
 * switches on the system's freeform support (the two
 * global settings the Taskbar-style launchers use —
 * `enable_freeform_support` and `force_resizable_activities`),
 * remembering each key's prior value before touching it.
 * Then it starts the app's launcher activity with
 * windowing mode FREEFORM (5), so the app opens as a small
 * window over the game instead of taking the screen. The
 * resize to the remembered bounds is best-effort: the
 * recents dump's format varies by phone, so a dump that
 * does not name the task simply leaves the window at the
 * system's own freeform size — still floating.
 *
 * Pure (no Android classes) for the desktop proof; the
 * command lines themselves are built by {@link PrivCommands}.
 */
public final class FreeformLaunch {

    /** WINDOWING_MODE_FREEFORM in ActivityTaskManager. */
    public static final int WINDOWING_MODE_FREEFORM = 5;

    /** The two global settings freeform support hangs off. */
    public static final String KEY_FREEFORM_SUPPORT =
            "enable_freeform_support";
    public static final String KEY_FORCE_RESIZABLE =
            "force_resizable_activities";

    private FreeformLaunch() {
    }

    /**
     * What `settings get global <key>` printed, cleaned up:
     * the value itself, or null when the key was never set
     * (the command prints the word "null") or the output is
     * unusable. The null is what gets remembered as the
     * prior value — restoring later means deleting the key.
     */
    public static String settingValue(String output) {
        if (output == null) return null;
        String v = output.trim();
        if (v.isEmpty() || "null".equals(v)) return null;
        // A get prints exactly one token; anything longer is
        // an error message wearing a value's clothes.
        if (v.length() > 16) return null;
        for (int i = 0; i < v.length(); i++) {
            if (Character.isWhitespace(v.charAt(i))) return null;
        }
        return v;
    }

    /** True when a settings value reads as switched on. */
    public static boolean settingIsOn(String value) {
        return "1".equals(value);
    }

    /** True when the key still needs switching on. */
    public static boolean needsEnable(String value) {
        return !settingIsOn(value);
    }

    /**
     * Did `am start -W … --windowingMode 5` actually launch?
     * The command prints a "Starting: Intent { … }" line and,
     * with -W, a "Status: ok" line; a refusal shows up as an
     * Error/Exception line or a non-zero exit. ("Activity not
     * started … brought to the front" means the app's
     * existing full-screen task came forward instead — that
     * is not a float, so it counts as a no.)
     */
    public static boolean launchOk(ShellProtocol.Result r) {
        if (r == null || r.exitCode != 0 || r.output == null) {
            return false;
        }
        String out = r.output;
        if (!out.contains("Starting:")) return false;
        if (out.contains("Error") || out.contains("Exception")
                || out.contains("not started")) {
            return false;
        }
        return true;
    }

    /**
     * Finds the id of the most recent task belonging to a
     * package in a `dumpsys activity recents` dump, or -1.
     * AOSP prints one line per task like:
     *
     *   * Recent #0: Task{8f3e2d1 #42 type=standard
     *       A=10123:com.example.app U=0 visible=true …}
     *
     * (older phones print TaskRecord{… #42 A=com.example.app
     * …}). A line counts when it names a task AND the
     * package; the first (most recent) match wins. The id
     * is the number after the '#'.
     */
    public static int parseTaskId(String dump, String pkg) {
        if (dump == null || pkg == null || pkg.isEmpty()) return -1;
        String[] lines = dump.split("\n");
        for (String line : lines) {
            int taskAt = line.indexOf("Task");
            if (taskAt < 0 || !line.contains(pkg)) {
                continue;
            }
            // The id's '#' follows the Task{ token — the one
            // in "Recent #0" comes before it and is the
            // recency rank, not the task id.
            int hash = line.indexOf('#', taskAt);
            if (hash < 0) continue;
            int i = hash + 1;
            long id = 0;
            boolean any = false;
            while (i < line.length()) {
                char c = line.charAt(i);
                if (c < '0' || c > '9') break;
                id = id * 10 + (c - '0');
                any = true;
                i++;
                if (id > 1_000_000) return -1;
            }
            if (any && id > 0) return (int) id;
        }
        return -1;
    }
}

package com.cjd.gxgalaxy;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Access mode capability matrix: for each of the three
 * ways in (Non-root, Shizuku, Root), what every Gx Galaxy
 * feature can honestly do — the same table the Access mode
 * page shows, so the page and the code can never drift
 * apart. The rows describe each mode's CAPABILITY; which
 * marks are actually live right now depends on the tier
 * that answers — see {@link PrivCaps#effectiveMark}, which
 * folds the live tier into this table.
 *
 * Marks:
 *   WORKS   — the feature does its full job in this mode.
 *   LIMITED — it works with a real, stated limit.
 *   NEEDS   — the feature itself needs a stronger mode;
 *             the note says what it falls back to here.
 *   INACTIVE — capability exists in this mode, but that
 *             mode is not the way in right now (set by
 *             PrivCaps, never by a row itself).
 *
 * Pure logic, no Android imports, so the desktop test
 * suite can verify the matrix covers every feature
 * exactly once.
 */
public final class AccessMatrix {

    public enum Mode { NON_ROOT, SHIZUKU, ROOT }

    public enum Mark { WORKS, LIMITED, NEEDS, INACTIVE, NOT_IN_BUILD }

    public static final class Row {
        public final String feature;
        public final Mark[] marks;
        public final String[] notes;

        Row(String feature, Mark nonRoot, String nonRootNote,
            Mark shizuku, String shizukuNote, Mark root, String rootNote) {
            this.feature = feature;
            this.marks = new Mark[]{nonRoot, shizuku, root};
            this.notes = new String[]{nonRootNote, shizukuNote, rootNote};
        }

        public Mark mark(Mode mode) {
            return marks[mode.ordinal()];
        }

        public String note(Mode mode) {
            return notes[mode.ordinal()];
        }
    }

    /** Every feature the matrix must cover, in display order. */
    public static final String[] REQUIRED_FEATURES = {
            "Game library",
            "Boost",
            "True FPS meter",
            "Chips (Hz / ping / temperature)",
            "Crosshair",
            "Record & screenshot",
            "Floating apps & mini tools",
            "Game Focus (DND & quick reply)",
            "Network guard",
            "Macros & key mapping",
            "Force refresh rate",
            "Per-app DPI",
            "Freeze apps",
            "Clear all caches",
            "Performance governor",
            "FLAG_SECURE screenshot",
            "Event-driven game detection",
            "Hunt Mode lens",
            "Kernel depth",
            "Max+ mode",
            "Helper tap injection",
            "Texture Quality (ANGLE)",
            "Frame Generation",
            "Virtual-display floating windows",
    };

    private static final String NEEDS_HELPER =
            "Needs the Shizuku or Root helper — until then this "
                    + "stays off and everything else works as usual.";

    public static final List<Row> ROWS = buildRows();

    private static List<Row> buildRows() {
        List<Row> r = new ArrayList<>();
        r.add(new Row("Game library",
                Mark.WORKS, "Reads your installed games and playtime. No helper needed.",
                Mark.WORKS, "Same as Non-root.",
                Mark.WORKS, "Same as Non-root."));
        r.add(new Row("Boost",
                Mark.LIMITED, "Boost & Play frees memory the public way. Performance mode also force-stops background apps one by one through App Info (the accessibility parade) — Safe list and system apps are always skipped.",
                Mark.WORKS, "One tap force-stops background apps through the shell helper — no parade, no App Info screens. The result says how many were stopped.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("True FPS meter",
                Mark.NEEDS, NEEDS_HELPER + " The FPS chip shows your screen's refresh rate (Hz) meanwhile — never dressed up as FPS.",
                Mark.WORKS, "Reads the game's real frame times (dumpsys gfxinfo framestats) through Shizuku — the FPS chip shows true frames per second.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Chips (Hz / ping / temperature)",
                Mark.WORKS, "Refresh rate, network ping and battery temperature — all readable without a helper.",
                Mark.WORKS, "Same as Non-root.",
                Mark.WORKS, "Same as Non-root."));
        r.add(new Row("Crosshair",
                Mark.WORKS, "Drawn over the game. No helper needed.",
                Mark.WORKS, "Same as Non-root.",
                Mark.WORKS, "Same as Non-root."));
        r.add(new Row("Record & screenshot",
                Mark.WORKS, "Uses Android's screen capture, with your OK each session. Screens that block capture stay blocked — see the FLAG_SECURE row.",
                Mark.WORKS, "Same capture as Non-root; blocked screens can use the helper's own screenshot (FLAG_SECURE row).",
                Mark.WORKS, "Same as Shizuku."));
        r.add(new Row("Floating apps & mini tools",
                Mark.LIMITED, "Real apps float only on phones with freeform windows turned on; the built-in mini tools (notes, calculator, timer, mini browser) always work.",
                Mark.LIMITED, "Same freeform rule — the helper cannot force a phone to support freeform windows.",
                Mark.LIMITED, "Same freeform rule — the helper cannot force a phone to support freeform windows."));
        r.add(new Row("Game Focus (DND & quick reply)",
                Mark.WORKS, "Do Not Disturb and held notifications while you play, restored when you stop. Needs DND access + notification access — no helper.",
                Mark.WORKS, "Same as Non-root.",
                Mark.WORKS, "Same as Non-root."));
        r.add(new Row("Network guard",
                Mark.WORKS, "A local VPN keeps other apps off the network during a game. No helper needed.",
                Mark.WORKS, "Same as Non-root.",
                Mark.WORKS, "Same as Non-root."));
        r.add(new Row("Macros & key mapping",
                Mark.WORKS, "Runs through the accessibility service. The in-app warning stands: some games ban macros — your call.",
                Mark.WORKS, "Runs through the accessibility service, or — with the helper live — as injected taps through the helper's input tool (see Helper tap injection). The ban warning stands either way.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Force refresh rate",
                Mark.NEEDS, NEEDS_HELPER,
                Mark.LIMITED, "Pins the peak and minimum refresh rate in system settings while you play. Phones that honour those settings follow them; some makers' panels ignore them.",
                Mark.LIMITED, "Same as Shizuku, through the root helper."));
        r.add(new Row("Per-app DPI",
                Mark.NEEDS, NEEDS_HELPER,
                Mark.LIMITED, "Honest shape: Android's density is device-wide, so picking a DPI on a game's page applies it while that game runs and puts it back when you stop. Set from the game's page.",
                Mark.LIMITED, "Same as Shizuku, through the root helper."));
        r.add(new Row("Freeze apps",
                Mark.NEEDS, NEEDS_HELPER,
                Mark.WORKS, "Freezes an app (pm disable) so it cannot run at all, and thaws it back (pm enable) — from a game's page. A frozen app's icon greys out in your launcher until thawed.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Clear all caches",
                Mark.LIMITED, "Clears Gx Galaxy's own cache only — Android does not let one app clear another's cache without a helper. Never touches app data.",
                Mark.WORKS, "Asks the system to trim every app's cache (pm trim-caches). Cache only — never app data, never your saves.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Performance governor",
                Mark.NEEDS, NEEDS_HELPER,
                Mark.NEEDS, "The Shizuku shell user cannot write the CPU governor — this one is Root-only. Gx Galaxy leaves the governor alone in this mode.",
                Mark.WORKS, "Sets the CPU governor to performance from Settings. Heat warning stands: performance holds top clocks and can make the phone hot — Balance is the everyday pick."));
        r.add(new Row("FLAG_SECURE screenshot",
                Mark.NEEDS, "Screens that block capture (banking screens, some login pages) stay blocked without a helper — by Android's design.",
                Mark.WORKS, "The shell's own screencap sees screens that refuse the normal capture. When a normal screenshot comes back black, Gx Galaxy retakes it this way.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Event-driven game detection",
                Mark.LIMITED, "The watcher polls usage stats every 2 seconds. It works — it just notices a game a moment after it opens, and it needs usage access.",
                Mark.WORKS, "The helper registers a process observer with ActivityManager, so a game opening or closing is pushed to Gx Galaxy the moment it happens — no polling, and no usage access needed for detection itself. If registration fails on a phone, the watcher falls back to polling and the watcher card says which is live.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Hunt Mode lens",
                Mark.NEEDS, NEEDS_HELPER,
                Mark.WORKS, "Writes a colour matrix and a saturation value into SurfaceFlinger for the session: the whole display takes the preset's tint while the game runs — it is not an overlay — and the identity reset lands when the session ends (or at the next launch, if a session died first).",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Kernel depth",
                Mark.NEEDS, NEEDS_HELPER,
                Mark.NEEDS, "The Shizuku shell user cannot write /sys or /proc/sys nodes on most phones — Gx Galaxy does not try, and reports the nodes as unavailable.",
                Mark.WORKS, "GPU governor and frequency readouts (on phones whose kernel exposes them), the I/O scheduler pick and the TCP congestion pick — each set with the value found first saved for restore. A node a phone does not expose reads as unavailable, never as a guess."));
        r.add(new Row("Max+ mode",
                Mark.LIMITED, "The fourth tier runs without a helper too — fastest cadence, screen awake, Game Focus and the parade — but the governor, the forced refresh rate and the Hunt lens stay helper-only, and the Thermal Advance critical cut-off (drop to Balance at 48 °C) is armed in Max+ in every mode.",
                Mark.LIMITED, "Everything in Max+ except the CPU governor, which is Root-only: forced refresh, Hunt lens and the parade all run through Shizuku. The 48 °C cut-off is armed and cannot be switched off in this tier.",
                Mark.WORKS, "The full tier: performance governor, the panel's best refresh rate forced, the Hunt lens, keep-awake and the parade — with the Thermal Advance cut-off armed at 48 °C, always."));
        r.add(new Row("Helper tap injection",
                Mark.NEEDS, "Trigger buttons and macro playback fall back to the accessibility service's gestures — the same taps, through Android's accessibility door. The in-app warning stands: some games ban automation.",
                Mark.WORKS, "The helper runs the platform's own input tool (input tap / swipe / keyevent): trigger buttons fire real taps, rapid fire repeats them, and a macro can play back as a sequence of injected taps. Single-pointer and one command per tap — coarser than a native merged touch stream (see the virtual-display row's note for what is not shipped), but real.",
                Mark.WORKS, "Same as Shizuku, through the root helper."));
        r.add(new Row("Texture Quality (ANGLE)",
                Mark.NEEDS, NEEDS_HELPER + " Without one, the system picks each game's GL driver and Gx Galaxy leaves it alone.",
                Mark.LIMITED, "The real, public slice: per game, the helper writes the system's own ANGLE driver-selection settings (angle_gl_driver_selection_pkgs / values), so an OpenGL ES game can be told to render through ANGLE or stay native. It is a DRIVER choice, not a texture-quality dial — and Vulkan games ignore the lists entirely. The beta-grade ANGLE feature-override writes the reference app uses are not shipped: they are per-ROM and unstable, and Gx Galaxy does not pretend otherwise.",
                Mark.LIMITED, "Same as Shizuku, through the root helper."));
        r.add(new Row("Frame Generation",
                Mark.NOT_IN_BUILD, "True frame generation — inventing in-between frames — needs vendor/system support: a graphics layer hooked into the phone's rendering, plus a per-device module. An app cannot add it, and Gx Galaxy does not fake it: there is no frame-generation switch anywhere in this app, only this note.",
                Mark.NOT_IN_BUILD, "Same in every mode: frame generation needs vendor/system support an app cannot add. Not shipped, not faked.",
                Mark.NOT_IN_BUILD, "Same in every mode: frame generation needs vendor/system support an app cannot add. Not shipped, not faked."));
        r.add(new Row("Virtual-display floating windows",
                Mark.NOT_IN_BUILD, "The reference app floats games on a private virtual display hosted by a shell-side server built on non-public display APIs. Gx Galaxy's helper runs only public shell commands, so that route is not shipped — the Floating apps row above (freeform windows) is the floating route that exists here.",
                Mark.NOT_IN_BUILD, "Same in every mode: a private virtual display needs a shell-side display server on non-public APIs; the helper's public-command rule rules it out. Freeform floating is the shipped route.",
                Mark.NOT_IN_BUILD, "Same in every mode: a private virtual display needs a shell-side display server on non-public APIs; the helper's public-command rule rules it out. Freeform floating is the shipped route."));
        return r;
    }

    /** True when ROWS lines up exactly with
     *  REQUIRED_FEATURES (the desktop proof checks this). */
    public static boolean rowsChecked() {
        if (ROWS.size() != REQUIRED_FEATURES.length) return false;
        for (int i = 0; i < ROWS.size(); i++) {
            if (!REQUIRED_FEATURES[i].equals(ROWS.get(i).feature)) return false;
        }
        return true;
    }

    /** The row for one feature name, or null. */
    public static Row rowFor(String feature) {
        for (Row r : ROWS) {
            if (r.feature.equals(feature)) return r;
        }
        return null;
    }

    /** Mode display names, in the page's words. */
    public static String modeName(Mode mode) {
        switch (mode) {
            case SHIZUKU: return "Shizuku";
            case ROOT: return "Root";
            default: return "Non-root";
        }
    }

    /** Every feature name the matrix knows (for tests). */
    public static List<String> featureNames() {
        List<String> out = new ArrayList<>();
        for (Row r : ROWS) out.add(r.feature);
        return out;
    }

    static List<String> requiredList() {
        return Arrays.asList(REQUIRED_FEATURES);
    }
}

package com.cjd.gxgalaxy;

/**
 * Texture Quality via ANGLE (Wave 4) — the honest slice.
 *
 * What genuinely exists on Android: the global settings
 * `angle_gl_driver_selection_pkgs` and
 * `angle_gl_driver_selection_values` — two parallel
 * comma-separated lists the system itself reads to decide,
 * per app, whether OpenGL ES runs through ANGLE (Google's
 * GL-on-Vulkan translator) or the native driver. Android's
 * own developer tooling writes exactly these keys.
 *
 * What does NOT exist as a public setting: per-game
 * texture-detail levels. ZKMNEXT's Texture Quality writes
 * ANGLE feature overrides through its privileged backend;
 * the overrides are beta-grade, per-ROM, and only ever
 * touch OpenGL-ES-through-ANGLE rendering — a Vulkan game
 * ignores the whole mechanism. Gx Galaxy ships the part
 * that is real on stock mechanisms — the per-game ANGLE
 * driver choice — labels it as a driver choice (not a
 * texture-quality dial), and marks everything beyond it
 * unavailable. No invented toggles.
 *
 * Pure: the parallel-list editing and the per-package
 * status are desktop-tested; the shell lines are built by
 * {@link PrivCommands}.
 */
public final class AngleSettings {

    public static final String KEY_PKGS = "angle_gl_driver_selection_pkgs";
    public static final String KEY_VALUES = "angle_gl_driver_selection_values";

    public static final String VALUE_ANGLE = "angle";
    public static final String VALUE_NATIVE = "native";
    public static final String VALUE_DEFAULT = "default";

    /** Status of one package in the lists. */
    public static final int ABSENT = 0;
    public static final int ANGLE = 1;
    public static final int NATIVE = 2;
    public static final int OTHER = 3;

    private AngleSettings() {
    }

    private static String[] split(String csv) {
        if (csv == null) return new String[0];
        String s = csv.trim();
        if (s.isEmpty() || s.equals("null")) return new String[0];
        return s.split(",");
    }

    private static String join(String[] parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(parts[i]);
        }
        return sb.toString();
    }

    /** The status of one package: ANGLE / NATIVE / OTHER
     *  (listed with a value we do not write) / ABSENT. */
    public static int statusOf(String pkgsCsv, String valuesCsv,
                               String pkg) {
        if (pkg == null) return ABSENT;
        String[] pkgs = split(pkgsCsv);
        String[] values = split(valuesCsv);
        for (int i = 0; i < pkgs.length; i++) {
            if (pkgs[i].equals(pkg)) {
                String v = i < values.length ? values[i] : "";
                if (VALUE_ANGLE.equals(v)) return ANGLE;
                if (VALUE_NATIVE.equals(v)) return NATIVE;
                return OTHER;
            }
        }
        return ABSENT;
    }

    /**
     * The new {pkgs, values} pair with one package's driver
     * choice set ("angle" / "native"), or removed when
     * value is null — the "system decides" state. The two
     * lists stay parallel and the package appears at most
     * once; other packages' entries are untouched, in their
     * stored order. Returns null for an invalid package or
     * value.
     */
    public static String[] withChoice(String pkgsCsv, String valuesCsv,
                                      String pkg, String value) {
        if (!PrivCommands.isValidPackage(pkg)) return null;
        if (value != null && !value.equals(VALUE_ANGLE)
                && !value.equals(VALUE_NATIVE)
                && !value.equals(VALUE_DEFAULT)) {
            return null;
        }
        String[] pkgs = split(pkgsCsv);
        String[] values = split(valuesCsv);
        java.util.List<String> outPkgs = new java.util.ArrayList<>();
        java.util.List<String> outVals = new java.util.ArrayList<>();
        for (int i = 0; i < pkgs.length; i++) {
            if (pkgs[i].equals(pkg)) continue; // re-added below
            outPkgs.add(pkgs[i]);
            outVals.add(i < values.length ? values[i] : VALUE_DEFAULT);
        }
        if (value != null) {
            outPkgs.add(pkg);
            outVals.add(value);
        }
        return new String[]{
                join(outPkgs.toArray(new String[0])),
                join(outVals.toArray(new String[0]))};
    }

    /** Plain words for a status, as the game page shows it. */
    public static String statusName(int status) {
        switch (status) {
            case ANGLE: return "ANGLE (through Vulkan)";
            case NATIVE: return "Native driver (forced)";
            case OTHER: return "Listed with a custom value";
            default: return "System decides (not listed)";
        }
    }
}

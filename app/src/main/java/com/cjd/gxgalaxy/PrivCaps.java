package com.cjd.gxgalaxy;

/**
 * The capability model the whole app consults: which
 * privileged way in — if any — is live right now, and what
 * that means for the Access mode matrix.
 *
 * The tiers are ordered by strength: a live Root helper can
 * do everything a live Shizuku helper can, and both sit
 * above plain Non-root. The user picks ONE way in on the
 * Access mode page (the family pattern); the live tier is
 * that pick, when the helper actually answers. Nothing here
 * pretends: a picked-but-not-running Shizuku is tier NONE,
 * and every feature falls back to its Non-root behaviour.
 *
 * Pure (no Android classes) so the desktop proof can check
 * the tier math and the capability → matrix mapping. The
 * Android side (detection, backends) lives in PrivAccess.
 */
public final class PrivCaps {

    /** The live privileged tier, weakest first. */
    public enum Tier { NONE, SHIZUKU, ROOT }

    /** The picked-mode strings (stored by PrivAccess; kept
     *  here so this class stays free of Android imports). */
    public static final String MODE_NOROOT = "noroot";
    public static final String MODE_SHIZUKU = "shizuku";
    public static final String MODE_ROOT = "root";

    private PrivCaps() {
    }

    public static int strength(Tier tier) {
        return tier == null ? 0 : tier.ordinal();
    }

    public static int strength(AccessMatrix.Mode mode) {
        return mode == null ? 0 : mode.ordinal();
    }

    /**
     * The live tier for a picked mode and the two helpers'
     * readiness. Readiness means "the helper is up and has
     * granted us" — detection details live in PrivAccess;
     * this is only the arithmetic.
     */
    public static Tier liveTier(String pickedMode,
                                boolean shizukuReady,
                                boolean rootReady) {
        if (MODE_SHIZUKU.equals(pickedMode)) {
            return shizukuReady ? Tier.SHIZUKU : Tier.NONE;
        }
        if (MODE_ROOT.equals(pickedMode)) {
            return rootReady ? Tier.ROOT : Tier.NONE;
        }
        return Tier.NONE;
    }

    /** True when a shell helper is live at the given tier or
     *  stronger — the check the privileged features make. */
    public static boolean shellLive(Tier live) {
        return strength(live) >= strength(Tier.SHIZUKU);
    }

    /**
     * The mark the Access matrix shows for one feature and
     * mode, given the live tier. A mode at or below the live
     * tier shows the row's own mark (what that mode can do);
     * a mode above the live tier reads INACTIVE — it is a
     * real capability, just not the way in right now.
     */
    public static AccessMatrix.Mark effectiveMark(
            AccessMatrix.Row row, AccessMatrix.Mode mode, Tier live) {
        if (row == null || mode == null) return AccessMatrix.Mark.INACTIVE;
        // A feature that is not in the build at all (Wave 4's
        // honest notes: frame generation, virtual displays)
        // reads NOT_IN_BUILD in every mode — it is not
        // "inactive", it does not exist, whatever the tier.
        if (row.mark(mode) == AccessMatrix.Mark.NOT_IN_BUILD) {
            return AccessMatrix.Mark.NOT_IN_BUILD;
        }
        if (strength(live) >= strength(mode)) return row.mark(mode);
        return AccessMatrix.Mark.INACTIVE;
    }

    /** The note under an effective mark: the row's own note
     *  when the mode is live, a plain "not the way in" line
     *  when it is not. */
    public static String effectiveNote(
            AccessMatrix.Row row, AccessMatrix.Mode mode, Tier live) {
        if (row == null || mode == null) return "";
        if (row.mark(mode) == AccessMatrix.Mark.NOT_IN_BUILD) {
            return row.note(mode);
        }
        if (strength(live) >= strength(mode)) return row.note(mode);
        if (mode == AccessMatrix.Mode.SHIZUKU) {
            return "Shizuku is not the active way in right now. "
                    + "Set it up above and pick \u201cUse Shizuku\u201d.";
        }
        if (mode == AccessMatrix.Mode.ROOT) {
            return "Root is not the active way in right now. "
                    + "Set it up above and pick \u201cUse Root\u201d.";
        }
        return row.note(mode);
    }
}

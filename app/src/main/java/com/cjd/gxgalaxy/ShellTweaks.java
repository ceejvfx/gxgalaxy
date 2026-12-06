package com.cjd.gxgalaxy;

import android.content.Context;

/**
 * The shell tweaks more than one screen needs (v0.9):
 * today, the CPU governor — Settings' Shell tools set it
 * by hand, and Max+ sessions set it at session start and
 * restore it at session end. One implementation, so the
 * save-the-found-value-first rule can never drift between
 * the two callers.
 *
 * Root tier only (the Shizuku shell user cannot write the
 * governor — the Access matrix says so). Every method is
 * blocking (helper round-trips): background threads only.
 * Return values report what actually happened; a refused
 * write is a false / 0, never a dressed-up success.
 */
public final class ShellTweaks {

    private static final String KEY_GOV_SAVED = "gov_saved";

    private ShellTweaks() {
    }

    /** The governor name a restore would write, or null
     *  when none was saved. */
    public static String savedGovernor(Context ctx) {
        return GxStore.of(ctx).get(KEY_GOV_SAVED);
    }

    /**
     * Saves cpu0's current governor the first time (the
     * value Restore will write back), then sets
     * "performance" on every CPU the helper can reach.
     * Returns how many CPUs accepted the write.
     */
    public static int applyPerformanceGovernor(Context ctx) {
        GxStore store = GxStore.of(ctx);
        try {
            PrivBackend b = PrivAccess.backend(ctx);
            if (store.get(KEY_GOV_SAVED) == null) {
                ShellProtocol.Result cur = b.exec(
                        PrivCommands.governorRead(0));
                if (cur != null && cur.exitCode == 0
                        && cur.output != null
                        && PrivCommands.isValidGovernor(
                                cur.output.trim())) {
                    store.put(KEY_GOV_SAVED, cur.output.trim());
                }
            }
            return setGovernorAll(ctx, "performance");
        } catch (Throwable failed) {
            PrivAccess.invalidate();
            return 0;
        }
    }

    /** Writes one governor name on every CPU the helper
     *  can reach; returns how many accepted it. */
    public static int setGovernorAll(Context ctx, String name) {
        if (!PrivCommands.isValidGovernor(name)) return 0;
        int done = 0;
        try {
            PrivBackend b = PrivAccess.backend(ctx);
            for (int cpu = 0; cpu < 8; cpu++) {
                String cmd = PrivCommands.governorSet(cpu, name);
                if (cmd == null) continue;
                try {
                    ShellProtocol.Result r = b.exec(cmd);
                    if (r != null && r.exitCode == 0) done++;
                } catch (Exception ignored) {
                }
            }
        } catch (Throwable failed) {
            PrivAccess.invalidate();
        }
        return done;
    }

    /**
     * Writes the saved governor back and clears the saved
     * value. False when there is nothing saved or no CPU
     * accepted the write.
     */
    public static boolean restoreGovernor(Context ctx) {
        String saved = savedGovernor(ctx);
        if (saved == null) return false;
        int done = setGovernorAll(ctx, saved);
        if (done > 0) {
            GxStore.of(ctx).put(KEY_GOV_SAVED, null);
            return true;
        }
        return false;
    }
}

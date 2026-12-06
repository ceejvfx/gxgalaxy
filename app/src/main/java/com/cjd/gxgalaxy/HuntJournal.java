package com.cjd.gxgalaxy;

import android.content.Context;

/**
 * The Hunt Mode journal (v0.9): one stored line — which
 * game, if any, currently has the colour lens applied.
 *
 * The lens lives in SurfaceFlinger, outside the app, so if
 * a session ends abnormally (the app is killed, the phone
 * reboots the overlay away) the tint could outlive the
 * session that applied it. The journal is the guard: the
 * overlay marks the journal when it applies a preset and
 * clears it when it writes the identity reset, and
 * {@link #restoreIfLeftOn} — called when the watcher
 * starts and when the app opens — puts the display back
 * whenever it finds the journal still marked with no
 * session running. A reset that cannot run (no helper
 * live) leaves the journal marked, so the next launch
 * with a helper tries again; nothing pretends the display
 * was restored when it was not.
 */
public final class HuntJournal {

    private static final String KEY = "hunt_left_on";

    private HuntJournal() {
    }

    /** The package the lens is marked applied for, or
     *  null when the display is (as far as we know) clean. */
    public static String leftOnPkg(Context ctx) {
        String v = GxStore.of(ctx).get(KEY);
        return v == null || v.isEmpty() ? null : v;
    }

    public static void markApplied(Context ctx, String pkg) {
        GxStore.of(ctx).put(KEY, pkg == null ? "" : pkg);
    }

    public static void markCleared(Context ctx) {
        GxStore.of(ctx).put(KEY, "");
    }

    /**
     * If the journal says a lens was left on, reset the
     * display through the helper on a side thread. Safe to
     * call from anywhere; a no-op when the journal is
     * clean or a session is visibly running.
     */
    public static void restoreIfLeftOn(final Context ctx) {
        final String pkg = leftOnPkg(ctx);
        if (pkg == null) return;
        if (OverlayService.sessionShown) return;
        new Thread(() -> {
            try {
                if (!PrivCaps.shellLive(PrivAccess.liveTier(ctx))) {
                    return; // stays marked; a later launch retries
                }
                PrivBackend b = PrivAccess.backend(ctx);
                String[] lines = PrivCommands.huntReset();
                boolean ok = lines != null;
                if (lines != null) {
                    for (String c : lines) {
                        ShellProtocol.Result r = b.exec(c);
                        if (r == null || r.exitCode != 0) ok = false;
                    }
                }
                if (ok) markCleared(ctx);
            } catch (Throwable failed) {
                PrivAccess.invalidate();
            }
        }, "gx-hunt-restore").start();
    }
}

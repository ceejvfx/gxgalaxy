package com.cjd.gxgalaxy;

import android.content.Context;
import android.content.pm.PackageManager;

import java.io.IOException;

import rikka.shizuku.Shizuku;

/**
 * Gx Galaxy's privileged access: which way in the user
 * picked (Non-root by default — the app is fully functional
 * without any helper), detection for Shizuku and root, and
 * the cached shell backend the features share.
 *
 * Ported from the family's working stack (K-Task ZJ /
 * Pack by CJVFX): a tiny length-prefixed protocol over pipes
 * to a helper process — under root, a plain-Java helper
 * started through `su` + app_process; under Shizuku, a user
 * service inside Shizuku's shell process. Both end up as
 * the same {@link PrivBackend} here.
 *
 * Defensive rules (the crash-audit discipline):
 *   - backend calls BLOCK (process spawn, binder bind) —
 *     callers stay off the main thread;
 *   - a helper that fails is invalidated, and the caller
 *     degrades to the Non-root path with a plain note;
 *   - Shizuku permission denial is a state, never an error.
 */
public final class PrivAccess {

    public static final String MODE_NOROOT = PrivCaps.MODE_NOROOT;
    public static final String MODE_SHIZUKU = PrivCaps.MODE_SHIZUKU;
    public static final String MODE_ROOT = PrivCaps.MODE_ROOT;

    private static final String KEY_MODE = "access_mode";
    private static final String KEY_ROOT_AVAILABLE = "root_available";
    private static final String KEY_ROOT_CHECKED_AT = "root_checked_at";
    private static final long ROOT_CHECK_TTL_MS = 5 * 60 * 1000L;

    /** Shizuku states, in plain words for the Access page. */
    public enum ShizukuStatus {
        NOT_INSTALLED, NOT_RUNNING, NEEDS_PERMISSION, READY
    }

    private static volatile PrivBackend cached;
    private static volatile ShizukuStatus cachedShizuku;
    private static volatile long cachedShizukuAt;

    private PrivAccess() {
    }

    // The picked way in ------------------------------------------------

    public static String mode(Context ctx) {
        String m = GxStore.of(ctx).get(KEY_MODE);
        if (MODE_SHIZUKU.equals(m) || MODE_ROOT.equals(m)) return m;
        return MODE_NOROOT;
    }

    public static void setMode(Context ctx, String mode) {
        GxStore.of(ctx).put(KEY_MODE,
                mode == null ? MODE_NOROOT : mode);
        invalidate();
    }

    /** The live capability tier right now: the picked mode,
     *  when its helper actually answers. Detection here is
     *  the cached status (cheap) — refresh it from a
     *  background thread before trusting a "not live". */
    public static PrivCaps.Tier liveTier(Context ctx) {
        String m = mode(ctx);
        if (MODE_SHIZUKU.equals(m)) {
            return shizukuStatusCached(ctx) == ShizukuStatus.READY
                    ? PrivCaps.Tier.SHIZUKU : PrivCaps.Tier.NONE;
        }
        if (MODE_ROOT.equals(m)) {
            return rootAvailableCached(ctx)
                    ? PrivCaps.Tier.ROOT : PrivCaps.Tier.NONE;
        }
        return PrivCaps.Tier.NONE;
    }

    // Backends ---------------------------------------------------------

    /**
     * The shared backend for the picked mode, connecting on
     * first use. Throws IOException with a plain-English
     * reason when the picked way in is not usable — callers
     * catch it, invalidate, and degrade. Never call on the
     * main thread.
     */
    public static synchronized PrivBackend backend(Context ctx)
            throws IOException {
        PrivBackend b = cached;
        if (b != null) {
            try {
                b.ping();
                return b;
            } catch (Exception dead) {
                closeQuietly(b);
                cached = null;
            }
        }
        String m = mode(ctx);
        if (MODE_SHIZUKU.equals(m)) {
            // The backends connect lazily — the first ping is
            // what actually binds / spawns, and it throws the
            // plain-English reason when it cannot.
            ShizukuBackend sb = new ShizukuBackend(ctx);
            sb.ping();
            cached = sb;
            return sb;
        }
        if (MODE_ROOT.equals(m)) {
            RootBackend rb = new RootBackend(
                    ctx.getApplicationInfo().sourceDir);
            rb.ping();
            rememberRootCheck(ctx, true);
            cached = rb;
            return rb;
        }
        throw new IOException("Non-root mode is on — the shell "
                + "helper is not used.");
    }

    /** Drop the cached backend (after a failure, or when the
     *  picked mode changes). The next use reconnects. */
    public static synchronized void invalidate() {
        closeQuietly(cached);
        cached = null;
    }

    // Event stream (Wave 3) -------------------------------------

    private static ShizukuBackend eventShizuku;

    /**
     * Opens the helper's event stream (see {@link EventClient})
     * for the picked mode, or returns null when the mode is
     * Non-root or the helper cannot observe — the watcher
     * then polls, and the Access page says so. The stream
     * runs over its OWN helper connection, apart from the
     * exec conversation, and the caller owns closing it.
     * Blocks while connecting: background thread only.
     */
    public static EventClient openEvents(Context ctx) {
        String m = mode(ctx);
        try {
            if (MODE_ROOT.equals(m)) {
                return new RootBackend(
                        ctx.getApplicationInfo().sourceDir).openEvents();
            }
            if (MODE_SHIZUKU.equals(m)) {
                ShizukuBackend sb = eventShizuku;
                if (sb == null) {
                    sb = new ShizukuBackend(ctx);
                    eventShizuku = sb;
                }
                return sb.openEvents();
            }
        } catch (Exception unavailable) {
            return null;
        }
        return null;
    }

    private static void closeQuietly(PrivBackend b) {
        if (b == null) return;
        try {
            b.close();
        } catch (Exception ignored) {
        }
    }

    /**
     * Run one command through the live backend, or return
     * null when no helper is live or the command fails.
     * The never-throw convenience the features use: null
     * means "degrade to the Non-root path". Background
     * thread only.
     */
    public static ShellProtocol.Result execOrNull(Context ctx,
                                                  String command) {
        if (command == null) return null;
        try {
            return backend(ctx).exec(command);
        } catch (Exception failed) {
            invalidate();
            return null;
        }
    }

    // Shizuku detection --------------------------------------------------

    public static boolean shizukuInstalled(Context ctx) {
        try {
            ctx.getPackageManager().getPackageInfo(
                    "moe.shizuku.privileged.api", 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    /** The live Shizuku state. Touches the binder — call
     *  from a background thread, then read the cached copy
     *  anywhere. */
    public static ShizukuStatus shizukuStatus(Context ctx) {
        ShizukuStatus s;
        if (!shizukuInstalled(ctx)) {
            s = ShizukuStatus.NOT_INSTALLED;
        } else {
            try {
                if (!Shizuku.pingBinder()) {
                    s = ShizukuStatus.NOT_RUNNING;
                } else if (Shizuku.checkSelfPermission()
                        != PackageManager.PERMISSION_GRANTED) {
                    s = ShizukuStatus.NEEDS_PERMISSION;
                } else {
                    s = ShizukuStatus.READY;
                }
            } catch (Exception e) {
                s = ShizukuStatus.NOT_RUNNING;
            }
        }
        cachedShizuku = s;
        cachedShizukuAt = System.currentTimeMillis();
        return s;
    }

    /** The last computed Shizuku state (recomputed when
     *  stale). Safe on the main thread: at worst it returns
     *  a slightly old answer. */
    public static ShizukuStatus shizukuStatusCached(Context ctx) {
        ShizukuStatus s = cachedShizuku;
        if (s != null && System.currentTimeMillis() - cachedShizukuAt
                < 3000L) {
            return s;
        }
        return shizukuStatus(ctx);
    }

    /** Ask Shizuku for permission. The answer arrives
     *  through Shizuku's listener (registered by the
     *  Activity); this only fires the request. Denial is a
     *  state the page shows, not an error. */
    public static void requestShizukuPermission(int requestCode) {
        try {
            if (Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission()
                    != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(requestCode);
            }
        } catch (Exception ignored) {
        }
    }

    // Root detection -----------------------------------------------------

    /** The last root answer we remember, without running su. */
    public static boolean rootAvailableCached(Context ctx) {
        return "1".equals(GxStore.of(ctx)
                .get(KEY_ROOT_AVAILABLE));
    }

    /** Whether a recent root check exists (so the page can
     *  say "not checked yet" honestly). */
    public static boolean rootChecked(Context ctx) {
        String at = GxStore.of(ctx).get(KEY_ROOT_CHECKED_AT);
        if (at == null) return false;
        try {
            return System.currentTimeMillis() - Long.parseLong(at)
                    < ROOT_CHECK_TTL_MS;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static void rememberRootCheck(Context ctx, boolean ok) {
        GxStore kv = GxStore.of(ctx);
        kv.put(KEY_ROOT_AVAILABLE, ok ? "1" : "0");
        kv.put(KEY_ROOT_CHECKED_AT,
                Long.toString(System.currentTimeMillis()));
    }

    /**
     * Run the real root check (`su -c id`). The first call
     * makes the phone's root manager show its prompt — the
     * user taps Allow there. Background thread only.
     */
    public static boolean detectRoot(Context ctx) {
        boolean ok = RootBackend.detectRoot();
        rememberRootCheck(ctx, ok);
        return ok;
    }

    // Accessibility (the Non-root parade engine) -------------------------

    /** Whether Gx Galaxy's accessibility service is on —
     *  the Non-root Performance parade needs it. */
    public static boolean accessibilityEnabled(Context ctx) {
        try {
            String enabled = android.provider.Settings.Secure.getString(
                    ctx.getContentResolver(),
                    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (enabled == null) return false;
            String prefix = ctx.getPackageName() + "/";
            for (String part : enabled.split(":")) {
                if (part.startsWith(prefix)) return true;
            }
            return false;
        } catch (Exception e) {
            return false;
        }
    }
}

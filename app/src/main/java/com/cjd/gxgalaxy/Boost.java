package com.cjd.gxgalaxy;

import android.app.ActivityManager;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;

import java.util.List;

/**
 * The pre-game boost, honestly tiered:
 *
 * - Every phone: free RAM is measured, background processes of
 *   other apps are asked to stop through the public
 *   killBackgroundProcesses API (Android only honours it for
 *   processes it considers killable — the readout never claims
 *   more than the before/after measurement shows), and app
 *   caches are trimmed through the public cache-trim call.
 * - With the shell helper live (Shizuku or Root, v0.5), a
 *   second pass force-stops the recent background apps
 *   outright (`am force-stop`) — the same protected set the
 *   accessibility parade uses (never the game, Gx Galaxy,
 *   the launcher, the keyboard, the Safe list, or system
 *   packages). The Result names the tier that actually ran,
 *   and the boost dialog reports it as-is.
 */
public final class Boost {

    private Boost() {
    }

    public static final class Result {
        public long freeBefore;
        public long freeAfter;
        public int killRequested;
        /** Apps force-stopped through the shell helper. */
        public int forceStopped;
        /** The tier that actually ran, in display words. */
        public String tier = "Standard clean";
    }

    /**
     * The force-stop candidates: recently used packages,
     * filtered through the parade's protected-set rules.
     * Needs usage access; without it the list is empty and
     * the helper pass simply has nothing to do.
     */
    public static java.util.List<String> candidates(Context ctx,
                                                    String keepPkg) {
        java.util.List<String> out = new java.util.ArrayList<>();
        try {
            android.app.usage.UsageStatsManager usm =
                    (android.app.usage.UsageStatsManager)
                            ctx.getSystemService(
                                    Context.USAGE_STATS_SERVICE);
            if (usm == null) return out;
            long now = System.currentTimeMillis();
            java.util.List<android.app.usage.UsageStats> stats =
                    usm.queryUsageStats(
                            android.app.usage.UsageStatsManager
                                    .INTERVAL_DAILY,
                            now - 12 * 3600_000L, now);
            if (stats == null) return out;
            java.util.List<android.app.usage.UsageStats> live =
                    new java.util.ArrayList<>();
            for (android.app.usage.UsageStats s : stats) {
                if (s.getLastTimeUsed() > 0
                        && s.getTotalTimeInForeground() > 0) {
                    live.add(s);
                }
            }
            java.util.Collections.sort(live, (a, b) ->
                    Long.compare(b.getLastTimeUsed(),
                            a.getLastTimeUsed()));
            java.util.List<String> recent = new java.util.ArrayList<>();
            java.util.Set<String> seen = new java.util.HashSet<>();
            for (android.app.usage.UsageStats s : live) {
                if (seen.add(s.getPackageName())) {
                    recent.add(s.getPackageName());
                }
                if (recent.size() >= 40) break;
            }
            ParadeLogic.Selection sel = ParadeLogic.selectTargets(
                    recent, keepPkg, ctx.getPackageName(),
                    defaultHome(ctx), defaultIme(ctx),
                    GxStore.of(ctx).protectedApps());
            out.addAll(sel.targets);
        } catch (Throwable ignored) {
        }
        return out;
    }

    private static String defaultHome(Context ctx) {
        try {
            android.content.Intent home = new android.content.Intent(
                    android.content.Intent.ACTION_MAIN);
            home.addCategory(android.content.Intent.CATEGORY_HOME);
            android.content.pm.ResolveInfo ri =
                    ctx.getPackageManager().resolveActivity(home,
                            PackageManager.MATCH_DEFAULT_ONLY);
            return ri != null && ri.activityInfo != null
                    ? ri.activityInfo.packageName : null;
        } catch (Throwable e) {
            return null;
        }
    }

    private static String defaultIme(Context ctx) {
        try {
            String flat = android.provider.Settings.Secure.getString(
                    ctx.getContentResolver(),
                    android.provider.Settings.Secure
                            .DEFAULT_INPUT_METHOD);
            if (flat == null) return null;
            int slash = flat.indexOf('/');
            return slash > 0 ? flat.substring(0, slash) : flat;
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * The App Templates close-at-start pass (v0.7): the union
     * of every ACTIVE template's close list, filtered through
     * the same protected-set rules as everything else (the
     * game, Gx Galaxy, the launcher, the keyboard, system
     * essentials and every never-close list are untouchable
     * even if a template names them — protection always wins
     * over a close list). With the shell helper live the apps
     * are force-stopped outright; without it they get the
     * public kill request, which the system honours only for
     * processes it considers killable — the returned line
     * says which route ran and how many apps it closed.
     * Synchronous; call off the main thread.
     */
    public static String closeBlacklist(Context ctx, String keepPkg) {
        GxStore store = GxStore.of(ctx);
        store.ensureTemplates();
        java.util.List<GameStore.Template> templates =
                GameStore.loadTemplates(store);
        java.util.List<String> wanted =
                GameStore.templateCloseList(templates, keepPkg);
        if (wanted.isEmpty()) return null;
        ParadeLogic.Selection sel = ParadeLogic.selectTargets(
                wanted, keepPkg, ctx.getPackageName(),
                defaultHome(ctx), defaultIme(ctx),
                store.protectedApps());
        if (sel.targets.isEmpty()) {
            return "Template close list: every app on it is "
                    + "protected, so nothing was closed.";
        }
        int closed = 0;
        boolean viaShell = false;
        try {
            PrivCaps.Tier tier = PrivAccess.liveTier(ctx);
            if (PrivCaps.shellLive(tier)) {
                PrivBackend backend = PrivAccess.backend(ctx);
                for (String pkg : sel.targets) {
                    String cmd = PrivCommands.forceStop(pkg);
                    if (cmd == null) continue;
                    try {
                        ShellProtocol.Result one = backend.exec(cmd);
                        if (one != null && one.exitCode == 0) closed++;
                    } catch (Exception ignored) {
                    }
                }
                viaShell = true;
            }
        } catch (Throwable helperDown) {
            PrivAccess.invalidate();
        }
        if (!viaShell) {
            ActivityManager am = (ActivityManager)
                    ctx.getSystemService(Context.ACTIVITY_SERVICE);
            if (am != null) {
                for (String pkg : sel.targets) {
                    try {
                        am.killBackgroundProcesses(pkg);
                        closed++;
                    } catch (Throwable ignored) {
                    }
                }
            }
        }
        return "Template close list: closed " + closed + " of "
                + sel.targets.size() + " app(s) at session start"
                + (viaShell ? " (force-stopped through the shell "
                        + "helper)."
                        : " (standard kill requests — the system "
                        + "decides what is killable).");
    }

    /** Free RAM in bytes, from the system itself. */
    public static long freeRam(Context ctx) {
        ActivityManager am = (ActivityManager)
                ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return -1;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem;
    }

    public static long totalRam(Context ctx) {
        ActivityManager am = (ActivityManager)
                ctx.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return -1;
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.totalMem;
    }

    /** Runs the boost. Synchronous; call off the main thread. */
    public static Result run(Context ctx, String keepPkg) {
        Result r = new Result();
        r.freeBefore = freeRam(ctx);
        ActivityManager am = (ActivityManager)
                ctx.getSystemService(Context.ACTIVITY_SERVICE);
        PackageManager pm = ctx.getPackageManager();
        if (am != null) {
            List<ActivityManager.RunningAppProcessInfo> procs =
                    am.getRunningAppProcesses();
            if (procs != null) {
                for (ActivityManager.RunningAppProcessInfo p : procs) {
                    if (p.pkgList == null) continue;
                    if (p.importance <= ActivityManager.RunningAppProcessInfo
                            .IMPORTANCE_FOREGROUND) continue;
                    for (String pkg : p.pkgList) {
                        if (pkg.equals(ctx.getPackageName())
                                || pkg.equals(keepPkg)) continue;
                        try {
                            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                            if ((ai.flags & ApplicationInfo.FLAG_SYSTEM) != 0)
                                continue;
                        } catch (PackageManager.NameNotFoundException e) {
                            continue;
                        }
                        am.killBackgroundProcesses(pkg);
                        r.killRequested++;
                    }
                }
            }
            // Ask the system to trim caches; the system decides
            // how much it can actually free. The call is hidden
            // on newer Android versions, so it goes through
            // reflection and simply does not happen where the
            // system does not offer it.
            try {
                java.lang.reflect.Method m = PackageManager.class
                        .getMethod("freeStorageAndNotify", long.class,
                                Class.forName(
                                        "android.content.pm.IPackageDataObserver"));
                m.invoke(pm, 0L, null);
            } catch (Exception ignored) {
            }
        }
        // The shell-helper pass (v0.5): with Shizuku or Root
        // live, force-stop the recent background apps outright.
        // Any failure drops the tier back to the standard clean
        // — the boost never fails because the helper did.
        try {
            PrivCaps.Tier tier = PrivAccess.liveTier(ctx);
            if (PrivCaps.shellLive(tier)) {
                PrivBackend backend = PrivAccess.backend(ctx);
                int stopped = 0;
                for (String pkg : candidates(ctx, keepPkg)) {
                    String cmd = PrivCommands.forceStop(pkg);
                    if (cmd == null) continue;
                    try {
                        ShellProtocol.Result one = backend.exec(cmd);
                        if (one != null && one.exitCode == 0) stopped++;
                    } catch (Exception ignored) {
                    }
                }
                r.forceStopped = stopped;
                r.tier = tier == PrivCaps.Tier.ROOT
                        ? "Shell helper (Root)"
                        : "Shell helper (Shizuku)";
            }
        } catch (Throwable helperDown) {
            PrivAccess.invalidate();
            r.forceStopped = 0;
            r.tier = "Standard clean";
        }
        try {
            Thread.sleep(600);
        } catch (InterruptedException ignored) {
        }
        r.freeAfter = freeRam(ctx);
        return r;
    }
}

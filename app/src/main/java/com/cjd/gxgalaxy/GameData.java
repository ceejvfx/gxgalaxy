package com.cjd.gxgalaxy;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Build;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The game library's facts, read live from the phone: which
 * apps are games, how long each was played, when it was last
 * opened. Nothing here is guessed — without usage access the
 * playtime figures simply read as "no data" (the UI words them
 * that way), never as made-up numbers.
 */
public final class GameData {

    private GameData() {
    }

    public static final class GameInfo {
        public String pkg;
        public String label;
        public boolean favorite;
        public long playTodayMs = -1;   // -1: no usage access
        public long playTotalMs = -1;
        public long lastUsedMs = 0;
        public long sizeBytes = -1;     // -1: could not be read
    }

    /** True when the user has granted usage access. */
    public static boolean hasUsageAccess(Context ctx) {
        UsageStatsManager usm = (UsageStatsManager)
                ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return false;
        long now = System.currentTimeMillis();
        List<UsageStats> stats = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, now - 60_000, now);
        return stats != null && !stats.isEmpty();
    }

    public static long dayStartMs() {
        Calendar c = Calendar.getInstance();
        c.set(Calendar.HOUR_OF_DAY, 0);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        return c.getTimeInMillis();
    }

    /** Packages Android itself calls games: launcher apps whose
     *  ApplicationInfo category is CATEGORY_GAME (API 26+), plus
     *  anything the user added by hand. Store categories cannot
     *  be read offline, so a game the system does not categorise
     *  only appears once the user adds it — the Games tab says
     *  exactly that. */
    public static Set<String> detectGamePackages(Context ctx) {
        Set<String> out = new HashSet<>();
        PackageManager pm = ctx.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(launcher, 0);
        for (ResolveInfo ri : apps) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(ctx.getPackageName())) continue;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                if (Build.VERSION.SDK_INT >= 26
                        && ai.category == ApplicationInfo.CATEGORY_GAME) {
                    out.add(pkg);
                }
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return out;
    }

    /** Every launchable app (for the "add any app" picker). */
    public static List<GameInfo> allLaunchableApps(Context ctx) {
        PackageManager pm = ctx.getPackageManager();
        Intent launcher = new Intent(Intent.ACTION_MAIN);
        launcher.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(launcher, 0);
        Map<String, GameInfo> byPkg = new HashMap<>();
        for (ResolveInfo ri : apps) {
            String pkg = ri.activityInfo.packageName;
            if (pkg.equals(ctx.getPackageName()) || byPkg.containsKey(pkg)) continue;
            GameInfo g = new GameInfo();
            g.pkg = pkg;
            g.label = ri.loadLabel(pm).toString();
            byPkg.put(pkg, g);
        }
        List<GameInfo> out = new ArrayList<>(byPkg.values());
        out.sort((a, b) -> a.label.compareToIgnoreCase(b.label));
        return out;
    }

    /** The library: detected games + manual adds, minus hidden,
     *  with playtime filled in when usage access allows. */
    public static List<GameInfo> library(Context ctx) {
        GxStore store = GxStore.of(ctx);
        Set<String> pkgs = detectGamePackages(ctx);
        pkgs.addAll(store.manualGames());
        pkgs.removeAll(store.hidden());
        Set<String> favs = store.favorites();

        boolean usage = hasUsageAccess(ctx);
        Map<String, long[]> usageMap = usage ? readUsage(ctx) : new HashMap<>();

        PackageManager pm = ctx.getPackageManager();
        List<GameInfo> out = new ArrayList<>();
        for (String pkg : pkgs) {
            GameInfo g = new GameInfo();
            g.pkg = pkg;
            try {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                g.label = pm.getApplicationLabel(ai).toString();
            } catch (PackageManager.NameNotFoundException e) {
                continue; // uninstalled since it was added
            }
            g.favorite = favs.contains(pkg);
            g.sizeBytes = sizeBytes(ctx, pkg, usage);
            long[] u = usageMap.get(pkg);
            if (u != null) {
                g.playTodayMs = u[0];
                g.playTotalMs = u[1];
                g.lastUsedMs = u[2];
            } else if (usage) {
                g.playTodayMs = 0;
                g.playTotalMs = 0;
            }
            out.add(g);
        }
        // Favorites first, then most played today, then A-Z.
        out.sort((a, b) -> {
            if (a.favorite != b.favorite) return a.favorite ? -1 : 1;
            if (b.playTodayMs != a.playTodayMs)
                return Long.compare(b.playTodayMs, a.playTodayMs);
            return a.label.compareToIgnoreCase(b.label);
        });
        return out;
    }

    /** pkg -> [todayMs, totalMs (last 30 days), lastUsedMs]. */
    private static Map<String, long[]> readUsage(Context ctx) {
        Map<String, long[]> out = new HashMap<>();
        UsageStatsManager usm = (UsageStatsManager)
                ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return out;
        long now = System.currentTimeMillis();
        long start = dayStartMs();
        List<UsageStats> today = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_DAILY, start, now);
        if (today != null) {
            for (UsageStats s : today) {
                long[] v = out.computeIfAbsent(s.getPackageName(), k -> new long[3]);
                v[0] += s.getTotalTimeInForeground();
                v[2] = Math.max(v[2], s.getLastTimeUsed());
            }
        }
        List<UsageStats> month = usm.queryUsageStats(
                UsageStatsManager.INTERVAL_MONTHLY, now - 30L * 24 * 3600 * 1000, now);
        if (month != null) {
            for (UsageStats s : month) {
                long[] v = out.computeIfAbsent(s.getPackageName(), k -> new long[3]);
                v[1] += s.getTotalTimeInForeground();
                v[2] = Math.max(v[2], s.getLastTimeUsed());
            }
        }
        return out;
    }

    /** The foreground package right now, per usage stats, or
     *  null when it cannot be told. */
    public static String foregroundPackage(Context ctx) {
        UsageStatsManager usm = (UsageStatsManager)
                ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) return null;
        long now = System.currentTimeMillis();
        android.app.usage.UsageEvents events =
                usm.queryEvents(now - 30_000, now);
        android.app.usage.UsageEvents.Event e =
                new android.app.usage.UsageEvents.Event();
        String fg = null;
        long best = -1;
        while (events.hasNextEvent()) {
            events.getNextEvent(e);
            if (e.getEventType()
                    == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND
                    && e.getTimeStamp() >= best) {
                best = e.getTimeStamp();
                fg = e.getPackageName();
            }
        }
        return fg;
    }

    /**
     * How much room an app takes up, from the phone itself:
     * the storage stats total (app + data + cache) when usage
     * access allows reading it, otherwise the size of the
     * installed package file. -1 when neither can be read —
     * the UI shows a dash rather than a guess.
     */
    public static long sizeBytes(Context ctx, String pkg, boolean usageAccess) {
        if (usageAccess) {
            try {
                android.app.usage.StorageStatsManager ssm =
                        (android.app.usage.StorageStatsManager)
                                ctx.getSystemService(
                                        Context.STORAGE_STATS_SERVICE);
                if (ssm != null) {
                    android.app.usage.StorageStats st =
                            ssm.queryStatsForPackage(
                                    android.os.storage.StorageManager
                                            .UUID_DEFAULT,
                                    pkg, android.os.Process.myUserHandle());
                    long total = st.getAppBytes() + st.getDataBytes()
                            + st.getCacheBytes();
                    if (total > 0) return total;
                }
            } catch (Throwable ignored) {
                // fall through to the package file size
            }
        }
        try {
            ApplicationInfo ai = ctx.getPackageManager()
                    .getApplicationInfo(pkg, 0);
            long len = new java.io.File(ai.sourceDir).length();
            return len > 0 ? len : -1;
        } catch (Throwable e) {
            return -1;
        }
    }

    public static String labelOf(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
            return pm.getApplicationLabel(ai).toString();
        } catch (PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }
}

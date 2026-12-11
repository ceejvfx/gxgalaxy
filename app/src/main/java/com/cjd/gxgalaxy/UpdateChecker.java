package com.cjd.gxgalaxy;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Build;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;

/**
 * The family's shared update system: once a day at most, and
 * only while online, the app reads the shared CJVFX catalogue
 * and compares its own entry (id "gxgalaxy", matched by package
 * name com.cjd.gxgalaxy) against the installed copy. A newer
 * version is offered once ("Update found", Update now / Later);
 * downloads are checked against the catalogue's SHA-256 before
 * the system installer ever sees them. A healthy catalogue that
 * does not list Gx Galaxy yet reads as "up to date", never as
 * an error. Settings -> About has a manual check.
 */
public final class UpdateChecker {

    /** Primary catalogue home (the CJVFX account). */
    public static final String CATALOGUE_URL =
            "https://raw.githubusercontent.com/ceejvfx/ceejvfx-apps/main/catalogue.json";

    /** Fallback catalogue home (the pre-rebrand account), tried
     *  whenever the primary cannot be read. */
    public static final String CATALOGUE_URL_FALLBACK =
            "https://raw.githubusercontent.com/ziijhayvfx/ziijhay-apps/main/catalogue.json";

    private static final String PREFS = "gx_updates";
    private static final long DAY_MS = 24L * 3600 * 1000;

    private UpdateChecker() {
    }

    public interface CheckCallback {
        /** result: 0 update found, 1 up to date, 2 check failed. */
        void onResult(int result, Catalogue.Entry entry);
    }

    public static long ownVersionCode(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            return Build.VERSION.SDK_INT >= 28
                    ? pi.getLongVersionCode() : pi.versionCode;
        } catch (Exception e) {
            return 1;
        }
    }

    public static String ownVersionName(Context ctx) {
        try {
            return ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "0.14";
        }
    }

    private static boolean online(Context ctx) {
        ConnectivityManager cm = (ConnectivityManager)
                ctx.getSystemService(Context.CONNECTIVITY_SERVICE);
        if (cm == null) return false;
        NetworkInfo ni = cm.getActiveNetworkInfo();
        return ni != null && ni.isConnected();
    }

    /** The once-a-day automatic check; silent in every outcome
     *  except that a found update is remembered for the popup. */
    public static void maybeCheck(final Context ctx, final Runnable onDone) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long last = sp.getLong("last_check", 0);
        if (System.currentTimeMillis() - last < DAY_MS || !online(ctx)) {
            if (onDone != null) onDone.run();
            return;
        }
        // The daily slot is only spent on a catalogue that was
        // actually read: a failed check (no signal, a broken
        // catalogue) retries on the next open instead of
        // silently waiting a full day.
        checkNow(ctx, (result, entry) -> {
            if (result != 2) {
                sp.edit().putLong("last_check",
                        System.currentTimeMillis()).apply();
            }
            if (onDone != null) onDone.run();
        });
    }

    /** A full check right now (the manual button, and the daily
     *  check's worker). Runs its network work off the main
     *  thread; the callback fires on a background thread too —
     *  callers hop to the UI thread themselves. */
    public static void checkNow(final Context ctx, final CheckCallback callback) {
        new Thread(() -> {
            int result = 2;
            Catalogue.Entry entry = null;
            try {
                String body = httpGet(CATALOGUE_URL);
                if (body == null || !Catalogue.isCatalogue(body)) {
                    String fallback = httpGet(CATALOGUE_URL_FALLBACK);
                    if (fallback != null && Catalogue.isCatalogue(fallback)) {
                        body = fallback;
                    }
                }
                if (body != null && Catalogue.isCatalogue(body)) {
                    entry = Catalogue.entryFor(body, ctx.getPackageName());
                    if (entry != null && entry.versionCode > ownVersionCode(ctx)) {
                        result = 0;
                        SharedPreferences sp = ctx.getSharedPreferences(
                                PREFS, Context.MODE_PRIVATE);
                        sp.edit()
                                .putLong("found_code", entry.versionCode)
                                .putString("found_name", entry.versionName)
                                .putString("found_whatsnew", entry.whatsNew)
                                .putString("found_url", entry.downloadUrl)
                                .putLong("found_size", entry.apkSizeBytes)
                                .putString("found_sha", entry.sha256)
                                .apply();
                    } else {
                        result = 1;
                    }
                }
            } catch (Exception ignored) {
            }
            if (callback != null) {
                try {
                    callback.onResult(result, entry);
                } catch (Throwable ignored) {
                    // A broken listener never crashes the checker.
                }
            }
        }, "gx-update-check").start();
    }

    /** The update found by the last check, if it is still newer
     *  than the installed copy and was not skipped. */
    public static Catalogue.Entry pendingUpdate(Context ctx) {
        SharedPreferences sp = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long code = sp.getLong("found_code", 0);
        if (code <= ownVersionCode(ctx)) return null;
        if (sp.getLong("skipped_code", 0) == code) return null;
        String url = sp.getString("found_url", "");
        if (url == null || !url.startsWith("https://")) return null;
        Catalogue.Entry e = new Catalogue.Entry();
        e.versionCode = code;
        e.versionName = sp.getString("found_name", "");
        e.whatsNew = sp.getString("found_whatsnew", "");
        e.downloadUrl = sp.getString("found_url", "");
        e.apkSizeBytes = sp.getLong("found_size", 0);
        e.sha256 = sp.getString("found_sha", "");
        return e;
    }

    public static void skip(Context ctx, long versionCode) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong("skipped_code", versionCode).apply();
    }

    public static boolean popupShown(Context ctx, long versionCode) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong("popup_code", 0) == versionCode;
    }

    public static void markPopupShown(Context ctx, long versionCode) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putLong("popup_code", versionCode).apply();
    }

    /** Downloads the update, verifies its SHA-256 when the
     *  catalogue carries one, and hands it to the system
     *  installer. Progress and failure are reported in plain
     *  words through the callback (called on the main thread via
     *  the activity). */
    public static void downloadAndInstall(final Activity act,
                                          final Catalogue.Entry entry,
                                          final java.util.function.Consumer<String> status) {
        new Thread(() -> {
            try {
                if (entry == null || entry.downloadUrl == null
                        || !entry.downloadUrl.startsWith("https://")) {
                    report(act, status,
                            "This update has no safe download link.");
                    return;
                }
                File dir = ApkProvider.downloadDir(act);
                File out = new File(dir, "gxgalaxy-update.apk");
                HttpURLConnection c = (HttpURLConnection)
                        new URL(entry.downloadUrl).openConnection();
                c.setConnectTimeout(15000);
                c.setReadTimeout(30000);
                c.connect();
                if (c.getResponseCode() != 200) {
                    report(act, status, "Download failed. Check your connection.");
                    return;
                }
                try (InputStream in = c.getInputStream();
                     FileOutputStream fos = new FileOutputStream(out)) {
                    byte[] buf = new byte[64 * 1024];
                    int n;
                    while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
                }
                if (entry.sha256 != null && !entry.sha256.isEmpty()) {
                    String actual = sha256(out);
                    if (!entry.sha256.equalsIgnoreCase(actual)) {
                        out.delete();
                        report(act, status,
                                "The downloaded file did not match its fingerprint, so it was deleted.");
                        return;
                    }
                }
                act.runOnUiThread(() -> {
                    try {
                        if (act.isFinishing() || act.isDestroyed()) return;
                        Uri uri = ApkProvider.uriFor(act, out);
                        Intent install = new Intent(Intent.ACTION_VIEW);
                        install.setDataAndType(uri,
                                "application/vnd.android.package-archive");
                        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                                | Intent.FLAG_ACTIVITY_NEW_TASK);
                        act.startActivity(install);
                    } catch (Throwable refused) {
                        report(act, status,
                                "The installer could not be opened. "
                                        + "The verified update file is kept.");
                    }
                });
            } catch (Exception e) {
                report(act, status, "Download failed. Check your connection.");
            }
        }, "gx-update-download").start();
    }

    private static void report(Activity act,
                               java.util.function.Consumer<String> status,
                               String msg) {
        if (status != null) act.runOnUiThread(() -> status.accept(msg));
    }

    private static String sha256(File f) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static String httpGet(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(12000);
            c.setReadTimeout(12000);
            c.setRequestProperty("User-Agent", "GxGalaxy");
            if (c.getResponseCode() != 200) return null;
            try (InputStream in = c.getInputStream()) {
                java.io.ByteArrayOutputStream bos =
                        new java.io.ByteArrayOutputStream();
                byte[] buf = new byte[32 * 1024];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                return bos.toString("UTF-8");
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }
}

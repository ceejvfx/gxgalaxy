package com.cjd.gxgalaxy;

import android.content.Context;
import android.content.pm.PackageInfo;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Gx Galaxy's crash net (v0.5). A default uncaught-exception
 * handler installed by {@link GxApp} writes the last crash —
 * timestamp, app version, thread, the session state note,
 * and the full stack trace — to a private file before
 * chaining to the system's own handler (so Android still
 * shows its dialog and collects its report). Session code
 * also records CAUGHT failures here (kind=ERROR): a step
 * that was guarded and degraded still leaves a trace Carl
 * can read — and share in one tap — from Settings →
 * "Last crash report".
 *
 * Rules:
 *   - writing never throws (it runs while the process may
 *     be dying);
 *   - a CRASH record is not overwritten by a later caught
 *     ERROR within 7 days — the crash is the evidence that
 *     matters most;
 *   - the file holds exactly one report (the latest kept),
 *     readable and clearable from Settings.
 */
public final class CrashLog {

    private static final String FILE_NAME = "last_crash.txt";
    private static final long ERROR_OVERWRITE_AFTER_MS =
            7L * 24 * 60 * 60 * 1000;

    /** One-line "what was happening" note, kept current by
     *  the session components (watcher / overlay). Read by
     *  the crash handler at write time. */
    public static volatile String sessionNote = "app start";

    private static volatile boolean installed;

    private CrashLog() {
    }

    /** Install the uncaught-exception handler. Called once
     *  from GxApp.onCreate — the earliest point app code
     *  runs, so even a crash in the first Activity is
     *  recorded. */
    public static void install(final Context ctx) {
        if (installed) return;
        installed = true;
        final Thread.UncaughtExceptionHandler previous =
                Thread.getDefaultUncaughtExceptionHandler();
        final Context app = ctx.getApplicationContext();
        Thread.setDefaultUncaughtExceptionHandler(
                (thread, error) -> {
                    try {
                        write(app, "CRASH", thread.getName(),
                                "uncaught", error);
                    } catch (Throwable ignored) {
                        // The net must never become the bug.
                    }
                    if (previous != null) {
                        previous.uncaughtException(thread, error);
                    }
                });
    }

    /** Record a caught, degraded failure (a guarded session
     *  step that did not take the process down). */
    public static void recordCaught(Context ctx, String where,
                                    Throwable error) {
        try {
            File f = file(ctx);
            if (f.exists()) {
                String head = headLine(f);
                if (head != null && head.startsWith("kind=CRASH")
                        && System.currentTimeMillis()
                        - f.lastModified()
                        < ERROR_OVERWRITE_AFTER_MS) {
                    return; // keep the crash evidence
                }
            }
            write(ctx, "ERROR", Thread.currentThread().getName(),
                    where, error);
        } catch (Throwable ignored) {
        }
    }

    /** The saved report text, or null when none exists. */
    public static String read(Context ctx) {
        try {
            File f = file(ctx);
            if (!f.exists()) return null;
            byte[] bytes = Files.readAllBytes(f.toPath());
            String text = new String(bytes, StandardCharsets.UTF_8)
                    .trim();
            return text.isEmpty() ? null : text;
        } catch (Throwable e) {
            return null;
        }
    }

    public static void clear(Context ctx) {
        try {
            File f = file(ctx);
            if (f.exists()) f.delete();
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------

    private static File file(Context ctx) {
        return new File(ctx.getApplicationContext().getFilesDir(),
                FILE_NAME);
    }

    private static String headLine(File f) {
        try {
            byte[] bytes = Files.readAllBytes(f.toPath());
            String text = new String(bytes, StandardCharsets.UTF_8);
            int nl = text.indexOf('\n');
            return nl < 0 ? text : text.substring(0, nl);
        } catch (Throwable e) {
            return null;
        }
    }

    private static void write(Context ctx, String kind,
                              String threadName, String where,
                              Throwable error) {
        StringBuilder sb = new StringBuilder();
        sb.append("kind=").append(kind).append('\n');
        sb.append("time=").append(new SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss Z", Locale.US)
                .format(new Date())).append('\n');
        sb.append("app=").append(versionLabel(ctx)).append('\n');
        sb.append("thread=").append(threadName).append('\n');
        sb.append("where=").append(where).append('\n');
        sb.append("session=").append(sessionNote).append('\n');
        if (error != null) {
            sb.append("error=").append(error).append('\n');
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            sb.append(sw);
        }
        File f = file(ctx);
        try (FileOutputStream out = new FileOutputStream(f, false)) {
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (Throwable ignored) {
        }
    }

    private static String versionLabel(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName + " (" + pi.versionCode + ")";
        } catch (Throwable e) {
            return "0.5 (5)";
        }
    }
}

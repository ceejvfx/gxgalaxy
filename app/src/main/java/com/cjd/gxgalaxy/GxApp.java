package com.cjd.gxgalaxy;

import android.app.Application;

/**
 * Gx Galaxy's Application: its only job is installing the
 * crash net ({@link CrashLog}) before anything else in the
 * app runs, so a crash anywhere — first Activity, watcher,
 * overlay — leaves a readable report in Settings.
 */
public class GxApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();
        CrashLog.install(this);
    }
}

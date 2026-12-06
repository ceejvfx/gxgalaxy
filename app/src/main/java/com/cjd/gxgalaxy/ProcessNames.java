package com.cjd.gxgalaxy;

/**
 * Process-name reading for the event-driven watcher
 * (Wave 3): the helper's process observer reports process
 * NAMES (from /proc/&lt;pid&gt;/cmdline), and the watcher
 * thinks in packages.
 *
 * An Android app's main process is named exactly its
 * package; sub-processes append ":something" (":push",
 * ":remote", …) and belong to the same app. Anything that
 * is not a plausible package name after that trim — system
 * processes like "system_server" or "surfaceflinger", a
 * bare word, an unreadable name — maps to null, and the
 * watcher resolves the foreground some other way (one
 * usage-stats look) instead of guessing. Pure.
 */
public final class ProcessNames {

    private ProcessNames() {
    }

    /**
     * The package a process name belongs to, or null when
     * the name cannot be one. Trims a ":sub-process" suffix
     * first, then applies the same package validation every
     * shell command builder uses.
     */
    public static String packageOf(String processName) {
        if (processName == null) return null;
        String name = processName.trim();
        if (name.isEmpty()) return null;
        // cmdline is NUL-separated; the helper passes the
        // first token, but never trust a stray tail.
        int nul = name.indexOf('\0');
        if (nul >= 0) name = name.substring(0, nul);
        int colon = name.indexOf(':');
        if (colon >= 0) name = name.substring(0, colon);
        return PrivCommands.isValidPackage(name) ? name : null;
    }
}

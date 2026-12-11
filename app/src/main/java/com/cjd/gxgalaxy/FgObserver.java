package com.cjd.gxgalaxy;

/**
 * Foreground/process observation inside the privileged
 * helper (Wave 3): the event-driven half of game detection.
 *
 * The mechanism, in our own implementation: the helper
 * process hand-rolls a raw Binder that stands in for the
 * system's hidden process-observer interface and registers
 * it with ActivityManager, so foreground changes and
 * process deaths are PUSHED to the helper the moment they
 * happen instead of being discovered by polling. The
 * transaction codes for the hidden interface are resolved
 * reflectively at runtime, so the same code adapts to the
 * Android version on the phone — and where any piece of it
 * is missing, {@link #start} simply returns false and the
 * app keeps its polling watcher. No detection is ever
 * faked: events live, or polling — the Access page says
 * which.
 *
 * This interface is pure Java so the wire side
 * ({@link ShellServer}) can look the Android implementation
 * up reflectively and stay runnable on a desktop JVM, where
 * the lookup fails cleanly and event watching reports
 * itself unavailable.
 */
public interface FgObserver {

    /** Where the observer reports what it sees. Callbacks
     *  arrive on the helper's Binder threads; implementations
     *  of the sink must be quick and thread-safe. */
    interface Sink {
        /** A process came to the foreground (fg = true) or
         *  left it (fg = false). name is the process name as
         *  read from /proc — usually the package name for a
         *  main process, "package:sub" for a sub-process,
         *  "" when it could not be read. */
        void foreground(int pid, String name, boolean fg);

        /** A process died. */
        void died(int pid, String name);
    }

    /** Registers with the system. False when this helper
     *  cannot observe (no Android runtime, the hidden
     *  interface is absent, registration was refused). */
    boolean start(Sink sink);

    /** Unregisters, best effort. Safe to call when never
     *  started. */
    void stop();
}

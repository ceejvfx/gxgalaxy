package com.cjd.gxgalaxy;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * The helper side of {@link ShellProtocol}: runs shell lines
 * with {@code /system/bin/sh} and reports how each one ended.
 *
 * Pure Java — it runs inside the root helper process, inside the
 * Shizuku service process, and on a desktop JVM in the proof.
 *
 * Safety: this server only ever receives commands from Gx Galaxy
 * itself, and Gx Galaxy only builds them from package names the
 * user picked in the app list (package names are validated
 * before they ever reach a command). As a second line of
 * defence, the server refuses any command line containing
 * characters a package name can never contain. (v0.9: '~'
 * joins the allowed list — install paths under /data/app
 * carry it ("/data/app/~~…/base.apk"), always mid-word in
 * the one builder that uses such a path, where the shell
 * gives it no special meaning.)
 */
public final class ShellServer {

    private static final long COMMAND_TIMEOUT_SECONDS = 60;

    /** Serves until the app side closes the streams. Always
     *  writes the handshake first. */
    public void serve(InputStream rawIn, OutputStream rawOut) throws IOException {
        DataInputStream in = new DataInputStream(new BufferedInputStream(rawIn, 64 * 1024));
        DataOutputStream out = new DataOutputStream(new BufferedOutputStream(rawOut, 64 * 1024));
        out.writeInt(ShellProtocol.MAGIC);
        out.writeInt(ShellProtocol.VERSION);
        out.flush();
        try {
            while (true) {
                byte cmd = in.readByte();
                switch (cmd) {
                    case ShellProtocol.CMD_EXEC:
                        doExec(in, out);
                        break;
                    case ShellProtocol.CMD_PING:
                        ShellProtocol.writeStatus(out, null);
                        break;
                    case ShellProtocol.CMD_OBSERVE:
                        doObserve(in, out);
                        return;
                    default:
                        ShellProtocol.writeStatus(out, "Unknown command.");
                        break;
                }
            }
        } catch (IOException closed) {
            // The app went away (or was killed). Nothing to clean
            // up: every command is self-contained.
        }
    }

    /**
     * The event stream (Wave 3): registers the helper's
     * process observer and forwards its events as frames
     * until the app closes the connection.
     *
     * The Android implementation ({@link FgObserver}'s
     * Android class) is looked up reflectively: this server
     * also runs on a desktop JVM in the proof, where the
     * lookup fails cleanly and observing reports itself
     * unavailable — the app then keeps its polling watcher,
     * exactly the fallback the Access page describes.
     */
    private void doObserve(final DataInputStream in,
                           final DataOutputStream out) throws IOException {
        FgObserver observer = newFgObserver();
        if (observer == null) {
            ShellProtocol.writeStatus(out,
                    "Event watching is not available in this helper.");
            return;
        }
        FgObserver.Sink sink = new FgObserver.Sink() {
            @Override
            public void foreground(int pid, String name, boolean fg) {
                synchronized (out) {
                    try {
                        out.writeByte(ShellProtocol.EVENT_FG);
                        out.writeInt(pid);
                        out.writeUTF(name == null ? "" : name);
                        out.writeByte(fg ? 1 : 0);
                        out.flush();
                    } catch (IOException gone) {
                        // The app closed the stream; the park
                        // loop below notices and stops the
                        // observer.
                    }
                }
            }

            @Override
            public void died(int pid, String name) {
                synchronized (out) {
                    try {
                        out.writeByte(ShellProtocol.EVENT_DIED);
                        out.writeInt(pid);
                        out.writeUTF(name == null ? "" : name);
                        out.flush();
                    } catch (IOException gone) {
                        // See foreground().
                    }
                }
            }
        };
        boolean started;
        try {
            started = observer.start(sink);
        } catch (Throwable failed) {
            started = false;
        }
        if (!started) {
            ShellProtocol.writeStatus(out,
                    "The helper could not register for game events.");
            return;
        }
        ShellProtocol.writeStatus(out, null);
        // Park: this connection carries events only now.
        // Reading (and ignoring) whatever arrives keeps the
        // thread alive until the app closes the stream,
        // which is the signal to unregister and end.
        try {
            while (in.read() >= 0) {
                // No further commands are expected here.
            }
        } catch (IOException closed) {
            // The app went away.
        }
        try {
            observer.stop();
        } catch (Throwable ignored) {
        }
    }

    /** The Android FgObserver, or null where there is no
     *  Android runtime (the desktop proof). */
    private static FgObserver newFgObserver() {
        try {
            Class<?> c = Class.forName(
                    "com.cjd.gxgalaxy.ProcessObserverAndroid");
            Object o = c.getDeclaredConstructor().newInstance();
            return (FgObserver) o;
        } catch (Throwable unavailable) {
            return null;
        }
    }

    private void doExec(DataInputStream in, DataOutputStream out) throws IOException {
        String command = in.readUTF();
        if (!isSafeCommand(command)) {
            ShellProtocol.writeStatus(out, "That command is not allowed.");
            return;
        }
        ShellProtocol.Result result;
        try {
            result = run(command);
        } catch (Exception e) {
            ShellProtocol.writeStatus(out, "The command could not be run.");
            return;
        }
        ShellProtocol.writeStatus(out, null);
        out.writeInt(result.exitCode);
        out.writeUTF(result.output);
        out.flush();
    }

    /** Runs one shell line, draining its combined output while it
     *  runs so a full pipe can never deadlock it. */
    static ShellProtocol.Result run(String command) throws IOException, InterruptedException {
        // On the phone the shell is /system/bin/sh; the desktop
        // proof points the property at the desktop's own shell.
        String shell = System.getProperty("gxgalaxy.shell", "/system/bin/sh");
        Process process = new ProcessBuilder(shell, "-c", command)
                .redirectErrorStream(true)
                .start();
        StringBuilder sb = new StringBuilder();
        Thread drain = new Thread(() -> {
            try (InputStream in = process.getInputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = in.read(buf)) > 0) {
                    synchronized (sb) {
                        if (sb.length() < ShellProtocol.MAX_OUTPUT) {
                            sb.append(new String(buf, 0,
                                    Math.min(n, ShellProtocol.MAX_OUTPUT - sb.length()),
                                    StandardCharsets.UTF_8));
                        }
                    }
                }
            } catch (IOException ignored) {
            }
        });
        drain.setDaemon(true);
        drain.start();
        if (!process.waitFor(COMMAND_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            drain.join(1000);
            synchronized (sb) {
                return new ShellProtocol.Result(-1, sb.toString());
            }
        }
        drain.join(1000);
        synchronized (sb) {
            return new ShellProtocol.Result(process.exitValue(), sb.toString());
        }
    }

    /**
     * The commands Gx Galaxy sends are built by {@link PrivCommands}
     * from package names (validated there), fixed words and plain
     * numbers only. Anything with shell punctuation beyond the
     * few characters those fixed shapes need is refused outright:
     * no separators, no substitution, no quoting, no pipes — a
     * command here is always exactly one simple command line.
     * (Gx Galaxy's set is slightly wider than the sibling apps':
     * the CPU-governor write needs '>' and the settings writes
     * need '='-free key/value pairs with '.' and ':' shapes.)
     */
    public static boolean isSafeCommand(String command) {
        if (command == null || command.isEmpty() || command.length() > 512) return false;
        for (int i = 0; i < command.length(); i++) {
            char c = command.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9')
                    || c == '.' || c == '_' || c == '-' || c == ' '
                    || c == '/' || c == '#' || c == '>' || c == '='
                    || c == ':' || c == ',' || c == '+' || c == '~';
            if (!ok) return false;
        }
        return true;
    }
}

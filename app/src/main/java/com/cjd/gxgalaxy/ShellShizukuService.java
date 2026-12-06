package com.cjd.gxgalaxy;

import android.content.Context;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * The Shizuku helper: a small service Shizuku starts inside its
 * shell process (uid 2000 — the same identity `adb shell` has,
 * which Android allows to force-stop other apps).
 *
 * Its whole job is to open one {@link ShellProtocol} conversation:
 * it makes two pipes, runs a {@link ShellServer} on its ends in a
 * thread, and hands the app the other ends. From then on it is the
 * same conversation the root helper speaks — shell commands run
 * here because of who this process is.
 *
 * Loaded by Shizuku from this app's own APK; keep it free of UI
 * classes. Android-only.
 */
public class ShellShizukuService extends IShellPipe.Stub {

    /** Every pipe end this service has handed out and not
     *  yet closed (v0.9: connect() may be called twice —
     *  the exec conversation and the event stream are two
     *  separate pipe pairs served by two server threads). */
    private final java.util.List<ParcelFileDescriptor> openEnds =
            new java.util.ArrayList<>();

    public ShellShizukuService() {
    }

    /** Shizuku may pass a Context on newer versions; unused here. */
    public ShellShizukuService(Context context) {
    }

    @Override
    public ShellPipeEnds connect() {
        try {
            ParcelFileDescriptor[] toApp = ParcelFileDescriptor.createPipe();
            ParcelFileDescriptor[] fromApp = ParcelFileDescriptor.createPipe();
            ParcelFileDescriptor serverWrite = toApp[1];
            ParcelFileDescriptor serverRead = fromApp[0];
            synchronized (openEnds) {
                openEnds.add(serverWrite);
                openEnds.add(serverRead);
            }
            final FileInputStream in = new FileInputStream(serverRead.getFileDescriptor());
            final FileOutputStream out = new FileOutputStream(serverWrite.getFileDescriptor());
            Thread worker = new Thread(() -> {
                try {
                    new ShellServer().serve(in, out);
                } catch (Exception ignored) {
                    // The app closed the conversation.
                }
            }, "gx-priv");
            worker.setDaemon(true);
            worker.start();
            return new ShellPipeEnds(toApp[0], fromApp[1]);
        } catch (Exception e) {
            throw new IllegalStateException("The helper could not start.", e);
        }
    }

    @Override
    public void destroy() {
        synchronized (openEnds) {
            for (ParcelFileDescriptor end : openEnds) {
                try { end.close(); } catch (Exception ignored) { }
            }
            openEnds.clear();
        }
    }
}

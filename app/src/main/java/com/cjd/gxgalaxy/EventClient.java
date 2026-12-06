package com.cjd.gxgalaxy;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * The app side of the helper's event stream (Wave 3): one
 * dedicated {@link ShellProtocol} connection that carries
 * nothing but pushed foreground / died events, kept apart
 * from the request/response exec connection so an event can
 * never land in the middle of a command's answer.
 *
 * The conversation on this connection is short:
 *
 *   helper -> app : handshake (as usual)
 *   app -> helper : CMD_OBSERVE
 *   helper -> app : status (error = observing unavailable
 *                   here; the caller falls back to polling)
 *   helper -> app : event frames until either side closes
 *
 * Pure Java over streams, like the rest of the wire, so the
 * desktop proof can drive it against a hand-written frame
 * source as well as against the real server.
 */
public final class EventClient {

    /** One pushed event. */
    public static final class Event {
        public final boolean died;
        public final int pid;
        /** The process name ("" when the helper could not
         *  read it). */
        public final String name;
        /** Foreground events only: true = came to the front. */
        public final boolean foreground;

        Event(boolean died, int pid, String name, boolean foreground) {
            this.died = died;
            this.pid = pid;
            this.name = name == null ? "" : name;
            this.foreground = foreground;
        }
    }

    private final DataInputStream in;
    private final DataOutputStream out;
    private final Runnable closeHook;
    private volatile boolean closed;

    public EventClient(InputStream rawIn, OutputStream rawOut)
            throws IOException {
        this(rawIn, rawOut, null);
    }

    /**
     * Opens the event stream: handshake, then the observe
     * request. Throws IOException — with the helper's own
     * plain reason when it sends one — when observing is
     * unavailable; the caller then falls back to polling.
     * closeHook runs once when the stream is closed (a root
     * backend uses it to reap its helper process).
     */
    public EventClient(InputStream rawIn, OutputStream rawOut,
                       Runnable closeHook) throws IOException {
        this.in = new DataInputStream(
                new java.io.BufferedInputStream(rawIn, 64 * 1024));
        this.out = new DataOutputStream(
                new java.io.BufferedOutputStream(rawOut, 64 * 1024));
        this.closeHook = closeHook;
        try {
            ShellProtocol.readHandshake(this.in);
            this.out.writeByte(ShellProtocol.CMD_OBSERVE);
            this.out.flush();
            ShellProtocol.readStatus(this.in);
        } catch (IOException e) {
            closed = true;
            throw e;
        }
    }

    /**
     * Blocks until the next event frame arrives and returns
     * it. Throws IOException when the stream ends or breaks
     * — the watcher treats that as "events are gone" and
     * falls back to polling.
     */
    public Event readEvent() throws IOException {
        int tag = in.read();
        if (tag < 0) throw new IOException("The event stream closed.");
        if (tag == (ShellProtocol.EVENT_FG & 0xFF)) {
            int pid = in.readInt();
            String name = in.readUTF();
            boolean fg = in.readByte() != 0;
            return new Event(false, pid, name, fg);
        }
        if (tag == (ShellProtocol.EVENT_DIED & 0xFF)) {
            int pid = in.readInt();
            String name = in.readUTF();
            return new Event(true, pid, name, false);
        }
        throw new IOException("The helper sent an unknown event.");
    }

    public boolean isClosed() {
        return closed;
    }

    public void close() {
        if (closed) return;
        closed = true;
        try { in.close(); } catch (Exception ignored) { }
        try { out.close(); } catch (Exception ignored) { }
        if (closeHook != null) {
            try {
                closeHook.run();
            } catch (Exception ignored) {
            }
        }
    }
}

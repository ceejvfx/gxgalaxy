package com.cjd.gxgalaxy;

import android.os.Binder;
import android.os.IBinder;
import android.os.Parcel;

import java.io.FileInputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * The Android {@link FgObserver} (Wave 3): runs INSIDE the
 * privileged helper process (root helper under app_process,
 * or Shizuku's shell process), where the framework's hidden
 * observer interface can be reached reflectively.
 *
 * The mechanism, our own code throughout: a hand-rolled raw
 * Binder stands in for the hidden process-observer
 * interface. Its transaction codes are read from the
 * interface's Stub fields at runtime (with the AIDL method
 * order as fallback), so the same class adapts across
 * Android versions. Registration is one manual transact on
 * the ActivityManager service binder. Foreground and died
 * callbacks are decoded from their Parcels by hand; the
 * process name comes from /proc/&lt;pid&gt;/cmdline, which
 * the helper's identity may read.
 *
 * Every step is guarded: any missing class, field or
 * permission makes {@link #start} return false, and the
 * app keeps its polling watcher. Nothing here is allowed
 * to throw into the helper's serve loop.
 */
public final class ProcessObserverAndroid implements FgObserver {

    private static final String OBSERVER_DESCRIPTOR =
            "android.app.IProcessObserver";
    private static final String AM_DESCRIPTOR =
            "android.app.IActivityManager";

    // AIDL method order in IProcessObserver (the fallback
    // when a Stub transaction field cannot be read):
    // onForegroundActivitiesChanged, onForegroundServicesChanged,
    // onProcessDied.
    private static final int FALLBACK_FG = IBinder.FIRST_CALL_TRANSACTION;
    private static final int FALLBACK_FGS = IBinder.FIRST_CALL_TRANSACTION + 1;
    private static final int FALLBACK_DIED = IBinder.FIRST_CALL_TRANSACTION + 2;

    private volatile Sink sink;
    private Binder binder;
    private IBinder activityManager;
    private int codeFg = -1;
    private int codeFgs = -1;
    private int codeDied = -1;
    private int codeRegister = -1;
    private int codeUnregister = -1;

    public ProcessObserverAndroid() {
    }

    @Override
    public synchronized boolean start(Sink sink) {
        if (sink == null) return false;
        try {
            Class<?> stub = Class.forName(OBSERVER_DESCRIPTOR + "$Stub");
            codeFg = transactionCode(stub,
                    "TRANSACTION_onForegroundActivitiesChanged", FALLBACK_FG);
            codeFgs = transactionCode(stub,
                    "TRANSACTION_onForegroundServicesChanged", FALLBACK_FGS);
            codeDied = transactionCode(stub,
                    "TRANSACTION_onProcessDied", FALLBACK_DIED);
            Class<?> amStub = Class.forName(AM_DESCRIPTOR + "$Stub");
            codeRegister = transactionCode(amStub,
                    "TRANSACTION_registerProcessObserver", -1);
            codeUnregister = transactionCode(amStub,
                    "TRANSACTION_unregisterProcessObserver", -1);
            if (codeRegister < 0) return false;

            Class<?> sm = Class.forName("android.os.ServiceManager");
            Method getService = sm.getMethod("getService", String.class);
            Object svc = getService.invoke(null, "activity");
            if (!(svc instanceof IBinder)) return false;
            activityManager = (IBinder) svc;

            this.sink = sink;
            this.binder = new ObserverBinder();
            Parcel data = Parcel.obtain();
            Parcel reply = Parcel.obtain();
            try {
                data.writeInterfaceToken(AM_DESCRIPTOR);
                data.writeStrongBinder(binder);
                boolean ok = activityManager.transact(
                        codeRegister, data, reply, 0);
                if (!ok) return false;
                reply.readException();
            } finally {
                data.recycle();
                reply.recycle();
            }
            return true;
        } catch (Throwable unavailable) {
            this.sink = null;
            this.binder = null;
            return false;
        }
    }

    @Override
    public synchronized void stop() {
        try {
            if (activityManager != null && binder != null
                    && codeUnregister > 0) {
                Parcel data = Parcel.obtain();
                Parcel reply = Parcel.obtain();
                try {
                    data.writeInterfaceToken(AM_DESCRIPTOR);
                    data.writeStrongBinder(binder);
                    activityManager.transact(
                            codeUnregister, data, reply, 0);
                } finally {
                    data.recycle();
                    reply.recycle();
                }
            }
        } catch (Throwable ignored) {
            // Best effort: a dead helper unregisters nothing
            // and harms nothing — the registration dies with
            // the binder when the helper process goes away.
        }
        sink = null;
        binder = null;
        activityManager = null;
    }

    /** One Stub transaction field, read reflectively; the
     *  fallback when the field is absent on this Android. */
    private static int transactionCode(Class<?> stub, String field,
                                       int fallback) {
        try {
            Field f = stub.getDeclaredField(field);
            f.setAccessible(true);
            return f.getInt(null);
        } catch (Throwable absent) {
            return fallback;
        }
    }

    /** The first token of /proc/<pid>/cmdline — the process
     *  name. "" when unreadable (the watcher then resolves
     *  the foreground itself). */
    private static String processName(int pid) {
        try {
            FileInputStream in = new FileInputStream(
                    "/proc/" + pid + "/cmdline");
            try {
                byte[] buf = new byte[256];
                int n = in.read(buf);
                if (n <= 0) return "";
                int end = 0;
                while (end < n && buf[end] != 0) end++;
                return new String(buf, 0, end, "UTF-8").trim();
            } finally {
                in.close();
            }
        } catch (Throwable unreadable) {
            return "";
        }
    }

    /** The raw Binder the system calls back. Decodes the
     *  three observer callbacks by hand; anything else is
     *  not ours and is handed to Binder's default handling. */
    private final class ObserverBinder extends Binder {

        @Override
        protected boolean onTransact(int code, Parcel data,
                                     Parcel reply, int flags) {
            Sink s = sink;
            if (s == null) return false;
            try {
                if (code == codeFg) {
                    data.readString(); // interface token
                    int pid = data.readInt();
                    data.readInt(); // uid
                    boolean fg = data.readInt() != 0;
                    s.foreground(pid, processName(pid), fg);
                    if (reply != null) reply.writeNoException();
                    return true;
                }
                if (code == codeFgs) {
                    // Foreground SERVICES changing is not a
                    // game coming to the front; acknowledged
                    // and otherwise ignored.
                    data.readString();
                    data.readInt();
                    data.readInt();
                    data.readInt();
                    if (reply != null) reply.writeNoException();
                    return true;
                }
                if (code == codeDied) {
                    data.readString();
                    int pid = data.readInt();
                    data.readInt(); // uid
                    s.died(pid, processName(pid));
                    if (reply != null) reply.writeNoException();
                    return true;
                }
            } catch (Throwable badParcel) {
                // A callback shaped differently on this
                // Android must not kill the helper's binder
                // thread; the event is simply lost and the
                // polling fallback covers detection.
                return false;
            }
            return false;
        }
    }
}

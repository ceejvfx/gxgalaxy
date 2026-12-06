package com.cjd.gxgalaxy;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.VpnService;
import android.os.ParcelFileDescriptor;

import java.io.FileInputStream;
import java.nio.ByteBuffer;

/**
 * Network guard: a local VPN that sinkholes traffic. While it
 * runs, only the game being played (plus any apps the user
 * allowed for this game's profile) are set as allowed apps on
 * the VPN — and the VPN itself forwards nothing anywhere, so
 * every other app's traffic goes into the void, while the
 * allowed apps bypass the VPN entirely and use the network
 * normally.
 *
 * Honest notes the UI repeats: this uses the phone's one VPN
 * slot (another VPN cannot run at the same time), Android
 * shows its key icon while it is on, and it blocks traffic —
 * it does not speed anything up by itself; the game simply
 * gets the connection to itself.
 */
public class GxVpnService extends VpnService implements Runnable {

    public static final String ACTION_START =
            "com.cjd.gxgalaxy.vpn.START";
    public static final String ACTION_STOP =
            "com.cjd.gxgalaxy.vpn.STOP";
    public static final String EXTRA_GAME = "game";
    public static final String EXTRA_ALLOWED = "allowed"; // String[] json list

    private static volatile boolean running;
    private static volatile String guardedGame = "";

    public static boolean isRunning() {
        return running;
    }

    public static String guardedGame() {
        return guardedGame;
    }

    private ParcelFileDescriptor iface;
    private Thread thread;
    private volatile boolean stop;

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            shutdown();
            stopSelf();
            return START_NOT_STICKY;
        }
        if (intent != null && ACTION_START.equals(intent.getAction())) {
            String game = intent.getStringExtra(EXTRA_GAME);
            String allowedJson = intent.getStringExtra(EXTRA_ALLOWED);
            startGuard(game, GxStore.jsonToList(allowedJson));
        }
        return START_STICKY;
    }

    private void startGuard(String game, java.util.List<String> extraAllowed) {
        shutdown();
        if (game == null || game.isEmpty()) {
            stopSelf();
            return;
        }
        try {
            Builder b = new Builder()
                    .setSession("Gx Galaxy network guard")
                    .addAddress("10.77.0.2", 32)
                    .addRoute("0.0.0.0", 0)
                    .setBlocking(true);
            // Allowed apps bypass the VPN; everything else is
            // routed into it and sinkholed below.
            b.addAllowedApplication(game);
            b.addAllowedApplication(getPackageName());
            for (String pkg : extraAllowed) {
                try {
                    b.addAllowedApplication(pkg);
                } catch (PackageManager.NameNotFoundException ignored) {
                }
            }
            iface = b.establish();
            if (iface == null) {
                stopSelf();
                return;
            }
            guardedGame = game;
            running = true;
            stop = false;
            thread = new Thread(this, "gx-vpn");
            thread.start();
        } catch (Exception e) {
            running = false;
            stopSelf();
        }
    }

    @Override
    public void run() {
        // Read packets and drop them. Nothing is forwarded,
        // logged or inspected — the contents never leave this
        // loop.
        try (FileInputStream in = new FileInputStream(iface.getFileDescriptor())) {
            ByteBuffer packet = ByteBuffer.allocate(32767);
            while (!stop) {
                int n = in.read(packet.array());
                if (n <= 0) {
                    Thread.sleep(20);
                }
                packet.clear();
            }
        } catch (Exception ignored) {
        }
    }

    private void shutdown() {
        stop = true;
        running = false;
        guardedGame = "";
        if (thread != null) {
            thread.interrupt();
            thread = null;
        }
        if (iface != null) {
            try {
                iface.close();
            } catch (Exception ignored) {
            }
            iface = null;
        }
    }

    @Override
    public void onRevoke() {
        shutdown();
        stopSelf();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        shutdown();
        super.onDestroy();
    }
}

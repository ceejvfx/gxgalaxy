package com.cjd.gxgalaxy;

import android.app.Notification;
import android.app.RemoteInput;
import android.content.Intent;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import java.util.ArrayList;
import java.util.List;

/**
 * Reads the phone's notifications for three game-bar jobs:
 * music controls (through the media sessions this access
 * unlocks), quick reply (sending through a notification's own
 * reply action), and holding notifications during a game
 * (they are snoozed, counted in the bar, and re-posted by the
 * system when the game ends). The user turns this access on by
 * hand in the system settings; without it those three tiles
 * simply explain themselves.
 */
public class GxNotificationListener extends NotificationListenerService {

    private static volatile GxNotificationListener instance;

    public static GxNotificationListener instance() {
        return instance;
    }

    public static boolean connected() {
        return instance != null;
    }

    /** While true, new notifications from other apps are held. */
    public static volatile boolean holding;
    private static int heldCount;

    public static int heldCount() {
        return heldCount;
    }

    public static void resetHeld() {
        heldCount = 0;
    }

    @Override
    public void onListenerConnected() {
        instance = this;
    }

    @Override
    public void onListenerDisconnected() {
        if (instance == this) instance = null;
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (!holding) return;
        if (sbn.getPackageName().equals(getPackageName())) return;
        if ((sbn.getNotification().flags
                & Notification.FLAG_ONGOING_EVENT) != 0) return;
        try {
            // Snooze for an hour; the watcher re-checks when the
            // game ends and the count in the bar is what the user
            // sees meanwhile. Snoozed notifications come back on
            // their own — nothing is deleted.
            snoozeNotification(sbn.getKey(), 60L * 60 * 1000);
            heldCount++;
        } catch (Exception ignored) {
        }
    }

    // Music --------------------------------------------------------

    public static final class MusicState {
        public String title = "";
        public String artist = "";
        public boolean playing;
        public boolean hasSession;
    }

    public MusicState musicState() {
        MediaController c = activeController();
        MusicState s = new MusicState();
        if (c == null) return s;
        s.hasSession = true;
        android.media.session.PlaybackState ps = c.getPlaybackState();
        s.playing = ps != null && ps.getState()
                == android.media.session.PlaybackState.STATE_PLAYING;
        android.media.MediaMetadata md = c.getMetadata();
        if (md != null) {
            CharSequence t = md.getText(
                    android.media.MediaMetadata.METADATA_KEY_TITLE);
            CharSequence a = md.getText(
                    android.media.MediaMetadata.METADATA_KEY_ARTIST);
            s.title = t == null ? "" : t.toString();
            s.artist = a == null ? "" : a.toString();
        }
        return s;
    }

    public void musicPlayPause() {
        MediaController c = activeController();
        if (c == null) return;
        android.media.session.PlaybackState ps = c.getPlaybackState();
        boolean playing = ps != null && ps.getState()
                == android.media.session.PlaybackState.STATE_PLAYING;
        if (playing) c.getTransportControls().pause();
        else c.getTransportControls().play();
    }

    public void musicNext() {
        MediaController c = activeController();
        if (c != null) c.getTransportControls().skipToNext();
    }

    public void musicPrev() {
        MediaController c = activeController();
        if (c != null) c.getTransportControls().skipToPrevious();
    }

    private MediaController activeController() {
        try {
            MediaSessionManager msm = (MediaSessionManager)
                    getSystemService(MEDIA_SESSION_SERVICE);
            List<MediaController> list = msm.getActiveSessions(
                    new android.content.ComponentName(this,
                            GxNotificationListener.class));
            return list.isEmpty() ? null : list.get(0);
        } catch (Exception e) {
            return null;
        }
    }

    // Quick reply ----------------------------------------------------

    public static final class Replyable {
        public String key;
        public String appLabel;
        public String title = "";
        public String text = "";
        public Notification.Action action;
        public RemoteInput remoteInput;
    }

    /** Notifications currently up that carry a reply action. */
    public List<Replyable> replyables() {
        List<Replyable> out = new ArrayList<>();
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (Exception e) {
            return out;
        }
        if (active == null) return out;
        for (StatusBarNotification sbn : active) {
            Notification n = sbn.getNotification();
            if (n.actions == null) continue;
            for (Notification.Action a : n.actions) {
                RemoteInput[] inputs = a.getRemoteInputs();
                if (inputs == null || inputs.length == 0) continue;
                Replyable r = new Replyable();
                r.key = sbn.getKey();
                r.appLabel = GameData.labelOf(this, sbn.getPackageName());
                Bundle ex = n.extras;
                CharSequence t = ex.getCharSequence(Notification.EXTRA_TITLE);
                CharSequence x = ex.getCharSequence(Notification.EXTRA_TEXT);
                r.title = t == null ? r.appLabel : t.toString();
                r.text = x == null ? "" : x.toString();
                r.action = a;
                r.remoteInput = inputs[0];
                out.add(r);
                break;
            }
        }
        return out;
    }

    /** Sends a reply through the notification's own action —
     *  the same button the user would tap in the shade. */
    public boolean sendReply(Replyable r, String message) {
        try {
            Intent intent = new Intent();
            Bundle results = new Bundle();
            results.putCharSequence(r.remoteInput.getResultKey(), message);
            RemoteInput.addResultsToIntent(
                    new RemoteInput[]{r.remoteInput}, intent, results);
            r.action.actionIntent.send(this, 0, intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}

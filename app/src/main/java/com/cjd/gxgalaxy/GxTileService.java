package com.cjd.gxgalaxy;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.provider.Settings;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/**
 * Quick Settings tile (v0.15): "Gx game bar". One tap
 * toggles the game bar for the game picked in the Lobby —
 * the bar carries Boost (Optimize) and every tool, so the
 * tile is the fast way in and out without opening the app.
 * The user adds it from the shade's tile editor; Settings
 * explains how. No game picked, or no draw-over-apps
 * permission yet: the tap opens Gx Galaxy instead of
 * failing silently. Works fully offline, like the bar.
 */
public class GxTileService extends TileService {

    /** Ask the system to refresh the tile (bar shown/hidden,
     *  selection changed). Safe anywhere; never throws. */
    static void refresh(Context ctx) {
        try {
            TileService.requestListeningState(ctx,
                    new ComponentName(ctx, GxTileService.class));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onStartListening() {
        super.onStartListening();
        paint();
    }

    private void paint() {
        Tile tile = getQsTile();
        if (tile == null) return;
        String pkg = GameStore.selectedGame(GxStore.of(this));
        boolean on = OverlayService.sessionShown;
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel("Gx game bar");
        tile.setIcon(Icon.createWithResource(this,
                R.drawable.ic_stat_gx));
        if (Build.VERSION.SDK_INT >= 29) {
            tile.setSubtitle(on ? "Bar is up — tap to hide"
                    : pkg == null ? "Pick a game in the Lobby"
                    : GameData.labelOf(this, pkg));
        }
        tile.updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        try {
            if (OverlayService.sessionShown) {
                Intent hide = new Intent(this, OverlayService.class);
                hide.setAction(OverlayService.ACTION_HIDE);
                startService(hide);
                paint();
                return;
            }
            String pkg = GameStore.selectedGame(GxStore.of(this));
            if (pkg == null || !Settings.canDrawOverlays(this)) {
                openApp(null);
                return;
            }
            Intent show = new Intent(this, OverlayService.class);
            show.setAction(OverlayService.ACTION_SHOW);
            show.putExtra(OverlayService.EXTRA_PKG, pkg);
            try {
                startForegroundService(show);
            } catch (Throwable refused) {
                // Background-start rules said no: land in the
                // app, which starts the bar from the
                // foreground and hands back to the game.
                openApp(pkg);
                return;
            }
            paint();
        } catch (Throwable bad) {
            CrashLog.recordCaught(this, "qs tile", bad);
            openApp(null);
        }
    }

    private void openApp(String showOverlayPkg) {
        Intent i = new Intent(this, MainActivity.class);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (showOverlayPkg != null) {
            i.putExtra(MainActivity.EXTRA_SHOW_OVERLAY,
                    showOverlayPkg);
        }
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                PendingIntent pi = PendingIntent.getActivity(this, 0, i,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE);
                startActivityAndCollapse(pi);
            } else {
                startActivityAndCollapse(i);
            }
        } catch (Throwable ignored) {
        }
    }
}

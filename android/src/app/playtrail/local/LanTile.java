package app.playtrail.local;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile "Thuisnetwerk": lets other devices on your Wi-Fi reach the server on this phone, or not. */
public class LanTile extends TileService {
    @Override
    public void onStartListening() {
        update();
    }

    private static long lastClick;

    @Override
    public void onClick() {
        long now = android.os.SystemClock.elapsedRealtime();
        boolean repeat = now - lastClick < 1500; // Samsung can deliver one tap as several clicks
        lastClick = now;
        if (repeat) return;
        if (!local()) {
            update();
            return;
        }
        boolean on = !MediaListener.prefs(this).getBoolean("lan", false);
        android.util.Log.i("Playtrail", "tile click: home network " + (on ? "on" : "off"));
        MediaListener.prefs(this).edit().putBoolean("lan", on).commit(); // commit: the restarted server reads it right away
        try {
            // the server runs as a foreground service, so this start is allowed from the tile
            startForegroundService(new Intent(this, ServerService.class).setAction(ServerService.RESTART));
        } catch (Exception e) {
            android.util.Log.w("Playtrail", "cannot restart server from tile", e);
        }
        update();
    }

    private boolean local() {
        return StartMenu.LOCAL.equals(MediaListener.prefs(this).getString("mode", null));
    }

    private void update() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = MediaListener.prefs(this).getBoolean("lan", false);
        t.setLabel(label());
        if (!local()) {
            t.setState(Tile.STATE_UNAVAILABLE);
            t.setSubtitle(T.t("Server niet op telefoon", "Server not on phone"));
        } else {
            t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
            String ip = ServerService.lanAddress(this);
            t.setSubtitle(on ? (ip != null ? ip + ":" + ServerService.PORT : T.t("Aan", "On")) : T.t("Alleen deze telefoon", "Only this phone"));
        }
        t.updateTile();
    }

    static String label() {
        return T.t("Thuisnetwerk", "Home network");
    }
}

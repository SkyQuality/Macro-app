package nl.macro;

import android.bluetooth.BluetoothAdapter;
import android.content.ComponentName;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Snelmenu-tegel: Bluetooth direct aan/uit, zonder hulpapp. */
public class BtTile extends TileService {
    public static void refresh(Context c) {
        try {
            TileService.requestListeningState(c, new ComponentName(c, BtTile.class));
        } catch (Exception ignored) { }
    }

    @Override
    public void onStartListening() {
        update();
    }

    @Override
    public void onClick() {
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) return;
        if (ad.isEnabled()) ad.disable(); else ad.enable();
        Tile t = getQsTile();
        if (t != null) {
            t.setState(ad.isEnabled() ? Tile.STATE_INACTIVE : Tile.STATE_ACTIVE);
            t.updateTile();
        }
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override public void run() { update(); }
        }, 1500);
    }

    void update() {
        Tile t = getQsTile();
        if (t == null) return;
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        boolean on = ad != null && ad.isEnabled();
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Bluetooth");
        t.updateTile();
    }
}

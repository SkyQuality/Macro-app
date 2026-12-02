package nl.macro;

import android.content.Intent;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import org.json.JSONObject;

/** Snelmenu-tegel die de gekozen macro start (kies de macro in Instellen). */
public class MacroTile extends TileService {
    @Override
    public void onStartListening() {
        Tile t = getQsTile();
        if (t == null) return;
        JSONObject m = Store.find(this, Store.prefs(this).getString("tile_macro", null));
        t.setLabel(m == null ? "Macro" : m.optString("name"));
        t.setState(m == null ? Tile.STATE_UNAVAILABLE : Tile.STATE_INACTIVE);
        t.updateTile();
    }

    @Override
    public void onClick() {
        String id = Store.prefs(this).getString("tile_macro", null);
        if (id == null || Store.find(this, id) == null) {
            Intent i = new Intent(this, SetupActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivityAndCollapse(i);
            return;
        }
        Engine.runById(this, id, false, "Tegel");
    }
}

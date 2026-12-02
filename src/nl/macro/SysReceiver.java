package nl.macro;

import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.location.LocationManager;
import android.net.Uri;

import org.json.JSONObject;

import java.util.List;

/** Ontvangt opstarten, Bluetooth-verbindingen, wekkers, locatie en widget-tikken. */
public class SysReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent i) {
        String a = i.getAction();
        if (a == null) return;
        switch (a) {
            case Intent.ACTION_BOOT_COMPLETED:
            case "android.intent.action.QUICKBOOT_POWERON":
                Engine.clearConnected(c);
                MacroService.start(c);
                Scheduler.rescheduleAll(c);
                Engine.fire(c, "boot", Engine.ev());
                break;
            case Intent.ACTION_MY_PACKAGE_REPLACED:
                MacroService.start(c);
                Scheduler.rescheduleAll(c);
                break;
            case BluetoothDevice.ACTION_ACL_CONNECTED:
            case BluetoothDevice.ACTION_ACL_DISCONNECTED: {
                BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (d == null) break;
                boolean on = BluetoothDevice.ACTION_ACL_CONNECTED.equals(a);
                String name = null;
                try { name = d.getName(); } catch (Exception ignored) { }
                Engine.setConnected(c, d.getAddress(), on);
                MacroService.start(c);
                Store.log(c, (on ? "Verbonden: " : "Ontkoppeld: ") + (name == null ? d.getAddress() : name));
                Engine.fire(c, on ? "bt_connected" : "bt_disconnected", Engine.ev("address", d.getAddress(), "name", name));
                break;
            }
            case Scheduler.ACTION_TIME: {
                String[] p = parts(i.getData());
                if (p != null) Engine.runById(c, p[0], true, "Tijdstip");
                Scheduler.rescheduleAll(c);
                break;
            }
            case Scheduler.ACTION_GEO: {
                String[] p = parts(i.getData());
                if (p == null) break;
                boolean entering = i.getBooleanExtra(LocationManager.KEY_PROXIMITY_ENTERING, true);
                JSONObject m = Store.find(c, p[0]);
                if (m == null || !m.optBoolean("enabled", true)) break;
                JSONObject t = m.optJSONArray("triggers").optJSONObject(Catalog.parseInt(p[1], 0));
                if (t != null && "enter".equals(t.optString("dir")) == entering) {
                    Engine.run(c, m, true, entering ? "Gebied binnen" : "Gebied verlaten");
                }
                break;
            }
            case Scheduler.ACTION_DELAYED: {
                String[] p = parts(i.getData());
                if (p == null) break;
                String addr = i.getStringExtra("address");
                if (addr != null && !addr.isEmpty() && Engine.connected(c).contains(addr.toUpperCase())) {
                    Store.log(c, "Overgeslagen: apparaat weer verbonden");
                    break;
                }
                JSONObject m = Store.find(c, p[0]);
                if (m != null && m.optBoolean("enabled", true)) Engine.run(c, m, true, "Ontkoppeld (vertraagd)");
                break;
            }
            case Scheduler.ACTION_RUN: {
                String id = i.getStringExtra("id");
                if (id != null) Engine.runById(c, id, false, "Widget/tegel");
                break;
            }
        }
    }

    /** macro://soort/<id>/<index> → {id, index} */
    static String[] parts(Uri u) {
        if (u == null) return null;
        List<String> seg = u.getPathSegments();
        if (seg.size() < 2) return null;
        return new String[]{seg.get(0), seg.get(1)};
    }
}

package nl.macro;

import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Koppelt gebeurtenissen aan macro's, controleert voorwaarden en voert acties uit. */
public final class Engine {
    private static final ExecutorService EX = Executors.newSingleThreadExecutor();

    /** Gebeurtenis van het systeem. Geeft het aantal gestarte macro's terug. */
    public static int fire(Context ctx, String type, JSONObject ev) {
        Context c = ctx.getApplicationContext();
        JSONArray ms = Store.load(c);
        int started = 0;
        for (int i = 0; i < ms.length(); i++) {
            JSONObject m = ms.optJSONObject(i);
            if (m == null || !m.optBoolean("enabled", true)) continue;
            JSONArray tr = m.optJSONArray("triggers");
            if (tr == null) continue;
            for (int j = 0; j < tr.length(); j++) {
                JSONObject t = tr.optJSONObject(j);
                if (t == null) continue;

                // Ontkoppelen met vertraging: plannen in plaats van direct uitvoeren.
                if ("bt_disconnected".equals(type) && "bt_disconnected".equals(t.optString("type")) && matches(t, ev)) {
                    int delay = Catalog.parseInt(t.optString("delay"), 0);
                    if (delay > 0) {
                        Scheduler.scheduleDelayed(c, m.optString("id"), j, delay, ev.optString("address"));
                        Store.log(c, "Gepland over " + delay + " min: " + m.optString("name"));
                        continue;
                    }
                }
                // Opnieuw verbonden: geplande "ontkoppeld"-macro annuleren.
                if ("bt_connected".equals(type) && "bt_disconnected".equals(t.optString("type"))) {
                    String dev = t.optString("device");
                    if (dev.isEmpty() || dev.equalsIgnoreCase(ev.optString("address"))) {
                        Scheduler.cancelDelayed(c, m.optString("id"), j);
                    }
                }

                // Scherm uit met vertraging: alleen uitvoeren als het scherm dan nog steeds uit is.
                if ("screen".equals(type) && "screen".equals(t.optString("type")) && "off".equals(ev.optString("state"))
                        && matches(t, ev) && Catalog.parseInt(t.optString("delay"), 0) > 0) {
                    scheduleScreenOff(c, m.optString("id"), Catalog.parseInt(t.optString("delay"), 0));
                    started++;
                    break;
                }

                if (type.equals(t.optString("type")) && matches(t, ev)) {
                    run(c, m, true, Catalog.title(t));
                    started++;
                    break;
                }
            }
        }
        return started;
    }

    static boolean matches(JSONObject t, JSONObject ev) {
        String type = t.optString("type");
        switch (type) {
            case "bt_connected":
            case "bt_disconnected": {
                String dev = t.optString("device");
                return dev.isEmpty() || dev.equalsIgnoreCase(ev.optString("address"));
            }
            case "bt_state": case "headset": case "charging": case "screen":
                return t.optString("state").equals(ev.optString("state"));
            case "wifi": {
                if (!t.optString("state").equals(ev.optString("state"))) return false;
                String ssid = t.optString("ssid").trim();
                return ssid.isEmpty() || ssid.equalsIgnoreCase(ev.optString("ssid"));
            }
            case "battery_low": {
                int pct = Catalog.parseInt(t.optString("pct"), 20);
                return ev.optInt("prev", 100) >= pct && ev.optInt("now", 100) < pct;
            }
            case "notification": {
                String app = t.optString("app");
                if (!app.isEmpty() && !app.equals(ev.optString("pkg"))) return false;
                String cont = t.optString("contains").trim().toLowerCase();
                return cont.isEmpty() || ev.optString("text").toLowerCase().contains(cont);
            }
            case "nfc":
                return !t.optString("tag").isEmpty() && t.optString("tag").equalsIgnoreCase(ev.optString("tag"));
            case "boot": case "call":
                return true;
            default:
                return false; // time, location en manual lopen via Scheduler/directe start
        }
    }

    public static void runById(Context ctx, String id, boolean checkConditions, String reason) {
        Context c = ctx.getApplicationContext();
        JSONObject m = Store.find(c, id);
        if (m == null) {
            Store.log(c, "Macro niet gevonden (" + id + ")");
            return;
        }
        run(c, m, checkConditions, reason);
    }

    public static void run(final Context c, final JSONObject m, final boolean checkConditions, final String reason) {
        EX.execute(new Runnable() {
            @Override
            public void run() {
                PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                PowerManager.WakeLock wl = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "macro:run");
                wl.acquire(10 * 60 * 1000L);
                try {
                    String name = m.optString("name");
                    if (checkConditions && !conditionsOk(c, m)) {
                        Store.log(c, "Voorwaarden niet ok: " + name);
                        return;
                    }
                    Store.log(c, "Start: " + name + " (" + reason + ")");
                    JSONArray ac = m.optJSONArray("actions");
                    if (ac == null) return;
                    for (int i = 0; i < ac.length(); i++) {
                        JSONObject a = ac.optJSONObject(i);
                        if (a == null) continue;
                        try {
                            String err = Actions.run(c, a);
                            if (err != null) Store.log(c, "  ! " + Catalog.title(a) + ": " + err);
                        } catch (Throwable e) {
                            Store.log(c, "  ! " + Catalog.title(a) + ": " + e);
                        }
                    }
                } finally {
                    if (wl.isHeld()) wl.release();
                }
            }
        });
    }

    // ---------- voorwaarden ----------
    static boolean conditionsOk(Context c, JSONObject m) {
        JSONArray cs = m.optJSONArray("conditions");
        if (cs == null) return true;
        for (int i = 0; i < cs.length(); i++) {
            JSONObject k = cs.optJSONObject(i);
            if (k != null && !condition(c, k)) return false;
        }
        return true;
    }

    private static volatile long screenOffAt = 0;
    private static final android.os.Handler H = new android.os.Handler(android.os.Looper.getMainLooper());

    /** Onthoudt wanneer het scherm uitging; een eerder geplande "scherm uit"-macro vervalt bij scherm aan. */
    public static void screenChanged(boolean on) {
        screenOffAt = on ? 0 : System.currentTimeMillis();
    }

    static void scheduleScreenOff(final Context c, final String id, int sec) {
        final long token = screenOffAt;
        H.postDelayed(new Runnable() {
            @Override
            public void run() {
                PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
                if (token == 0 || screenOffAt != token || pm.isInteractive()) {
                    Store.log(c, "Overgeslagen: scherm weer aan");
                    return;
                }
                JSONObject m = Store.find(c, id);
                if (m != null && m.optBoolean("enabled", true)) Engine.run(c, m, true, "Scherm uit (vertraagd)");
            }
        }, Math.min(sec, 3600) * 1000L);
    }

    public static boolean dndOn(Context c) {
        android.app.NotificationManager nm = (android.app.NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        int f = nm.getCurrentInterruptionFilter();
        return f != android.app.NotificationManager.INTERRUPTION_FILTER_ALL && f != android.app.NotificationManager.INTERRUPTION_FILTER_UNKNOWN;
    }

    static boolean condition(Context c, JSONObject k) {
        String t = k.optString("type");
        boolean yes = !"no".equals(k.optString("state"));
        switch (t) {
            case "c_bt": {
                BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
                boolean on = ad != null && ad.isEnabled();
                return "on".equals(k.optString("state")) == on;
            }
            case "c_bt_device": {
                Set<String> conn = connected(c);
                String dev = k.optString("device");
                boolean is = dev.isEmpty() ? !conn.isEmpty() : conn.contains(dev.toUpperCase());
                return is == yes;
            }
            case "c_wifi": {
                String cur = currentSsid(c);
                String want = k.optString("ssid").trim();
                boolean is = want.isEmpty() ? cur != null : cur != null && cur.equalsIgnoreCase(want);
                return is == yes;
            }
            case "c_charging":
                return isCharging(c) == yes;
            case "c_screen":
                return ((PowerManager) c.getSystemService(Context.POWER_SERVICE)).isInteractive() == yes;
            case "c_dnd":
                return dndOn(c) == yes;
            case "c_battery": {
                int lvl = batteryPct(c);
                int pct = Catalog.parseInt(k.optString("pct"), 50);
                return "below".equals(k.optString("op")) ? lvl < pct : lvl > pct;
            }
            case "c_time": {
                int from = minutes(k.optString("from")), to = minutes(k.optString("to"));
                Calendar cal = Calendar.getInstance();
                int now = cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE);
                return from <= to ? (now >= from && now < to) : (now >= from || now < to);
            }
        }
        return true;
    }

    static int minutes(String hhmm) {
        try {
            String[] p = hhmm.split(":");
            return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
        } catch (Exception e) {
            return 0;
        }
    }

    // ---------- systeemstatus ----------
    public static Set<String> connected(Context c) {
        return new HashSet<>(Store.prefs(c).getStringSet("bt_conn", new HashSet<String>()));
    }

    public static void setConnected(Context c, String address, boolean on) {
        SharedPreferences p = Store.prefs(c);
        Set<String> s = connected(c);
        if (address != null) {
            if (on) s.add(address.toUpperCase()); else s.remove(address.toUpperCase());
        }
        p.edit().putStringSet("bt_conn", s).apply();
    }

    public static void clearConnected(Context c) {
        Store.prefs(c).edit().putStringSet("bt_conn", new HashSet<String>()).apply();
    }

    /** Huidige wifi-naam, of null als er geen wifi is (of geen locatietoestemming). */
    @SuppressWarnings("deprecation")
    public static String currentSsid(Context c) {
        try {
            WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            WifiInfo wi = wm.getConnectionInfo();
            if (wi == null || wi.getNetworkId() == -1) return null;
            String s = wi.getSSID();
            if (s == null || s.contains("unknown ssid")) return null;
            if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 1) s = s.substring(1, s.length() - 1);
            return s;
        } catch (Exception e) {
            return null;
        }
    }

    public static boolean isCharging(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return b != null && b.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0;
    }

    public static int batteryPct(Context c) {
        Intent b = c.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        if (b == null) return 100;
        int l = b.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), s = b.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
        return l < 0 ? 100 : (int) (l * 100f / s);
    }

    public static JSONObject ev(String... kv) {
        JSONObject o = new JSONObject();
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) o.put(kv[i], kv[i + 1] == null ? "" : kv[i + 1]);
        } catch (Exception ignored) { }
        return o;
    }
}

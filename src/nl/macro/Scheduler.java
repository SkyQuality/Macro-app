package nl.macro;

import android.Manifest;
import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/** Plant tijd-triggers, locatiegebieden en vertraagde "ontkoppeld"-acties. */
public final class Scheduler {
    public static final String ACTION_TIME = "nl.macro.TIME";
    public static final String ACTION_GEO = "nl.macro.GEO";
    public static final String ACTION_DELAYED = "nl.macro.DELAYED";
    public static final String ACTION_RUN = "nl.macro.RUN";

    static PendingIntent pi(Context c, String action, String uri, int flags) {
        Intent i = new Intent(c, SysReceiver.class).setAction(action).setData(Uri.parse(uri));
        return PendingIntent.getBroadcast(c, 0, i, flags);
    }

    public static void rescheduleAll(Context ctx) {
        Context c = ctx.getApplicationContext();
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        LocationManager lm = (LocationManager) c.getSystemService(Context.LOCATION_SERVICE);

        // Oude planningen opruimen
        try {
            JSONArray old = new JSONArray(Store.prefs(c).getString("sched", "[]"));
            for (int i = 0; i < old.length(); i++) {
                String[] p = old.getString(i).split("\\|", 2);
                PendingIntent x = pi(c, p[0], p[1], PendingIntent.FLAG_NO_CREATE);
                if (x != null) {
                    am.cancel(x);
                    if (ACTION_GEO.equals(p[0])) {
                        try { lm.removeProximityAlert(x); } catch (Exception ignored) { }
                    }
                    x.cancel();
                }
            }
        } catch (Exception ignored) { }

        JSONArray now = new JSONArray();
        boolean locOk = c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
        JSONArray ms = Store.load(c);
        for (int i = 0; i < ms.length(); i++) {
            JSONObject m = ms.optJSONObject(i);
            if (m == null || !m.optBoolean("enabled", true)) continue;
            JSONArray tr = m.optJSONArray("triggers");
            if (tr == null) continue;
            for (int j = 0; j < tr.length(); j++) {
                JSONObject t = tr.optJSONObject(j);
                if (t == null) continue;
                String id = m.optString("id");
                if ("time".equals(t.optString("type"))) {
                    long at = nextTime(t.optString("time"), t.optString("days"));
                    if (at <= 0) continue;
                    String uri = "macro://time/" + id + "/" + j;
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c, ACTION_TIME, uri, PendingIntent.FLAG_UPDATE_CURRENT));
                    now.put(ACTION_TIME + "|" + uri);
                } else if ("location".equals(t.optString("type")) && locOk) {
                    double lat = Catalog.parseDouble(t.optString("lat"), 0), lon = Catalog.parseDouble(t.optString("lon"), 0);
                    if (lat == 0 && lon == 0) continue;
                    float r = Catalog.parseInt(t.optString("radius"), 200);
                    String uri = "macro://geo/" + id + "/" + j;
                    try {
                        lm.addProximityAlert(lat, lon, Math.max(50, r), -1, pi(c, ACTION_GEO, uri, PendingIntent.FLAG_UPDATE_CURRENT));
                        now.put(ACTION_GEO + "|" + uri);
                    } catch (Exception e) {
                        Store.log(c, "Locatie-trigger mislukt: " + e.getMessage());
                    }
                }
            }
        }
        Store.prefs(c).edit().putString("sched", now.toString()).apply();
    }

    /** Volgend moment in ms; days = cijfers 1 (ma) t/m 7 (zo). */
    static long nextTime(String hhmm, String days) {
        int min = Engine.minutes(hhmm);
        if (days == null || days.isEmpty()) days = "1234567";
        Calendar cal = Calendar.getInstance();
        long now = cal.getTimeInMillis();
        for (int d = 0; d < 8; d++) {
            Calendar k = Calendar.getInstance();
            k.add(Calendar.DAY_OF_YEAR, d);
            k.set(Calendar.HOUR_OF_DAY, min / 60);
            k.set(Calendar.MINUTE, min % 60);
            k.set(Calendar.SECOND, 0);
            k.set(Calendar.MILLISECOND, 0);
            int dow = k.get(Calendar.DAY_OF_WEEK); // zo=1 .. za=7
            int ours = ((dow + 5) % 7) + 1;        // ma=1 .. zo=7
            if (k.getTimeInMillis() > now + 1000 && days.indexOf((char) ('0' + ours)) >= 0) return k.getTimeInMillis();
        }
        return -1;
    }

    public static void scheduleDelayed(Context c, String macroId, int idx, int minutes, String address) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        String uri = "macro://delay/" + macroId + "/" + idx + "?a=" + Uri.encode(address == null ? "" : address);
        Intent i = new Intent(c, SysReceiver.class).setAction(ACTION_DELAYED).setData(Uri.parse("macro://delay/" + macroId + "/" + idx));
        i.putExtra("address", address);
        PendingIntent p = PendingIntent.getBroadcast(c, 0, i, PendingIntent.FLAG_UPDATE_CURRENT);
        am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + minutes * 60000L, p);
    }

    public static void cancelDelayed(Context c, String macroId, int idx) {
        PendingIntent p = pi(c, ACTION_DELAYED, "macro://delay/" + macroId + "/" + idx, PendingIntent.FLAG_NO_CREATE);
        if (p != null) {
            ((AlarmManager) c.getSystemService(Context.ALARM_SERVICE)).cancel(p);
            p.cancel();
            Store.log(c, "Geplande actie geannuleerd (weer verbonden)");
        }
    }
}

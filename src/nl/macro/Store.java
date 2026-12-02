package nl.macro;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/** Opslag van macro's (JSON-bestand), instellingen en een klein logboek. */
public final class Store {
    private static final Object LOCK = new Object();
    private static JSONArray cache;

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("macro", Context.MODE_PRIVATE);
    }

    private static File file(Context c) {
        return new File(c.getFilesDir(), "macros.json");
    }

    public static JSONArray load(Context c) {
        synchronized (LOCK) {
            if (cache != null) return copy(cache);
            JSONArray a = new JSONArray();
            File f = file(c);
            if (f.exists()) {
                try {
                    FileInputStream in = new FileInputStream(f);
                    byte[] b = new byte[(int) f.length()];
                    int off = 0;
                    while (off < b.length) {
                        int r = in.read(b, off, b.length - off);
                        if (r < 0) break;
                        off += r;
                    }
                    in.close();
                    a = new JSONArray(new String(b, StandardCharsets.UTF_8));
                } catch (Exception e) {
                    log(c, "Fout bij laden: " + e.getMessage());
                }
            } else {
                a = seed();
                saveInternal(c, a);
            }
            cache = a;
            return copy(a);
        }
    }

    private static JSONArray copy(JSONArray a) {
        try {
            return new JSONArray(a.toString());
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    public static void save(Context c, JSONArray a) {
        synchronized (LOCK) {
            saveInternal(c, a);
            cache = copy(a);
        }
    }

    private static void saveInternal(Context c, JSONArray a) {
        try {
            File tmp = new File(c.getFilesDir(), "macros.json.tmp");
            FileOutputStream out = new FileOutputStream(tmp);
            out.write(a.toString(2).getBytes(StandardCharsets.UTF_8));
            out.close();
            tmp.renameTo(file(c));
        } catch (Exception e) {
            log(c, "Fout bij opslaan: " + e.getMessage());
        }
    }

    public static JSONObject find(Context c, String id) {
        if (id == null) return null;
        JSONArray a = load(c);
        for (int i = 0; i < a.length(); i++) {
            JSONObject m = a.optJSONObject(i);
            if (m != null && id.equals(m.optString("id"))) return m;
        }
        return null;
    }

    public static void upsert(Context c, JSONObject m) {
        JSONArray a = load(c);
        String id = m.optString("id");
        boolean done = false;
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && id.equals(x.optString("id"))) {
                try { a.put(i, m); } catch (Exception ignored) { }
                done = true;
                break;
            }
        }
        if (!done) a.put(m);
        save(c, a);
    }

    public static void delete(Context c, String id) {
        JSONArray a = load(c);
        JSONArray b = new JSONArray();
        for (int i = 0; i < a.length(); i++) {
            JSONObject x = a.optJSONObject(i);
            if (x != null && !id.equals(x.optString("id"))) b.put(x);
        }
        save(c, b);
    }

    public static String newId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public static JSONObject newMacro(String name) {
        JSONObject m = new JSONObject();
        try {
            m.put("id", newId());
            m.put("name", name);
            m.put("enabled", true);
            m.put("triggers", new JSONArray());
            m.put("conditions", new JSONArray());
            m.put("actions", new JSONArray());
        } catch (Exception ignored) { }
        return m;
    }

    private static JSONArray seed() {
        JSONArray a = new JSONArray();
        try {
            JSONObject m = newMacro("Auto → Flitsmeister");
            m.put("enabled", false);
            m.getJSONArray("triggers").put(new JSONObject().put("type", "bt_connected").put("device", "").put("deviceName", ""));
            m.getJSONArray("conditions").put(new JSONObject().put("type", "c_bt").put("state", "on"));
            m.getJSONArray("actions").put(new JSONObject().put("type", "a_app").put("app", "").put("appName", ""));
            a.put(m);

            JSONObject n = newMacro("Bluetooth uit na rijden");
            n.put("enabled", false);
            n.getJSONArray("triggers").put(new JSONObject().put("type", "bt_disconnected").put("device", "").put("deviceName", "").put("delay", "2"));
            n.getJSONArray("actions").put(new JSONObject().put("type", "a_bt").put("state", "off"));
            a.put(n);
        } catch (Exception ignored) { }
        return a;
    }

    // ---------- logboek ----------
    public static void log(Context c, String msg) {
        try {
            SharedPreferences p = prefs(c);
            synchronized (LOCK) {
                String t = new SimpleDateFormat("dd-MM HH:mm:ss", Locale.US).format(new Date());
                String old = p.getString("log", "");
                String all = t + "  " + msg + "\n" + old;
                String[] lines = all.split("\n");
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < Math.min(60, lines.length); i++) sb.append(lines[i]).append('\n');
                p.edit().putString("log", sb.toString()).apply();
            }
        } catch (Exception ignored) { }
    }
}

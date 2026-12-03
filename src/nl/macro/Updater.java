package nl.macro;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.ProgressDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * Updates via GitHub: leest version.json uit de openbare repository,
 * downloadt de nieuwe APK en laat Android de installatie bevestigen.
 */
public final class Updater {
    public static final String REPO = "SkyQuality/Macro-app";
    static final String VERSION_URL = "https://raw.githubusercontent.com/" + REPO + "/main/version.json";
    static final String CH_UPDATE = "updates";
    static final long INTERVAL = 3 * 60 * 60 * 1000L;
    /** Bij openen van de app: hooguit eens per 10 minuten controleren. */
    static final long OPEN_INTERVAL = 10 * 60 * 1000L;

    public interface Cb {
        /** info == null en error == null: je hebt de nieuwste versie. */
        void result(JSONObject info, String error);
    }

    @SuppressWarnings("deprecation")
    public static int currentCode(Context c) {
        try {
            PackageInfo pi = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            return pi.versionCode;
        } catch (Exception e) {
            return 0;
        }
    }

    public static String currentName(Context c) {
        try {
            return c.getPackageManager().getPackageInfo(c.getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "?";
        }
    }

    /** Controleert op de achtergrond; resultaat komt op de hoofdthread. */
    public static void check(final Context ctx, final Cb cb) {
        final Context c = ctx.getApplicationContext();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                JSONObject info = null;
                String err = null;
                try {
                    HttpURLConnection con = (HttpURLConnection) new URL(VERSION_URL + "?t=" + System.currentTimeMillis()).openConnection();
                    con.setConnectTimeout(10000);
                    con.setReadTimeout(15000);
                    con.setUseCaches(false);
                    int code = con.getResponseCode();
                    if (code != 200) {
                        err = "server gaf " + code;
                    } else {
                        InputStream in = con.getInputStream();
                        ByteArrayOutputStream bo = new ByteArrayOutputStream();
                        byte[] buf = new byte[8192];
                        int r;
                        while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
                        in.close();
                        JSONObject j = new JSONObject(new String(bo.toByteArray(), StandardCharsets.UTF_8));
                        if (j.optInt("versionCode", 0) > currentCode(c)) info = j;
                    }
                    con.disconnect();
                    Store.prefs(c).edit().putLong("upd_last", System.currentTimeMillis()).apply();
                } catch (Exception e) {
                    err = e.getMessage();
                }
                final JSONObject fi = info;
                final String fe = err;
                main.post(new Runnable() {
                    @Override public void run() { cb.result(fi, fe); }
                });
            }
        }).start();
    }

    /** Automatische check (max. eens per 3 uur); toont een melding bij een update. */
    public static void autoCheck(final Context ctx) {
        final Context c = ctx.getApplicationContext();
        long last = Store.prefs(c).getLong("upd_last", 0);
        if (System.currentTimeMillis() - last < INTERVAL) return;
        check(c, new Cb() {
            @Override
            public void result(JSONObject info, String error) {
                if (info != null) notifyUpdate(c, info);
            }
        });
    }

    static void notifyUpdate(Context c, JSONObject info) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CH_UPDATE) == null) {
            nm.createNotificationChannel(new android.app.NotificationChannel(CH_UPDATE, "Updates", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(c, MainActivity.class).putExtra("update", true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        Notification n = new Notification.Builder(c, CH_UPDATE)
                .setSmallIcon(R.drawable.ic_bolt)
                .setContentTitle("Update beschikbaar: " + info.optString("versionName"))
                .setContentText("Tik om Macro's bij te werken")
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(c, 77, open, PendingIntent.FLAG_UPDATE_CURRENT))
                .build();
        nm.notify(77, n);
    }

    /** Dialoog: check → tonen → bijwerken. quiet = geen melding als alles actueel is. */
    public static void prompt(final Activity a, final boolean quiet) {
        check(a, new Cb() {
            @Override
            public void result(final JSONObject info, String error) {
                if (a.isFinishing()) return;
                if (info == null) {
                    if (!quiet) {
                        Toast.makeText(a, error != null ? "Controleren mislukt: " + error
                                : "Je hebt de nieuwste versie (" + currentName(a) + ")", Toast.LENGTH_SHORT).show();
                    }
                    return;
                }
                String notes = info.optString("notes");
                new AlertDialog.Builder(a)
                        .setTitle("Update " + info.optString("versionName") + " beschikbaar")
                        .setMessage((notes.isEmpty() ? "" : notes + "\n\n") + "Je macro's blijven bewaard.")
                        .setPositiveButton("Bijwerken", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { install(a, info); }
                        })
                        .setNegativeButton("Later", null).show();
            }
        });
    }

    static byte[] download(String url) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url + (url.contains("?") ? "&" : "?") + "t=" + System.currentTimeMillis()).openConnection();
        con.setConnectTimeout(15000);
        con.setReadTimeout(30000);
        con.setUseCaches(false);
        con.setInstanceFollowRedirects(true);
        if (con.getResponseCode() != 200) throw new Exception("download gaf " + con.getResponseCode());
        InputStream in = con.getInputStream();
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int r;
        while ((r = in.read(buf)) > 0) bo.write(buf, 0, r);
        in.close();
        con.disconnect();
        return bo.toByteArray();
    }

    public static void install(final Activity a, final JSONObject info) {
        if (!a.getPackageManager().canRequestPackageInstalls()) {
            Toast.makeText(a, "Sta \"Onbekende apps installeren\" toe en tik daarna opnieuw op Bijwerken", Toast.LENGTH_LONG).show();
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + a.getPackageName())));
            } catch (Exception ignored) { }
            return;
        }
        @SuppressWarnings("deprecation")
        final ProgressDialog pd = new ProgressDialog(a);
        pd.setMessage("Update downloaden…");
        pd.setCancelable(false);
        pd.show();
        final Handler main = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override
            public void run() {
                String err = null;
                try {
                    File f = new File(a.getCacheDir(), "update.apk");
                    byte[] buf = new byte[65536];
                    int r;
                    byte[] apk;
                    org.json.JSONArray parts = info.optJSONArray("parts");
                    if (parts != null && parts.length() > 0) {
                        // De APK staat in de repository als base64-tekst, verdeeld over delen
                        StringBuilder sb = new StringBuilder();
                        for (int i = 0; i < parts.length(); i++) {
                            sb.append(new String(download(parts.getString(i)), StandardCharsets.US_ASCII));
                        }
                        apk = android.util.Base64.decode(sb.toString(), android.util.Base64.DEFAULT);
                    } else {
                        apk = download(info.getString("apk"));
                        if (info.getString("apk").endsWith(".b64")) {
                            apk = android.util.Base64.decode(new String(apk, StandardCharsets.US_ASCII), android.util.Base64.DEFAULT);
                        }
                    }
                    OutputStream out = new FileOutputStream(f);
                    out.write(apk);
                    out.close();

                    PackageInstaller pi = a.getPackageManager().getPackageInstaller();
                    PackageInstaller.SessionParams sp = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                    sp.setAppPackageName(a.getPackageName());
                    int sid = pi.createSession(sp);
                    PackageInstaller.Session s = pi.openSession(sid);
                    OutputStream so = s.openWrite("base.apk", 0, f.length());
                    InputStream fi = new FileInputStream(f);
                    while ((r = fi.read(buf)) > 0) so.write(buf, 0, r);
                    fi.close();
                    s.fsync(so);
                    so.close();
                    Intent done = new Intent(a, InstallReceiver.class);
                    PendingIntent p = PendingIntent.getBroadcast(a, sid, done, PendingIntent.FLAG_UPDATE_CURRENT);
                    s.commit(p.getIntentSender());
                    s.close();
                } catch (Exception e) {
                    err = e.getMessage();
                }
                final String fe = err;
                main.post(new Runnable() {
                    @Override public void run() {
                        try { pd.dismiss(); } catch (Exception ignored) { }
                        if (fe != null) Toast.makeText(a, "Update mislukt: " + fe, Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }
}

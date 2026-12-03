package nl.macro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.bluetooth.BluetoothAdapter;
import android.content.Context;
import android.content.Intent;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.wifi.WifiManager;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.telephony.SmsManager;
import android.view.KeyEvent;

import org.json.JSONObject;

import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Voert één actie uit. Geeft null terug bij succes, anders een korte foutmelding. */
public final class Actions {
    public static final String CH_MSG = "meldingen";
    private static int notifId = 100;
    private static boolean torchOn = false;

    public static String run(final Context c, JSONObject a) throws Exception {
        String t = a.optString("type");
        switch (t) {
            case "a_bt": {
                BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
                if (ad == null) return "geen Bluetooth";
                String s = a.optString("state");
                boolean on = "toggle".equals(s) ? !ad.isEnabled() : "on".equals(s);
                boolean ok = on ? ad.enable() : ad.disable();
                return ok || ad.isEnabled() == on ? null : "telefoon weigerde";
            }
            case "a_wifi": {
                WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                String s = a.optString("state");
                boolean on = "toggle".equals(s) ? !wm.isWifiEnabled() : "on".equals(s);
                return wm.setWifiEnabled(on) ? null : "telefoon weigerde";
            }
            case "a_app":
                return openApp(c, a.optString("app"), a.optString("appName"));
            case "a_close": {
                String pkg = a.optString("app");
                if (pkg.isEmpty()) return "geen app gekozen";
                Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(home);
                Thread.sleep(800);
                ((android.app.ActivityManager) c.getSystemService(Context.ACTIVITY_SERVICE)).killBackgroundProcesses(pkg);
                return null;
            }
            case "a_forcestop":
                return ForceStopService.stop(c, a.optString("app"));
            case "a_media": {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                int code;
                switch (a.optString("key")) {
                    case "play": code = KeyEvent.KEYCODE_MEDIA_PLAY; break;
                    case "pause": code = KeyEvent.KEYCODE_MEDIA_PAUSE; break;
                    case "next": code = KeyEvent.KEYCODE_MEDIA_NEXT; break;
                    case "previous": code = KeyEvent.KEYCODE_MEDIA_PREVIOUS; break;
                    default: code = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
                }
                long now = SystemClock.uptimeMillis();
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, code, 0));
                am.dispatchMediaKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, code, 0));
                return null;
            }
            case "a_volume": {
                if (!"no".equals(a.optString("skipdnd")) && Engine.dndOn(c)) {
                    Store.log(c, "  Volume overgeslagen: Niet storen staat aan");
                    return null;
                }
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                String st = a.optString("stream");
                int stream = "notification".equals(st) ? AudioManager.STREAM_NOTIFICATION
                        : "ring".equals(st) ? AudioManager.STREAM_RING
                        : "alarm".equals(st) ? AudioManager.STREAM_ALARM : AudioManager.STREAM_MUSIC;
                int max = am.getStreamMaxVolume(stream);
                int pct = clamp(Catalog.parseInt(a.optString("pct"), 70), 0, 100);
                int vol = Math.round(max * pct / 100f);
                if (vol == 0 && (stream == AudioManager.STREAM_NOTIFICATION || stream == AudioManager.STREAM_RING)) {
                    int min = android.os.Build.VERSION.SDK_INT >= 28 ? am.getStreamMinVolume(stream) : 0;
                    vol = Math.max(vol, min);
                }
                try {
                    am.setStreamVolume(stream, vol, 0);
                } catch (SecurityException e) {
                    return "geen toestemming (geef Niet storen-toegang in Instellen)";
                }
                return null;
            }
            case "a_dnd": {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                if (!nm.isNotificationPolicyAccessGranted()) return "geen toegang tot Niet storen (zie Instellen)";
                String mode = a.optString("mode");
                nm.setInterruptionFilter("priority".equals(mode) ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        : "none".equals(mode) ? NotificationManager.INTERRUPTION_FILTER_NONE
                        : NotificationManager.INTERRUPTION_FILTER_ALL);
                return null;
            }
            case "a_ringer": {
                AudioManager am = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
                am.setRingerMode("vibrate".equals(a.optString("mode")) ? AudioManager.RINGER_MODE_VIBRATE : AudioManager.RINGER_MODE_NORMAL);
                return null;
            }
            case "a_brightness": {
                if (!Settings.System.canWrite(c)) return "geen toestemming voor systeeminstellingen (zie Instellen)";
                if ("auto".equals(a.optString("mode"))) {
                    Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC);
                } else {
                    int pct = clamp(Catalog.parseInt(a.optString("pct"), 50), 1, 100);
                    Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
                    Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, Math.round(pct * 255 / 100f));
                }
                return null;
            }
            case "a_timeout": {
                if (!Settings.System.canWrite(c)) return "geen toestemming voor systeeminstellingen (zie Instellen)";
                int sec = clamp(Catalog.parseInt(a.optString("sec"), 120), 10, 3600);
                Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_OFF_TIMEOUT, sec * 1000);
                return null;
            }
            case "a_torch": {
                CameraManager cm = (CameraManager) c.getSystemService(Context.CAMERA_SERVICE);
                String camId = null;
                for (String id : cm.getCameraIdList()) {
                    Boolean f = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (f != null && f) { camId = id; break; }
                }
                if (camId == null) return "geen flitser";
                String s = a.optString("state");
                boolean on = "toggle".equals(s) ? !torchOn : "on".equals(s);
                cm.setTorchMode(camId, on);
                torchOn = on;
                return null;
            }
            case "a_notify":
                notify(c, "Macro", a.optString("text"), null);
                return null;
            case "a_speak":
                return speak(c, a.optString("text"));
            case "a_sms": {
                String nr = a.optString("number").trim();
                if (nr.isEmpty()) return "geen nummer";
                SmsManager sm = SmsManager.getDefault();
                ArrayList<String> parts = sm.divideMessage(a.optString("text"));
                sm.sendMultipartTextMessage(nr, null, parts, null, null);
                return null;
            }
            case "a_http":
                return http(a.optString("method"), a.optString("url"), a.optString("body"));
            case "a_wait": {
                int sec = clamp(Catalog.parseInt(a.optString("sec"), 10), 0, 6 * 3600);
                Thread.sleep(sec * 1000L);
                return null;
            }
        }
        return "onbekende actie";
    }

    static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }

    static String openApp(Context c, String pkg, String name) {
        if (pkg == null || pkg.isEmpty()) return "geen app gekozen";
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return "app niet gevonden";
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED);
        try {
            c.startActivity(i);
        } catch (Exception e) {
            // val terug op een melding
        }
        if (!Settings.canDrawOverlays(c)) {
            // Zonder "weergeven over andere apps" kan Android het openen blokkeren: geef een tikbare melding.
            notify(c, "Tik om " + (name.isEmpty() ? "de app" : name) + " te openen", "Macro wilde de app openen", i);
        }
        return null;
    }

    public static void ensureChannels(Context c) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm.getNotificationChannel(CH_MSG) == null) {
            NotificationChannel ch = new NotificationChannel(CH_MSG, "Meldingen van macro's", NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
        if (nm.getNotificationChannel(MacroService.CH) == null) {
            NotificationChannel ch = new NotificationChannel(MacroService.CH, "Achtergronddienst", NotificationManager.IMPORTANCE_MIN);
            ch.setShowBadge(false);
            nm.createNotificationChannel(ch);
        }
    }

    static void notify(Context c, String title, String text, Intent tap) {
        ensureChannels(c);
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        Notification.Builder b = new Notification.Builder(c, CH_MSG)
                .setSmallIcon(R.drawable.ic_bolt)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true);
        if (tap != null) {
            b.setContentIntent(PendingIntent.getActivity(c, notifId, tap, PendingIntent.FLAG_UPDATE_CURRENT));
            b.setFullScreenIntent(PendingIntent.getActivity(c, notifId + 1000, tap, PendingIntent.FLAG_UPDATE_CURRENT), true);
        }
        nm.notify(notifId++, b.build());
    }

    static String speak(Context c, final String text) throws InterruptedException {
        final CountDownLatch init = new CountDownLatch(1), done = new CountDownLatch(1);
        final int[] status = {TextToSpeech.ERROR};
        final TextToSpeech[] holder = new TextToSpeech[1];
        holder[0] = new TextToSpeech(c, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int s) {
                status[0] = s;
                init.countDown();
            }
        });
        init.await(10, TimeUnit.SECONDS);
        TextToSpeech tts = holder[0];
        if (status[0] != TextToSpeech.SUCCESS) {
            tts.shutdown();
            return "spraak niet beschikbaar";
        }
        tts.setLanguage(new Locale("nl", "NL"));
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { done.countDown(); }
            @Override public void onError(String id) { done.countDown(); }
        });
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, new Bundle(), "m");
        done.await(60, TimeUnit.SECONDS);
        tts.shutdown();
        return null;
    }

    static String http(String method, String url, String body) throws Exception {
        if (url == null || url.trim().isEmpty()) return "geen URL";
        HttpURLConnection con = (HttpURLConnection) new URL(url.trim()).openConnection();
        con.setConnectTimeout(10000);
        con.setReadTimeout(15000);
        con.setRequestMethod("POST".equals(method) ? "POST" : "GET");
        if ("POST".equals(method)) {
            con.setDoOutput(true);
            String b = body == null ? "" : body;
            con.setRequestProperty("Content-Type", b.trim().startsWith("{") ? "application/json" : "text/plain; charset=utf-8");
            OutputStream os = con.getOutputStream();
            os.write(b.getBytes(StandardCharsets.UTF_8));
            os.close();
        }
        int code = con.getResponseCode();
        con.disconnect();
        return code >= 200 && code < 400 ? null : "HTTP " + code;
    }
}

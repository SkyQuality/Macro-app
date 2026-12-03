package nl.macro;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothAdapter;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.net.NetworkInfo;
import android.net.wifi.WifiManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.telephony.TelephonyManager;

/** Voorgronddienst die systeemgebeurtenissen opvangt en doorgeeft aan de Engine. */
public class MacroService extends Service {
    public static final String CH = "dienst";

    private boolean wifiConnected = false;
    private String lastSsid = null;
    private int lastBattery = -1;
    private String lastCallState = "";
    private boolean audioInit = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    public static void start(Context c) {
        try {
            c.startForegroundService(new Intent(c, MacroService.class));
        } catch (Exception e) {
            Store.log(c, "Dienst starten mislukt: " + e.getMessage());
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        Actions.ensureChannels(this);
        Intent open = new Intent(this, MainActivity.class);
        Notification n = new Notification.Builder(this, CH)
                .setSmallIcon(R.drawable.ic_bolt)
                .setContentTitle("Macro's actief")
                .setContentText("Luistert naar je triggers")
                .setOngoing(true)
                .setContentIntent(PendingIntent.getActivity(this, 1, open, PendingIntent.FLAG_UPDATE_CURRENT))
                .build();
        startForeground(1, n);

        IntentFilter f = new IntentFilter();
        f.addAction(BluetoothAdapter.ACTION_STATE_CHANGED);
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        f.addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION);
        registerReceiver(receiver, f);

        AudioManager am = (AudioManager) getSystemService(AUDIO_SERVICE);
        am.registerAudioDeviceCallback(audioCb, handler);
        handler.postDelayed(new Runnable() {
            @Override public void run() { audioInit = true; }
        }, 1500);

        Scheduler.rescheduleAll(this);
        Store.log(this, "Achtergronddienst gestart");
        handler.post(updateLoop);
    }

    private final Runnable updateLoop = new Runnable() {
        @Override
        public void run() {
            Updater.autoCheck(MacroService.this);
            handler.postDelayed(this, 60 * 60 * 1000L);
        }
    };

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(updateLoop);
        try { unregisterReceiver(receiver); } catch (Exception ignored) { }
        try { ((AudioManager) getSystemService(AUDIO_SERVICE)).unregisterAudioDeviceCallback(audioCb); } catch (Exception ignored) { }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) { return null; }

    private final BroadcastReceiver receiver = new BroadcastReceiver() {
        @Override
        @SuppressWarnings("deprecation")
        public void onReceive(Context c, Intent i) {
            String a = i.getAction();
            if (a == null) return;
            switch (a) {
                case BluetoothAdapter.ACTION_STATE_CHANGED: {
                    int s = i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1);
                    if (s == BluetoothAdapter.STATE_ON) Engine.fire(c, "bt_state", Engine.ev("state", "on"));
                    else if (s == BluetoothAdapter.STATE_OFF) {
                        Engine.clearConnected(c);
                        Engine.fire(c, "bt_state", Engine.ev("state", "off"));
                    }
                    BtTile.refresh(c);
                    break;
                }
                case Intent.ACTION_POWER_CONNECTED:
                    Engine.fire(c, "charging", Engine.ev("state", "start"));
                    break;
                case Intent.ACTION_POWER_DISCONNECTED:
                    Engine.fire(c, "charging", Engine.ev("state", "stop"));
                    break;
                case Intent.ACTION_BATTERY_CHANGED: {
                    int l = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1), sc = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    if (l < 0) break;
                    int pct = (int) (l * 100f / sc);
                    if (lastBattery >= 0 && pct < lastBattery) {
                        try {
                            Engine.fire(c, "battery_low", new org.json.JSONObject().put("prev", lastBattery).put("now", pct));
                        } catch (Exception ignored) { }
                    }
                    lastBattery = pct;
                    break;
                }
                case Intent.ACTION_SCREEN_ON:
                    Engine.screenChanged(true);
                    Engine.fire(c, "screen", Engine.ev("state", "on"));
                    break;
                case Intent.ACTION_SCREEN_OFF:
                    Engine.screenChanged(false);
                    Engine.fire(c, "screen", Engine.ev("state", "off"));
                    break;
                case Intent.ACTION_USER_PRESENT:
                    Engine.fire(c, "screen", Engine.ev("state", "unlocked"));
                    break;
                case TelephonyManager.ACTION_PHONE_STATE_CHANGED: {
                    String st = i.getStringExtra(TelephonyManager.EXTRA_STATE);
                    if (st == null || st.equals(lastCallState)) break;
                    lastCallState = st;
                    if (TelephonyManager.EXTRA_STATE_RINGING.equals(st)) Engine.fire(c, "call", Engine.ev());
                    break;
                }
                case WifiManager.NETWORK_STATE_CHANGED_ACTION: {
                    NetworkInfo ni = i.getParcelableExtra(WifiManager.EXTRA_NETWORK_INFO);
                    boolean conn = ni != null && ni.isConnected();
                    if (isInitialStickyBroadcast()) {
                        wifiConnected = conn;
                        lastSsid = conn ? Engine.currentSsid(c) : null;
                        break;
                    }
                    if (conn && !wifiConnected) {
                        wifiConnected = true;
                        lastSsid = Engine.currentSsid(c);
                        Engine.fire(c, "wifi", Engine.ev("state", "connected", "ssid", lastSsid));
                    } else if (!conn && wifiConnected) {
                        wifiConnected = false;
                        Engine.fire(c, "wifi", Engine.ev("state", "disconnected", "ssid", lastSsid));
                        lastSsid = null;
                    }
                    break;
                }
            }
        }
    };

    static boolean isHeadset(AudioDeviceInfo d) {
        if (!d.isSink()) return false;
        int t = d.getType();
        // 3 bedraad headset, 4 bedraad koptelefoon, 8 BT A2DP, 22 USB headset, 26 BLE headset
        return t == 3 || t == 4 || t == 8 || t == 22 || t == 26;
    }

    private final AudioDeviceCallback audioCb = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] devs) {
            if (!audioInit) return;
            for (AudioDeviceInfo d : devs) {
                if (isHeadset(d)) {
                    Engine.fire(MacroService.this, "headset", Engine.ev("state", "connected"));
                    return;
                }
            }
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] devs) {
            for (AudioDeviceInfo d : devs) {
                if (isHeadset(d)) {
                    Engine.fire(MacroService.this, "headset", Engine.ev("state", "disconnected"));
                    return;
                }
            }
        }
    };
}

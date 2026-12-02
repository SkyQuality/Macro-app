package nl.macro;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Rechten instellen, snelmenu-tegel kiezen en logboek. */
public class SetupActivity extends Activity {
    LinearLayout box;

    /** Aantal rechten dat voor de basis (Bluetooth + app openen op de achtergrond) nodig is. */
    public static int missingEssentials(Context c) {
        int n = 0;
        PowerManager pm = (PowerManager) c.getSystemService(POWER_SERVICE);
        if (!pm.isIgnoringBatteryOptimizations(c.getPackageName())) n++;
        if (!Settings.canDrawOverlays(c)) n++;
        return n;
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        ScrollView sv = new ScrollView(this);
        box = Ui.col(this);
        int p = Ui.dp(this, 16);
        box.setPadding(p, Ui.dp(this, 40), p, Ui.dp(this, 40));
        sv.addView(box);
        setContentView(sv);
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        render();
        Scheduler.rescheduleAll(this);
    }

    boolean perm(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    void render() {
        box.removeAllViews();
        LinearLayout head = Ui.row(this);
        head.addView(Ui.text(this, "Instellen", 28, Ui.TEXT, true), Ui.weight(1));
        head.addView(Ui.button(this, "Klaar", false, new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        }));
        box.addView(head);

        final String pkg = getPackageName();
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);

        box.addView(Ui.label(this, "Basis (aanbevolen)"));
        item("Batterijoptimalisatie uit", "Zodat ColorOS de app niet stopt", pm.isIgnoringBatteryOptimizations(pkg), new Runnable() {
            @Override public void run() {
                startSafe(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + pkg)));
            }
        });
        item("Weergeven over andere apps", "Nodig om apps (zoals Flitsmeister) op de achtergrond te openen", Settings.canDrawOverlays(this), new Runnable() {
            @Override public void run() {
                startSafe(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + pkg)));
            }
        });
        item("Automatisch starten (ColorOS)", "App-info → Batterijgebruik → zet \"Automatisch starten\" en \"Achtergrondactiviteit\" aan", null, new Runnable() {
            @Override public void run() { appInfo(); }
        });
        item("Meldingen", "Voor de vaste melding en meldingsacties", nm.areNotificationsEnabled(), new Runnable() {
            @Override public void run() {
                startSafe(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, pkg));
            }
        });

        box.addView(Ui.label(this, "Alleen als je ze gebruikt"));
        item("Locatie", "Voor wifi-naam en locatie-triggers. Kies \"Altijd toestaan\"", perm(Manifest.permission.ACCESS_FINE_LOCATION), new Runnable() {
            @Override public void run() {
                requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1);
            }
        });
        item("Telefoonstatus", "Voor de trigger \"Inkomend gesprek\"", perm(Manifest.permission.READ_PHONE_STATE), new Runnable() {
            @Override public void run() { requestPermissions(new String[]{Manifest.permission.READ_PHONE_STATE}, 2); }
        });
        item("Sms versturen", "Voor de actie \"Sms sturen\"", perm(Manifest.permission.SEND_SMS), new Runnable() {
            @Override public void run() { requestPermissions(new String[]{Manifest.permission.SEND_SMS}, 3); }
        });
        String listeners = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
        item("Toegang tot meldingen", "Voor de trigger \"Melding van app\". Grijs? App-info → ⋮ → \"Beperkte instellingen toestaan\"",
                listeners != null && listeners.contains(pkg), new Runnable() {
                    @Override public void run() { startSafe(new Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")); }
                });
        item("Niet storen-toegang", "Voor de acties \"Niet storen\" en belmodus", nm.isNotificationPolicyAccessGranted(), new Runnable() {
            @Override public void run() { startSafe(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)); }
        });
        String acc = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        item("Toegankelijkheid", "Voor de actie \"App geforceerd stoppen\". Grijs? App-info \\u2192 \\u22ee \\u2192 \"Beperkte instellingen toestaan\"",
                acc != null && acc.contains(pkg + "/"), new Runnable() {
                    @Override public void run() { startSafe(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
                });
        item("Systeeminstellingen wijzigen", "Voor helderheid en scherm-timeout", Settings.System.canWrite(this), new Runnable() {
            @Override public void run() {
                startSafe(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + pkg)));
            }
        });

        box.addView(Ui.label(this, "Snelmenu-tegel \"Macro\""));
        JSONObject tm = Store.find(this, Store.prefs(this).getString("tile_macro", null));
        item(tm == null ? "Geen macro gekozen" : tm.optString("name"), "Tik om te kiezen welke macro de tegel start", null, new Runnable() {
            @Override public void run() { pickTileMacro(); }
        });

        box.addView(Ui.label(this, "Updates"));
        item("Controleren op updates", "Je hebt versie " + Updater.currentName(this) + " · updates komen van github.com/" + Updater.REPO, null, new Runnable() {
            @Override public void run() { Updater.prompt(SetupActivity.this, false); }
        });

        box.addView(Ui.label(this, "Logboek"));
        LinearLayout logCard = Ui.card(this);
        String log = Store.prefs(this).getString("log", "");
        TextView lt = Ui.text(this, log.isEmpty() ? "Nog niets gebeurd." : log.trim(), 12, Ui.SUB, false);
        lt.setTypeface(android.graphics.Typeface.MONOSPACE);
        lt.setTextIsSelectable(true);
        logCard.addView(lt);
        box.addView(logCard);
        LinearLayout r = Ui.row(this);
        r.addView(Ui.linkButton(this, "Logboek wissen", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Store.prefs(SetupActivity.this).edit().remove("log").apply();
                render();
            }
        }), Ui.weight(1));
        r.addView(Ui.linkButton(this, "Dienst herstarten", new View.OnClickListener() {
            @Override public void onClick(View v) {
                stopService(new Intent(SetupActivity.this, MacroService.class));
                MacroService.start(SetupActivity.this);
                render();
            }
        }));
        box.addView(r);
        TextView ver = Ui.text(this, "Macro's " + Updater.currentName(this) + " · targetSdk 28 (zodat Bluetooth en wifi zonder hulpapp werken)", 11, Ui.SUB, false);
        ver.setPadding(Ui.dp(this, 4), Ui.dp(this, 16), 0, 0);
        box.addView(ver);
    }

    void item(String title, String sub, Boolean ok, final Runnable action) {
        LinearLayout card = Ui.row(this);
        int p = Ui.dp(this, 14);
        card.setPadding(p, p, p, p);
        Ui.clickable(this, card, Ui.round(this, Ui.CARD, 14, Ui.BORDER));
        LinearLayout t = Ui.col(this);
        t.addView(Ui.text(this, title, 15, Ui.TEXT, true));
        TextView s = Ui.text(this, sub, 12, Ui.SUB, false);
        s.setPadding(0, Ui.dp(this, 3), 0, 0);
        t.addView(s);
        card.addView(t, Ui.weight(1));
        if (ok != null) {
            TextView st = Ui.text(this, ok ? "✓ Aan" : "Instellen", 13, ok ? Ui.OK : Ui.ACCENT, true);
            st.setPadding(Ui.dp(this, 10), 0, 0, 0);
            card.addView(st);
        }
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { action.run(); }
        });
        box.addView(card, Ui.lpm(this, -1, -2, 8));
    }

    void startSafe(Intent i) {
        try {
            startActivity(i);
        } catch (Exception e) {
            appInfo();
        }
    }

    void appInfo() {
        try {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) { }
    }

    void pickTileMacro() {
        final JSONArray ms = Store.load(this);
        String[] names = new String[ms.length()];
        for (int i = 0; i < ms.length(); i++) names[i] = ms.optJSONObject(i).optString("name");
        if (names.length == 0) return;
        new AlertDialog.Builder(this).setTitle("Macro voor de tegel")
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Store.prefs(SetupActivity.this).edit().putString("tile_macro", ms.optJSONObject(w).optString("id")).apply();
                        render();
                    }
                }).show();
    }
}

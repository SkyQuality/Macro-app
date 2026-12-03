package nl.macro;

import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

/** Overzicht van alle macro's. */
public class MainActivity extends Activity {
    LinearLayout list;
    TextView status;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        Actions.ensureChannels(this);
        MacroService.start(this);

        FrameLayout frame = new FrameLayout(this);
        ScrollView sv = new ScrollView(this);
        LinearLayout root = Ui.col(this);
        int p = Ui.dp(this, 16);
        root.setPadding(p, Ui.dp(this, 40), p, Ui.dp(this, 110));
        sv.addView(root);
        frame.addView(sv);

        LinearLayout head = Ui.row(this);
        TextView title = Ui.text(this, "Macro's", 30, Ui.TEXT, true);
        head.addView(title, Ui.weight(1));
        head.addView(Ui.button(this, "Instellen", false, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, SetupActivity.class)); }
        }));
        root.addView(head);

        status = Ui.text(this, "", 13, Ui.SUB, false);
        status.setPadding(Ui.dp(this, 2), Ui.dp(this, 6), 0, Ui.dp(this, 8));
        root.addView(status);

        list = Ui.col(this);
        root.addView(list);

        root.addView(Ui.greyLabel(this, "Snel"));
        LinearLayout quick = Ui.row(this);
        TextView off = Ui.button(this, "Bluetooth uit", false, new View.OnClickListener() {
            @Override public void onClick(View v) { bt(false); }
        });
        TextView on = Ui.button(this, "Bluetooth aan", false, new View.OnClickListener() {
            @Override public void onClick(View v) { bt(true); }
        });
        LinearLayout.LayoutParams w1 = Ui.weight(1);
        LinearLayout.LayoutParams w2 = Ui.weight(1);
        w2.leftMargin = Ui.dp(this, 10);
        quick.addView(off, w1);
        quick.addView(on, w2);
        root.addView(quick);
        TextView hint = Ui.text(this, "Tip: voeg de tegels \"Bluetooth\" en \"Macro\" toe aan je snelmenu, of zet een Macro-widget op je startscherm.", 12, Ui.SUB, false);
        hint.setPadding(Ui.dp(this, 2), Ui.dp(this, 10), 0, 0);
        root.addView(hint);

        TextView fab = Ui.button(this, "+  Nieuwe macro", true, new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(MainActivity.this, EditorActivity.class)); }
        });
        fab.setMinHeight(Ui.dp(this, 56));
        fab.setElevation(Ui.dp(this, 4));
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.END);
        fl.setMargins(0, 0, Ui.dp(this, 20), Ui.dp(this, 28));
        frame.addView(fab, fl);

        setContentView(frame);
    }

    void bt(boolean on) {
        BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
        if (ad == null) return;
        boolean ok = on ? ad.enable() : ad.disable();
        Toast.makeText(this, ok ? (on ? "Bluetooth gaat aan" : "Bluetooth gaat uit") : "Telefoon weigerde", Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        render();
        if (getIntent() != null && getIntent().getBooleanExtra("update", false)) {
            getIntent().removeExtra("update");
            Updater.prompt(this, false);
        } else if (System.currentTimeMillis() - Store.prefs(this).getLong("upd_last", 0) > Updater.OPEN_INTERVAL) {
            Updater.prompt(this, true);
        }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
    }

    void render() {
        list.removeAllViews();
        JSONArray ms = Store.load(this);
        int missing = SetupActivity.missingEssentials(this);
        status.setText("● Achtergronddienst actief · " + ms.length() + (ms.length() == 1 ? " macro" : " macro's")
                + (missing > 0 ? "  ·  " + missing + " rechten nodig" : ""));
        if (missing > 0) status.setTextColor(Ui.DANGER); else status.setTextColor(Ui.SUB);

        if (ms.length() == 0) {
            TextView e = Ui.text(this, "Nog geen macro's. Tik op \"Nieuwe macro\".", 15, Ui.SUB, false);
            e.setPadding(0, Ui.dp(this, 24), 0, Ui.dp(this, 24));
            list.addView(e);
        }
        for (int i = 0; i < ms.length(); i++) {
            final JSONObject m = ms.optJSONObject(i);
            LinearLayout card = Ui.row(this);
            int p = Ui.dp(this, 16);
            card.setPadding(p, p, Ui.dp(this, 12), p);
            Ui.clickable(this, card, Ui.round(this, Ui.CARD, 16, Ui.BORDER));
            LinearLayout txt = Ui.col(this);
            txt.addView(Ui.text(this, m.optString("name"), 16, Ui.TEXT, true));
            TextView sub = Ui.text(this, Catalog.summary(m), 13, Ui.SUB, false);
            sub.setPadding(0, Ui.dp(this, 4), 0, 0);
            txt.addView(sub);
            card.addView(txt, Ui.weight(1));
            Switch sw = new Switch(this);
            sw.setChecked(m.optBoolean("enabled", true));
            sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
                @Override
                public void onCheckedChanged(CompoundButton b, boolean on) {
                    try { m.put("enabled", on); } catch (Exception ignored) { }
                    Store.upsert(MainActivity.this, m);
                    Scheduler.rescheduleAll(MainActivity.this);
                }
            });
            card.addView(sw);
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(MainActivity.this, EditorActivity.class).putExtra("id", m.optString("id")));
                }
            });
            list.addView(card, Ui.lpm(this, -1, -2, i == 0 ? 0 : 10));
        }
    }
}

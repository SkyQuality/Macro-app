package nl.macro;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.PendingIntent;
import android.app.TimePickerDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.os.Bundle;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TimePicker;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Macro bewerken: ALS (triggers) · EN (voorwaarden) · DAN (acties). */
public class EditorActivity extends Activity {
    JSONObject m;
    String original;
    EditText name;
    LinearLayout trigBox, condBox, actBox;
    NfcAdapter nfc;
    TextView nfcLabel;
    String[] nfcTarget;

    interface Col { boolean collect(JSONObject item) throws Exception; }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        nfc = NfcAdapter.getDefaultAdapter(this);
        String id = getIntent().getStringExtra("id");
        JSONObject found = Store.find(this, id);
        m = found != null ? found : Store.newMacro("Nieuwe macro");
        original = found != null ? found.toString() : "";

        LinearLayout outer = Ui.col(this);
        // bovenbalk
        LinearLayout bar = Ui.row(this);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 36), Ui.dp(this, 16), Ui.dp(this, 8));
        TextView back = Ui.text(this, "‹", 32, Ui.TEXT, false);
        back.setGravity(Gravity.CENTER);
        back.setMinWidth(Ui.dp(this, 44));
        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { onBackPressed(); }
        });
        bar.addView(back);
        bar.addView(Ui.text(this, found == null ? "Nieuwe macro" : "Macro bewerken", 17, Ui.TEXT, true), Ui.weight(1));
        bar.addView(Ui.button(this, "Opslaan", true, new View.OnClickListener() {
            @Override public void onClick(View v) { save(); }
        }));
        outer.addView(bar);

        ScrollView sv = new ScrollView(this);
        LinearLayout root = Ui.col(this);
        int p = Ui.dp(this, 16);
        root.setPadding(p, 0, p, Ui.dp(this, 32));
        sv.addView(root);
        outer.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1));

        root.addView(Ui.greyLabel(this, "Naam"));
        name = new EditText(this);
        name.setText(m.optString("name"));
        name.setSingleLine(true);
        name.setTextColor(Ui.TEXT);
        name.setPadding(Ui.dp(this, 14), Ui.dp(this, 12), Ui.dp(this, 14), Ui.dp(this, 12));
        name.setBackground(Ui.round(this, Ui.CARD, 12, Ui.BORDER));
        name.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                try { m.put("name", e.toString()); } catch (Exception ignored) { }
            }
        });
        root.addView(name);

        root.addView(Ui.label(this, "Als · trigger"));
        trigBox = Ui.col(this);
        root.addView(trigBox);
        root.addView(Ui.linkButton(this, "+ Trigger toevoegen", new View.OnClickListener() {
            @Override public void onClick(View v) { pick(Catalog.TRIGGER); }
        }));
        TextView th = Ui.text(this, "Meerdere triggers = één van de triggers is genoeg.", 12, Ui.SUB, false);
        th.setPadding(Ui.dp(this, 4), 0, 0, 0);
        root.addView(th);

        root.addView(Ui.label(this, "En · voorwaarden"));
        condBox = Ui.col(this);
        root.addView(condBox);
        root.addView(Ui.linkButton(this, "+ Voorwaarde toevoegen", new View.OnClickListener() {
            @Override public void onClick(View v) { pick(Catalog.CONDITION); }
        }));

        root.addView(Ui.label(this, "Dan · acties"));
        actBox = Ui.col(this);
        root.addView(actBox);
        root.addView(Ui.linkButton(this, "+ Actie toevoegen", new View.OnClickListener() {
            @Override public void onClick(View v) { pick(Catalog.ACTION); }
        }));

        LinearLayout btns = Ui.row(this);
        btns.setPadding(0, Ui.dp(this, 24), 0, 0);
        btns.addView(Ui.button(this, "Nu testen", false, new View.OnClickListener() {
            @Override public void onClick(View v) {
                Engine.run(getApplicationContext(), copy(m), false, "Test");
                Toast.makeText(EditorActivity.this, "Acties worden uitgevoerd", Toast.LENGTH_SHORT).show();
            }
        }), Ui.weight(1));
        LinearLayout.LayoutParams w = Ui.weight(1);
        w.leftMargin = Ui.dp(this, 10);
        btns.addView(Ui.button(this, "Op startscherm", false, new View.OnClickListener() {
            @Override public void onClick(View v) { pinShortcut(); }
        }), w);
        root.addView(btns);
        if (found != null) {
            TextView del = Ui.button(this, "Verwijderen", false, new View.OnClickListener() {
                @Override public void onClick(View v) { confirmDelete(); }
            });
            del.setTextColor(Ui.DANGER);
            root.addView(del, Ui.lpm(this, -1, -2, 10));
        }

        setContentView(outer);
        render();
    }

    static JSONObject copy(JSONObject o) {
        try { return new JSONObject(o.toString()); } catch (Exception e) { return new JSONObject(); }
    }

    JSONArray arr(String kind) {
        String k = Catalog.TRIGGER.equals(kind) ? "triggers" : Catalog.CONDITION.equals(kind) ? "conditions" : "actions";
        JSONArray a = m.optJSONArray(k);
        if (a == null) {
            a = new JSONArray();
            try { m.put(k, a); } catch (Exception ignored) { }
        }
        return a;
    }

    void render() {
        renderBox(trigBox, Catalog.TRIGGER, "Nog geen trigger");
        renderBox(condBox, Catalog.CONDITION, "Geen voorwaarden (altijd uitvoeren)");
        renderBox(actBox, Catalog.ACTION, "Nog geen actie");
    }

    void renderBox(LinearLayout box, final String kind, String empty) {
        box.removeAllViews();
        final JSONArray a = arr(kind);
        if (a.length() == 0) {
            TextView e = Ui.text(this, empty, 14, Ui.SUB, false);
            e.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), 0, Ui.dp(this, 4));
            box.addView(e);
        }
        for (int i = 0; i < a.length(); i++) {
            final int idx = i;
            final JSONObject it = a.optJSONObject(i);
            LinearLayout card = Ui.row(this);
            int p = Ui.dp(this, 12);
            card.setPadding(p, p, Ui.dp(this, 4), p);
            Ui.clickable(this, card, Ui.round(this, Ui.CARD, 14, Ui.BORDER));

            TextView badge = Ui.text(this, Catalog.ACTION.equals(kind) ? String.valueOf(i + 1) : Catalog.TRIGGER.equals(kind) ? "ALS" : "EN",
                    Catalog.ACTION.equals(kind) ? 13 : 10, Catalog.ACTION.equals(kind) ? 0xFFFFFFFF : Ui.ACCENT, true);
            badge.setGravity(Gravity.CENTER);
            badge.setBackground(Ui.round(this, Catalog.ACTION.equals(kind) ? Ui.TEXT : Ui.ACCENT_SOFT, 10, 0));
            if (Catalog.ACTION.equals(kind)) badge.setTextColor(Ui.BG);
            LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(Ui.dp(this, 34), Ui.dp(this, 34));
            bl.rightMargin = Ui.dp(this, 12);
            card.addView(badge, bl);

            LinearLayout t = Ui.col(this);
            t.addView(Ui.text(this, Catalog.title(it), 15, Ui.TEXT, true));
            String det = Catalog.detail(it);
            if (!det.isEmpty()) {
                TextView d = Ui.text(this, det, 13, Ui.SUB, false);
                d.setPadding(0, Ui.dp(this, 2), 0, 0);
                t.addView(d);
            }
            card.addView(t, Ui.weight(1));

            if (Catalog.ACTION.equals(kind) && a.length() > 1) {
                card.addView(iconBtn("↑", new View.OnClickListener() {
                    @Override public void onClick(View v) { move(a, idx, -1); }
                }));
                card.addView(iconBtn("↓", new View.OnClickListener() {
                    @Override public void onClick(View v) { move(a, idx, 1); }
                }));
            }
            card.addView(iconBtn("×", new View.OnClickListener() {
                @Override public void onClick(View v) {
                    a.remove(idx);
                    render();
                }
            }));
            card.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    Catalog.Def d = Catalog.get(it.optString("type"));
                    if (d != null && d.fields.length > 0) form(d, it, null);
                }
            });
            box.addView(card, Ui.lpm(this, -1, -2, i == 0 ? 0 : 8));
        }
    }

    TextView iconBtn(String s, View.OnClickListener l) {
        TextView b = Ui.text(this, s, 20, Ui.SUB, false);
        b.setGravity(Gravity.CENTER);
        b.setMinWidth(Ui.dp(this, 40));
        b.setMinHeight(Ui.dp(this, 44));
        b.setContentDescription(s.equals("×") ? "Verwijderen" : s.equals("↑") ? "Omhoog" : "Omlaag");
        b.setOnClickListener(l);
        return b;
    }

    void move(JSONArray a, int i, int dir) {
        int j = i + dir;
        if (j < 0 || j >= a.length()) return;
        try {
            Object x = a.get(i);
            a.put(i, a.get(j));
            a.put(j, x);
        } catch (Exception ignored) { }
        render();
    }

    // ---------- kiezen ----------
    void pick(final String kind) {
        List<Catalog.Def> defs = Catalog.of(kind);
        ScrollView sv = new ScrollView(this);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 16), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 16));
        sv.addView(col);
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(Catalog.TRIGGER.equals(kind) ? "Trigger kiezen" : Catalog.CONDITION.equals(kind) ? "Voorwaarde kiezen" : "Actie kiezen")
                .setView(sv).setNegativeButton("Annuleren", null).create();
        String group = "";
        for (final Catalog.Def d : defs) {
            if (!d.group.equals(group)) {
                group = d.group;
                col.addView(Ui.greyLabel(this, group));
            }
            LinearLayout r = Ui.col(this);
            r.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
            Ui.clickable(this, r, Ui.round(this, Ui.MUTED_BG, 12, 0));
            r.addView(Ui.text(this, d.title, 15, Ui.TEXT, true));
            if (!d.sub.isEmpty()) r.addView(Ui.text(this, d.sub, 12, Ui.SUB, false));
            r.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    dlg.dismiss();
                    JSONObject it = new JSONObject();
                    try {
                        it.put("type", d.type);
                        for (Catalog.Field f : d.fields) {
                            if (f.kind == Catalog.LOCATION) { it.put("lat", ""); it.put("lon", ""); }
                            else it.put(f.key, f.def);
                        }
                    } catch (Exception ignored) { }
                    if (d.fields.length == 0) {
                        arr(kind).put(it);
                        render();
                    } else {
                        form(d, it, arr(kind));
                    }
                }
            });
            col.addView(r, Ui.lpm(this, -1, -2, 6));
        }
        dlg.show();
    }

    // ---------- formulier voor de instellingen van een item ----------
    void form(final Catalog.Def d, final JSONObject item, final JSONArray addTo) {
        ScrollView sv = new ScrollView(this);
        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 20), Ui.dp(this, 8), Ui.dp(this, 20), Ui.dp(this, 8));
        sv.addView(col);
        final List<Col> cols = new ArrayList<>();
        for (Catalog.Field f : d.fields) {
            TextView l = Ui.text(this, f.label, 13, Ui.SUB, true);
            l.setPadding(0, Ui.dp(this, 14), 0, Ui.dp(this, 4));
            col.addView(l);
            cols.add(field(col, f, item));
        }
        nfcLabel = null;
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle(d.title).setView(sv)
                .setPositiveButton("OK", null).setNegativeButton("Annuleren", null).create();
        dlg.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface di) {
                dlg.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        JSONObject tmp = copy(item);
                        try {
                            for (Col c : cols) if (!c.collect(tmp)) return;
                            JSONArray names = tmp.names();
                            for (int i = 0; names != null && i < names.length(); i++) {
                                item.put(names.getString(i), tmp.get(names.getString(i)));
                            }
                        } catch (Exception e) {
                            Toast.makeText(EditorActivity.this, "Fout: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (addTo != null) addTo.put(item);
                        stopNfc();
                        dlg.dismiss();
                        render();
                    }
                });
            }
        });
        dlg.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override public void onDismiss(DialogInterface di) { stopNfc(); }
        });
        dlg.show();
    }

    EditText edit(String val, int type) {
        EditText e = new EditText(this);
        e.setText(val);
        e.setInputType(type);
        e.setTextColor(Ui.TEXT);
        return e;
    }

    Col field(LinearLayout col, final Catalog.Field f, final JSONObject item) {
        final String val = item.optString(f.key, f.def);
        switch (f.kind) {
            case Catalog.NUMBER: {
                final EditText e = edit(val, InputType.TYPE_CLASS_NUMBER);
                col.addView(e);
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        String s = e.getText().toString().trim();
                        it.put(f.key, s.isEmpty() ? f.def : s);
                        return true;
                    }
                };
            }
            case Catalog.CHOICE: {
                final Spinner sp = new Spinner(this);
                sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, f.labels));
                for (int i = 0; i < f.values.length; i++) if (f.values[i].equals(val)) sp.setSelection(i);
                col.addView(sp);
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        it.put(f.key, f.values[sp.getSelectedItemPosition()]);
                        return true;
                    }
                };
            }
            case Catalog.BT_DEVICE: {
                final List<String> addr = new ArrayList<>(), names = new ArrayList<>();
                addr.add("");
                names.add("Elk apparaat");
                BluetoothAdapter ad = BluetoothAdapter.getDefaultAdapter();
                Set<BluetoothDevice> bonded = null;
                try { bonded = ad == null ? null : ad.getBondedDevices(); } catch (Exception ignored) { }
                if (bonded != null) for (BluetoothDevice bd : bonded) {
                    addr.add(bd.getAddress());
                    names.add(bd.getName() == null ? bd.getAddress() : bd.getName());
                }
                String cur = item.optString(f.key);
                if (!cur.isEmpty() && !addr.contains(cur)) {
                    addr.add(cur);
                    names.add(item.optString(f.key + "Name", cur));
                }
                final Spinner sp = new Spinner(this);
                sp.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, names));
                sp.setSelection(Math.max(0, addr.indexOf(cur)));
                col.addView(sp);
                if (ad == null || !ad.isEnabled()) {
                    col.addView(Ui.text(this, "Zet Bluetooth aan om je gekoppelde apparaten te zien.", 12, Ui.SUB, false));
                }
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        int i = sp.getSelectedItemPosition();
                        it.put(f.key, addr.get(i));
                        it.put(f.key + "Name", i == 0 ? "" : names.get(i));
                        return true;
                    }
                };
            }
            case Catalog.APP: {
                final String[] sel = {item.optString(f.key), item.optString(f.key + "Name")};
                final boolean optional = "notification".equals(item.optString("type"));
                final TextView b = Ui.button(this, sel[1].isEmpty() ? (optional ? "Elke app (tik om te kiezen)" : "Kies app…") : sel[1], false, null);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        pickApp(optional, new AppPicked() {
                            public void picked(String pkg, String label) {
                                sel[0] = pkg;
                                sel[1] = label;
                                b.setText(pkg.isEmpty() ? "Elke app" : label);
                            }
                        });
                    }
                });
                col.addView(b);
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        if (sel[0].isEmpty() && !optional) {
                            Toast.makeText(EditorActivity.this, "Kies eerst een app", Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        it.put(f.key, sel[0]);
                        it.put(f.key + "Name", sel[1]);
                        return true;
                    }
                };
            }
            case Catalog.TIME: {
                final String[] t = {val.isEmpty() ? f.def : val};
                final TextView b = Ui.button(this, t[0], false, null);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int mins = Engine.minutes(t[0]);
                        new TimePickerDialog(EditorActivity.this, new TimePickerDialog.OnTimeSetListener() {
                            @Override public void onTimeSet(TimePicker tp, int h, int mi) {
                                t[0] = String.format(Locale.US, "%02d:%02d", h, mi);
                                b.setText(t[0]);
                            }
                        }, mins / 60, mins % 60, true).show();
                    }
                });
                col.addView(b);
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        it.put(f.key, t[0]);
                        return true;
                    }
                };
            }
            case Catalog.DAYS: {
                final StringBuilder days = new StringBuilder(val.isEmpty() ? f.def : val);
                LinearLayout r = Ui.row(this);
                String[] n = {"Ma", "Di", "Wo", "Do", "Vr", "Za", "Zo"};
                for (int i = 0; i < 7; i++) {
                    final char ch = (char) ('1' + i);
                    final TextView chip = Ui.text(this, n[i], 13, Ui.TEXT, true);
                    chip.setGravity(Gravity.CENTER);
                    styleChip(chip, days.indexOf(String.valueOf(ch)) >= 0);
                    chip.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            int at = days.indexOf(String.valueOf(ch));
                            if (at >= 0) days.deleteCharAt(at); else days.append(ch);
                            styleChip(chip, at < 0);
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 40), 1);
                    if (i > 0) lp.leftMargin = Ui.dp(this, 4);
                    r.addView(chip, lp);
                }
                col.addView(r);
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        char[] cs = days.toString().toCharArray();
                        java.util.Arrays.sort(cs);
                        if (cs.length == 0) {
                            Toast.makeText(EditorActivity.this, "Kies minstens één dag", Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        it.put(f.key, new String(cs));
                        return true;
                    }
                };
            }
            case Catalog.SSID: {
                final EditText e = edit(val, InputType.TYPE_CLASS_TEXT);
                col.addView(e);
                col.addView(Ui.linkButton(this, "Huidig netwerk invullen", new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        if (!hasLoc()) return;
                        String s = Engine.currentSsid(EditorActivity.this);
                        if (s == null) Toast.makeText(EditorActivity.this, "Geen wifi gevonden (staat locatie aan?)", Toast.LENGTH_SHORT).show();
                        else e.setText(s);
                    }
                }));
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        it.put(f.key, e.getText().toString().trim());
                        return true;
                    }
                };
            }
            case Catalog.LOCATION: {
                final EditText lat = edit(item.optString("lat"), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
                lat.setHint("Breedtegraad, bijv. 52.0115");
                final EditText lon = edit(item.optString("lon"), InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
                lon.setHint("Lengtegraad, bijv. 4.7104");
                col.addView(lat);
                col.addView(lon);
                col.addView(Ui.linkButton(this, "Huidige locatie gebruiken", new View.OnClickListener() {
                    @Override public void onClick(View v) { fillLocation(lat, lon); }
                }));
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        double a = Catalog.parseDouble(lat.getText().toString(), 999), o = Catalog.parseDouble(lon.getText().toString(), 999);
                        if (Math.abs(a) > 90 || Math.abs(o) > 180) {
                            Toast.makeText(EditorActivity.this, "Vul een geldige locatie in", Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        it.put("lat", String.valueOf(a));
                        it.put("lon", String.valueOf(o));
                        if (!hasLocSilent()) Toast.makeText(EditorActivity.this, "Geef locatietoestemming via Instellen", Toast.LENGTH_LONG).show();
                        return true;
                    }
                };
            }
            case Catalog.NFC: {
                final String[] tag = {val};
                nfcTarget = tag;
                nfcLabel = Ui.text(this, val.isEmpty() ? "Nog geen sticker" : "Sticker " + val, 15, Ui.TEXT, true);
                col.addView(nfcLabel);
                col.addView(Ui.linkButton(this, "Sticker scannen", new View.OnClickListener() {
                    @Override public void onClick(View v) { startNfc(); }
                }));
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        if (tag[0].isEmpty()) {
                            Toast.makeText(EditorActivity.this, "Scan eerst een sticker", Toast.LENGTH_SHORT).show();
                            return false;
                        }
                        it.put(f.key, tag[0]);
                        return true;
                    }
                };
            }
            default: {
                final EditText e = edit(val, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                        | ("url".equals(f.key) ? InputType.TYPE_TEXT_VARIATION_URI : 0));
                if ("number".equals(f.key)) e.setInputType(InputType.TYPE_CLASS_PHONE);
                col.addView(e);
                return new Col() {
                    public boolean collect(JSONObject it) throws Exception {
                        it.put(f.key, e.getText().toString());
                        return true;
                    }
                };
            }
        }
    }

    void styleChip(TextView chip, boolean on) {
        chip.setBackground(Ui.round(this, on ? Ui.ACCENT : Ui.MUTED_BG, 10, 0));
        chip.setTextColor(on ? 0xFFFFFFFF : Ui.TEXT);
    }

    // ---------- apps ----------
    interface AppPicked { void picked(String pkg, String label); }

    void pickApp(boolean allowAny, final AppPicked cb) {
        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> ri = pm.queryIntentActivities(main, 0);
        final List<String[]> apps = new ArrayList<>();
        java.util.HashSet<String> seen = new java.util.HashSet<>();
        for (ResolveInfo r : ri) {
            String pkg = r.activityInfo.packageName;
            if (seen.add(pkg)) apps.add(new String[]{r.loadLabel(pm).toString(), pkg});
        }
        Collections.sort(apps, new Comparator<String[]>() {
            @Override public int compare(String[] a, String[] b) { return a[0].compareToIgnoreCase(b[0]); }
        });
        if (allowAny) apps.add(0, new String[]{"Elke app", ""});

        LinearLayout col = Ui.col(this);
        col.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
        final EditText search = new EditText(this);
        search.setHint("Zoeken");
        search.setSingleLine(true);
        col.addView(search);
        final ListView lv = new ListView(this);
        final List<String[]> shown = new ArrayList<>(apps);
        final ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, new ArrayList<String>());
        for (String[] a : shown) ad.add(a[0]);
        lv.setAdapter(ad);
        col.addView(lv, new LinearLayout.LayoutParams(-1, Ui.dp(this, 420)));
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle("App kiezen").setView(col)
                .setNegativeButton("Annuleren", null).create();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable e) {
                String q = e.toString().toLowerCase();
                shown.clear();
                ad.clear();
                for (String[] a : apps) {
                    if (a[0].toLowerCase().contains(q)) {
                        shown.add(a);
                        ad.add(a[0]);
                    }
                }
                ad.notifyDataSetChanged();
            }
        });
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override public void onItemClick(AdapterView<?> p, View v, int pos, long id) {
                String[] a = shown.get(pos);
                cb.picked(a[1], a[0]);
                dlg.dismiss();
            }
        });
        dlg.show();
    }

    // ---------- locatie ----------
    boolean hasLocSilent() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED;
    }

    boolean hasLoc() {
        if (hasLocSilent()) return true;
        requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 7);
        return false;
    }

    @SuppressWarnings("MissingPermission")
    void fillLocation(final EditText lat, final EditText lon) {
        if (!hasLoc()) return;
        final LocationManager lm = (LocationManager) getSystemService(LOCATION_SERVICE);
        Location best = null;
        for (String prov : new String[]{LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER}) {
            try {
                Location l = lm.getLastKnownLocation(prov);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            } catch (Exception ignored) { }
        }
        if (best != null && System.currentTimeMillis() - best.getTime() < 5 * 60 * 1000) {
            lat.setText(String.format(Locale.US, "%.6f", best.getLatitude()));
            lon.setText(String.format(Locale.US, "%.6f", best.getLongitude()));
            return;
        }
        Toast.makeText(this, "Locatie bepalen…", Toast.LENGTH_SHORT).show();
        try {
            String prov = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ? LocationManager.NETWORK_PROVIDER : LocationManager.GPS_PROVIDER;
            lm.requestSingleUpdate(prov, new LocationListener() {
                @Override public void onLocationChanged(Location l) {
                    lat.setText(String.format(Locale.US, "%.6f", l.getLatitude()));
                    lon.setText(String.format(Locale.US, "%.6f", l.getLongitude()));
                }
                @Override public void onStatusChanged(String p, int s, Bundle b) { }
                @Override public void onProviderEnabled(String p) { }
                @Override public void onProviderDisabled(String p) { }
            }, Looper.getMainLooper());
        } catch (Exception e) {
            Toast.makeText(this, "Locatie niet beschikbaar: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    // ---------- NFC ----------
    void startNfc() {
        if (nfc == null) {
            Toast.makeText(this, "Deze telefoon heeft geen NFC", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!nfc.isEnabled()) {
            Toast.makeText(this, "Zet NFC aan in je instellingen", Toast.LENGTH_SHORT).show();
            return;
        }
        PendingIntent pi = PendingIntent.getActivity(this, 0,
                new Intent(this, EditorActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), 0);
        nfc.enableForegroundDispatch(this, pi, null, null);
        if (nfcLabel != null) nfcLabel.setText("Houd de sticker tegen de achterkant…");
    }

    void stopNfc() {
        try { if (nfc != null) nfc.disableForegroundDispatch(this); } catch (Exception ignored) { }
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        Tag tag = i.getParcelableExtra(NfcAdapter.EXTRA_TAG);
        if (tag != null && nfcTarget != null) {
            nfcTarget[0] = NfcActivity.hex(tag.getId());
            if (nfcLabel != null) nfcLabel.setText("Sticker " + nfcTarget[0]);
            stopNfc();
        }
    }

    @Override
    protected void onPause() {
        stopNfc();
        super.onPause();
    }

    // ---------- opslaan ----------
    void save() {
        String n = name.getText().toString().trim();
        try { m.put("name", n.isEmpty() ? "Macro" : n); } catch (Exception ignored) { }
        Store.upsert(this, m);
        Scheduler.rescheduleAll(this);
        MacroWidget.updateAll(this);
        Toast.makeText(this, "Opgeslagen", Toast.LENGTH_SHORT).show();
        finish();
    }

    void confirmDelete() {
        new AlertDialog.Builder(this).setTitle("Macro verwijderen?")
                .setPositiveButton("Verwijderen", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        Store.delete(EditorActivity.this, m.optString("id"));
                        Scheduler.rescheduleAll(EditorActivity.this);
                        MacroWidget.updateAll(EditorActivity.this);
                        finish();
                    }
                }).setNegativeButton("Annuleren", null).show();
    }

    void pinShortcut() {
        if (Store.find(this, m.optString("id")) == null || !m.toString().equals(String.valueOf(Store.find(this, m.optString("id"))))) {
            Store.upsert(this, m);
            Scheduler.rescheduleAll(this);
        }
        ShortcutManager sm = getSystemService(ShortcutManager.class);
        if (sm == null || !sm.isRequestPinShortcutSupported()) {
            Toast.makeText(this, "Je startscherm ondersteunt dit niet", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent run = new Intent(this, RunActivity.class).setAction(Intent.ACTION_VIEW).putExtra("id", m.optString("id"));
        String label = m.optString("name", "Macro");
        ShortcutInfo si = new ShortcutInfo.Builder(this, "m_" + m.optString("id"))
                .setShortLabel(label.length() > 24 ? label.substring(0, 24) : label)
                .setLongLabel(label)
                .setIcon(Icon.createWithResource(this, R.mipmap.ic_launcher))
                .setIntent(run).build();
        sm.requestPinShortcut(si, null);
    }

    @Override
    public void onBackPressed() {
        String now = m.toString();
        if (now.equals(original) || (original.isEmpty() && arr(Catalog.TRIGGER).length() == 0 && arr(Catalog.ACTION).length() == 0)) {
            super.onBackPressed();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Wijzigingen opslaan?")
                .setPositiveButton("Opslaan", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { save(); }
                })
                .setNegativeButton("Weggooien", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { finish(); }
                }).show();
    }
}

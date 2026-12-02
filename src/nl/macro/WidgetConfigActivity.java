package nl.macro;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import org.json.JSONArray;
import org.json.JSONObject;

/** Kies welke macro een widget start. */
public class WidgetConfigActivity extends Activity {
    int wid;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Ui.init(this);
        wid = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        setResult(RESULT_CANCELED, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid));

        ScrollView sv = new ScrollView(this);
        LinearLayout root = Ui.col(this);
        int p = Ui.dp(this, 16);
        root.setPadding(p, Ui.dp(this, 48), p, p);
        sv.addView(root);
        root.addView(Ui.text(this, "Widget: kies een macro", 24, Ui.TEXT, true));

        JSONArray ms = Store.load(this);
        if (ms.length() == 0) root.addView(Ui.text(this, "Maak eerst een macro aan.", 15, Ui.SUB, false));
        for (int i = 0; i < ms.length(); i++) {
            final JSONObject m = ms.optJSONObject(i);
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, m.optString("name"), 16, Ui.TEXT, true));
            card.addView(Ui.text(this, Catalog.summary(m), 13, Ui.SUB, false));
            Ui.clickable(this, card, Ui.round(this, Ui.CARD, 16, Ui.BORDER));
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Store.prefs(WidgetConfigActivity.this).edit().putString("w_" + wid, m.optString("id")).apply();
                    MacroWidget.update(WidgetConfigActivity.this, AppWidgetManager.getInstance(WidgetConfigActivity.this), wid);
                    setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid));
                    finish();
                }
            });
            root.addView(card, Ui.lpm(this, -1, -2, 10));
        }
        setContentView(sv);
    }
}

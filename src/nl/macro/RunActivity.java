package nl.macro;

import android.app.Activity;
import android.os.Bundle;
import android.widget.Toast;

import org.json.JSONObject;

/** Onzichtbaar scherm voor snelkoppelingen op het startscherm. */
public class RunActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        String id = getIntent().getStringExtra("id");
        JSONObject m = Store.find(this, id);
        if (m == null) {
            Toast.makeText(this, "Macro bestaat niet meer", Toast.LENGTH_SHORT).show();
        } else {
            Engine.run(getApplicationContext(), m, false, "Snelkoppeling");
            Toast.makeText(this, m.optString("name"), Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}

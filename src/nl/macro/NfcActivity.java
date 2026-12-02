package nl.macro;

import android.app.Activity;
import android.nfc.NfcAdapter;
import android.nfc.Tag;
import android.os.Bundle;
import android.widget.Toast;

/** Wordt geopend als een NFC-sticker gescand wordt. */
public class NfcActivity extends Activity {
    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Tag tag = getIntent().getParcelableExtra(NfcAdapter.EXTRA_TAG);
        if (tag != null) {
            String id = hex(tag.getId());
            int n = Engine.fire(this, "nfc", Engine.ev("tag", id));
            Store.log(this, "NFC-sticker " + id + " → " + n + " macro('s)");
            if (n == 0) Toast.makeText(this, "Geen macro gekoppeld aan sticker " + id, Toast.LENGTH_SHORT).show();
        }
        finish();
    }

    public static String hex(byte[] b) {
        if (b == null) return "";
        StringBuilder sb = new StringBuilder();
        for (byte x : b) sb.append(String.format("%02X", x));
        return sb.toString();
    }
}

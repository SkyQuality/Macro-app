package nl.macro;

import android.accessibilityservice.AccessibilityService;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.provider.Settings;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Toegankelijkheidsdienst voor de actie "App geforceerd stoppen":
 * opent de app-info en tikt zelf op "Geforceerd stoppen" en daarna op "OK".
 * Doet niets zolang er geen stop-opdracht loopt.
 */
public class ForceStopService extends AccessibilityService {
    static volatile ForceStopService inst;
    static volatile String target;
    static volatile long until;
    static volatile int stage;
    static volatile CountDownLatch latch;

    static final String[] FORCE = {"Gedwongen stoppen", "Geforceerd stoppen", "Force stop", "Forceer stop",
            "Stoppen forceren", "Beëindigen", "Stoppen"};
    static final String[] CONFIRM = {"OK", "Gedwongen stoppen", "Geforceerd stoppen", "Force stop", "Stoppen", "Beëindigen"};

    public static boolean available() {
        return inst != null;
    }

    /** Wordt aangeroepen vanaf de actie-thread; wacht maximaal 10 seconden. */
    public static String stop(Context c, String pkg) throws InterruptedException {
        if (pkg == null || pkg.isEmpty()) return "geen app gekozen";
        if (inst == null) return "toegankelijkheid staat uit (zie Instellen)";
        latch = new CountDownLatch(1);
        stage = 0;
        until = System.currentTimeMillis() + 10000;
        target = pkg;
        Intent i = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + pkg))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NO_HISTORY);
        c.startActivity(i);
        boolean ok = latch.await(10, TimeUnit.SECONDS);
        target = null;
        return ok ? null : "knop \"Geforceerd stoppen\" niet gevonden";
    }

    @Override
    protected void onServiceConnected() {
        inst = this;
    }

    @Override
    public boolean onUnbind(Intent intent) {
        inst = null;
        return super.onUnbind(intent);
    }

    @Override
    public void onDestroy() {
        inst = null;
        super.onDestroy();
    }

    @Override
    public void onInterrupt() { }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (target == null || System.currentTimeMillis() > until) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;
        if (stage == 0) {
            AccessibilityNodeInfo n = find(root, FORCE);
            if (n == null) return;
            if (!n.isEnabled()) {          // app was al gestopt
                finish();
                return;
            }
            if (click(n)) stage = 1;
        } else if (stage == 1) {
            AccessibilityNodeInfo n = null;
            List<AccessibilityNodeInfo> b = root.findAccessibilityNodeInfosByViewId("android:id/button1");
            if (b != null && !b.isEmpty()) n = b.get(0);
            if (n == null) n = find(root, CONFIRM);
            if (n != null && click(n)) finish();
        }
    }

    void finish() {
        stage = 2;
        target = null;
        performGlobalAction(GLOBAL_ACTION_HOME);
        CountDownLatch l = latch;
        if (l != null) l.countDown();
    }

    static AccessibilityNodeInfo find(AccessibilityNodeInfo root, String[] labels) {
        for (String label : labels) {
            List<AccessibilityNodeInfo> list = root.findAccessibilityNodeInfosByText(label);
            if (list == null) continue;
            for (AccessibilityNodeInfo n : list) {
                CharSequence t = n.getText();
                if (t != null && t.toString().trim().equalsIgnoreCase(label)) return n;
            }
        }
        return null;
    }

    static boolean click(AccessibilityNodeInfo n) {
        AccessibilityNodeInfo x = n;
        while (x != null && !x.isClickable()) x = x.getParent();
        return x != null && x.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}

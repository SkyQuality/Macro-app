package nl.macro;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.RemoteViews;

import org.json.JSONObject;

/** Startscherm-widget: één knop die een gekozen macro start. */
public class MacroWidget extends AppWidgetProvider {
    @Override
    public void onUpdate(Context c, AppWidgetManager wm, int[] ids) {
        for (int id : ids) update(c, wm, id);
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        for (int id : ids) Store.prefs(c).edit().remove("w_" + id).apply();
    }

    public static void update(Context c, AppWidgetManager wm, int wid) {
        String macroId = Store.prefs(c).getString("w_" + wid, null);
        JSONObject m = Store.find(c, macroId);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        v.setTextViewText(R.id.label, m == null ? "Macro kiezen" : m.optString("name"));
        Intent i;
        PendingIntent pi;
        if (m != null) {
            i = new Intent(c, SysReceiver.class).setAction(Scheduler.ACTION_RUN)
                    .setData(Uri.parse("macro://widget/" + wid)).putExtra("id", macroId);
            pi = PendingIntent.getBroadcast(c, wid, i, PendingIntent.FLAG_UPDATE_CURRENT);
        } else {
            i = new Intent(c, WidgetConfigActivity.class).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, wid)
                    .setData(Uri.parse("macro://cfg/" + wid));
            pi = PendingIntent.getActivity(c, wid, i, PendingIntent.FLAG_UPDATE_CURRENT);
        }
        v.setOnClickPendingIntent(R.id.root, pi);
        wm.updateAppWidget(wid, v);
    }

    public static void updateAll(Context c) {
        AppWidgetManager wm = AppWidgetManager.getInstance(c);
        int[] ids = wm.getAppWidgetIds(new ComponentName(c, MacroWidget.class));
        for (int id : ids) update(c, wm, id);
    }
}

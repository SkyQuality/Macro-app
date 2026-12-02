package nl.macro;

import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Voor de trigger "Melding van app ontvangen". */
public class NotifListener extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || getPackageName().equals(sbn.getPackageName()) || sbn.isOngoing()) return;
        Bundle ex = sbn.getNotification().extras;
        CharSequence title = ex.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence text = ex.getCharSequence(Notification.EXTRA_TEXT);
        String all = (title == null ? "" : title) + " " + (text == null ? "" : text);
        Engine.fire(this, "notification", Engine.ev("pkg", sbn.getPackageName(), "text", all));
    }
}

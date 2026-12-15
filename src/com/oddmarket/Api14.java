package com.oddmarket;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;

final class Api14 {

    private Api14() {
    }

    @SuppressWarnings("deprecation")
    static Notification buildNotification(Context c, int icon, Bitmap largeIcon, CharSequence title,
                                          CharSequence text, PendingIntent open, boolean ongoing, long when,
                                          boolean hasProgress, int progress, boolean indeterminate) {
        Notification.Builder b = new Notification.Builder(c);
        b.setSmallIcon(icon);
        if (largeIcon != null) b.setLargeIcon(largeIcon);
        b.setContentTitle(title);
        if (text != null) b.setContentText(text);
        b.setContentIntent(open);
        b.setOngoing(ongoing);
        b.setWhen(when);
        if (hasProgress) b.setProgress(100, indeterminate ? 0 : progress, indeterminate);
        return b.getNotification();
    }
}

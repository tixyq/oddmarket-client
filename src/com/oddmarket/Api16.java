package com.oddmarket;

import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.graphics.Bitmap;
import android.view.View;

final class Api16 {

    private Api16() {
    }

    static void postOnAnimation(View view, Runnable action) {
        view.postOnAnimation(action);
    }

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
        return b.build();
    }
}

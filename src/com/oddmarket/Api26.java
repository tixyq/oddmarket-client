package com.oddmarket;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;

final class Api26 {

    private Api26() {
    }

    static void startForegroundService(Context context, Intent intent) {
        context.startForegroundService(intent);
    }

    static boolean canRequestPackageInstalls(PackageManager pm) {
        return pm.canRequestPackageInstalls();
    }

    static void createChannel(Context c, String id, CharSequence name, int importance) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel(id, name, importance));
    }

    static Notification buildNotification(Context c, String channelId, int icon, Bitmap largeIcon,
                                          CharSequence title, CharSequence text, PendingIntent open,
                                          boolean ongoing, long when, boolean hasProgress, int progress,
                                          boolean indeterminate) {
        Notification.Builder b = new Notification.Builder(c, channelId);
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

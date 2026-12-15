package com.oddmarket;

import android.app.Activity;
import android.app.Notification;
import android.app.Service;
import android.view.View;
import android.webkit.WebSettings;

final class Api5 {

    private Api5() {
    }

    static void startForeground(Service service, int id, Notification notification) {
        service.startForeground(id, notification);
    }

    static void stopForeground(Service service, boolean removeNotification) {
        service.stopForeground(removeNotification);
    }

    static void setScrollbarFadingEnabled(View view, boolean enabled) {
        view.setScrollbarFadingEnabled(enabled);
    }

    static void overridePendingTransition(Activity activity, int enterAnim, int exitAnim) {
        activity.overridePendingTransition(enterAnim, exitAnim);
    }

    static void enableDatabase(WebSettings settings, String path) {
        settings.setDatabasePath(path);
        settings.setDatabaseEnabled(true);
    }
}

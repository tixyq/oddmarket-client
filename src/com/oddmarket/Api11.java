package com.oddmarket;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.StrictMode;
import android.view.MenuItem;
import android.view.View;
import android.webkit.WebSettings;
import android.webkit.WebView;

final class Api11 {

    private Api11() {
    }

    static Object goAsync(BroadcastReceiver receiver) {
        return receiver.goAsync();
    }

    static void finish(Object pendingResult) {
        ((BroadcastReceiver.PendingResult) pendingResult).finish();
    }

    static void setLayerType(View view, boolean hardware) {
        view.setLayerType(hardware ? View.LAYER_TYPE_HARDWARE : View.LAYER_TYPE_NONE, null);
    }

    static void setAlpha(View view, float alpha) {
        view.setAlpha(alpha);
    }

    static void setDisplayZoomControls(WebSettings settings, boolean enabled) {
        settings.setDisplayZoomControls(enabled);
    }

    static void removeJavascriptInterface(WebView webView, String name) {
        webView.removeJavascriptInterface(name);
    }

    static void invalidateOptionsMenu(Activity activity) {
        activity.invalidateOptionsMenu();
    }

    static void recreate(Activity activity) {
        activity.recreate();
    }

    static void setShowAsAction(MenuItem item, int flag) {
        item.setShowAsAction(flag);
    }

    static void detectLeakedClosableObjects(StrictMode.VmPolicy.Builder builder) {
        builder.detectLeakedClosableObjects();
    }

    static AlertDialog.Builder newDialogBuilder(Context context, int theme) {
        return new AlertDialog.Builder(context, theme);
    }

    static void setInMutable(BitmapFactory.Options options) {
        options.inMutable = true;
    }

    static void setInBitmap(BitmapFactory.Options options, Bitmap reuse) {
        options.inBitmap = reuse;
    }

    @SuppressWarnings("deprecation")
    static Notification buildNotification(Context c, int icon, Bitmap largeIcon, CharSequence title,
                                          CharSequence text, PendingIntent open, boolean ongoing, long when) {
        Notification.Builder b = new Notification.Builder(c);
        b.setSmallIcon(icon);
        if (largeIcon != null) b.setLargeIcon(largeIcon);
        b.setContentTitle(title);
        if (text != null) b.setContentText(text);
        b.setContentIntent(open);
        b.setOngoing(ongoing);
        b.setWhen(when);
        return b.getNotification();
    }
}

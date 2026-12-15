package com.oddmarket;

import android.app.Activity;
import android.app.ActivityManager;
import android.view.View;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;

final class Api21 {

    private Api21() {
    }

    static void allowMixedContent(WebSettings settings) {
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
    }

    static void acceptThirdPartyCookies(CookieManager manager, WebView webView) {
        manager.setAcceptThirdPartyCookies(webView, true);
    }

    static void flushCookies(CookieManager manager) {
        manager.flush();
    }

    static void flatten(View view) {
        view.setStateListAnimator(null);
        view.setElevation(0f);
    }

    static void applyBars(Window w, int statusColor, int navigationColor) {
        w.clearFlags(0x04000000 | 0x08000000);
        w.addFlags(0x80000000);
        w.setStatusBarColor(statusColor);
        w.setNavigationBarColor(navigationColor);
    }

    static void setTaskDescription(Activity activity, int color) {
        activity.setTaskDescription(new ActivityManager.TaskDescription(null, null, color));
    }

    static int dialogTheme(boolean dark) {
        return dark ? android.R.style.Theme_Material_Dialog_Alert
                : android.R.style.Theme_Material_Light_Dialog_Alert;
    }
}

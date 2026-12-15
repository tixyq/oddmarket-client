package com.oddmarket;

import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.webkit.CookieManager;
import android.webkit.CookieSyncManager;

public final class CookieHelper {

    private static volatile boolean initialized = false;

    private static final long FLUSH_DEBOUNCE_MS = 300;
    private static Handler flushHandler;
    private static boolean flushPending = false;

    private CookieHelper() {}

    private static volatile Context pendingContext;

    public static void init(Context context) {
        pendingContext = context.getApplicationContext();
    }

    public static void prepare(Context context) {
        if (pendingContext == null && context != null) pendingContext = context.getApplicationContext();
        ensureInit();
    }

    private static synchronized void ensureInit() {
        if (initialized) return;
        Context context = pendingContext;
        if (context == null) return;

        try {
            if (Build.VERSION.SDK_INT < 21) {
                CookieSyncManager.createInstance(context.getApplicationContext());
            }

            CookieManager cookieManager = CookieManager.getInstance();
            cookieManager.setAcceptCookie(true);
        } catch (Throwable t) {
        }

        initialized = true;
    }

    public static void enableCookiesForWebView(android.webkit.WebView webView) {
        if (pendingContext == null) pendingContext = webView.getContext().getApplicationContext();
        ensureInit();
        CookieManager cookieManager = CookieManager.getInstance();
        cookieManager.setAcceptCookie(true);
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                Api21.acceptThirdPartyCookies(cookieManager, webView);
            } catch (Throwable e) {
            }
        }
    }

    public static void flush() {
        synchronized (CookieHelper.class) {
            if (flushPending) return;
            flushPending = true;
        }
        getFlushHandler().postDelayed(new Runnable() {
            public void run() {
                synchronized (CookieHelper.class) {
                    flushPending = false;
                }
                flushNow();
            }
        }, FLUSH_DEBOUNCE_MS);
    }

    private static Handler getFlushHandler() {
        Handler h = flushHandler;
        if (h == null) {
            synchronized (CookieHelper.class) {
                h = flushHandler;
                if (h == null) {

                    h = new Handler(Looper.getMainLooper());
                    flushHandler = h;
                }
            }
        }
        return h;
    }

    private static void flushNow() {
        ensureInit();
        if (Build.VERSION.SDK_INT >= 21) {
            try {
                Api21.flushCookies(CookieManager.getInstance());
            } catch (Throwable e) {
            }
        } else {
            try {
                CookieSyncManager.getInstance().sync();
            } catch (IllegalStateException e) {

            }
        }
    }

    private static final long SESSION_TTL_MS = 30L * 24 * 60 * 60 * 1000;

    public static void clearSessionCookie(String url) {
        ensureInit();
        CookieManager cookieManager = CookieManager.getInstance();
        String[] domains = {"", "; Domain=oddmarket.ct.ws", "; Domain=.oddmarket.ct.ws"};
        String[] paths = {"/", "/c.php"};
        for (int i = 0; i < domains.length; i++) {
            for (int j = 0; j < paths.length; j++) {
                cookieManager.setCookie(url, "PHPSESSID=; Path=" + paths[j] + domains[i]
                        + "; Expires=Thu, 01 Jan 1970 00:00:01 GMT");
            }
        }
        flush();
    }

    public static void persistSession(String url) {
        try {
            ensureInit();
            CookieManager cookieManager = CookieManager.getInstance();
            String all = cookieManager.getCookie(url);
            if (all == null) return;
            String[] parts = all.split(";");
            for (int i = 0; i < parts.length; i++) {
                String part = parts[i].trim();
                if (!part.startsWith("PHPSESSID=")) continue;
                String value = part.substring("PHPSESSID=".length());
                if (value.length() == 0) return;
                java.text.SimpleDateFormat fmt =
                        new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", java.util.Locale.US);
                fmt.setTimeZone(java.util.TimeZone.getTimeZone("GMT"));
                String expires = fmt.format(new java.util.Date(System.currentTimeMillis() + SESSION_TTL_MS));
                cookieManager.setCookie(url, "PHPSESSID=" + value + "; Path=/; Expires=" + expires);
                flush();
                return;
            }
        } catch (Throwable ignored) {
        }
    }
}

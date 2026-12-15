package com.oddmarket;

import android.webkit.WebSettings;

final class Api7 {

    private Api7() {
    }

    static void enableDomStorage(WebSettings settings) {
        settings.setDomStorageEnabled(true);
    }

    static void enableAppCache(WebSettings settings, String path, long maxBytes) {
        settings.setAppCachePath(path);
        settings.setAppCacheMaxSize(maxBytes);
        settings.setAppCacheEnabled(true);
    }
}

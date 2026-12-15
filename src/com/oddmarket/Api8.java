package com.oddmarket;

import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.webkit.WebView;
import android.webkit.WebViewClient;

final class Api8 {

    private Api8() {}

    static int uiMode(Configuration config) {
        return config.uiMode;
    }

    static WebViewClient trustSsl(WebViewClient inner) {
        if (inner instanceof SslTrustingWebViewClient) return inner;
        return new SslForwarder(inner);
    }

    private static final class SslForwarder extends SslTrustingWebViewClient {
        private final WebViewClient inner;

        SslForwarder(WebViewClient inner) {
            this.inner = inner;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView view, String url) {
            return inner.shouldOverrideUrlLoading(view, url);
        }

        @Override
        public void onPageStarted(WebView view, String url, Bitmap favicon) {
            inner.onPageStarted(view, url, favicon);
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            inner.onPageFinished(view, url);
        }

        @Override
        public void onReceivedError(WebView view, int errorCode, String description, String failingUrl) {
            inner.onReceivedError(view, errorCode, description, failingUrl);
        }
    }
}
